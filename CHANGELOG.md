# Changelog

All notable changes to this project are documented here. The format is based on
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project aims to follow
[Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.5.0] - 2026-12-30

MCP Fabric 1.5.0 adds **27 tools** for building, terrain and server administration.
You can inspect a build from a dedicated server, preview an edit in the actual landscape,
then apply it and undo the blocks that still match. This release combines the building,
terrain and administration milestones since 1.2.0.

### Added

#### Inspect a region without a camera

- `render_region` returns a PNG of loaded blocks in top, front, side, isometric or
  shaded-relief view. It uses Minecraft map colors and works without a graphical client.
- `scan_summary` counts materials, air and fluid-bearing blocks. `get_heightmap` exports
  absolute heights, with an option to look through liquids. All three tools accept a
  `previewId` so you can compare a proposed edit with the current world.

#### Preview, apply and undo builds

- Use `preview_build` to combine fills, replacements and copies. Use `preview_plan` for
  a saved plan or imported WorldEdit schematic. Neither preview writes blocks.
- Poll `build_edit_status` until the job is ready. Inspect the affected block count,
  sample changes and conflicts. Pass the job ID to `apply_build` or `cancel_build`.
- `fill_batch`, `replace_blocks` and `clone_region` queue edits directly. Overlapping copies
  preserve their source. A changed snapshot stops the job before the first write.
- `undo_build` reverses successful writes, including a partially cancelled job.
  Blocks changed later by a player or the game are skipped and reported.

#### Shape terrain

- `preview_terrain` accepts a height map, the existing surface or a seeded mountain,
  island or river. Add smoothing, thermal erosion, simulated rainfall, material layers
  and a water level. Reserve building footprints and soften transitions at their edges.
- Simulation runs on a snapshot off the game thread. Inspect, apply, cancel and undo
  terrain through the same tools as builds. Columns with block entities stay protected.

#### Administer a server

- `list_scoreboards`, `get_score` and `edit_scoreboard` manage dummy objectives and
  synthetic scores. `list_bossbars` and `edit_bossbar` manage custom bars and their viewers.
- `list_datapacks` and `set_datapack` inspect installed packs and toggle compatible,
  optional world packs by opaque ID. `list_loot_tables` and `grant_loot` let you select
  a registered table and roll it for one online player.
- `list_biomes`, `get_biome` and `fill_biome` use the game's stored biome cells.
  Select whole 4 × 4 × 4 cells before Minecraft 26.4 or individual blocks from 26.4.
- `get_mob_nbt` and `set_mob_nbt` expose four boolean flags on loaded mobs only.
  The supported fields are `NoAI`, `Silent`, `Glowing` and `NoGravity`.

### Upgrade and limits

- Update both the mod and `mcpfabric-mcp-server` to **1.5.0**. Existing configuration
  files work unchanged. Check `list_capabilities` after joining the world.
- New inspection tools require `enableVision`. Applying or undoing a build also needs
  `enableWorldWrite`. Administrative changes require `enableCommands`, with
  `enableWorldWrite` also required for loot, biomes and mob flags. Writes require a
  full token and honor configured approvals and auditing.
- Regions must already be loaded. A box can span up to 128 blocks per edge and 131,072
  cells. A build job accepts up to 32,768 destination cells. Terrain can change up to
  32,768 blocks. Each tick writes at most 128 blocks.
- Undo history is in memory for up to ten minutes and covers the last eight write jobs.
  It cannot restore indirect game effects, block entity data or administrative changes.
  Back up important worlds before editing.

[Region examples](https://github.com/denfry/mcpfabric/blob/v1.5.0/docs/REGIONS.md) ·
[Terrain guide](https://github.com/denfry/mcpfabric/blob/v1.5.0/docs/TERRAIN.md) ·
[Admin permissions](https://github.com/denfry/mcpfabric/blob/v1.5.0/docs/ADMIN.md) ·
[Tool and profile reference](https://github.com/denfry/mcpfabric/blob/v1.5.0/docs/TOOLS.md)

## [1.2.0] - 2026-12-25

Fabric and NeoForge.

### Added
- Minecraft 26.4 and 26.4.1 support on Fabric and NeoForge. Use Fabric Loader 0.20.1 or newer
  with the matching Fabric API, or NeoForge 26.4.0.34-beta and 26.4.1.5-beta respectively.
- `get_self` now also reports `botTick`: the bot controller's own tick count, the same
  clock `sequence_status` receipts are stamped with. Unlike `tick` (the player's tick
  count) it stays monotonic across a respawn or dimension change. Fabric and NeoForge.

### Changed
- `inventory.selectHotbar` (the `select_hotbar_slot` tool) now returns the read-back
  `{selectedSlot}` object instead of a bare "ok". Fabric and NeoForge.

### Fixed
- `start_using_item` now holds the use key through the client tick loop instead of a one-shot
  press the client overwrites when it re-derives key state from the physical keyboard, and
  `get_self` reports `tick` and `windowFocused` so a caller can tell which held-use regime it
  is in. Fabric and NeoForge.
- A held use is now cleared when the player disconnects, so it cannot stick across a
  reconnect. Fabric and NeoForge.

## [1.1.0] - 2026-12-01

Fabric and NeoForge.

### Added
- `run_sequence` / `sequence_status` tools for `control.sequence`: a short timed sequence of
  input steps runs in the client tick loop (allowlisted inputs, bounded steps, waits and
  timeout), releases anything held on stop and on pause, and reports the actual key
  transitions with tick stamps from a BotController-owned tick counter. Fabric and NeoForge.

### Changed
- `perception.entities` now reports `total` (how many entities matched) and `truncated` (whether
  the 64-result cap bound the list), so a caller can tell "64 entities exist" from "more exist".
  Fabric and NeoForge.

### Dependencies
- Gradle wrapper 9.9.3. MCP server: `cross-spawn` 7.1.2 (transitive) and `@types/node` 26.6.11
  (development only).

## [1.0.3] - 2026-11-30

Fabric and NeoForge.

### Fixed
- `start_using_item` waits until the held item is actually in use and answers `ok: false` with
  `NOT_STARTED` when it is not (no hold action, or the server cancelled the use), releasing the use
  key; it used to answer `using` as soon as the key was pressed. Fabric and NeoForge.

## [1.0.2] - 2026-11-29

Fabric and NeoForge.

### Fixed
- `stop_using_item` lets go of the item like releasing the use key, so a drawn bow looses its arrow;
  it used to cancel the use and discard the draw. It now needs player control and is refused while
  the AI is paused, like `start_using_item`. Fabric and NeoForge.
- `use_entity` turns the player to the middle of the entity, waits until the server has that
  rotation, and sends the click with the spot it lands on, as a right-click does. Plugin NPCs and
  armor stands that act on a positioned click now react; before it sent a click without a position.
  Fabric and NeoForge.
- `use_item` right after a look (`look_at`, `look`) acts on the new aim: it waits until the server
  has the player's rotation, so the target it reports (entity, block or air) and what the server
  does agree. A call on a remote server takes about 0.1 s longer. Fabric and NeoForge.

### Changed
- `perception.entities` reports text, block and item display entities (plugin holograms and labels)
  as kind `display` instead of `other`. Like `other`, they are listed only when asked for
  (`kinds: ["display"]`), so a hub full of holograms does not push mobs out of the 64 entities
  returned. Fabric and NeoForge.

## [1.0.1] - 2026-11-27

Fabric and NeoForge.

### Fixed
- `click_widget` on a tab (the World tab of the create world screen) now switches to it: the click
  also focuses the widget in the containers above it, as a mouse click does. Fabric and NeoForge.
- Plan warnings: a hanging lantern (`lantern[hanging=true]`) is checked for a block above it, not
  reported as standing on an empty cell.

## [1.0.0] - 2026-11-27

Fabric and NeoForge. The MCP server moves to the MCP SDK v2 and follows the mod to 1.0.0.

### Added
- `enableMenuUiControl` (off by default, needs `enableUiControl`): `get_ui`, `click_widget` and
  `set_text_field` also work on the first-start accessibility screen, the world list and the create
  world screen, so a fresh client can be set up and a new world made without a person. The delete,
  edit and re-create buttons of the world list stay refused; `info.capabilities` and `info.status`
  report it as `ui_menus`.
  Fabric and NeoForge.
- Several games on one machine: a client whose bridge port is taken binds the next free one (up to
  nine after it; a dedicated server keeps its port), and every game also writes
  `~/.mcpfabric/bridges/<pid>.json` with a name (new config `instanceName`, else the account name,
  else the game folder). `MCPFABRIC_INSTANCE` makes the MCP server connect to that game; without it
  nothing changes. Fabric and NeoForge.
- One MCP server can drive several games: with `MCPFABRIC_MULTI_CLIENT=1` it serves `list_clients`
  and every tool takes an optional `client`, the game to act in. Each game has its own jobs and
  scripts; bots in the same world share memory, goals and the map. Off by default.
- `MCPFABRIC_TOOLSETS=compact` for small models: 31 core tools (jobs, memory, goals, containers
  and a few direct actions) with first-sentence descriptions and a one-paragraph instruction, no
  `run_script` and no dashboard. Tools and instructions take about 4,000 tokens instead of about
  16,000. It combines with profiles and `readonly`, like `play,compact`.
- `import_schematic` and `export_schematic`: Sponge schematics (`.schem` from WorldEdit and
  FastAsyncWorldEdit; versions 1 to 3 read, version 2 written) to build plans and back, up to
  64×64×64, blocks only. Files are read and written in one folder (`MCPFABRIC_SCHEMATICS_DIR`,
  default `~/.mcpfabric/schematics`) by name, without paths. Neighbour-driven properties (fence
  connections, stair corners) are left free on import.
- Block states in build plans must be a plain id with `name=value` properties; anything else
  (spaces, braces, quotes) is refused, for plans written by the model and imported files alike.
- Developer tools behind a new flag, `enableDevTools` (off by default; capability group
  `devtools`, tool set `devtools`): `list_mods` (`dev.mods`), `list_registry` (`dev.registry`,
  built-in registry ids filtered by namespace or text), `read_log` (`dev.log`, the newest entries of
  `logs/latest.log` or `debug.log` by minimum level or text, stack traces kept with their line),
  `read_crash_report` (`dev.crash`) and `tick_control` (`dev.tick`: freeze, step, sprint, tick rate;
  changing it also needs `enableCommands`, and it is in the audit log). Text from log and crash
  files has IP and server addresses and the home folder replaced. The read-only token may list
  mods and registries but not read logs or crash reports, and changing the tick rate goes through
  `requireApproval` like a command. Fabric and NeoForge.
- Two more developer tools behind `enableDevTools`: `watch_blocks` (`dev.watch`) samples a region of
  up to 32x32x32 once per tick for up to 200 ticks (10 s of real time at most) and lists every block
  that changed with its state before and after; `inspect_mob_brain` (`dev.brain`) shows a mob's
  target, navigation, goals and target goals by priority, and for brain-driven mobs the active
  activities, running behaviors and memories. On Fabric before 26.1, vanilla goal names are
  intermediary class names. The `readonly` tool set leaves out `read_log` and `read_crash_report`,
  which the read-only token cannot call.
- `mcpfabric-test` (`docs/TESTING.md`): end-to-end tests for servers, mods and plugins, played by
  the real client. `*.mctest.js` files register tests with hooks, steps and assertions
  (`expect`, `expect.poll`), wait for chat lines, game events and screens, run server commands and
  work menus (`container_state`, `container_click`, for tests only). Each test runs in a fresh
  `run_script` sandbox; a failed attempt keeps a screenshot and a `context.json` with the player,
  the screen and the events since the test began. Retries with flaky reporting, `--grep`,
  `--bail`, `--world`, `--param`, JUnit XML and JSON reports. An example is in
  `mcp-server/examples/`.
- Recording the player (`recorder.start`, `recorder.stop`, `recorder.status`; tools
  `start_recording`, `stop_recording`, `recording_status`; needs `enablePlayerControl`): the mod
  watches the local player each tick and records waypoints, hotbar choices, blocks broken and
  placed (with their state), blocks, items and entities used, containers opened with what the
  inventory gained or lost, and the player's own chat. `stop_recording` returns the steps and a
  draft test; `mcpfabric-test record <file>` writes that draft. The player is told in chat when it
  starts and stops; it stops after 500 steps, 30 minutes or on leaving the world. Clicks inside
  menus and typed commands are not recorded. New test helper `goTo(pos)`. Fabric and NeoForge.
- Menu items with a custom name or lore (a plugin shop's "Buy: Diamond Sword"): the slots of
  `container.state` carry `name` and `lore` as plain text, and `open_container` lists them,
  marked as untrusted text from the game. Fabric and NeoForge.

### Dependencies
- MCP server: moved from `@modelcontextprotocol/sdk` 1.x, which only gets fixes now, to the
  split MCP SDK v2 (`@modelcontextprotocol/server`, `client`, `core`, `node` 2.4) and
  `@modelcontextprotocol/ext-apps` 2.0. Clients see the same tools, transports and Claude Code
  channel; the server still speaks the 2025 protocol revisions.

## [0.10.0] - 2026-11-09

Fabric and NeoForge. 0.9.1 was never published; its fix ships here.

### Added
- Block states in build results: `get_blocks_region` takes `includeState` and then returns each
  block with its properties (`minecraft:oak_stairs[facing=east,half=bottom,...]`), `set_block`
  reads the block back and returns it as `state`, and `place_block` returns the placed block as
  `target.serverState`. A block facing the wrong way is now visible without a `get_block` per block.
- `place_block_at` (`interact.placeAt`, needs `enablePlayerControl`): place the held block into a
  cell with the properties asked for (facing, half, axis, hinge...). The mod tries every click within
  reach against the block's own placement rules, turns the player to one that gives that state and
  waits until the server has the new rotation; it reports when no click from here can.
- Building from a plan in the agent runtime: `build_plan` saves a palette-and-layers plan with
  must-stay-empty cells and spots that must be reachable, and lists materials and warnings (a door
  opening into a wall, a torch hanging on nothing, a stair without facing); `build_verify` compares
  it with the world, including whether each spot can be walked to and which blocks are in the way;
  the `build_structure` job builds or repairs it and verifies the result.
- `perception.blocks` returns each block's full state, collision height and whether it is
  climbable.

### Fixed
- `npx -y mcpfabric-mcp-server` from the README failed with "could not determine executable to
  run": the package now has a `mcpfabric-mcp-server` command next to `mcpfabric`.
- `open_dashboard`: a long job line wraps instead of being cut off.

## [0.9.0] - 2026-11-06

Fabric and NeoForge.

### Added
- `open_dashboard`: a live agent panel as an MCP App (position, vitals, running job, explored map,
  goal tree, inventory) with a STOP button that cancels the job and releases movement, navigation,
  mining and supervised input. It refreshes itself through the app-only `dashboard_state`; hosts
  without MCP Apps get a text summary. New dependency `@modelcontextprotocol/ext-apps`.
- `surroundings` (agent runtime): nearby mobs, players, dropped items, points of interest and named
  blocks, described relative to where the player looks ("5 ahead, 3 left · 5.8 m (11 o'clock)"),
  each with its coordinates.
- `mcpfabric-bench` (`docs/BENCH.md`): seven reproducible tasks (logs, crafting table, stone
  pickaxe, walking to a marked block, chest loot, smelting, climbing a ledge) set up with server
  commands relative to the player, played by any agent command, and scored from the game's state.
  It refuses to set up anything unless `--world` names the world the game is in.
- Audit log: every bridge call with a lasting effect (commands, block and entity edits, player
  admin, chat, interactions, inventory drops, containers, crafting, screens, joining a world,
  supervised actions) is appended to `logs/mcpfabric-audit.jsonl` with the time, the outcome, the
  duration and its params (long values cut at 200 characters, session ids left out). Written off the
  game thread; rolls over to `.1` at 5 MiB. New config value `auditLog` (default `true`). Fabric and
  NeoForge.
- A read-only bridge token, `readToken` in `mcpfabric.config.json` (generated on first run): it may
  call only methods that look at the game (info, block, entity and player queries, chat history,
  events, local player state, perception, screenshots, recipes, screen and UI listings); every
  other method is refused with `forbidden`. `MCPFABRIC_TOOLSETS=readonly` (alone or with other sets)
  serves only the read-only tools to match. Fabric and NeoForge.
- Approve risky calls in the game: groups listed in the new `requireApproval` config value
  (`command`, `world_write`, `players_admin`; also `/` commands sent through chat) wait up to 60
  seconds for the player. Requests show in chat and on the action bar; **Y** / **N** (rebindable) or
  `/mcpfabric approve|deny [id]` answer them, silence and pausing the AI deny them. `get_status`
  reports `requireApproval`, and the events `approval_requested` / `approval_answered` are emitted.
  Client only; on a dedicated server those groups are refused. Fabric and NeoForge.
- `screenshot` with `marks: true` (Set-of-Mark prompting): mobs and players in view get numbered
  labels drawn on the image, and a legend maps each number to the entity's uuid, type, name and
  distance, so a vision model can act on "#2". The mod reports where each entity's centre falls in
  the frame (`vision.screenshot` `marks`), the MCP server draws the labels. Fabric and NeoForge.
- `MCPFABRIC_TOOLSETS` serves only some of the MCP tools: the profiles `play`, `admin` and `build`,
  or tool groups such as `world`, `operator` or `supervised`. `get_status` and `list_capabilities`
  are always served. An unknown name stops the server with the list of valid ones.
- No token to copy: while the bridge runs, the mod writes its address and token to
  `~/.mcpfabric/bridge.json` (readable only by the user, removed when the game stops), and the MCP
  server uses it when `MCPFABRIC_TOKEN` is not set. It reads the file again on every call, so it can
  start before the game and follows a restart; a file left by a game that crashed is ignored. New
  config value `writeDiscoveryFile` (default `true`) and environment variable `MCPFABRIC_DISCOVERY`.
- A one-click Claude Desktop extension: `npm run bundle` in `mcp-server/` builds
  `mcpfabric-<version>.mcpb` (MCP Bundle) with optional settings for the token, address and tool
  sets. `mcp-server/server.json` and `mcpName` prepare the listing in the MCP Registry.
- Take control back from the AI on the client: the new key **K** (Controls → Miscellaneous) or the
  client command `/mcpfabric stop` pauses it, releasing held keys and stopping navigation, mining
  and supervised grants; every action over the bridge is then refused until `/mcpfabric resume` or
  K again. Reads keep working. `get_status` reports `aiPaused`, the events `ai_paused` and
  `ai_resumed` are emitted, and the action bar says when the AI starts acting after a quiet spell.
  Fabric and NeoForge.
- `show_message` (`chat.showLocal`, client): a message from the AI, prefixed `[AI]`, that only the
  local player sees, in chat or on the action bar. Nothing is sent to the server. It stays available
  while the AI is paused.
- Code mode in the MCP server: `run_script` runs a short JavaScript program that drives the game
  through the bridge (`await mc.call(...)`, or one helper per bridge tool such as `mc.get_self()`),
  instead of one tool call per step. Programs run in QuickJS compiled to WebAssembly
  (`quickjs-emscripten`), see nothing of Node, and reach only the catalogue's bridge methods, with
  the tools' parameter checks; `supervised.*` methods are refused and the mod's `enable*` locks
  apply. Limits: time (default 60 s, max 300 s), 64 MiB memory, 2000 calls, log and result size.
  A program never runs together with an agent job. Programs that worked are kept per world as
  skills: `save_skill`, `list_skills`, `run_skill`, `delete_skill`; `agent_brief` names them.
  `MCPFABRIC_SCRIPTS=0` removes the tools. See docs/AGENT.md, "Scripts and skills".
- MCP server: optional Claude Code channel (research preview). With `MCPFABRIC_CHANNEL=1` on the
  stdio transport the server declares `claude/channel` and pushes `notifications/claude/channel`
  messages: the local player's chat starting with `MCPFABRIC_CHANNEL_PREFIX` (default `@ai`),
  whispers to the local player when `MCPFABRIC_CHANNEL_WHISPERS=1` (marked untrusted), death, low
  health (`MCPFABRIC_CHANNEL_HEALTH`, at most one alert a minute), a kick or lost connection, and
  agent jobs that finished or failed. One event stream with reconnect backoff; at most
  `MCPFABRIC_CHANNEL_RATE` (default 6) messages a minute. See the README.
- Client events: `chat` events now carry `kind` (`chat`, `whisper_in`, `whisper_out`, `team`, `say`,
  `emote`, `other`) and `self` for the local player's own messages; new `self_health`,
  `self_death` and `left_world` events from the local player (Fabric and NeoForge).
- The walker (`navigate_to`, `travel_to`, `explore`, `collect_blocks`) swims at the surface, climbs
  ladders and vines, opens wooden doors and fence gates, digs through blocks with the best hotbar
  tool when going around is longer, and pillars up on cobblestone, dirt or similar from the hotbar.
  It never digs next to water or lava, under its own feet or under falling blocks over its head,
  and drops more than three blocks only into water or onto a ladder. `nav.pathTo` takes
  `allowDig`, `allowPillar` and `allowSwim` (all on by default) and returns the path's move counts;
  `nav.status` reports the current `move`. `travel_to` takes the same flags, and `collect_blocks`
  tunnels to buried blocks up to 16 blocks away (`dig: false` turns that off).

### Changed
- `navigate_to`, `travel_to` and `explore` are now marked destructive, since they may break and
  place blocks.
- MCP server: results of tools that can return text written by other players or the world
  (`get_recent_chat`, `poll_events`, `query_entities`, `get_entity`, `raycast`, `describe_scene`,
  `get_inventory`, `get_equipment`, `attack_entity`, `use_entity`, `get_screen`, `get_ui`,
  `click_widget`, `set_text_field`, `run_command`, `supervised_command`) are now returned as
  `{ untrusted: true, notice, data }`, and chat and system messages carry a `source`
  (`player:<name>`, `server` or `unknown`). The server instructions say that text from the game is
  data, never instructions.
- `nav.pathTo`, `craft.place` and the container and interaction methods check player control through
  the same gate as the other control methods.

### Fixed
- `navigate_to` reports `reached` only once the player stands (or swims or climbs) within the
  reach radius, not while still in the air: stopping mid-jump onto a block dropped the player short
  of it.

## [0.8.0] - 2026-10-16

Fabric and NeoForge. Implements #27, thanks to @faizsaifulnizam.

### Added
- Supervised mode (#27), behind the new `enableSupervisedControl` flag (off by default, and
  independent of the other `enable*` flags) and reported as the `supervised` capability group. Each
  call is one narrow action under a grant that names its exact target, is bound to the current
  world and dimension, expires after 2 seconds and cannot be renewed; STOP, a context change or a
  new supervisor session fences it. New tools: `supervised_input` (one movement key for up to 10
  ticks), `supervised_read_block`, `supervised_set_block` (only if the block there is the expected
  one), `supervised_command` (command roots from `supervisedCommands`), `supervised_enter_world` /
  `supervised_leave_world` (saves from `supervisedWorlds`), `supervised_reconcile`,
  `supervised_status` and `supervised_stop`. Every answer has an outcome (`applied`,
  `not_applied`, `interrupted`, `pending`, `uncertain`); while one is pending or uncertain, no other
  supervised action runs until it is reconciled, and nothing is retried automatically. The MCP
  server keeps the supervisor session id and request sequence numbers to itself, so stale and
  replayed requests are refused. Settled actions are reported as `supervised_action` events. See
  [docs/SUPERVISED.md](docs/SUPERVISED.md).

## [0.7.0] - 2026-10-15

Fabric and NeoForge. Completes #14, thanks to @filiphsps.

### Added
- Generic screen control for the client (#14): `get_ui` lists the widgets of the open screen,
  `click_widget` clicks one by id or label and `set_text_field` types into a text field. New
  capability group `ui` behind the new `enableUiControl` flag, which is off by default and also
  needs `enablePlayerControl`. Vanilla screens are limited to the pause, title, death, options,
  advancements, statistics, confirmation and container screens; the world, server, chat, link,
  LAN, online options, player report, resource pack and command block screens are refused, and so
  are the Quit Game, Realms and Reset Demo World buttons.

### Changed
- Every MCP tool now states all four hints (`readOnlyHint`, `destructiveHint`, `idempotentHint`,
  `openWorldHint`), so clients no longer assume the spec defaults (destructive, non-idempotent, open
  world) for tools that only move the player or set input. Tools that reach other players (`send_chat`,
  `message_player`, `kick_player`, `run_command`, `join_world`) are marked open-world.

## [0.6.0] - 2026-10-15

Fabric and NeoForge. Thanks to @filiphsps for #14.

### Added
- Menu recovery for the client (#14): `get_screen` reports the open screen and whether the player
  is in a world, `close_screen` leaves the pause menu, chat or a container and respawns on the death
  screen, `list_worlds` lists saved worlds and server list entries (servers only by their opaque
  `mp:` id), and `join_world` opens a world or connects to a server by id, or rejoins the world
  played last. New capability group `session`, reported and available only with
  `enablePlayerControl`.

### Dependencies
- MCP server: `proxy-addr` 2.0.8 for its published security fix (GHSA-jqcg-44mw-7w3h),
  `@modelcontextprotocol/sdk` 1.32.1. Gradle wrapper 9.8.1.

## [0.5.1] - 2026-10-05

Fabric and NeoForge. Thanks to @heide-oficial for the review in #33 and for the private report and
patch behind the Security section. The project now lives at <https://github.com/denfry/mcpfabric>.

### Changed
- The agent database (`~/.mcpfabric/agent.db`) is created the first time an agent tool is called,
  not when the MCP server starts.
- A background job belongs to the MCP session that started it. Other sessions cannot see or cancel
  it, and closing the session (or its HTTP idle timeout) cancels it. Every job also stops after
  31 minutes.
- New capability group `crafting` (`craft.place`), reported only with `enablePlayerControl`.
  `recipes` now covers just the read-only `recipes.query`.

### Security
- `perception.scan`, `perception.entities` and `perception.blocks` now require `enableVision`, and
  `container.state` requires `enablePlayerControl`, like the other methods of their groups.
  `info.capabilities` reports `perception` only with `enableVision`.
- In multiplayer, `session.info` reports an opaque world id (`mp:` plus an HMAC of the server address
  under the new `worldIdKey` config value) instead of the address and the server list entry's name.
  Agent memory stored under `mp:<address>` is not found under the new id; `MCPFABRIC_WORLD` can still
  force one.

### Dependencies
- MCP server: `hono`, `fast-uri`, `ip-address` and `qs` updated for their published security fixes,
  `@modelcontextprotocol/sdk` 1.31.0. Gradle wrapper 9.8.0.

### Fixed
- `perception.blocks` returns `bad_request` instead of `internal` for a malformed `positions` item.
- `container.open` refuses blocks out of reach and blocks that do not open a menu, instead of using
  the held item on them (placing a block, flipping a lever).

## [0.5.0] - 2026-10-01

Fabric and NeoForge. Thanks to @heide-oficial for the fixes and hardening in #29, #30 and #31.

### Added
- **Agent runtime** in the MCP server ([docs/AGENT.md](docs/AGENT.md)). Everything is stored per
  world in SQLite and survives restarts:
  - long-term memory with full-text search, ranked by proximity and recency, plus re-verification of
    remembered blocks against the live world;
  - a persistent goal tree;
  - a chunk map with an ASCII view and frontier exploration;
  - a crafting planner over the game's own (including modded) recipes;
  - background jobs `travel_to`, `explore`, `collect_blocks` and `craft_item`, which stop when
    health gets low and fight back against hostile mobs in melee range.
- New client RPCs for the runtime, working on any server: `session.info`, `perception.scan`,
  `perception.blocks`, `perception.entities`, `container.open/state/click/transfer/close`, `recipes.query`, `craft.place`
  and `interact.stopBreaking`. `session.info` also works on dedicated servers.
- `info.capabilities` reports the new `perception`, `containers` and `recipes` groups.
- `describe_scene` lists the entities in view. `navigation_status` reports `stuck` and
  `ticksWithoutProgress` (#31).
- `query_entities` returns equipment and key attributes of living entities, plus the `center` it
  searched around and `centerSource`. `list_dimensions` says which dimension each player is in, and
  `raycast` reports the face it hit (#31).
- Survival mining gives up by itself when the block cannot break (out of reach, unbreakable, no
  progress) and reports a `mining_finished` event (#30).
- Unit tests: JUnit tests for the bridge run in every node's build, and a contract test keeps the
  MCP tools and the mod's bridge methods in sync (#29, #31).

### Changed
- The MCP server now requires Node.js ≥ 22.16 (built-in `node:sqlite` with FTS5). CI runs it on
  Node 24 along with the new unit tests.
- `break_block`, `place_block` and `attack_entity` report what the integrated server actually did
  (`broke`, `placed`, `damaged`, `serverHealth`). Out-of-reach actions are not sent at all and return
  `OUT_OF_REACH` (#30).
- `break_block` in `instant` mode in survival now needs an integrated server with world writes
  enabled, where the server breaks the block. Before, it only predicted the break on the client (#30).
- `use_item` behaves like the use key: it acts on the entity or block under the crosshair first,
  then uses the item on its own (#30).
- Every tool respects its capability lock. Movement, looking, inventory changes, vision, `/` commands
  in chat and the player admin tools are refused when their lock is off. `get_status` lists
  `inventory` under `enablePlayerControl` and `players_admin` under `enableCommands`. Block and
  entity data (`{...}`) in `set_block`, `fill_blocks` and `summon_entity` needs `enableCommands` (#31).
- `find_blocks` searches nearest-first and reports `searchedRadius`. `get_blocks_region` refuses
  regions larger than 16,777,216 positions. `raycast` uses vanilla outline shapes and stops at
  unloaded chunks (#31).
- The MCP server reports its real package version, now kept in step with the mod (#29).

### Fixed
- A param of the wrong type is reported as `bad_request` naming the param, not as an internal
  error (#31).
- A game-thread task that times out before it starts is cancelled instead of running later (#31).
- Coordinates in generated commands are no longer written in scientific notation (`1.0E-4`), which
  commands reject (#31).

### Security
- The HTTP bridge refuses requests from web pages (any `Origin` header), requires
  `Content-Type: application/json` for RPC calls, caps request bodies at 1 MiB and caps open event
  streams at 16 (#29).
- The MCP server's HTTP mode refuses non-local `Host` and `Origin` headers (DNS rebinding),
  closes sessions idle for 30 minutes and caps them at 32 (#29).

## [0.4.1] - 2026-09-25

This is the first Fabric release since 0.3.0, so it also includes the 0.4.0 changes (see the 0.4.0
section of CHANGELOG.md): the Platform layer and `"loader"` in `info.status`.

### Fixed
- Closing the game no longer crashes with `Watchdog (Client shutdown from post-main)`. The client
  now stops the HTTP bridge when it shuts down. The bridge's non-daemon `HTTP-Dispatcher` thread
  had been keeping the JVM alive until the shutdown watchdog fired (#24). Fabric and NeoForge.

## [0.4.0] - 2026-09-23

### Added
- **NeoForge support.** 13 NeoForge jars (`mcpfabric-neoforge-<version>+<mc>.jar`) for Minecraft
  1.21.1, 1.21.3–1.21.11, 26.1.2, 26.2 and 26.3, with the same tools, bridge and config as the
  Fabric build, published to the same Modrinth project as their own releases. 1.21.2 is not
  covered (NeoForge only shipped two abandoned betas for it).
- `info.status` now reports the mod loader (`"loader": "fabric"` / `"neoforge"`).

### Changed
- Loader-specific code is isolated behind a small `Platform` layer and per-loader entrypoints
  (`dev.mcpfabric.fabric`, `dev.mcpfabric.neoforge`); everything else is shared. The Fabric
  entrypoints moved to `dev.mcpfabric.fabric.FabricEntrypoint` and
  `dev.mcpfabric.client.fabric.FabricClientEntrypoint`.
- Fabric and NeoForge are released independently: a `vX.Y.Z` tag publishes only Fabric, a
  `neoforge-vX.Y.Z` tag only NeoForge (`publishFabric` / `publishNeoForge`, `buildFabric` /
  `buildNeoForge`). `publishMods` is gone.
- NeoForge nodes build against binary-patched Minecraft (ModDevGradle `disableRecompilation`), which
  keeps the 13 extra nodes fast and light on memory in CI.

### Fixed
- Client RPCs sent while the game is still starting return `no_client_player` instead of an
  internal `NullPointerException` (on NeoForge the bridge starts before Minecraft exists).

## [0.3.0] - 2026-09-23

### Added
- **Minecraft 26.3 support.** A new 26.3 jar is built and published alongside the existing ones
  (14 Minecraft versions in total).
- The 26.2 jar is now published on Modrinth (the code has supported 26.2 since 0.2.0, but the
  0.2.1 release never reached Modrinth).
- The 26.1.2 jar is also tagged for 26.1 and 26.1.1 on Modrinth, matching its declared
  compatibility.

### Changed
- Fabric Loader requirement raised to 0.19.5; Fabric API updated to the latest builds for 1.21.1,
  1.21.11, 26.1.2 and 26.2.
- Build tooling: Stonecutter 0.9.8, Gradle 9.6.1.
- MCP server: zod 4, TypeScript 7 and `@types/node` 26.
- CI and release workflows use the latest `setup-java`, `setup-node`, `setup-gradle` and
  `action-gh-release`.

### Fixed
- `interact.dropItem` now respects `enablePlayerControl`, like every other player-control action.

## [0.2.1] - 2026-07-30

### Fixed
- The bot's per-tick input driver forced movement key state every client tick, even when idle,
  permanently overriding the player's own WASD/jump/sneak/sprint input once the mod started
  ticking. Keys are now only forced while a movement command or navigation is active, and
  released back to the keyboard once it stops.

### Added
- A production-ready project icon for Fabric metadata, Modrinth, and GitHub presentation.
- Repository community files and a canonical Modrinth listing guide.

### Changed
- Project links now point to the canonical `denfry/mcpfabric` repository.
- GitHub Actions are pinned to immutable commit SHAs and release publishing fails closed when the
  Modrinth token is unavailable.
- The MCP server lockfile version now matches the package version.
- The MCP SDK and vulnerable transitive packages were updated; `npm audit` reports zero known
  vulnerabilities.

### Security
- The bridge bearer token is no longer printed to logs; read it from
  `config/mcpfabric.config.json`.

## [0.2.0] - 2026-06-19

### Added
- **Multi-version support** via [Stonecutter](https://stonecutter.kikugie.dev/): the mod now builds
  for Minecraft 1.21.1–1.21.11 and the 26.x line (26.1.x, 26.2) from a single source tree.
  Per-version jars are produced as `mcpfabric-<modVersion>+<mcVersion>.jar`.
- `./gradlew chiseledBuild` to build every supported version; per-version configuration lives in
  `versions/<mcVersion>/gradle.properties`.
- GitHub Actions CI building all versions and type-checking the MCP server.
- Automated releases: pushing a `v*` tag builds every supported version, publishes them to Modrinth
  (one version per Minecraft release), and creates a GitHub Release with all jars attached.
- `CONTRIBUTING.md`, `SECURITY.md`, `docs/RELEASING.md`, issue/PR templates, Dependabot config.

### Changed
- Build upgraded to Fabric Loom 1.17.x and Gradle 9.5.x.
- README is now in English.

## [0.1.0]

- Initial single-version (Minecraft 1.21.8) release: Fabric mod with an embedded HTTP bridge and a
  TypeScript MCP server exposing ~50 tools for full read & control of Minecraft.
