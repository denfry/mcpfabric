import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync, readdirSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

// Runs against the compiled server: npm run build first (npm test does).
import { AGENT_TOOLS } from "../dist/agent/tools.js";
import { SCRIPT_TOOLS } from "../dist/script/tools.js";
import { TOOLS } from "../dist/tools.js";

const repoRoot = join(dirname(fileURLToPath(import.meta.url)), "..", "..");

function filesEndingWith(dir, suffix) {
  return readdirSync(dir, { withFileTypes: true }).flatMap((entry) => {
    const path = join(dir, entry.name);
    if (entry.isDirectory()) return filesEndingWith(path, suffix);
    return entry.name.endsWith(suffix) ? [path] : [];
  });
}

/** Bridge methods the mod registers (router.register("method", ...)) in src/. */
function registeredMethods() {
  const methods = new Set();
  for (const file of filesEndingWith(join(repoRoot, "src"), ".java")) {
    for (const match of readFileSync(file, "utf8").matchAll(/router\.register\("([^"]+)"/g)) methods.add(match[1]);
  }
  return methods;
}

/** Bridge methods the MCP server calls itself (bridge.call("method", ...)) in mcp-server/src/: the agent runtime, the supervisor session. */
function agentMethods() {
  const methods = new Set();
  for (const file of filesEndingWith(join(repoRoot, "mcp-server", "src"), ".ts")) {
    for (const match of readFileSync(file, "utf8").matchAll(/bridge\.call(?:<[^>]*>)?\(\s*"([^"]+)"/g)) methods.add(match[1]);
  }
  return methods;
}

test("every tool calls a bridge method the mod registers, and every method is used", () => {
  const registered = registeredMethods();
  const agent = agentMethods();
  assert.ok(agent.size > 0, "no bridge.call calls found under mcp-server/src/");
  const used = new Set([...TOOLS.map((tool) => tool.method), ...agent]);
  assert.ok(registered.size > 0, "no router.register calls found under src/");
  assert.deepEqual([...used].filter((m) => !registered.has(m)).sort(), [], "tools calling a method the mod does not register");
  assert.deepEqual([...registered].filter((m) => !used.has(m)).sort(), [], "registered methods no tool or agent skill uses");
});

test("render_region uses a read-only image result with a top view by default", () => {
  const render = TOOLS.find((t) => t.name === "render_region");
  assert.equal(render.method, "world.renderRegion");
  assert.equal(render.annotations.readOnlyHint, true);
  assert.equal(render.kind, "image");
  assert.equal(render.inputSchema.view.parse(undefined), "top");
  assert.equal(render.inputSchema.from.safeParse({ x: 0.5, y: 64, z: 0 }).success, false);
});

test("loaded region reads share the same integer corners and allow the observer", () => {
  for (const name of ["scan_summary", "get_heightmap", "render_region", "preview_terrain"]) {
    const tool = TOOLS.find((t) => t.name === name);
    assert.ok(tool.annotations.readOnlyHint && !tool.fullToken);
    assert.equal(tool.inputSchema.to.safeParse({ x: 30000000, y: 64, z: 1 }).success, false);
  }
  assert.equal(TOOLS.find((t) => t.name === "render_region").inputSchema.view.parse("hillshade"), "hillshade");
});

test("region write tools need full access, validation and audit", () => {
  const java = (...path) => readFileSync(join(repoRoot, "src/main/java/dev/mcpfabric", ...path), "utf8");
  const audit = java("bridge/AuditLog.java");
  const approvals = java("handlers/support/Approvals.java");
  for (const name of ["fill_batch", "replace_blocks", "clone_region", "apply_build", "undo_build"]) {
    const tool = TOOLS.find((t) => t.name === name);
    assert.ok(tool.annotations.destructiveHint && !tool.annotations.readOnlyHint, name);
    assert.ok(audit.includes(`"${tool.method}"`), name);
    assert.ok(approvals.includes(`Map.entry("${tool.method}", "world_write")`), name);
  }
});

test("structured server administration has explicit read and write permissions", () => {
  const root = join(repoRoot, "src/main/java/dev/mcpfabric");
  const audit = readFileSync(join(root, "bridge/AuditLog.java"), "utf8");
  const approvals = readFileSync(join(root, "handlers/support/Approvals.java"), "utf8");
  const handlers = readFileSync(join(root, "handlers/AdminHandlers.java"), "utf8");
  const changes = ["edit_scoreboard", "edit_bossbar", "set_datapack", "grant_loot", "fill_biome", "set_mob_nbt"];
  const world = ["grant_loot", "fill_biome", "set_mob_nbt"];
  const admin = TOOLS.filter((t) => t.method.startsWith("admin."));
  assert.equal(admin.length, 14);
  for (const { name, method, annotations } of admin) {
    const write = changes.includes(name);
    const group = world.includes(name) ? "WORLD" : write ? "ADMIN" : "READ";
    assert.ok(handlers.includes(`"${method}", ctx -> call(ctx, Access.${group},`), method);
    assert.equal(annotations.readOnlyHint, !write, method);
    assert.equal(annotations.destructiveHint, write, method);
    assert.equal(audit.includes(`"${method}"`), write, method);
    assert.equal(approvals.includes(`Map.entry("${method}", "command")`), write, method);
  }
});

test("every tool states all four MCP hints, consistently", () => {
  const hints = ["readOnlyHint", "destructiveHint", "idempotentHint", "openWorldHint"];
  for (const tool of [...TOOLS, ...AGENT_TOOLS, ...SCRIPT_TOOLS]) {
    for (const hint of hints) assert.equal(typeof tool.annotations?.[hint], "boolean", `${tool.name} lacks ${hint}`);
    if (tool.annotations.readOnlyHint) assert.equal(tool.annotations.destructiveHint, false, `${tool.name} is read-only but destructive`);
  }
  const run = TOOLS.find((tool) => tool.name === "run_command");
  assert.deepEqual(run.annotations, { readOnlyHint: false, destructiveHint: true, idempotentHint: false, openWorldHint: true });
  // A script can do what run_command and send_chat do.
  for (const name of ["run_script", "run_skill"]) {
    assert.deepEqual(SCRIPT_TOOLS.find((tool) => tool.name === name).annotations, run.annotations, `${name} hints`);
  }
});

test("tool names are unique across the bridge, agent and script tools", () => {
  const names = [...TOOLS, ...AGENT_TOOLS, ...SCRIPT_TOOLS].map((tool) => tool.name);
  assert.equal(new Set(names).size, names.length);
});

test("the read-only token allows exactly the methods of the read-only bridge tools", () => {
  const java = readFileSync(join(repoRoot, "src", "main", "java", "dev", "mcpfabric", "bridge", "ReadAccess.java"), "utf8");
  const block = /Set\.of\(([\s\S]*?)\);/.exec(java)[1];
  const allowed = new Set([...block.matchAll(/"([^"]+)"/g)].map((m) => m[1]));
  const registered = registeredMethods();
  assert.deepEqual([...allowed].filter((m) => !registered.has(m)).sort(), [], "ReadAccess lists methods the mod does not register");
  // Supervised reads run under a grant of a supervisor session, which only the full token can open.
  // Logs and crash reports only read, but can hold private text; they need the full token.
  const readTools = TOOLS.filter((t) => t.annotations.readOnlyHint && !t.supervised && !t.fullToken);
  assert.deepEqual(readTools.filter((t) => !allowed.has(t.method)).map((t) => `${t.name} (${t.method})`).sort(), [], "read-only tools the read token cannot call");
  const writing = TOOLS.filter((t) => !t.annotations.readOnlyHint && allowed.has(t.method));
  assert.deepEqual(writing.map((t) => t.name).sort(), [], "ReadAccess allows a method of a tool that is not read-only");
  const fullOnly = TOOLS.filter((t) => t.fullToken && allowed.has(t.method));
  assert.deepEqual(fullOnly.map((t) => t.name).sort(), [], "ReadAccess allows a method of a tool marked fullToken");
});
