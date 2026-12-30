# Terrain previews

`preview_terrain` uses the same [region jobs](REGIONS.md) as building. It takes a snapshot
of loaded blocks in one dimension, computes an elevation for each column off the game thread,
then plans individual block changes on the server thread. The preview requires `enableVision`.
Applying it needs a full token, `enableWorldWrite` and any configured `world_write` approval.

## Example

Try a small hill on an open test site. Select a box that includes its base and the entire
height you want to edit. Blocks above and below the box are outside the calculation.

```json
{
  "from": {"x":0,"y":60,"z":0},
  "to": {"x":31,"y":85,"z":23},
  "preset": "mountain",
  "baseY": 64,
  "amplitude": 14,
  "seed": 425,
  "smooth": 2,
  "thermal": 3,
  "droplets": 700,
  "layers": [
    {"blockId":"grass_block"},
    {"blockId":"dirt","thickness":2},
    {"blockId":"stone"}
  ],
  "protect": [{"from":{"x":12,"y":60,"z":8},"to":{"x":16,"y":85,"z":11}}],
  "apron": 3
}
```

1. Call `preview_terrain` and poll `build_edit_status` with its `jobId`. The state may switch
   between `planning` and `simulating`. Wait for `ready` and inspect `affected`, `overwritten`,
   `terrain.protectedColumns`, `raised`, `lowered` and `maxDelta`. Height counts exclude
   material-only changes and water.
2. Use the same box and dimension with `get_heightmap`, `scan_summary` or `render_region`.
   Pass the job ID as `previewId` to see proposed changes over the current world. Omit it for
   the original view. For dry elevations use `includeFluids: false` in `get_heightmap`.
3. Call `apply_build` or `cancel_build` with the ID. Check status through completion. A stale
   snapshot reports conflicts before writing. Changes during writing can stop the job partway.
   Use `undo_build` for successful writes that still match. Back up important worlds first.

## Elevation, protection and materials

- The box is inclusive, up to 128 blocks per edge, 131,072 cells total and 32,768 changes.
  Surface height is the highest non-air, non-liquid block in the selected Y interval.
- `existing` uses that surface. `heightmap` imports absolute integer Y values in
  `heights[z][x]`, ordered by increasing Z and X from the minimum corner. Match the exact box
  depth and width. A `null` leaves the column untouched. The preset defaults to `heightmap`
  with `heights`, otherwise `existing`.
- `mountain`, `island` and `river` take an absolute `baseY` (default mid-height) and
  `amplitude` (1–128, default a third of the height, at least one block). They generate
  box-relative relief. Heights are clipped to the box. The same snapshot, options and
  signed 32-bit `seed` (default 0) reproduce a preview.
- After generation, `smooth` averages adjacent elevations (0–32 passes). `thermal`
  transfers material down slopes steeper than one block (0–64 passes). `droplets`
  simulates 0–50,000 rain drops, each carrying sediment downhill for up to 48 steps.
  These are height-field approximations. Each option defaults to zero.
- `protect` reserves whole X/Z footprints of up to 32 boxes. `apron` eases **height**
  changes around protected columns over 0–16 blocks of Manhattan distance. Materials and
  water outside the footprint can still change. Block entities always protect their column.
  By default the mod skips columns containing blocks outside a conservative terrain list.
  This also skips many plants, ores and trees. A stone structure can look natural, so
  explicitly reserve buildings. `protectStructures: false` turns off the terrain list check.
- `layers` specifies up to 16 surface materials, top down, each one block thick unless
  `thickness` is given. Their total thickness must fit the box. New fill deeper than the
  last layer repeats that layer. Without layers it uses the old top block or stone.
  Existing material and caves below the layers are preserved. Terrain layers cannot be
  air, liquids or block entities.
- A supplied `waterLevel` fills above the new surface through this absolute Y and clears
  higher liquids. Without it, existing liquids above the new surface stay in place.
  Flow, gravity, vegetation and other game updates can change the result after application.
