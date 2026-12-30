# Tool reference

This table comes from `tools/list` on the local MCP server with the agent runtime and scripts enabled.
Regenerate it with `npm run docs:tools` in `mcp-server/`.

Set `MCPFABRIC_TOOLSETS` to a profile or comma-separated groups. The default is `all`.
Every tool below appears in `all`. A check marks membership in another profile.
The last two columns show the `readonly` and `compact` filters applied individually to all groups.
Optional arguments end in `?`. The live schema supplies types, defaults and bounds.

| Profile or filter | Tools |
| --- | ---: |
| `all` | 146 |
| `play` | 78 |
| `admin` | 55 |
| `build` | 29 |
| `readonly` | 57 |
| `compact` | 31 |

Profiles control discovery. Bridge tokens, server presence, capability locks and approvals still apply.
Multi-client discovery adds `list_clients` and an optional `client` argument to game tools.
The dashboard follows the default game. Its state and stop tools are for the panel.

See [region jobs](REGIONS.md), [terrain](TERRAIN.md), [administration](ADMIN.md) and [agent tools](AGENT.md) for examples.

## agent

| Tool | Purpose | Arguments | `play` | `admin` | `build` | `readonly` | `compact` |
| --- | --- | --- | :---: | :---: | :---: | :---: | :---: |
| `agent_brief` | Agent brief (resume here) | — | ✓ |  |  | ✓ | ✓ |
| `build_plan` | Save a build plan | `name`, `origin?`, `rotate?`, `palette?`, `layers?`, `spots?` | ✓ |  |  |  |  |
| `build_structure` | Build a plan (job) | `name`, `method?`, `maxSeconds?`, `waitSeconds?` | ✓ |  |  |  |  |
| `build_verify` | Check a build against its plan | `name` | ✓ |  |  | ✓ |  |
| `close_container` | Close the open container | — | ✓ |  |  |  | ✓ |
| `collect_blocks` | Collect blocks (job) | `blocks`, `count`, `radius?`, `maxSeconds?`, `dig?`, `waitSeconds?` | ✓ |  |  |  | ✓ |
| `container_transfer` | Move items in/out of the open container | `direction`, `item?`, `count?` | ✓ |  |  |  | ✓ |
| `craft_item` | Craft an item (job) | `item`, `count?`, `waitSeconds?` | ✓ |  |  |  | ✓ |
| `explore` | Explore (job) | `legs?`, `waitSeconds?` | ✓ |  |  |  |  |
| `explore_next` | Suggest where to explore | `count?` | ✓ |  |  | ✓ |  |
| `export_schematic` | Export a plan as a schematic | `name`, `file`, `overwrite?` | ✓ |  |  |  |  |
| `get_recipes` | Get recipes for an item | `item` | ✓ |  |  | ✓ |  |
| `goal_add` | Add a goal | `title`, `parent?`, `detail?`, `doneWhen?`, `priority?`, `activate?` | ✓ |  |  |  | ✓ |
| `goal_list` | List goals | `all?` | ✓ |  |  | ✓ | ✓ |
| `goal_update` | Update a goal | `id`, `status?`, `outcome?`, `title?`, `detail?`, `doneWhen?`, `priority?`, `parent?`, `delete?` | ✓ |  |  |  | ✓ |
| `import_schematic` | Import a schematic as a plan | `file?`, `name?`, `origin?`, `rotate?`, `air?` | ✓ |  |  |  |  |
| `job_cancel` | Cancel the job | `id?` | ✓ |  |  |  | ✓ |
| `job_status` | Job status | `id?`, `waitSeconds?` | ✓ |  |  | ✓ | ✓ |
| `map_view` | Show the explored map | `radius?` | ✓ |  |  | ✓ |  |
| `memory_update` | Edit or delete a memory | `id`, `title?`, `body?`, `tags?`, `importance?`, `status?`, `delete?` | ✓ |  |  |  |  |
| `memory_verify` | Verify remembered places | `ids?`, `radius?` | ✓ |  |  |  |  |
| `observe` | Observe surroundings | `radius?`, `find?` | ✓ |  |  |  | ✓ |
| `open_container` | Open a container | `x`, `y`, `z` | ✓ |  |  |  | ✓ |
| `plan_craft` | Plan a craft | `item`, `count?`, `knownOnly?` | ✓ |  |  | ✓ | ✓ |
| `preview_plan` | Preview a saved plan | `name` | ✓ |  |  | ✓ |  |
| `recall` | Search memory | `query?`, `kind?`, `tags?`, `radius?`, `limit?`, `ids?`, `includeGone?`, `fresh?` | ✓ |  |  | ✓ | ✓ |
| `remember` | Remember something | `kind?`, `title`, `body?`, `tags?`, `here?`, `x?`, `y?`, `z?`, `dimension?`, `importance?` | ✓ |  |  |  | ✓ |
| `surroundings` | What is around me, relative to my view | `radius?`, `find?`, `limit?` | ✓ |  |  | ✓ | ✓ |
| `travel_to` | Travel to a position (job) | `x?`, `y?`, `z?`, `place?`, `reach?`, `sprint?`, `allowDig?`, `allowPillar?`, `allowSwim?`, `waitSeconds?` | ✓ |  |  |  | ✓ |

## chat

| Tool | Purpose | Arguments | `play` | `admin` | `build` | `readonly` | `compact` |
| --- | --- | --- | :---: | :---: | :---: | :---: | :---: |
| `get_recent_chat`<br>`chat.getRecent` | Get recent chat | `limit?` | ✓ | ✓ | ✓ | ✓ | ✓ |
| `send_chat`<br>`chat.send` | Send chat message | `message` | ✓ | ✓ | ✓ |  | ✓ |
| `show_message`<br>`chat.showLocal` | Show a message to the player | `text`, `actionBar?` | ✓ | ✓ | ✓ |  | ✓ |

## dashboard

| Tool | Purpose | Arguments | `play` | `admin` | `build` | `readonly` | `compact` |
| --- | --- | --- | :---: | :---: | :---: | :---: | :---: |
| `dashboard_state` | Dashboard state | — | ✓ |  |  |  |  |
| `dashboard_stop` | Stop the agent | — | ✓ |  |  |  |  |
| `open_dashboard` | Open the agent dashboard | — | ✓ |  |  |  |  |

## devtools

| Tool | Purpose | Arguments | `play` | `admin` | `build` | `readonly` | `compact` |
| --- | --- | --- | :---: | :---: | :---: | :---: | :---: |
| `inspect_mob_brain`<br>`dev.brain` | Inspect a mob's AI | `uuid` |  |  |  | ✓ |  |
| `list_mods`<br>`dev.mods` | List loaded mods | — |  |  |  | ✓ |  |
| `list_registry`<br>`dev.registry` | List registry ids | `registry?`, `namespace?`, `contains?`, `limit?` |  |  |  | ✓ |  |
| `read_crash_report`<br>`dev.crash` | Read a crash report | `index?`, `maxChars?` |  |  |  |  |  |
| `read_log`<br>`dev.log` | Read the game log | `file?`, `level?`, `contains?`, `lines?` |  |  |  |  |  |
| `tick_control`<br>`dev.tick` | Freeze, step or speed up the game | `action?`, `ticks?`, `rate?` |  |  |  |  |  |
| `watch_blocks`<br>`dev.watch` | Watch blocks change | `from`, `to`, `dimension?`, `ticks?`, `maxChanges?` |  |  |  | ✓ |  |

## entities

| Tool | Purpose | Arguments | `play` | `admin` | `build` | `readonly` | `compact` |
| --- | --- | --- | :---: | :---: | :---: | :---: | :---: |
| `get_entity`<br>`entities.get` | Get entity details | `uuid` |  | ✓ |  | ✓ |  |
| `query_entities`<br>`entities.query` | Query entities | `center?`, `radius?`, `types?`, `includePlayers?`, `onlyLiving?`, `maxResults?`, `dimension?` |  | ✓ |  | ✓ |  |
| `remove_entity`<br>`entities.remove` | Remove entity | `uuid` |  | ✓ |  |  |  |
| `summon_entity`<br>`entities.summon` | Summon entity | `type`, `x`, `y`, `z`, `nbt?`, `dimension?` |  | ✓ |  |  |  |

## events

| Tool | Purpose | Arguments | `play` | `admin` | `build` | `readonly` | `compact` |
| --- | --- | --- | :---: | :---: | :---: | :---: | :---: |
| `poll_events`<br>`events.getRecent` | Poll recent game events | `limit?`, `types?`, `sinceId?` | ✓ | ✓ |  | ✓ |  |

## info

| Tool | Purpose | Arguments | `play` | `admin` | `build` | `readonly` | `compact` |
| --- | --- | --- | :---: | :---: | :---: | :---: | :---: |
| `get_status`<br>`info.status` | Server/client status | — | ✓ | ✓ | ✓ | ✓ | ✓ |
| `list_capabilities`<br>`info.capabilities` | List capabilities | — | ✓ | ✓ | ✓ | ✓ |  |

## operator

| Tool | Purpose | Arguments | `play` | `admin` | `build` | `readonly` | `compact` |
| --- | --- | --- | :---: | :---: | :---: | :---: | :---: |
| `apply_effect`<br>`players.applyEffect` | Apply status effect | `player`, `effectId`, `durationSeconds?`, `amplifier?`, `showParticles?` |  | ✓ |  |  |  |
| `edit_bossbar`<br>`admin.editBossbar` | Edit a custom boss bar | `id`, `action`, `uuid?`, `value?`, `max?`, `visible?`, `color?`, `style?` |  | ✓ |  |  |  |
| `edit_scoreboard`<br>`admin.editScoreboard` | Edit a dummy objective | `objective`, `action`, `holder?`, `value?` |  | ✓ |  |  |  |
| `fill_biome`<br>`admin.fillBiome` | Change stored biomes | `from`, `to`, `dimension?`, `biome` |  | ✓ |  |  |  |
| `get_biome`<br>`admin.getBiome` | Read a stored biome cell | `pos`, `dimension?` |  | ✓ |  | ✓ |  |
| `get_mob_nbt`<br>`admin.getMobNbt` | Read selected mob flags | `uuid` |  | ✓ |  | ✓ |  |
| `get_player`<br>`players.get` | Get player details | `player` |  | ✓ |  | ✓ |  |
| `get_score`<br>`admin.getScore` | Read a synthetic score | `objective`, `holder` |  | ✓ |  | ✓ |  |
| `give_item`<br>`players.give` | Give item to player | `player`, `itemId`, `count?`, `nbt?` |  | ✓ |  |  |  |
| `grant_loot`<br>`admin.grantLoot` | Grant loot to one player | `uuid`, `table` |  | ✓ |  |  |  |
| `kick_player`<br>`players.kick` | Kick player | `player`, `reason?` |  | ✓ |  |  |  |
| `list_biomes`<br>`admin.listBiomes` | List registered biomes | `prefix?`, `offset?`, `limit?` |  | ✓ |  | ✓ |  |
| `list_bossbars`<br>`admin.listBossbars` | List custom boss bars | `prefix?`, `offset?`, `limit?` |  | ✓ |  | ✓ |  |
| `list_datapacks`<br>`admin.listDatapacks` | List installed data packs | `prefix?`, `offset?`, `limit?`, `fileName?` |  | ✓ |  | ✓ |  |
| `list_loot_tables`<br>`admin.listLootTables` | List loot tables | `prefix?`, `offset?`, `limit?` |  | ✓ |  | ✓ |  |
| `list_players`<br>`players.list` | List online players | — |  | ✓ |  | ✓ |  |
| `list_scoreboards`<br>`admin.listScoreboards` | List objectives | `prefix?`, `offset?`, `limit?` |  | ✓ |  | ✓ |  |
| `message_player`<br>`players.message` | Send system message | `player`, `text` |  | ✓ |  |  |  |
| `run_command`<br>`command.run` | Run a server command | `command` |  | ✓ |  |  |  |
| `set_datapack`<br>`admin.setDatapack` | Enable or disable an installed data pack | `id`, `enabled` |  | ✓ |  |  |  |
| `set_gamemode`<br>`players.setGameMode` | Set player game mode | `player`, `mode` |  | ✓ |  |  |  |
| `set_mob_nbt`<br>`admin.setMobNbt` | Set one mob flag | `uuid`, `field`, `value` |  | ✓ |  |  |  |
| `teleport_player`<br>`players.teleport` | Teleport player | `player`, `x`, `y`, `z`, `yaw?`, `pitch?`, `dimension?` |  | ✓ |  |  |  |

## player

| Tool | Purpose | Arguments | `play` | `admin` | `build` | `readonly` | `compact` |
| --- | --- | --- | :---: | :---: | :---: | :---: | :---: |
| `attack_entity`<br>`interact.attackEntity` | Attack entity | `uuid` | ✓ |  |  |  | ✓ |
| `break_block`<br>`interact.breakBlock` | Break a block | `x`, `y`, `z`, `mode?` | ✓ |  |  |  | ✓ |
| `drop_held_item`<br>`interact.dropItem` | Drop held item | `wholeStack?` | ✓ |  |  |  |  |
| `drop_slot`<br>`inventory.dropSlot` | Drop a specific slot | `slot`, `wholeStack?` | ✓ |  |  |  |  |
| `get_equipment`<br>`player.getEquipment` | Get equipment | — | ✓ |  |  | ✓ |  |
| `get_inventory`<br>`player.getInventory` | Get inventory | — | ✓ |  |  | ✓ | ✓ |
| `get_self`<br>`player.getState` | Get local player state | — | ✓ |  |  | ✓ | ✓ |
| `get_status_effects`<br>`player.getStatusEffects` | Get active effects | — | ✓ |  |  | ✓ |  |
| `jump`<br>`control.jumpOnce` | Jump once | — | ✓ |  |  |  |  |
| `look`<br>`control.look` | Set/adjust look angles | `yaw?`, `pitch?`, `deltaYaw?`, `deltaPitch?` | ✓ |  |  |  |  |
| `look_at`<br>`control.lookAt` | Look at a point | `x`, `y`, `z` | ✓ |  |  |  |  |
| `navigate_to`<br>`nav.pathTo` | Navigate to a position | `x`, `y`, `z`, `reachRadius?`, `sprint?`, `timeoutSeconds?`, `allowDig?`, `allowPillar?`, `allowSwim?` | ✓ |  |  |  |  |
| `navigation_status`<br>`nav.status` | Navigation status | — | ✓ |  |  | ✓ |  |
| `place_block`<br>`interact.placeBlock` | Place held block | `x`, `y`, `z`, `face?` | ✓ |  |  |  |  |
| `place_block_at`<br>`interact.placeAt` | Place held block with a given state | `x`, `y`, `z`, `state` | ✓ |  |  |  | ✓ |
| `recording_status`<br>`recorder.status` | Recording status | — | ✓ |  |  | ✓ |  |
| `run_sequence`<br>`control.sequence` | Run a timed input sequence | `steps`, `timeoutTicks?` | ✓ |  |  |  |  |
| `select_hotbar_slot`<br>`inventory.selectHotbar` | Select hotbar slot | `slot` | ✓ |  |  |  | ✓ |
| `sequence_status`<br>`control.sequenceStatus` | Timed sequence status | — | ✓ |  |  | ✓ |  |
| `set_movement`<br>`control.setInput` | Set movement input | `forward?`, `back?`, `left?`, `right?`, `jump?`, `sneak?`, `sprint?` | ✓ |  |  |  |  |
| `start_recording`<br>`recorder.start` | Record the player | — | ✓ |  |  |  |  |
| `start_using_item`<br>`control.startUsing` | Start using held item | — | ✓ |  |  |  |  |
| `stop_movement`<br>`control.stop` | Release all movement | — | ✓ |  |  |  | ✓ |
| `stop_navigation`<br>`nav.stop` | Stop navigation | — | ✓ |  |  |  |  |
| `stop_recording`<br>`recorder.stop` | Stop recording | `name?` | ✓ |  |  |  |  |
| `stop_using_item`<br>`control.stopUsing` | Stop using held item | — | ✓ |  |  |  |  |
| `swap_slots`<br>`inventory.swapSlots` | Swap two inventory slots | `slotA`, `slotB` | ✓ |  |  |  |  |
| `use_entity`<br>`interact.useEntity` | Interact with entity | `uuid` | ✓ |  |  |  |  |
| `use_item`<br>`interact.useItem` | Use item / right-click | — | ✓ |  |  |  | ✓ |

## script

| Tool | Purpose | Arguments | `play` | `admin` | `build` | `readonly` | `compact` |
| --- | --- | --- | :---: | :---: | :---: | :---: | :---: |
| `delete_skill` | Delete a skill | `name` | ✓ |  |  |  |  |
| `list_skills` | List skills | `name?` | ✓ |  |  |  |  |
| `run_script` | Run a script | `code`, `args?`, `timeoutSeconds?` | ✓ |  |  |  |  |
| `run_skill` | Run a skill | `name`, `args?`, `timeoutSeconds?` | ✓ |  |  |  |  |
| `save_skill` | Save a script as a skill | `name`, `description`, `code` | ✓ |  |  |  |  |

## session

| Tool | Purpose | Arguments | `play` | `admin` | `build` | `readonly` | `compact` |
| --- | --- | --- | :---: | :---: | :---: | :---: | :---: |
| `close_screen`<br>`screen.close` | Close the open screen | — | ✓ |  |  |  | ✓ |
| `get_screen`<br>`screen.get` | Current screen | — | ✓ |  |  | ✓ | ✓ |
| `join_world`<br>`session.join` | Join a world or server | `worldId?` | ✓ |  |  |  |  |
| `list_worlds`<br>`session.worlds` | List worlds and servers | — | ✓ |  |  | ✓ |  |

## supervised

| Tool | Purpose | Arguments | `play` | `admin` | `build` | `readonly` | `compact` |
| --- | --- | --- | :---: | :---: | :---: | :---: | :---: |
| `supervised_command`<br>`supervised.command` | Supervised command | `command` |  |  |  |  |  |
| `supervised_enter_world`<br>`supervised.enterWorld` | Enter an approved save | `worldId` |  |  |  |  |  |
| `supervised_input`<br>`supervised.input` | One supervised input sample | `direction`, `ticks?` |  |  |  |  |  |
| `supervised_leave_world`<br>`supervised.leaveWorld` | Save and leave the world | `worldId` |  |  |  |  |  |
| `supervised_read_block`<br>`supervised.readBlock` | Supervised block readback | `x`, `y`, `z`, `dimension?` |  |  |  | ✓ |  |
| `supervised_reconcile`<br>`supervised.reconcile` | Reconcile a supervised action | `actionId`, `acknowledge?` |  |  |  |  |  |
| `supervised_set_block`<br>`supervised.setBlock` | Supervised block change | `x`, `y`, `z`, `dimension?`, `block`, `expect` |  |  |  |  |  |
| `supervised_status`<br>`supervised.status` | Supervised mode status | — |  |  |  | ✓ |  |
| `supervised_stop`<br>`supervised.stop` | Stop supervised actions | — |  |  |  |  |  |

## ui

| Tool | Purpose | Arguments | `play` | `admin` | `build` | `readonly` | `compact` |
| --- | --- | --- | :---: | :---: | :---: | :---: | :---: |
| `click_widget`<br>`ui.click` | Click a widget | `widget`, `fraction?` |  |  |  |  |  |
| `get_ui`<br>`ui.widgets` | List the widgets of the open screen | — |  |  |  | ✓ |  |
| `set_text_field`<br>`ui.setText` | Type into a text field | `widget`, `text` |  |  |  |  |  |

## vision

| Tool | Purpose | Arguments | `play` | `admin` | `build` | `readonly` | `compact` |
| --- | --- | --- | :---: | :---: | :---: | :---: | :---: |
| `describe_scene`<br>`vision.describeScene` | Describe visible scene | `maxDistance?`, `rayColumns?`, `rayRows?` | ✓ |  | ✓ | ✓ |  |
| `screenshot`<br>`vision.screenshot` | Capture screenshot | `marks?` | ✓ |  | ✓ | ✓ |  |

## world

| Tool | Purpose | Arguments | `play` | `admin` | `build` | `readonly` | `compact` |
| --- | --- | --- | :---: | :---: | :---: | :---: | :---: |
| `apply_build`<br>`world.applyBuild` | Apply a ready region preview | `jobId` |  | ✓ | ✓ |  |  |
| `build_edit_status`<br>`world.buildStatus` | Inspect a region job | `jobId` |  | ✓ | ✓ | ✓ |  |
| `cancel_build`<br>`world.cancelBuild` | Stop a region job | `jobId` |  | ✓ | ✓ |  |  |
| `clone_region`<br>`world.cloneRegion` | Copy a loaded region | `from`, `to`, `destination`, `masked?`, `dimension?` |  | ✓ | ✓ |  |  |
| `fill_batch`<br>`world.fillBatch` | Fill multiple boxes | `fills`, `dimension?` |  | ✓ | ✓ |  |  |
| `fill_blocks`<br>`world.fill` | Fill a region with a block | `from`, `to`, `blockId`, `dimension?` |  | ✓ | ✓ |  |  |
| `find_blocks`<br>`world.findBlocks` | Find nearby blocks by id | `center`, `radius`, `blockIds`, `maxResults?`, `dimension?` |  | ✓ | ✓ | ✓ |  |
| `get_block`<br>`world.getBlock` | Get block at position | `x`, `y`, `z`, `dimension?` |  | ✓ | ✓ | ✓ |  |
| `get_blocks_region`<br>`world.getBlocks` | Scan a cuboid region | `from`, `to`, `includeAir?`, `includeState?`, `maxBlocks?`, `dimension?` |  | ✓ | ✓ | ✓ |  |
| `get_heightmap`<br>`world.getHeightmap` | Read surface heights | `from`, `to`, `dimension?`, `previewId?`, `includeFluids?` |  | ✓ | ✓ | ✓ |  |
| `get_time_and_weather`<br>`world.getTimeAndWeather` | Time & weather | `dimension?` |  | ✓ | ✓ | ✓ |  |
| `list_dimensions`<br>`world.getDimensions` | List dimensions | — |  | ✓ | ✓ | ✓ |  |
| `preview_build`<br>`world.previewBuild` | Preview block edits | `operations`, `dimension?` |  | ✓ | ✓ | ✓ |  |
| `preview_terrain`<br>`world.previewTerrain` | Preview terrain | `from`, `to`, `dimension?`, `preset?`, `heights?`, `baseY?`, `amplitude?`, `waterLevel?`, `seed?`, `smooth?`, `thermal?`, `droplets?`, `layers?`, `protect?`, `apron?`, `protectStructures?` |  | ✓ | ✓ | ✓ |  |
| `raycast`<br>`world.raycast` | Raycast from a point | `origin`, `direction?`, `yaw?`, `pitch?`, `maxDistance?`, `includeFluids?`, `includeEntities?`, `dimension?` |  | ✓ | ✓ | ✓ |  |
| `render_region`<br>`world.renderRegion` | Render a region | `from`, `to`, `dimension?`, `view?`, `previewId?` |  | ✓ | ✓ | ✓ |  |
| `replace_blocks`<br>`world.replaceBlocks` | Replace matching blocks | `from`, `to`, `match`, `blockId`, `dimension?` |  | ✓ | ✓ |  |  |
| `scan_summary`<br>`world.scanSummary` | Count blocks in a region | `from`, `to`, `dimension?`, `previewId?`, `maxKinds?` |  | ✓ | ✓ | ✓ |  |
| `set_block`<br>`world.setBlock` | Set a block | `x`, `y`, `z`, `blockId`, `dimension?` |  | ✓ | ✓ |  |  |
| `set_time`<br>`world.setTime` | Set time of day | `time` |  | ✓ | ✓ |  |  |
| `set_weather`<br>`world.setWeather` | Set weather | `weather`, `durationSeconds?` |  | ✓ | ✓ |  |  |
| `undo_build`<br>`world.undoBuild` | Undo a region edit | `jobId` |  | ✓ | ✓ |  |  |
