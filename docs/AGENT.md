# Agent runtime

The MCP server now includes an agent runtime on top of the bridge tools. The bridge tools are the
agent's "body": move, mine, look. The runtime adds the state an autonomous Minecraft agent needs to
work across many sessions:

- **long-term memory**: notes, places, storage contents, events and skills, with full-text search;
- **a persistent goal tree**;
- **a chunk-level world map** with exploration by frontier;
- **a crafting planner** over the game's own recipes, vanilla and modded;
- **background jobs** that run multi-step actions without the model driving every tick.

All of it is stored per world in one SQLite file (`~/.mcpfabric/agent.db`). The file is created the
first time an agent tool is called, not when the server starts. A new conversation can pick up
where the last one stopped. Call `agent_brief` first.

## Where things live

```
Claude / any MCP client ── reasoning, planning, deciding what to do next
        │ MCP
mcp-server (Node)
  ├─ tools.ts            bridge tools (thin forwarders)          "body" primitives
  └─ agent/              agent runtime                            "memory + cerebellum"
       memory.ts         memories + FTS5 search + ledger
       goals.ts          goal tree
       worldmap.ts       chunk map, frontier, ASCII map
       observe.ts        scan → map + places (incremental "index update")
       planner.ts        recipe graph → craft/smelt steps
       jobs.ts, skills.ts  travel / explore / collect / craft / build jobs
       build.ts          build plans: palette + layers, lint, verify, walking check
  └─ script/             code mode                                 programs instead of round trips
       sandbox.ts        QuickJS (WebAssembly) sandbox, limits
       tools.ts          run_script, skill tools, the call gate
       skills.ts         saved programs per world
        │ HTTP /rpc
mod (Fabric / NeoForge) ── perception, actions, tick-level executors (A* walking, mining)
```

The runtime lives in TypeScript and not in the mod on purpose. Every Java feature has to compile
for 14 Minecraft versions × 2 loaders, while the runtime is version-independent and can be unit
tested without a game. The mod only gained what needs game access:

| RPC | Side | What it returns |
|---|---|---|
| `session.info` | client / server | a stable world id: `sp:<save folder>`, `mp:<opaque id>` (an HMAC of the address with the mod's `worldIdKey`, so the address never leaves the game), `server:<level name>` |
| `perception.scan` | client | per-chunk surface height, biome and ore/log counts; points of interest (containers, workstations, beds, portals, spawners); positions of requested blocks |
| `perception.blocks` | client | block ids and full states at positions, the top of each collision box and whether it is climbable (for the walking check), optionally with the best hotbar tool and whether it can harvest the block |
| `interact.placeAt` | client | place the held block into a cell with given properties: the mod tries every click within reach against the block's placement rules and turns the player to the one that gives them |
| `control.sequence` / `control.sequenceStatus` | client | a short timed sequence of input steps run in the tick loop (allowlisted inputs, bounded steps/waits/timeout, released on stop and on pause), and its receipt: the actual key transitions with tick stamps from a BotController-owned tick counter |
| `perception.entities` | client | nearby dropped items, hostile/passive mobs and players, nearest first; `kinds: ["display"]` lists display entities (holograms, labels) and `["other"]` the rest (armor stands, projectiles, vehicles) |
| `container.open/state/click/transfer/close` | client | open a block's menu, read it, click or shift-click slots, move items in bulk |
| `recipes.query` | client | recipes producing given items: type, result, one list of accepted ids per slot, `known` (unlocked) |
| `craft.place` | client | place a recipe into the open crafting grid through the recipe book (needs `enablePlayerControl`; capability group `crafting`) |
| `interact.stopBreaking` | client | stop an unfinished survival mining action |

Perception reads the client's own copy of the world. It therefore works on vanilla multiplayer
servers, unlike the server-only `world.*` tools. It also sees through walls and as far as the loaded
chunks, so it is vision: `perception.*` needs `enableVision`, and `container.state` needs
`enablePlayerControl` like the other container methods.

## Memory: the codebase-index approach, applied to a world

The design borrows from the `codebase-index` workflow:

| codebase-index | agent memory |
|---|---|
| hybrid search, ranked, compact numbered output | FTS5/BM25 plus proximity, recency and importance, one compact line per memory with an `#id` to cite |
| `index update` after files change | `observe`: rescans loaded chunks, adds new places, marks vanished ones `gone` |
| evidence verification by content hash (`valid/changed/deleted`) | `memory_verify`: each place stores the block id it saw (a fingerprint) and is re-checked against the live world |
| session dedup: `(already sent)` | `recall` does not resend entries this MCP session already received (`fresh:true` repeats them) |

Kinds: `note`, `place`, `container` (last seen contents), `event` (every finished job is logged,
so earlier failures inform later plans), `skill` (a procedure that worked).

## Relative directions

Models confuse world axes easily, so `surroundings` describes what is near relative to where the
player looks: `zombie 20hp: 5 ahead, 3 left · 5.8 m (11 o'clock) · 4 64 6`. It lists hostile mobs,
players, passive mobs, dropped items, points of interest (containers, workstations, beds, portals)
and, with `find`, the blocks you name, nearest first. Each line ends with the coordinates for tools
that need them. It reads `perception.entities` and `perception.scan`, so it needs `enableVision`.

## Jobs

`travel_to`, `explore`, `collect_blocks`, `craft_item` and `build_structure` start background jobs and return at once.
You can also pass `waitSeconds` to block for a while. Follow a job with `job_status`, which
long-polls, and stop it with `job_cancel`. Only one job runs at a time, because there is one body.
A job belongs to the MCP session that started it: other sessions cannot see or cancel it, and
closing the session (or its idle timeout in HTTP mode) cancels it. Any job stops after 31 minutes.

Every job checks health before each step. It stops with a clear reason when health drops to the
limit (6 by default), so the model can decide whether to retreat, eat or fight.

Jobs also have a **self-defence reflex**, the kind of "mode" Mindcraft runs underneath the language
model. While walking or mining, a job hits any hostile mob within melee range at the attack-cooldown
rate. The exception is creepers, since hitting one does not stop its fuse. Without the reflex, mobs
keep pushing the bot back until navigation gives up.

- **travel_to**: walks in segments of about 40 blocks, since the A* walker has a node budget. It
  fans out to the sides when the straight line is blocked and uses the mapped surface height of
  the chunks along the way. The walker (the same one behind `navigate_to`) walks, steps up one
  block, drops at most three blocks (more only into water or onto a ladder), swims at the surface,
  climbs ladders and vines, and opens wooden doors and fence gates. Where going around is longer it
  digs through blocks with the best hotbar tool, and it pillars up by jumping and placing
  cobblestone, dirt, netherrack or similar from the hotbar. Digging costs by break time, so it
  tunnels through dirt sooner than through stone. `allowDig`, `allowPillar` and `allowSwim` turn
  the moves off.
- **explore**: moves to the best frontier chunk, meaning an unexplored chunk next to an explored
  one. It keeps its previous direction and avoids water, remembers unreachable frontiers, and
  reports new chunks, places and ores.
- **collect_blocks**: finds the nearest *exposed* blocks, picks the best hotbar tool, and refuses
  blocks that no tool it has can harvest. When none are exposed, it tunnels to a buried one up to
  16 blocks away (`dig: false` turns that off). It walks within reach, mines and confirms the block broke.
  It then walks onto the dropped item where it actually landed, found through the entity list,
  because the pickup range is barely more than a block. At the end it sweeps up any drops that
  bounced away.
- **craft_item**: plans with unlocked recipes only, crafts the intermediates (planks → sticks →
  tool) through the recipe book, and uses the 2×2 grid or a crafting table. It walks to a table
  nearby, or places one from the inventory if there is none.
- **build_structure**: builds or repairs a saved plan (see below). It clears cells that must be
  empty and blocks that are wrong, places the solid blocks bottom-up and the hanging or standing
  ones (torches, doors, ladders, beds) last, each with `interact.placeAt`, from a spot within reach
  that is not part of the plan. A block with nothing to place it against yet is retried after the
  others, so a roof closes from its edges inward. Then it runs the same check as `build_verify`. `method: "set"` writes
  the blocks on the server instead (needs `enableWorldWrite`, no items).

## Building

Small mistakes in a build are hard to see from block ids: a stair that faces the wrong way, a slab
in the wrong half, a door hinged on the wrong side, a block placed in a doorway. A plan states what
the build must look like, so those become checkable.

- `build_plan` saves a plan: a palette (one character → a block with the properties that matter,
  e.g. `"S": "oak_stairs[facing=north,half=bottom]"`), layers bottom-up (rows north → south, columns
  west → east), `' '` for "any block" and `'.'` for "must stay empty" (doorways, head room, the cell
  a door opens into). `spots` are places to stand that must be reachable on foot from the first
  one. `rotate` turns the plan with its properties (facing, axis, rotation, side flags, rail shapes).
  The answer lists materials against the inventory and warnings: a door that opens into a wall, a
  torch hanging on nothing, a stair or log without facing or axis.
- `preview_plan` converts a saved or imported plan into ordered runs for a [region job](REGIONS.md).
  It preserves rotation, skips spaces and maps dots to air. Use `build_edit_status` to inspect
  the returned job, then `render_region` with the job ID as `previewId` in the same dimension.
  `apply_build` places exact states directly with no inventory cost and needs world-write access.
  Use the default `build_structure` path for normal player placement. Region jobs use
  `cancel_build` and `undo_build`, separately from `job_cancel` for player jobs.
- `build_verify` compares the plan with the world. Only the properties the plan names are checked
  (stair shapes and fence connections follow the neighbours). It reports missing blocks, wrong
  blocks, wrong states (`facing=east (want north)`), obstructed empty cells, and for every spot
  whether it can be walked to. When it cannot, it names the fewest blocks in the way.
- `import_schematic` turns a Sponge schematic (`.schem` from WorldEdit or FastAsyncWorldEdit,
  versions 1 to 3, up to 64×64×64) into a saved plan; `export_schematic` writes a plan as a version 2
  schematic that `//schem load` reads. Files live in one folder (`MCPFABRIC_SCHEMATICS_DIR`, default
  `~/.mcpfabric/schematics`) and are named without a path. Only blocks are carried, not chest
  contents, sign text or entities. Fence and wall connections, stair corners and similar
  properties the game sets from the neighbours are left free on import. Air imports as "any block"
  unless `air: "empty"`, which makes the build clear those cells. Structure voids are "any block"
  both ways.
- The walking check uses the client's blocks: feet and head cells must be passable (air, plants,
  carpets, ladders, wooden doors and gates, which can be opened), there must be something to stand
  on, a jump climbs one block but not a fence or wall, and a drop is at most three blocks.

## Scripts and skills

A job is a fixed macro. For anything else that takes many bridge calls (scan an area and act on what
is there, loop until something changes, retry with a different tool), the model can write one short
JavaScript program and run it with `run_script`, instead of one tool round trip per step. The
program's intermediate results stay in the program and do not fill the model's context; only its
return value and its log come back.

```js
// walk to each coal ore within 12 blocks and start mining it
const me = await mc.get_self();
const { matches } = await mc.find_blocks({ center: me, radius: 12, blockIds: ["minecraft:coal_ore"] });
const visited = [];
for (const b of matches) {
  try {
    await mc.navigate_to({ x: b.x, y: b.y, z: b.z, reachRadius: 3 });
    let nav;
    do {
      await mc.sleep(250);
      nav = await mc.navigation_status();
    } while (nav.active);
    await mc.break_block({ x: b.x, y: b.y, z: b.z });
    visited.push([b.x, b.y, b.z, nav.state]);
  } catch (e) {
    mc.log("skipped", b, e.code);
  }
}
return visited;
```

**API inside the program.** The program is the body of an async function: `await` and `return`
work at the top level.

| | |
|---|---|
| `await mc.call(name, params)` | calls a bridge tool, by tool name (`get_self`) or RPC method (`player.getState`) |
| `await mc.<tool>(params)` | the same, one helper per bridge tool: `mc.get_self()`, `mc.find_blocks({...})`, ... |
| `mc.log(...)`, `console.log(...)` | records a log line (strings as is, other values as JSON) |
| `await mc.sleep(ms)` | waits; never past the time limit |
| `mc.args` | the JSON `args` passed to `run_script` / `run_skill` |

Parameters are checked against the tool's schema before anything is sent, with the same defaults
as the tool. A failed call throws an `Error` whose `code` is the bridge error code
(`capability_disabled`, `not_found`, ...) or one of `forbidden`, `unknown_method`,
`invalid_params`, `too_large`, and whose `data` carries the bridge's error data.

**What a program can reach.** Only the bridge methods of the tool catalogue (`mcp-server/src/tools.ts`):
every call goes through the bridge, so the mod's `enable*` locks apply exactly as for the tools.
`supervised.*` methods are refused, because supervised actions need the supervisor session that
only the `supervised_*` tools carry. The runtime's internal methods (`perception.*`, `container.*`,
...) are not in the catalogue and are refused too. The program runs in QuickJS compiled to
WebAssembly (`quickjs-emscripten`), in a fresh WebAssembly instance per run: no `require`,
`process`, `fetch`, file system, network or timers, and nothing survives from one run to the next.

**Limits.**

| Limit | Value |
|---|---|
| wall clock | `timeoutSeconds`, default 60, max 300 |
| memory | 64 MiB heap |
| calls | 2000 per run (refused calls count) |
| computation between two awaits | 5 s (the sandbox shares the server's event loop) |
| log | 16 KB, then cut |
| result | 32 KB of JSON, then cut; one bridge result handed to the program at most 8 MB |
| program | 64 KB |

When a limit stops a program it is interrupted, makes no further calls, and the server stops
movement, navigation and mining (`control.stop`, `nav.stop`, `interact.stopBreaking`) in case it
left them on; this also happens when a program fails after making calls. Closing the MCP session
stops its program. Only one program runs at a time, and never together with a job: `run_script`
is refused while a job runs, and jobs are refused while a program runs. The result reports
`ok`/`failed`, the call count, the duration, the returned JSON, the log, and the error with its
stack (`script.js:<line>`).

**Skills.** A program that worked can be kept with `save_skill` (name, description, code; the
code is compiled first and a syntax error is refused) and run again with `run_skill` and new
`args`. Skills are stored per world in `agent.db` (table `script_skills`) with their run count and
last outcome; `list_skills` lists them (with `name`, also the code), `delete_skill` removes one,
and `agent_brief` names them. They are not the `skill` memory kind, which is a note.

**Configuration.** `MCPFABRIC_SCRIPTS=0` removes all script tools. `run_script` needs only the
bridge and is served even with `MCPFABRIC_AGENT=0` (then there are no jobs to clash with); the
skill tools need the agent database and are only served with the runtime.

## Learning by demonstration

When a task is easier to show than to describe, the player can show it. `start_recording` starts
the mod's recorder and tells the player in chat; the player does the task by hand; `stop_recording`
returns the steps (waypoints, hotbar choices, blocks broken and placed with their state, blocks
and items used, containers opened with what the inventory gained or lost, the player's chat) and a
draft `mcpfabric-test` program that replays them. The model can follow the steps itself, turn them
into a `run_script` program and keep it with `save_skill`, or hand the draft to the player as a
test. The steps are marked untrusted: chat and block names in them come from the game. Clicks
inside menus, typed commands and which entity was hit cannot be replayed from a recording.

## Dashboard

`open_dashboard` is an [MCP App](https://modelcontextprotocol.io/extensions/apps): hosts that render
MCP Apps (Claude among them) show a live panel with the position, health and food, the running job,
the explored map, the goal tree and the inventory. It refreshes every 3 seconds while it is visible,
through the app-only tool `dashboard_state`. Its **STOP** button calls `dashboard_stop`, which cancels
the running job and stops navigation, mining, held keys and supervised input. The model does not see
these two tools. Other hosts get a short text summary from `open_dashboard`.

## Known limits

- The walker never digs a block next to water or lava, under its own feet, under sand or gravel
  that would fall on its head, nor bedrock, containers, ice or waterlogged blocks. It does not
  build bridges, swim under water, sprint-jump gaps, or move diagonally, and it pillars only with
  throwaway blocks that are in the hotbar. Doors it opens stay open. A path is planned once per
  segment against the blocks the client sees; when the world changes on the way, the step fails
  (`dig_failed`, `unsafe_dig`, `pillar_failed`) and the job plans again.
- Break times are estimated without enchantments or effects, so digging may be quicker than planned.
- `build_structure` only places what it can reach from where it can stand: a tall build needs
  scaffolding in the plan, or `method: "set"`.
- On 1.21.2+ **multiplayer**, the client only sees the recipes it has unlocked. The rest cannot be
  planned or placed. In singleplayer, the integrated server's full recipe list is used for planning
  (`known: false` marks what the recipe book cannot place yet).
- Smelting and smithing steps are planned but not executed automatically.
- Drops are counted from the inventory difference. Loot tables live on the server, so the block →
  item mapping is not known in advance.

## Configuration

| Variable | Default | Meaning |
|---|---|---|
| `MCPFABRIC_AGENT` | on | `0` / `false` / `off` serves only the bridge tools |
| `MCPFABRIC_DATA_DIR` | `~/.mcpfabric` | where `agent.db` lives |
| `MCPFABRIC_SCHEMATICS_DIR` | `<data dir>/schematics` | the only folder `import_schematic` reads and `export_schematic` writes |
| `MCPFABRIC_WORLD` | from the game | force a world id (e.g. to share memory between two saves) |
| `MCPFABRIC_SCRIPTS` | on | `0` / `false` / `off` removes `run_script` and the skill tools |
| `MCPFABRIC_MULTI_CLIENT` | off | `1`: one server drives several games; every tool takes `client` (see below) |

**Several bots.** With `MCPFABRIC_MULTI_CLIENT=1` each running game has its own body, job and
script, so `travel_to` in one game and `collect_blocks` in another run at the same time. Memory,
goals and the map are kept per world, so bots in the same world share them. A job a bot finishes is
remembered with its name (`[name] collect_blocks done: ...`, tag `client:<name>`), which tells the
bots' work apart when one of them recalls it.

It requires Node.js ≥ 22.16 for `node:sqlite` with FTS5. From Node 24.15 on there is no
experimental warning; on earlier versions the runtime suppresses that one warning.

## Suggested loop for the model

1. `agent_brief`: where am I, what was I doing.
2. `goal_list`, or `goal_add` with a checkable `doneWhen` and concrete subgoals.
3. `recall` before searching the world. `plan_craft` before gathering.
4. Start a job (`collect_blocks`, `craft_item`, `travel_to`, `explore`) and follow it with
   `job_status`.
5. `observe` after arriving somewhere new. `remember` anything that matters: bases, dangers,
   player requests, procedures that worked.
6. `goal_update` with an outcome, then continue with the next goal.
7. For a sequence of many bridge calls, write one `run_script` program; keep it with `save_skill`
   when it worked, and reuse it with `run_skill`.
