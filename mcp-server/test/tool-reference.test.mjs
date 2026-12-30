import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

import { referencePath, toolReference } from "../scripts/tool-reference.mjs";

test("the reference lists the tools, profiles and parameters served by the compiled MCP server", async () => {
  const committed = readFileSync(referencePath, "utf8").replaceAll("\r\n", "\n");
  assert.equal(committed, await toolReference(), "Run npm run docs:tools in mcp-server/ and commit docs/TOOLS.md.");
});
