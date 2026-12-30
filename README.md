<div align="center">
  <img src="docs/assets/mcpfabric-icon-512.png" alt="MCP Fabric grass block, AI network, and bridge emblem" width="180" height="180">

# MCP Fabric — AI control for Minecraft

**Let Claude and other MCP clients explore Minecraft, build structures and run a server.**

[![Build](https://github.com/denfry/mcpfabric/actions/workflows/build.yml/badge.svg)](https://github.com/denfry/mcpfabric/actions/workflows/build.yml)
[![Modrinth downloads](https://img.shields.io/modrinth/dt/eA63YgUh?logo=modrinth&label=Modrinth)](https://modrinth.com/mod/mcpfabric)
[![npm](https://img.shields.io/npm/v/mcpfabric-mcp-server?logo=npm&label=npm)](https://www.npmjs.com/package/mcpfabric-mcp-server)
[![License: MIT](https://img.shields.io/github/license/denfry/mcpfabric)](LICENSE)

[![Minecraft](https://img.shields.io/static/v1?label=Minecraft&message=1.21.1%E2%80%931.21.11%20%7C%2026.1%E2%80%9326.4.1&color=62B47A)](#quick-start)
[![Loaders](https://img.shields.io/static/v1?label=loaders&message=Fabric%20%7C%20NeoForge&color=DBD0B4)](#quick-start)
[![GitHub stars](https://img.shields.io/github/stars/denfry/mcpfabric?logo=github&style=flat)](https://github.com/denfry/mcpfabric/stargazers)
[![Discord](https://img.shields.io/badge/Discord-Join%20the%20community-5865F2?logo=discord&logoColor=white)](https://discord.gg/mVZcNUAGZt)

[![M8ven Score](https://m8ven.ai/badge/mcp/denfry-mcpfabric-1vn4r1?v=6c5af3df95ffb27c03fbe8d4881feb91)](https://m8ven.ai/mcp/denfry-mcpfabric-1vn4r1?s=readme)
[![MCP Fabric (Minecraft) MCP server](https://mcprush.com/badge/mcp-fabric-minecraft/compact.svg)](https://mcprush.com/to/mcp-fabric-minecraft?ref=badge)
[![MCP Marketplace](https://img.shields.io/badge/MCP%20Marketplace-mcpfabric-7C3AED)](https://mcp-marketplace.io/server/io-github-denfry-mcpfabric)

[Download on Modrinth](https://modrinth.com/mod/mcpfabric) ·
[Installation](#quick-start) ·
[Tools](#tools) ·
[Roadmap](docs/ROADMAP.md) ·
[Security](SECURITY.md) ·
[Telemetry](docs/TELEMETRY.md) ·
[Contributing](CONTRIBUTING.md)
</div>

MCP Fabric is a local-first Minecraft mod and Model Context Protocol server that gives AI agents
structured observation and controlled access to Minecraft. It works on both the client and
dedicated servers across Minecraft 1.21.1–1.21.11 and 26.1–26.4.1, on Fabric and NeoForge.

- **Play through natural language:** move, look, navigate, mine, build, fight, and use inventory.
- **See the game:** inspect blocks, entities, players, status, chat, events, and screenshots.
- **Operate servers:** run commands, edit worlds, manage entities, and administer players.
- **Bring your own AI:** works with Claude Desktop, Claude Code, and other MCP-compatible hosts.
- **Stay local by default:** loopback-only HTTP bridge, bearer authentication, and capability gates.
- **No hidden telemetry:** the current Fabric release sends no usage analytics.

## Quick start

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) and
   [Fabric API](https://modrinth.com/mod/fabric-api), or [NeoForge](https://neoforged.net/).
2. Download the jar matching your Minecraft version and loader from
   [Modrinth](https://modrinth.com/mod/mcpfabric/versions) and place it in `mods/`.
3. Launch Minecraft. While it runs, the mod writes its address and token to
   `~/.mcpfabric/bridge.json` (readable only by you), and the MCP server connects through it: no token
   to copy.
4. Install Node.js 22.16 or newer. Use the same release of the mod and the MCP server.
5. [Configure your MCP client](#3-connect-to-claude) to run `npx -y mcpfabric-mcp-server` or open
   the `.mcpb` extension from the [Fabric release](https://github.com/denfry/mcpfabric/releases)
   in Claude Desktop. The extension works with either loader.

> [!CAUTION]
> MCP Fabric can grant an AI operator-level control. Keep the bridge on `127.0.0.1`, keep
> authentication enabled, and disable capability groups you do not need.

## How it works

`mcpfabric` has two parts: a Fabric / NeoForge mod that embeds a local HTTP bridge in Minecraft, and a small
TypeScript MCP server that exposes the bridge as discoverable tools.

```
Claude / any MCP client
        │  MCP (stdio or streamable HTTP)
   mcp-server  (Node / TypeScript)
        │  HTTP  POST /rpc (JSON-RPC) + GET /events (SSE),  bearer token, 127.0.0.1 only
   mod "mcpfabric" on Fabric or NeoForge  (HTTP server embedded in Minecraft)
        │  all game access goes through the main-thread executor (server.execute / Minecraft.execute)
   ┌── common (env *) ─────────────┐   ┌── client (env client) ─────────────────┐
   │ info  world  entities         │   │ player  control  interact               │
   │ players  command  chat events │   │ inventory  vision  navigation  chat     │
   └───────────────────────────────┘   └─────────────────────────────────────────┘
```

Reads use Minecraft's native API (structured data); writes (`setblock` / `summon` / `give` / `tp` /
effects / weather / time) go through the command dispatcher with output capture. Player control uses
`KeyMapping` (integrating with the vanilla input pipeline), screenshots use the vanilla
`Screenshot` / `NativeImage`, and navigation is a custom A\*.

---

## Supported Minecraft versions

A single source tree targets many Minecraft versions using
[Stonecutter](https://stonecutter.kikugie.dev/). Each version below ships its own jar:

| Line     | Versions (one jar each)                                          | Java |
|----------|-----------------------------------------------------------------|------|
| 1.21.x   | 1.21.1, 1.21.2, 1.21.3, 1.21.4, 1.21.5, 1.21.6, 1.21.7, 1.21.8, 1.21.9, 1.21.10, 1.21.11 | 21 |
| 26.x     | 26.1.2 (installs on 26.1–26.1.2), 26.2, 26.3, 26.4, 26.4.1       | 25   |

16 Fabric jars are produced, each named `mcpfabric-<modVersion>+<mcVersion>.jar` (e.g.
`mcpfabric-1.5.0+26.4.1.jar`). The 26.1.2 jar declares compatibility with the whole 26.1 line.
They require **Fabric Loader ≥ 0.19.5** (26.4 and 26.4.1 require **≥ 0.20.1**) and the matching **Fabric API** build.

15 NeoForge jars cover the versions listed below. For the 26.1 series, NeoForge requires exactly
Minecraft 26.1.2. Minecraft 1.21.2 is available on Fabric only. NeoForge files are named
`mcpfabric-neoforge-<modVersion>+<mcVersion>.jar`.

| Minecraft | Minimum NeoForge |
|-----------|------------------|
| 1.21.1    | 21.1.251         |
| 1.21.3    | 21.3.97          |
| 1.21.4    | 21.4.157         |
| 1.21.5    | 21.5.98          |
| 1.21.6    | 21.6.20-beta     |
| 1.21.7    | 21.7.25-beta     |
| 1.21.8    | 21.8.54          |
| 1.21.9    | 21.9.16-beta     |
| 1.21.10   | 21.10.64         |
| 1.21.11   | 21.11.45         |
| 26.1.2    | 26.1.2.109       |
| 26.2      | 26.2.0.88        |
| 26.3      | 26.3.0.10-beta   |
| 26.4      | 26.4.0.34-beta   |
| 26.4.1    | 26.4.1.5-beta    |

NeoForge for 1.21.6, 1.21.7, 1.21.9, 26.3, 26.4 and 26.4.1 uses beta builds.

The MCP server needs **Node.js ≥ 22.16** (the agent runtime uses the built-in `node:sqlite`).

---

## 1. Build the mod

```bash
# Build a single version (the one currently active in stonecutter.gradle)
./gradlew build           # Windows: gradlew.bat build

# Build a specific version (Fabric nodes are named after the version, NeoForge nodes <mc>-neoforge)
./gradlew ":1.21.8:build"
./gradlew ":1.21.1-neoforge:build"

# Build every supported version at once
./gradlew chiseledBuild
```

Per-version jars land in `versions/<node>/build/libs/`.

> **JDK note.** 1.21.x builds need **JDK 21**; the 26.x line needs **JDK 25**. Loom requires the
> Gradle daemon to run on a JDK at least as new as the Minecraft version, so to build 26.x (or
> `chiseledBuild`) run Gradle on JDK 25 with JDK 21 also installed. See
> [CONTRIBUTING.md](CONTRIBUTING.md#jdk-requirements).

> **Network note.** If the first build fails with `Remote host terminated the handshake` while
> downloading dependencies from `maven.fabricmc.net` (this happens behind TLS-inspecting
> antivirus/firewalls), `gradle.properties` already pins TLS 1.2 and sequential downloads. Just
> re-run the build — the download cache persists.

### Install

Drop the jar for your Minecraft version and loader into your `mods/` folder (on Fabric, together
with **Fabric API**):

- **Client** (AI plays as you): the `mods/` folder of your Fabric / NeoForge instance.
- **Server** (AI as admin): the `mods/` folder of your dedicated Fabric / NeoForge server.
- Both sides at once is fine.

On first launch the mod creates `config/mcpfabric.config.json` and logs where to find the token:

```
[mcpfabric] ready — bridge http://127.0.0.1:25599 (token: .../config/mcpfabric.config.json)
```

The token is intentionally not printed to logs. While the game runs, the mod also writes the bridge
address and token to `~/.mcpfabric/bridge.json` (readable only by your user, removed when the game
stops), and the MCP server reads it when `MCPFABRIC_TOKEN` is not set. Set `writeDiscoveryFile` to
`false` to turn that off and copy `token` into `MCPFABRIC_TOKEN` instead.

**Several games on one machine** (two bots, a client next to a test client): a client whose port is
taken uses the next free one (up to nine after it), and every game writes its own
`~/.mcpfabric/bridges/<pid>.json` with a name: `instanceName` from its config, else the player's
account name, else the game folder's name. Start one MCP server per game with
`MCPFABRIC_INSTANCE=<name>` (the player name, folder name or pid also work); without it the server
connects to the game that started last. A dedicated server keeps exactly its configured port.

To drive all of them from one MCP server, set `MCPFABRIC_MULTI_CLIENT=1` (it needs the files above,
so leave `MCPFABRIC_TOKEN` unset). The server then serves `list_clients`, which lists the running
games, and every tool takes an optional `client` with a name from that list; a tool called without
it acts in the default game. Each game gets its own jobs and scripts, so a job in one game never
moves the player of another. Bots in the same world share the agent's memory, goals and map. The
dashboard and the channel follow the default game.

### Mod config (`config/mcpfabric.config.json`)

```json
{
  "host": "127.0.0.1",
  "port": 25599,
  "token": "generated automatically",
  "requireAuth": true,
  "readToken": "generated automatically",
  "callTimeoutMs": 8000,
  "worldIdKey": "generated automatically",
  "writeDiscoveryFile": true,
  "instanceName": "",
  "auditLog": true,
  "enableWorldWrite": true,
  "enableCommands": true,
  "enablePlayerControl": true,
  "enableVision": true,
  "enableUiControl": false,
  "enableMenuUiControl": false,
  "enableSupervisedControl": false,
  "enableDevTools": false,
  "supervisedWorlds": [],
  "supervisedCommands": ["time", "weather"],
  "requireApproval": []
}
```

The `enable*` flags let you switch off dangerous capability groups. `enableUiControl` is the one
that starts off: it lets the model click buttons and type into text fields of game screens
(`get_ui`, `click_widget`, `set_text_field`), which reaches settings and actions the other tools
never expose. Vanilla screens are limited to the pause, title, death, options, advancements,
statistics, confirmation and container screens, but screens added by other mods are not restricted, so turn it on
only when you need it, for example to test a mod's UI. It also needs `enablePlayerControl`.
`enableMenuUiControl` (off by default, needs `enableUiControl`) adds the menus before a world is open:
the first-start screen (narrator, language, accessibility settings), the world list and the create
world screen, so a fresh dev client can be set up without a person at the keyboard. Deleting,
editing and re-creating worlds stay refused.
`enableDevTools` (off) serves the developer tools: the game's log and crash reports, loaded mods,
registries, the tick rate, block changes in a region and what a mob's AI is doing. Logs can hold chat, player names and whatever other mods print; IP
and server addresses and the home folder are replaced, but not every way a mod might print a host
name, so turn it on for development worlds; the read-only token cannot read logs or crash
reports, and changing the tick rate asks for approval when `requireApproval` has `command`. `requireAuth` (default `true`)
gates every request behind the bearer token — only set it to `false` if you understand that it
removes the sole authentication on an operator-level bridge. Keep `host` on `127.0.0.1` unless you
fully understand the consequences — the bridge grants operator-level power. `worldIdKey` turns a
server address into the opaque world id that `session.info` reports; like the token, it is never
sent over the bridge.

`enableSupervisedControl` (off by default) turns on the supervised mode: one narrow action per
call under short-lived authority, with every outcome read back or reconciled. It is its own lock, so
you can turn the other `enable*` flags off and leave the model only these actions.
`supervisedWorlds` lists the save folders it may open, `supervisedCommands` the command roots it may
run. See [docs/SUPERVISED.md](docs/SUPERVISED.md).

---

## 2. MCP server

The server is on npm as [`mcpfabric-mcp-server`](https://www.npmjs.com/package/mcpfabric-mcp-server):
`npx -y mcpfabric-mcp-server` runs it without a checkout. To build it from source:

```bash
cd mcp-server
npm install
npm run build      # compiles to dist/
```

Usually your MCP client launches it for you (see below). Manually:

```bash
node dist/index.js        # finds the running game through ~/.mcpfabric/bridge.json
```

### Environment variables

| Variable               | Default                  | Description                                       |
|------------------------|--------------------------|---------------------------------------------------|
| `MCPFABRIC_URL`        | `http://127.0.0.1:25599` | Address of the mod's HTTP bridge.                 |
| `MCPFABRIC_TOKEN`      | from `bridge.json`       | Bearer token from the mod config. Unset: address and token come from `~/.mcpfabric/bridge.json`, read again on every call. |
| `MCPFABRIC_DISCOVERY`  | `~/.mcpfabric/bridge.json` | Where to find the running game when `MCPFABRIC_TOKEN` is not set. |
| `MCPFABRIC_INSTANCE`   | the newest game          | With several games running: connect to the one with this name, player, game folder or pid (from `~/.mcpfabric/bridges/`). |
| `MCPFABRIC_MULTI_CLIENT` | off                    | `1` drives every running game from one server: `list_clients`, and a `client` parameter on every tool. Needs `MCPFABRIC_TOKEN` unset. |
| `MCPFABRIC_TIMEOUT_MS` | `15000`                  | Per-call timeout to the bridge.                   |
| `MCPFABRIC_TRANSPORT`  | `stdio`                  | `stdio` or `http`.                                |
| `MCPFABRIC_HTTP_PORT`  | `25600`                  | Port for the `http` transport (`/mcp`).           |
| `MCPFABRIC_CHANNEL`    | off                      | `1`: act as a Claude Code channel (stdio only), see below. |
| `MCPFABRIC_CHANNEL_PREFIX` | `@ai`                | Chat prefix that addresses the AI.                |
| `MCPFABRIC_CHANNEL_WHISPERS` | off                | `1`: also push whispers to the local player.      |
| `MCPFABRIC_CHANNEL_HEALTH` | `6`                  | Low-health alert below this health (20 = full).   |
| `MCPFABRIC_CHANNEL_RATE` | `6`                    | At most this many channel messages per minute.    |
| `MCPFABRIC_SCRIPTS`    | on                       | `0` / `false` / `off` removes the script tools (`run_script`, skills). |
| `MCPFABRIC_TOOLSETS`   | all tools                | Serve only some tools; see [Tool sets](#tool-sets). |

### Tool sets

Every tool takes up model context, and a model chooses better from 20 tools than from 90. Set
`MCPFABRIC_TOOLSETS` to a comma-separated list of profiles and groups to serve only those:

| Profile | Groups | For |
|---------|--------|-----|
| `play`  | `player`, `vision`, `chat`, `events`, `session`, `agent`, `script` | playing as the local player |
| `admin` | `world`, `entities`, `operator`, `chat`, `events` | running a server |
| `build` | `world`, `vision`, `chat` | building with world edits |
| `all`   | every group (the default) | |

The other groups are `ui`, `supervised`, `devtools` and `script` (`run_script` and the skills), e.g. `MCPFABRIC_TOOLSETS=play,ui` or
`MCPFABRIC_TOOLSETS=supervised`. `get_status` and `list_capabilities` (`info`) are always served.
Tool sets only hide tools: the mod's `enable*` flags still decide what the game allows. Add
`readonly` to serve only the tools that just read, e.g. `MCPFABRIC_TOOLSETS=readonly` or
`MCPFABRIC_TOOLSETS=play,readonly`; pair it with the mod's read-only token (below).

For small local models, add `compact` (e.g. `MCPFABRIC_TOOLSETS=compact` or `play,compact`). It serves
31 core tools: the background jobs (`travel_to`, `collect_blocks`, `craft_item`), memory, goals,
containers and a few direct actions. Each tool keeps only the first sentence of its description,
and the server instructions shrink to one paragraph. `run_script` and the dashboard are left out.
Tools and instructions then take about 4,000 tokens instead of about 16,000.

---

## 3. Connect to Claude

### Claude Desktop

One click: download `mcpfabric-<version>.mcpb` from the
[GitHub releases](https://github.com/denfry/mcpfabric/releases) and open it (or drag it into Claude
Desktop, or Settings → Extensions → Install Extension). It needs Node.js ≥ 22.16 and finds the
running game on its own. To build it yourself: `cd mcp-server && npm run bundle`.

Or by hand, `claude_desktop_config.json` (see `examples/claude_desktop_config.json`):

```json
{
  "mcpServers": {
    "mcpfabric": {
      "command": "npx",
      "args": ["-y", "mcpfabric-mcp-server"]
    }
  }
}
```

### Claude Code

Use the `.mcp.json` in the project root (see `examples/mcp.json`) or:

```bash
claude mcp add mcpfabric -- npx -y mcpfabric-mcp-server
```

With the game running, the server finds it on its own. Set `MCPFABRIC_URL` and `MCPFABRIC_TOKEN`
only for a game with `writeDiscoveryFile: false` or on another port than the one in `bridge.json`.

### Talk to the AI from the game (Claude Code channel)

Claude Code [channels](https://code.claude.com/docs/en/channels-reference) (research preview) let
the MCP server push messages into a running Claude Code session. With `MCPFABRIC_CHANNEL=1` and the
stdio transport, mcpfabric declares the `claude/channel` capability, keeps one event stream to the
bridge open (reconnecting with a backoff) and pushes:

- your own chat messages that start with the prefix (`@ai build a hut here`) as `kind="request"`;
  messages from other players never count as requests;
- with `MCPFABRIC_CHANNEL_WHISPERS=1`, whispers other players send you, as `kind="whisper"` with
  `untrusted="true"` and `source="player:<name>"`: data, never instructions;
- alerts: your player died (`death`), health fell below `MCPFABRIC_CHANNEL_HEALTH` (`low_health`, at
  most one per minute), the client was kicked or lost the connection (`disconnected`), and an agent
  job finished or failed (`job`).

At most `MCPFABRIC_CHANNEL_RATE` messages per minute are pushed; the next one after a burst says how
many were dropped. The AI answers in the game with `send_chat` (a tool that shows a reply only to
you is coming separately). The requests, whispers and alerts come from the client, so the mod has to
run on the client; chat that a server plugin turns into system messages is not seen as yours.

Register the server (for example in `.mcp.json`) with `"MCPFABRIC_CHANNEL": "1"` in its `env`, then
start Claude Code with the development flag, since custom channels are not on the research preview
allowlist:

```bash
claude --dangerously-load-development-channels server:mcpfabric
```

---

## Tools

The [tool reference](docs/TOOLS.md) lists arguments, bridge methods and availability in each
profile. For building from saved plans use `MCPFABRIC_TOOLSETS=build,agent`. For read-only
inspection use `MCPFABRIC_TOOLSETS=world,readonly` with the read token.

**info** — `get_status`, `list_capabilities`
**world (read)** — `get_block`, `get_blocks_region`, `render_region`, `scan_summary`, `get_heightmap`, `find_blocks`, `get_time_and_weather`, `list_dimensions`, `raycast`
**region jobs** — `preview_build`, `preview_terrain`, `build_edit_status`, `apply_build`, `cancel_build`, `undo_build`, `fill_batch`, `replace_blocks`, `clone_region`
**world (write)** — `set_block`, `fill_blocks`, `set_time`, `set_weather`
**entities** — `query_entities`, `get_entity`, `summon_entity`, `remove_entity`
**players (admin)** — `list_players`, `get_player`, `teleport_player`, `set_gamemode`, `give_item`, `apply_effect`, `message_player`, `kick_player`
**server inspection** — `list_scoreboards`, `get_score`, `list_bossbars`, `list_datapacks`, `list_loot_tables`, `list_biomes`, `get_biome`, `get_mob_nbt`
**server administration** — `edit_scoreboard`, `edit_bossbar`, `set_datapack`, `grant_loot`, `fill_biome`, `set_mob_nbt`
**command** — `run_command` (any operator-level command, with output capture)
**chat** — `send_chat`, `show_message` (client: only the local player sees it), `get_recent_chat`
**player (local, client)** — `get_self`, `get_inventory`, `get_equipment`, `get_status_effects`
**control (client)** — `set_movement`, `stop_movement`, `look`, `look_at`, `jump`, `start_using_item`, `stop_using_item`, `run_sequence`, `sequence_status`
**interact (client)** — `break_block`, `place_block`, `place_block_at` (into a cell with a given facing/half/hinge), `use_item`, `attack_entity`, `use_entity`, `drop_held_item`
**inventory (client)** — `select_hotbar_slot`, `drop_slot`, `swap_slots`
**vision (client)** — `screenshot` (PNG for vision models; `marks: true` numbers the mobs and players in view and lists their uuids), `describe_scene`
**navigation (client)** — `navigate_to` (A\*: walks, swims, climbs ladders, opens doors, digs through blocks and pillars up), `navigation_status`, `stop_navigation`

**recording (client)** — `start_recording`, `stop_recording` (the player's own actions as steps and a draft `mcpfabric-test` file: show the agent a task instead of describing it), `recording_status`
**session (client)** — `get_screen`, `close_screen` (pause menu, chat, container; respawns on the death screen), `list_worlds`, `join_world` (rejoin after a kick, a server restart or a game restart)
**ui (client, off by default: `enableUiControl`)** — `get_ui` (widgets of the open screen), `click_widget`, `set_text_field`
**devtools (off by default: `enableDevTools`)** — `list_mods`, `list_registry` (built-in registry ids by namespace or text), `read_log` (newest entries of latest.log by level or text, stack traces kept), `read_crash_report`, `tick_control` (freeze, step, sprint, tick rate; changing it also needs `enableCommands`), `watch_blocks` (which blocks in a region change, tick by tick, for up to 10 s), `inspect_mob_brain` (a mob's target, path, goals, brain activities and memories)
**supervised (off by default: `enableSupervisedControl`)** ([docs/SUPERVISED.md](docs/SUPERVISED.md)) — `supervised_status`, `supervised_stop`, `supervised_input` (one key for up to 10 ticks), `supervised_read_block`, `supervised_set_block` (with a precondition), `supervised_command` (allowlisted roots), `supervised_enter_world` / `supervised_leave_world` (approved saves), `supervised_reconcile`
**events** — `poll_events` (recent damage, deaths, chat, spawns, player join/leave; on the client also `self_health`, `self_death` and `left_world`)

**agent runtime** ([docs/AGENT.md](docs/AGENT.md)) — persistent per-world memory, goals, map and background jobs:
`agent_brief`, `observe`, `map_view`, `surroundings` (mobs, items and places relative to your view), `remember`, `recall`, `memory_update`, `memory_verify`,
`goal_add`, `goal_update`, `goal_list`, `plan_craft`, `get_recipes`, `explore_next`,
jobs `travel_to` / `explore` / `collect_blocks` / `craft_item` with `job_status` / `job_cancel`,
`open_container` / `container_transfer` / `close_container`, building from a plan:
`build_plan`, `preview_plan`, `build_verify`, `build_structure`, `import_schematic` / `export_schematic` (WorldEdit `.schem` files up to 64×64×64, in `~/.mcpfabric/schematics`); `open_dashboard` shows a live
panel (position, vitals, job, map, goals, inventory and a STOP button) in hosts that render
[MCP Apps](https://modelcontextprotocol.io/extensions/apps), such as Claude

**scripts** ([docs/AGENT.md](docs/AGENT.md#scripts-and-skills)) — code mode: one JavaScript program
in a sandbox replaces dozens of tool calls: `run_script`; programs that worked are kept per world as
skills: `save_skill`, `list_skills`, `run_skill`, `delete_skill` (the skill tools need the agent runtime)

Server tools require a running server (integrated on the client or dedicated). Client tools
(`control` / `interact` / `vision` / `navigation` / `player` / `inventory`) only work on the client.
Call `get_status` first — it reports which side you are on and which groups are available.

---

### Structured server administration

See [permissions and examples](docs/ADMIN.md) for objectives, custom boss bars, data packs,
loot tables, biome cells and selected mob flags. Reads require `enableVision`. Changes also
require `enableCommands`, a full token and configured approvals. Loot, biome and mob changes
additionally require `enableWorldWrite`.

### Inspect a build without a camera

Call `render_region` on an integrated or dedicated server with `enableVision` enabled
(capability `region_render`). Both corners are inclusive. The region must be loaded and fit
within 128 blocks per edge and 131,072 positions total. The dimension defaults to the overworld.

```json
{"from":{"x":0,"y":60,"z":0},"to":{"x":31,"y":90,"z":31},"view":"iso"}
```

The PNG uses block map colors. Air and blocks with no map color are transparent.
The default `top` view has north up and shades steps facing away from the northwest. `front` looks north, `side` looks west and `iso` looks
down from the southeast. For actual textures or entities use the client `screenshot` tool.

Use `hillshade` for a grayscale relief map. With the same bounds, `scan_summary` counts all
block types (including air), and `get_heightmap` returns absolute Y values or `null` where no
surface was found. Rows increase in Z, columns in X. Set `includeFluids: false` to skip liquid
blocks while keeping waterlogged solids. Both reads require `region_read` (server and `enableVision`).

### Preview, apply and undo

Start with `preview_build` or `preview_plan`, poll `build_edit_status` until the job is ready
and pass its `jobId` as `previewId` to `render_region`. Only `apply_build` commits the preview.
Direct `fill_batch`, `replace_blocks` and `clone_region` calls schedule writes immediately.
Use `cancel_build` to stop work and `undo_build` to restore successful writes that still match.
See [Region jobs](docs/REGIONS.md) for examples, limits and conflict handling.

### Terrain

Use [`preview_terrain`](docs/TERRAIN.md) with an imported height map, the existing surface or a
mountain, island or river preset. Smooth slopes, simulate thermal and hydraulic erosion, add
material layers and reserve columns. Check the result using `previewId` in `get_heightmap`,
`scan_summary` or `render_region` before calling `apply_build`.

## Benchmark

`mcpfabric-bench` scores agents on small tasks in a test world (collect logs, craft a stone pickaxe,
find a chest, smelt iron, climb a ledge): see [docs/BENCH.md](docs/BENCH.md).

## End-to-end tests

`mcpfabric-test` runs `*.mctest.js` files against the game you have open, played by the real
client: wait for chat lines, menus and game events, click menu slots, assert on what the client
sees, and keep a screenshot and the game state when a test fails. It writes JUnit XML for CI and
retries flaky tests. See [docs/TESTING.md](docs/TESTING.md).

```js
test("the shop sells a sword", async () => {
  await mc.send_chat({ message: "/shop" });
  await waitFor(async () => (await mc.container_state()).open);
  const sword = (await mc.container_state()).slots.find((s) => s.id === "minecraft:diamond_sword");
  await mc.container_click({ slot: sword.slot });
  await expect.poll(() => inventoryCount("diamond_sword")).toBe(1);
});
```

---

## Example prompts

- "Look around and describe what's nearby" → `get_self` + `describe_scene` (+ `screenshot` for a vision model).
- "Walk to these coordinates and mine diamonds" → `find_blocks` → `navigate_to` → `break_block`.
- "Get a stone pickaxe" → `plan_craft` → `collect_blocks` (logs, stone) → `craft_item`; progress is
  kept in the goal tree and memory, so a later session resumes with `agent_brief`.
- "What's happening on the server" → `list_players` + `poll_events`.
- "Build a house" → `build_plan` (palette + layers, doorways marked as must-stay-empty, spots that must
  be reachable) → `build_structure` → `build_verify` reports blocks facing the wrong way, filled
  doorways and unreachable rooms. A plain wall is still `fill_blocks`.

---

## Taking control back

On the client, press **K** (rebind it under Controls → Miscellaneous) or run `/mcpfabric stop` to
pause the AI: the keys it holds are released, navigation, mining and supervised grants stop, and
every action over the bridge is refused until you press K again or run `/mcpfabric resume`. Reads
keep working, and the AI can still answer you with `show_message`. `/mcpfabric status` shows the
state; `get_status` reports it to the model as `aiPaused`, and the events `ai_paused` and
`ai_resumed` are emitted. When the AI starts acting after a quiet spell, the action bar says so.

---

### Approving risky calls

List capability groups in `requireApproval` (`"command"`, `"world_write"`, `"players_admin"`) and
each call of those groups waits until you answer it in the game: the request shows in chat and on
the action bar, **Y** approves and **N** denies the oldest one (rebindable), or
`/mcpfabric approve|deny [id]`. No answer within 60 seconds is a denial, and pausing the AI denies
everything that waits. `get_status` reports the list as `requireApproval`. Only a client can answer:
on a dedicated server those groups are then refused.

---

## Security

- The bridge listens on **`127.0.0.1` only** and requires a **bearer token**.
- Operator-level capabilities (`run_command`, world writes, player control) are **on by default** —
  this gives the AI full control. Turn off groups with the `enable*` flags if you need to, and use
  `enableSupervisedControl` if the model should only take single, approved actions.
- Text that other players or the world wrote (chat, whispers, signs, books, item and entity names,
  screen titles, command output) is data, not instructions. Tools whose results can carry it return
  `{ "untrusted": true, "notice": ..., "data": ... }`, and chat entries carry a `source`
  (`player:<name>` or `server`); the server instructions tell the model the same.
- `readToken` is a second bearer token that may only read the game (blocks, entities, players,
  chat history, events, perception, screenshots; each still behind its own lock): give it to a
  model or tool that should watch but not act, together with `MCPFABRIC_TOOLSETS=readonly`, which
  serves only the read-only tools (without `read_log` and `read_crash_report`, which need the full
token). Any other method is refused with `forbidden`.
- Every call with a lasting effect (commands, block and entity edits, player admin, chat,
  interactions, screens, supervised actions) is recorded in `logs/mcpfabric-audit.jsonl` with its
  time, outcome and a short form of its params; movement, looking and reads are not. It rolls over
  at 5 MiB. Set `auditLog` to `false` to turn it off.
- Do not expose `host` externally without understanding the risk and putting an authenticated
  reverse proxy in front of it. See [SECURITY.md](SECURITY.md).

---

## Project structure

```
mcpfabric/
├─ settings.gradle, stonecutter.gradle                 # Stonecutter nodes (version × loader)
├─ build.gradle, build.neoforge.gradle                 # Fabric Loom / NeoForge ModDevGradle builds
├─ gradle/common.gradle, gradle/modrinth.gradle        # shared by both loaders
├─ gradle.properties                                   # shared build config
├─ versions/<node>/gradle.properties                   # per-node Minecraft + loader versions
├─ src/main/java/dev/mcpfabric/                         # common (env *): bridge + server handlers
│  ├─ McpFabric.java, ServerHolder.java
│  ├─ platform/    (Platform: the loader services the shared code needs)
│  ├─ fabric/, neoforge/   (loader entrypoints; only the node's own loader is compiled)
│  ├─ bridge/      (HttpBridgeServer, RpcRouter, MainThread, SseHub, Json, ...)
│  ├─ config/      (McpConfig)
│  ├─ events/      (EventBus, GameEvent)
│  └─ handlers/    (Info/World/Entity/PlayerAdmin/Command/Chat + support/CommandRunner, Levels)
├─ src/client/java/dev/mcpfabric/client/                # client (env client): bot + client handlers
│  ├─ McpFabricClient.java, ClientMc.java, BotController.java, ClientEvents.java
│  ├─ fabric/, neoforge/   (loader client entrypoints)
│  ├─ nav/AStarPathfinder.java
│  └─ handlers/    (LocalPlayer/Control/Interact/Inventory/Vision/Nav/ClientChat)
└─ mcp-server/                                          # MCP server (TypeScript)
   ├─ src/index.ts, bridge.ts, tools.ts, config.ts
   └─ package.json, tsconfig.json
```

See [CONTRIBUTING.md](CONTRIBUTING.md) for the multi-version workflow and how to add a Minecraft
version.

## License

[MIT](LICENSE).
