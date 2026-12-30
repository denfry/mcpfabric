# Structured server administration

Use these tools with a running integrated or dedicated server. They are part of the
`operator` group in the `admin` and `all` profiles. Check `list_capabilities` after
joining a world. The server checks permissions on every request.

| Capability | Requires | Tools |
| --- | --- | --- |
| `admin_read` | `enableVision`, either token | `list_scoreboards`, `get_score`, `list_bossbars`, `list_datapacks`, `list_loot_tables`, `list_biomes`, `get_biome`, `get_mob_nbt` |
| `admin_write` | `enableVision`, `enableCommands`, full token | `edit_scoreboard`, `edit_bossbar`, `set_datapack` |
| `admin_world` | All `admin_write` requirements plus `enableWorldWrite` | `grant_loot`, `fill_biome`, `set_mob_nbt` |

All six changes respect pause, `auditLog` and the `command` approval group.
The last three also honor `world_write`. Giving loot honors `players_admin` as well.
If any applicable group is in `requireApproval`, the player must approve the call once.
A dedicated server has no approval screen, so it refuses these calls. Changes are immediate
and outside the block undo history. Save the previous settings and back up important worlds.

The list tools sort by ID. Use optional `prefix`, `limit` (1–256, default 64) and `offset`
(default 0). If `truncated` is true, supply `nextOffset` as `offset` for the next page.
Use the same filters. IDs and contents can change during a reload.

## Scoreboards and boss bars

- `list_scoreboards` returns objective IDs of up to 16 letters, digits or `_ . + -` and
  the `dummy` and `readOnly` flags. Scores are available only for a specified synthetic
  holder such as `#round`. No real-player entries or arbitrary display text are returned.
- With `edit_scoreboard`, send `{"objective":"quest","action":"create"}`. Then send
  `{"objective":"quest","action":"set","holder":"#round","value":2}`.
  Use `get_score` with only `objective` and `holder`. Action `add` takes a signed delta.
  `reset` drops one synthetic score. `remove` deletes the **entire** dummy objective and
  its scores, including any added separately in the game.
- `list_bossbars` lists custom bars and viewer counts. Use `edit_bossbar` with
  `{"action":"create","id":"quest:progress"}` to use the ID as its title. Then send
  `{"action":"set","id":"quest:progress","max":10,"value":3,"color":"green"}`.
  Optional fields include `style` and `visible`. Use `show` or `hide` with one online
  player `uuid` and the bar ID to change membership. `remove` deletes the bar.

## Data packs and loot tables

`list_datapacks` returns opaque IDs, enabled state, compatibility and editability.
Given the exact file name of a known local pack, filter with `{"fileName":"example.zip"}`.
Only compatible, optional world packs with simple filenames are editable. Built-in packs
and loader packs are excluded from writes. No paths, titles or descriptions are returned.

Use `set_datapack` with `id` and `enabled` only for a trusted installed pack. A pack reload
can change registries and run pack functions for the whole server. `reloadRequested`
reports whether a reload was requested. Check `list_datapacks` after the reload before
starting another change. Inspect the game's log locally if the state did not change.

`list_loot_tables` accepts a prefix such as `minecraft:chests/`. `grant_loot` takes a
registered `table` and one online player's `uuid`. It rolls once using the vanilla loot
command. Check the recipient's inventory before retrying. Every call rolls again.

## Biomes and mob flags

- `get_biome` takes `pos` and an optional `dimension`. It returns the registry ID and
  stored cell bounds. `list_biomes` lists valid IDs. `fill_biome` takes `from`, `to`,
  `biome` and an optional `dimension`. Both corners are included. The limit is 32,768
  blocks with no edge over 128 blocks. All affected chunks must already be loaded.
- Before Minecraft 26.4, stored cells measure 4 × 4 × 4. Each minimum coordinate must be
  divisible by four and each edge length a multiple of four. For example, select
  `[0,64,0]` through `[3,67,3]` using coordinate objects. From 26.4 a single block is
  sufficient. This changes biome data, leaving existing blocks in place.
- `get_mob_nbt` takes one loaded living mob's `uuid` from `query_entities`.
  `set_mob_nbt` also takes one `field` and a boolean `value`. The complete allowlist is
  `NoAI`, `Silent`, `Glowing` and `NoGravity`. The server uses Minecraft's typed methods
  for these flags. Players, raw tags, paths, inventories, commands and arbitrary entity
  data are outside this interface.

These constraints apply to the structured tools. The separate `run_command` tool has
operator privileges. To grant observation only, use a read token with the `readonly`
filter. Tool profiles by themselves do not restrict bridge permissions.
