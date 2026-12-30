# Region jobs

Use these tools with an integrated or dedicated server. They work on loaded chunks only.
The mod reads one dimension per request, defaulting to the overworld. Coordinates are
integers, both corners are included, and the two corners may be in either order.

## Inspect a proposed change

1. Use `scan_summary` and `get_heightmap` with the intended `from`, `to` and `dimension`.
   The map returns absolute heights in `heights[z][x]`, starting at the minimum corner.
   The block count includes air. The fluid count includes waterlogged blocks.
2. Send this example to `preview_build` in a test area, or call `preview_plan` on a saved plan.

```json
{
  "operations": [
    {"type":"fill","from":{"x":0,"y":70,"z":0},"to":{"x":5,"y":70,"z":5},"blockId":"oak_planks","keep":true},
    {"type":"replace","from":{"x":0,"y":70,"z":0},"to":{"x":5,"y":70,"z":0},"match":"oak_planks","blockId":"oak_log[axis=x]"},
    {"type":"clone","from":{"x":0,"y":70,"z":0},"to":{"x":5,"y":70,"z":0},"destination":{"x":0,"y":70,"z":5},"masked":true}
  ]
}
```

3. Poll `build_edit_status` with the returned `jobId` until `state` is `ready`. Check
   `affected` (unique changes), `overwritten` (non-air blocks changing), `sample` and `conflicts`.
   Give `render_region` the same dimension, a box around the build and the ID as `previewId`.
   It overlays proposed blocks on the current world. No blocks have been written.
4. Send `{"jobId":"…"}` to `apply_build` to commit or `cancel_build` to discard.
   Poll the same ID through `validating` and `writing`. A queued call is not a completed edit.
5. For `done`, `cancelled`, `failed` or `conflict`, inspect `written` and `canUndo`.
   `undo_build` restores matching cells in reverse order. Poll until `undoing` ends,
   then check `restored` and `conflictExamples`. Later changes are skipped.

## Direct operations

- `fill_batch` takes a `fills` array of fill objects without the `type` field.
  `keep: true` only fills air.
- `replace_blocks` takes the fields of one replace operation without `type`.
  `match` compares block IDs and ignores properties.
- `clone_region` takes one clone operation without `type`. The destination is the new
  minimum corner. Overlapping copies read the whole source before changing the destination.
  `masked: true` skips source air.

These calls plan and validate automatically, then write. Later operations see earlier operations
in the same request. The mod rejects invalid states, NBT and block entity edits (including
containers and signs) before the first write. Separate preview and application when you need
to review the effect. The renderer uses map colors, so it omits blocks without map colors.

## Limits and permissions

- Reads require `enableVision`. A read token may inspect, preview and poll. Only a full token
  can cancel, apply or undo. Writes also require `enableWorldWrite`, respect `world_write`
  approval and stop on player takeover. A stop never waits for approval.
- Each box is at most 128 cells per edge and 131,072 cells by volume. A block job accepts
  up to 2,048 operations and 32,768 destination cells in total, counting overlaps.
- One job runs at a time on the server. A tick processes at most 1,024 planning or validation
  steps or 128 writes, with a 3 ms soft budget between steps. Check status after a busy response.
- Up to four ready previews and the last eight completed write jobs are kept in memory.
  An active job times out after ten minutes. Inactive entries expire after ten minutes.
  A server restart or leaving the single-player world clears the history.
- The server checks its snapshot before the first write, then checks each target again before
  changing it. Other players and simulation can still change blocks while a job runs. A conflict
  during writing stops further changes and preserves the undo record for the successful prefix.
- Undo covers directly written block states. It cannot restore entities, elapsed time, drops,
  scheduled ticks or indirect effects of fluids, gravity, redstone or other mods. Use backups
  for important worlds. Audit logs record the request and the final `world.editResult`.
