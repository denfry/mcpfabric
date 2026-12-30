# Roadmap

## 1.5.0 · Regions, terrain and server administration

[1.5.0](../CHANGELOG.md#150---2026-12-30) combines three development milestones in a
single upgrade from 1.2.0. There are no separate 1.3.0 or 1.4.0 installs.

| Milestone | What you can do | Guide |
| --- | --- | --- |
| 1.3 · Building and inspection | Inspect loaded blocks on a server with no camera. Preview, apply, cancel and undo a bounded edit or saved plan. | [Region jobs](REGIONS.md) |
| 1.4 · Terrain | Import heights or generate seeded relief. Protect building footprints and preview erosion and material changes. | [Terrain](TERRAIN.md) |
| 1.5 · Administration | Inspect and manage scoreboards, boss bars, data packs, loot, biomes and selected mob flags. | [Server administration](ADMIN.md) |

The [tool reference](TOOLS.md) is generated from MCP discovery for each profile.
Run `npm run docs:tools` in `mcp-server/` after changing the catalogue.
The test suite checks the committed table against the server.

## 1.6.0 · Addon API

The next milestone is a supported way for other mods to register MCP tools.
The design discussion is open in [#133](https://github.com/denfry/mcpfabric/issues/133).
The existing `McpFabric.router()` is an internal implementation detail.

- Define a versioned, loader-independent registration API with namespaced IDs, descriptions,
  input schemas and tool hints. Reject naming conflicts.
- Discover explicitly enabled addons and update the advertised tools as games come online
  or disconnect. Keep stdio, Streamable HTTP and multiple game instances working.
- Have the bridge enforce permissions, token scope, approvals and audit rules independently
  of addon hints. Verify the behavior when an addon is missing or disabled.
- Use a Litematica addon as a proposed integration test. Start by reading the missing
  materials for a schematic and moving its placement. Keep the optional integration
  separate from the core mod.

## Distribution

- **Small local setups.** Use the existing stdio transport with
  `MCPFABRIC_TOOLSETS=world,readonly` and the read token to inspect a server without
  starting the agent runtime or the script host. Use `build,agent` when you need saved
  plans. A separate transport would add another connection and authentication path.
- **CurseForge.** The [upload API](https://support.curseforge.com/support/solutions/articles/9000197321-curseforge-upload-api)
  can publish the existing loader-specific jars with a project ID, an upload token and
  matching game version metadata. Keep it separate from the current release process
  until the project, credentials and duplicate-upload handling are ready.
  See [Releasing](RELEASING.md).

## Release checks

- Run MCP type checking and contract tests, then Java tests on both loaders.
- Build every supported node in CI. Exercise new behavior in both dev clients and test
  server-only features on a dedicated server.
- Record tested versions, limits and known gaps in the release PR before tagging.
