# Roadmap

[1.2.0](../CHANGELOG.md) is the released baseline. The milestones below describe priorities,
not release dates. Each feature targets Fabric and NeoForge. Patch releases can ship fixes
independently. Changes to permissions, dependencies or supported versions need separate review.

## 1.3.0 · Building and inspection

The first goal is to let a player inspect a build on a dedicated server without connecting
a graphical client. The next goal is to reduce calls for large edits while keeping them reversible.

| Stage | Work | Acceptance check |
| --- | --- | --- |
| In development | `render_region` returns a PNG from loaded blocks in top, front, side or isometric view | Check orientation against an asymmetric build, verify the vision lock and reject unloaded chunks. |
| Next | Summarize a region by block type and export its height map | Compare counts and heights with a known fixture, including air and water. |
| Planned | Preview a plan and report affected blocks before writing | A preview leaves the world unchanged and reports conflicts. |
| Planned | Batch fills, filtered replacements and region copies | Validate the entire request before the first write. Bound total work per tick and report partial progress on cancellation. |
| Planned | Undo a bounded edit | Restore block states without overwriting later changes. Refuse unsupported block entity data before editing. |

Keep the existing player-driven build path and schematic support. Direct edits must use the
world-write lock and respect pause, approval and audit settings. Add relief shading after
the height map is available.

## 1.4.0 · Terrain

Use the preview, edit and undo paths from 1.3.0 for height maps, layered materials and smoothing.
Then add thermal and hydraulic erosion with a seed, protected areas and cancellation.
Run simulation on snapshots off the game thread and apply changes in bounded batches.

A release candidate should reproduce the same preview for a fixed seed, leave protected cells
unchanged and report any differences between the preview and the live world before applying it.

## 1.5.0 · Server administration

Start with structured reads for scoreboards, boss bars, loot tables, datapacks and biomes.
Review permissions and data exposure before adding mutations or selected NBT fields.
Document which operations require administrative access and test each with a read-only token.

## Distribution and documentation

Generate the tool reference from the catalogue and show which tools each profile exposes.
Evaluate CurseForge publishing and a lightweight connection option separately from gameplay
changes. Keep existing stdio and Streamable HTTP clients working.

## Release checks

- Run MCP type checking, contract tests and Java tests on both loaders.
- Build every supported node in CI. Exercise new behaviour in both dev clients and test
  server-only features on a dedicated server.
- Record tested versions, limits and known gaps in the release PR before tagging.
