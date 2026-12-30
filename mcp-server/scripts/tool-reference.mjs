// Read the released MCP interface from local stdio processes. No running game or user token is needed.
import { mkdtempSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { basename, dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

import { Client } from "@modelcontextprotocol/client";
import { StdioClientTransport } from "@modelcontextprotocol/client/stdio";

import { TOOLS } from "../dist/tools.js";
import { AGENT_TOOLS } from "../dist/agent/tools.js";
import { SCRIPT_TOOLS } from "../dist/script/tools.js";
import { DASHBOARD_TOOLS } from "../dist/dashboard/register.js";
import { COMPACT, groupOfMethod, READONLY, TOOL_PROFILES } from "../dist/toolsets.js";

const root = fileURLToPath(new URL("../", import.meta.url));
export const referencePath = join(root, "../docs/TOOLS.md");
const profiles = [...Object.keys(TOOL_PROFILES), READONLY, COMPACT];
const groups = new Map([
  ...TOOLS.map((tool) => [tool.name, groupOfMethod(tool.method)]),
  ...AGENT_TOOLS.map((tool) => [tool.name, "agent"]),
  ...SCRIPT_TOOLS.map((tool) => [tool.name, "script"]),
  ...DASHBOARD_TOOLS.map((name) => [name, "dashboard"]),
]);
const rpc = new Map(TOOLS.map((tool) => [tool.name, tool.method]));

async function catalogue(profile, dir) {
  const client = new Client({ name: "tool-reference", version: "1" });
  const transport = new StdioClientTransport({
    command: process.execPath,
    args: [join(root, "dist/index.js")],
    env: {
      MCPFABRIC_URL: "http://127.0.0.1:9",
      MCPFABRIC_TOKEN: "tool-reference",
      MCPFABRIC_DATA_DIR: dir,
      MCPFABRIC_TOOLSETS: profile,
      MCPFABRIC_TRANSPORT: "stdio",
      MCPFABRIC_AGENT: "1",
      MCPFABRIC_SCRIPTS: "1",
    },
    stderr: "ignore",
  });
  try {
    await client.connect(transport);
    const tools = new Map();
    let cursor;
    do {
      const page = await client.listTools(cursor ? { cursor } : {});
      for (const tool of page.tools) tools.set(tool.name, tool);
      cursor = page.nextCursor;
    } while (cursor);
    return tools;
  } finally {
    await client.close();
  }
}

const code = (text) => "`" + text + "`";
const escape = (text) => text.replaceAll("|", "&#124;").replace(/\s+/g, " ").trim();

function render(sets) {
  const all = sets.get("all");
  if (all.size !== groups.size || [...groups.keys()].some((name) => !all.has(name))) {
    throw new Error("The all profile disagrees with the local catalogues. Check the Node.js runtime and tool registrations.");
  }
  const lines = [
    "# Tool reference",
    "",
    "This table comes from " + code("tools/list") + " on the local MCP server with the agent runtime and scripts enabled.",
    "Regenerate it with " + code("npm run docs:tools") + " in " + code("mcp-server/") + ".",
    "",
    "Set " + code("MCPFABRIC_TOOLSETS") + " to a profile or comma-separated groups. The default is " + code("all") + ".",
    "Every tool below appears in " + code("all") + ". A check marks membership in another profile.",
    "The last two columns show the " + code("readonly") + " and " + code("compact") + " filters applied individually to all groups.",
    "Optional arguments end in " + code("?") + ". The live schema supplies types, defaults and bounds.",
    "",
    "| Profile or filter | Tools |",
    "| --- | ---: |",
    ...profiles.map((p) => "| " + code(p) + " | " + sets.get(p).size + " |"),
    "",
    "Profiles control discovery. Bridge tokens, server presence, capability locks and approvals still apply.",
    "Multi-client discovery adds " + code("list_clients") + " and an optional " + code("client") + " argument to game tools.",
    "The dashboard follows the default game. Its state and stop tools are for the panel.",
    "",
    "See [region jobs](REGIONS.md), [terrain](TERRAIN.md), [administration](ADMIN.md) and [agent tools](AGENT.md) for examples.",
    "",
  ];
  const columns = profiles.filter((p) => p !== "all");
  for (const group of [...new Set(groups.values())].sort()) {
    const names = [...groups.keys()].filter((name) => groups.get(name) === group).sort();
    lines.push("## " + group, "",
      "| Tool | Purpose | Arguments | " + columns.map(code).join(" | ") + " |",
      "| --- | --- | --- | " + columns.map(() => ":---:").join(" | ") + " |");
    for (const name of names) {
      const tool = all.get(name);
      const required = new Set(tool.inputSchema.required ?? []);
      const args = Object.keys(tool.inputSchema.properties ?? {}).map((arg) => code(arg + (required.has(arg) ? "" : "?")));
      const purpose = escape(tool.title ?? name);
      const method = rpc.has(name) ? "<br>" + code(rpc.get(name)) : "";
      const flags = columns.map((p) => sets.get(p).has(name) ? "✓" : "");
      lines.push("| " + [code(name) + method, purpose, args.join(", ") || "—", ...flags].join(" | ") + " |");
    }
    lines.push("");
  }
  return lines.join("\n");
}

export async function toolReference() {
  const parent = resolve(tmpdir());
  const dir = mkdtempSync(join(parent, "mcpfabric-reference-"));
  try {
    const sets = new Map();
    for (const profile of profiles) sets.set(profile, await catalogue(profile, dir));
    return render(sets);
  } finally {
    if (dirname(dir) === parent && basename(dir).startsWith("mcpfabric-reference-")) {
      rmSync(dir, { recursive: true, force: true, maxRetries: 3 });
    }
  }
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const current = await toolReference();
  if (process.argv.includes("--check")) {
    if (readFileSync(referencePath, "utf8").replaceAll("\r\n", "\n") !== current) {
      throw new Error("docs/TOOLS.md is stale. Run npm run docs:tools in mcp-server/.");
    }
  } else {
    writeFileSync(referencePath, current);
  }
}
