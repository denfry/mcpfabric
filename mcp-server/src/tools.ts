/**
 * The full mcpfabric tool catalogue.
 *
 * This table is the single source of truth for the RPC contract on the TypeScript side: every
 * entry maps an MCP tool (snake_case name) to a bridge RPC `method` (namespaced, dotted) plus a
 * zod input schema. `src/index.ts` registers each entry generically. Keep this in sync with the
 * Java handler registry in the mod (`dev.mcpfabric.handlers.*`).
 */
import { z } from "zod";
import { draftTest, type RecordedStep } from "./testing/draft.js";

/**
 * MCP tool hints. Every tool states all four, so clients never fall back to the spec defaults
 * (which assume a destructive, non-idempotent, open-world tool).
 */
export interface ToolAnnotations {
  readOnlyHint: boolean;
  destructiveHint: boolean;
  idempotentHint: boolean;
  /** The game counts as a closed world; true only where the call reaches other people (chat, kicks, servers). */
  openWorldHint: boolean;
}

/** Only reads the game. */
export const READ: ToolAnnotations = { readOnlyHint: true, destructiveHint: false, idempotentHint: true, openWorldHint: false };
/** Changes the world or inventories in a way that cannot simply be undone; repeating it acts again. */
export const WRITE: ToolAnnotations = { readOnlyHint: false, destructiveHint: true, idempotentHint: false, openWorldHint: false };
/** Replaces state with the given value; repeating the same call changes nothing more. */
export const OVERWRITE: ToolAnnotations = { ...WRITE, idempotentHint: true };
/** Acts without destroying anything (moves the player, moves items, adds a note); repeating it acts again. */
export const ACT: ToolAnnotations = { readOnlyHint: false, destructiveHint: false, idempotentHint: false, openWorldHint: false };
/** Sets player input or session state; repeating the same call changes nothing more. */
export const STEER: ToolAnnotations = { ...ACT, idempotentHint: true };

export interface ToolDef {
  /** MCP tool name exposed to the model. */
  name: string;
  /** Bridge RPC method this tool forwards to. */
  method: string;
  /** Short human title. */
  title: string;
  /** Description shown to the model — be precise about behaviour and side requirements. */
  description: string;
  /** zod raw shape describing the tool arguments. */
  inputSchema: z.ZodRawShape;
  /** Hints surfaced to MCP clients. */
  annotations: ToolAnnotations;
  /** Rendering: "json" (default) returns text + structuredContent; "image" returns an image block. */
  kind?: "json" | "image";
  /**
   * Supervised request: the MCP server adds its supervisor session id and a growing sequence number
   * (see supervised.ts), so neither reaches the model.
   */
  supervised?: boolean;
  /**
   * The result can carry text other players or the world wrote (chat, names, titles, command
   * output): it is returned wrapped as untrusted data (see untrusted.ts).
   */
  untrusted?: boolean;
  /** Reshapes the bridge's answer before the model sees it (and before it is marked untrusted). */
  post?: (result: unknown, args: Record<string, unknown>) => unknown;
  /**
   * Only reads, but the mod refuses it for the read-only token (game logs and crash reports can hold
   * chat and other private text), so the `readonly` tool set leaves it out.
   */
  fullToken?: boolean;
}

// ----- reusable schema fragments -------------------------------------------------------------

const vec3 = () => ({
  x: z.number().describe("X coordinate (east/west)."),
  y: z.number().describe("Y coordinate (height)."),
  z: z.number().describe("Z coordinate (north/south)."),
});

const regionCorner = z.object({
  x: z.number().int().min(-30000000).max(29999999),
  y: z.number().int().min(-2048).max(2047),
  z: z.number().int().min(-30000000).max(29999999),
});

const dimensionOpt = {
  dimension: z
    .string()
    .optional()
    .describe('Dimension id, e.g. "minecraft:overworld", "minecraft:the_nether". Defaults to the current/overworld dimension.'),
};

const region = { from: regionCorner, to: regionCorner, ...dimensionOpt };

const previewId = z.uuid().optional().describe("Overlay a ready build or terrain preview in the same dimension.");
const blockName = z.string().min(1).max(256).regex(/^(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+$/);
const blockState = z.string().min(1).max(256).regex(/^(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+(?:\[[a-z0-9_=,.-]+\])?$/);
const corners = { from: regionCorner, to: regionCorner };
const fill = { ...corners, blockId: blockState, keep: z.boolean().optional().describe("Only fill air.") };
const replace = { ...corners, match: blockName, blockId: blockState };
const clone = { ...corners, destination: regionCorner, masked: z.boolean().optional().describe("Skip source air.") };
const operation = z.discriminatedUnion("type", [
  z.strictObject({ type: z.literal("fill"), ...fill }),
  z.strictObject({ type: z.literal("replace"), ...replace }),
  z.strictObject({ type: z.literal("clone"), ...clone }),
]);
const editId = { jobId: z.uuid().describe("Region job ID returned by a preview or edit on this server.") };

const adminPage = {
  prefix: z.string().max(192).optional().describe("Filter by the start of a machine ID."),
  offset: z.int32().nonnegative().optional().describe("Use nextOffset from the previous page."),
  limit: z.int().min(1).max(256).optional().describe("Maximum rows per page, default 64."),
};
const resourceId = z.string().max(192).regex(/^[a-z0-9_.-]+:[a-z0-9_./-]+$/);
const objective = z.string().regex(/^[a-zA-Z0-9_.+-]{1,16}$/);
const scoreHolder = z.string().regex(/^#[a-zA-Z0-9_.+-]{1,39}$/).describe("Synthetic scoreboard entry, e.g. #round.");
const mobId = z.uuid().describe("UUID of a loaded living mob from query_entities.");

const playerRef = {
  player: z
    .string()
    .describe('Target player by name or UUID. Use "@all" where broadcasting is meaningful.'),
};

// ----- catalogue ------------------------------------------------------------------------------

export const TOOLS: ToolDef[] = [
  // ===== info ================================================================================
  {
    name: "get_status",
    method: "info.status",
    title: "Server/client status",
    description:
      "Get the current state of the running game: mod & Minecraft version, which side this bridge runs on (client / dedicated_server), whether an integrated server is present, whether the player is in a world, current dimension, and the list of available capability groups. Call this first to learn what you can do right now.",
    inputSchema: {},
    annotations: READ,
  },
  {
    name: "list_capabilities",
    method: "info.capabilities",
    title: "List capabilities",
    description:
      "List every capability group and whether it is currently available on this side (e.g. control/interact/vision/nav are client-only; players/command admin need a server). Useful to decide which tools will work.",
    inputSchema: {},
    annotations: READ,
  },

  // ===== world (read) ========================================================================
  {
    name: "get_block",
    method: "world.getBlock",
    title: "Get block at position",
    description:
      "Read the block at an exact integer position: its block id, blockstate properties, whether it is air/fluid/solid, light levels, and hardness. Requires a loaded chunk.",
    inputSchema: { ...vec3(), ...dimensionOpt },
    annotations: READ,
  },
  {
    name: "get_blocks_region",
    method: "world.getBlocks",
    title: "Scan a cuboid region",
    description:
      "Scan all blocks in the cuboid between two corners (inclusive) and return their ids. Regions above 16,777,216 positions (e.g. 256x256x256) are refused to protect the server: split larger areas. The answer is capped at maxBlocks (default 32768, truncated=true when hit); air is omitted unless includeAir is true. With includeState each block also has 'state', the id with its properties (facing, half, open, ...), to check that what was built faces the right way.",
    inputSchema: {
      from: z.object(vec3()).describe("One corner of the cuboid."),
      to: z.object(vec3()).describe("Opposite corner of the cuboid."),
      includeAir: z.boolean().optional().default(false).describe("Include air blocks in the result."),
      includeState: z.boolean().optional().default(false).describe("Add each block's full state, e.g. \"minecraft:oak_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]\"."),
      maxBlocks: z.number().int().min(1).max(200000).optional().describe("Override the per-call block cap."),
      ...dimensionOpt,
    },
    annotations: READ,
  },
  {
    name: "render_region",
    method: "world.renderRegion",
    title: "Render a region",
    description:
      "Render loaded blocks as a PNG using map colors on the server (requires enableVision). Inclusive corners, at most 128 blocks per edge and 131072 total. Top faces north up, front looks north, side looks west, iso looks from the southeast. Use hillshade for relief. Air and blocks without map color are transparent.",
    inputSchema: {
      ...region,
      view: z.enum(["top", "front", "side", "iso", "hillshade"]).default("top"),
      previewId,
    },
    kind: "image",
    annotations: READ,
  },
  {
    name: "scan_summary",
    method: "world.scanSummary",
    title: "Count blocks in a region",
    description:
      "Count block types, air and fluid-bearing cells in an inclusive loaded region. Most common types first. At most 128 blocks per edge and 131072 total. Requires enableVision.",
    inputSchema: { ...region, previewId, maxKinds: z.number().int().min(1).max(512).default(64) },
    annotations: READ,
  },
  {
    name: "get_heightmap",
    method: "world.getHeightmap",
    title: "Read surface heights",
    description:
      "Return the highest non-air Y within the inclusive box, null for empty columns. Rows run north to south, columns west to east. Set includeFluids=false to look through water and lava. Loaded chunks only, 128 per edge and 131072 total. Requires enableVision.",
    inputSchema: { ...region, previewId, includeFluids: z.boolean().default(true) },
    annotations: READ,
  },
  {
    name: "find_blocks",
    method: "world.findBlocks",
    title: "Find nearby blocks by id",
    description:
      "Search a spherical radius around a center point for blocks matching any of the given ids (e.g. minecraft:diamond_ore). Searches outward from the center, so the nearest blocks are always covered; a scan budget of 250,000 positions may stop it early (truncated=true, searchedRadius tells how far it got). Returns matches sorted by distance. Only searches loaded chunks.",
    inputSchema: {
      center: z.object(vec3()).describe("Center of the search sphere."),
      radius: z.number().int().min(1).max(128).describe("Search radius in blocks."),
      blockIds: z.array(z.string()).min(1).describe('Block ids to match, e.g. ["minecraft:diamond_ore","minecraft:ancient_debris"].'),
      maxResults: z.number().int().min(1).max(1024).optional().default(64).describe("Maximum matches to return."),
      ...dimensionOpt,
    },
    annotations: READ,
  },
  {
    name: "get_time_and_weather",
    method: "world.getTimeAndWeather",
    title: "Time & weather",
    description:
      "Get the current day-time (0-24000), total game-time, day count, and weather (raining/thundering) for a dimension.",
    inputSchema: { ...dimensionOpt },
    annotations: READ,
  },
  {
    name: "list_dimensions",
    method: "world.getDimensions",
    title: "List dimensions",
    description: "List all dimensions present on the server and which one the player is currently in.",
    inputSchema: {},
    annotations: READ,
  },
  {
    name: "raycast",
    method: "world.raycast",
    title: "Raycast from a point",
    description:
      "Cast a ray and report the first block and/or entity it hits. Blocks are hit by their outline shape, as the crosshair sees them (a ray above a bottom slab passes), and the ray stops at unloaded chunks. Provide either an explicit direction vector or yaw/pitch angles. Great for 'what am I looking at' and line-of-sight checks.",
    inputSchema: {
      origin: z.object(vec3()).describe("Ray start position (usually an eye position)."),
      direction: z.object(vec3()).optional().describe("Ray direction vector (need not be normalized). Use this OR yaw/pitch."),
      yaw: z.number().optional().describe("Yaw in degrees (Minecraft convention). Use with pitch instead of direction."),
      pitch: z.number().optional().describe("Pitch in degrees (-90 up .. 90 down)."),
      maxDistance: z.number().min(0.1).max(256).optional().default(32).describe("Maximum ray length in blocks."),
      includeFluids: z.boolean().optional().default(false).describe("Treat fluids as hittable."),
      includeEntities: z.boolean().optional().default(true).describe("Also test entities along the ray."),
      ...dimensionOpt,
    },
    annotations: READ,
    untrusted: true,
  },

  // ===== world (write) =======================================================================
  {
    name: "preview_terrain",
    method: "world.previewTerrain",
    title: "Preview terrain",
    description:
      "Preview terrain in a loaded box, up to 128 per edge, 131072 cells and 32768 changes. Supply absolute heights or generate relief, then smooth and erode. Poll build_edit_status and pass the ready jobId as previewId to get_heightmap or render_region. Only apply_build writes.",
    inputSchema: {
      ...region,
      preset: z.enum(["existing", "heightmap", "mountain", "island", "river"]).optional()
        .describe("Defaults to heightmap when heights are supplied, otherwise existing."),
      heights: z.array(z.array(z.int().min(-2048).max(2047).nullable()).min(1).max(128)).min(1).max(128).optional()
        .describe("One absolute surface Y per X in each Z row, as in get_heightmap. A null protects that column."),
      baseY: z.int().min(-2048).max(2047).optional().describe("Absolute baseline for mountain, island or river."),
      amplitude: z.int().min(1).max(128).optional(),
      waterLevel: z.int().min(-2048).max(2047).optional().describe("Fill above terrain through this absolute Y and remove higher liquids."),
      seed: z.int32().optional().describe("Reproducible generator and rain seed. Default 0."),
      smooth: z.int().min(0).max(32).optional().describe("Smoothing passes."),
      thermal: z.int().min(0).max(64).optional().describe("Thermal erosion passes."),
      droplets: z.int().min(0).max(50000).optional().describe("Number of hydraulic erosion droplets."),
      layers: z.array(z.strictObject({ blockId: blockState, thickness: z.int().min(1).max(128).optional() })).max(16).optional()
        .describe("Surface first. Thickness defaults to 1. Deeper new fill repeats the last layer."),
      protect: z.array(z.strictObject(corners)).max(32).optional().describe("Reserve entire X/Z footprints of these boxes."),
      apron: z.int().min(0).max(16).optional().describe("Ease height changes around protected columns over this many blocks."),
      protectStructures: z.boolean().optional().describe("Skip columns with non-terrain blocks by default. Block entities are always protected."),
    },
    annotations: READ,
  },
  {
    name: "preview_build",
    method: "world.previewBuild",
    title: "Preview block edits",
    description:
      "Plan up to 2048 ordered fills, filtered replacements and copies, at most 32768 cells total. No writes. Poll build_edit_status for ready, counts and conflicts. Render with render_region(previewId), then apply_build(jobId) or cancel_build. Requires enableVision.",
    inputSchema: { operations: z.array(operation).min(1).max(2048), ...dimensionOpt },
    annotations: READ,
  },
  {
    name: "build_edit_status",
    method: "world.buildStatus",
    title: "Inspect a region job",
    description:
      "Get planning, simulating, ready, validating, writing, undoing, done, cancelled, conflict or failed, with counts and samples. The ID is valid on this server for up to 10 minutes after completion. Check written and canUndo even on failure.",
    inputSchema: editId,
    annotations: READ,
  },
  {
    name: "apply_build",
    method: "world.applyBuild",
    title: "Apply a ready region preview",
    description:
      "Recheck all sampled blocks, then apply this preview in bounded batches. Requires enableVision and enableWorldWrite. Poll build_edit_status. Changes during writes may leave a partial result that undo_build can restore.",
    inputSchema: editId,
    annotations: WRITE,
  },
  {
    name: "fill_batch",
    method: "world.fillBatch",
    title: "Fill multiple boxes",
    description:
      "Queue up to 2048 ordered inclusive box fills, 32768 cells total. keep fills only air. Loaded chunks and simple block states only. Use preview_build to inspect first. Poll build_edit_status for completion and undo information.",
    inputSchema: { fills: z.array(z.strictObject(fill)).min(1).max(2048), ...dimensionOpt },
    annotations: WRITE,
  },
  {
    name: "replace_blocks",
    method: "world.replaceBlocks",
    title: "Replace matching blocks",
    description:
      "Queue a filtered replacement in at most 32768 loaded cells. match is an exact block id regardless of properties. blockId can include properties. Poll build_edit_status for completion.",
    inputSchema: { ...replace, ...dimensionOpt },
    annotations: WRITE,
  },
  {
    name: "clone_region",
    method: "world.cloneRegion",
    title: "Copy a loaded region",
    description:
      "Queue a copy of up to 32768 cells within one dimension. destination is the minimum corner. Overlap is supported. Set masked to skip air. Block entities are refused. Poll build_edit_status for completion.",
    inputSchema: { ...clone, ...dimensionOpt },
    annotations: WRITE,
  },
  {
    name: "cancel_build",
    method: "world.cancelBuild",
    title: "Stop a region job",
    description:
      "Stop a pending region edit or simulation or discard a ready preview. Returns partial progress. Already written cells remain until undo_build. This is separate from job_cancel for player jobs.",
    inputSchema: editId,
    annotations: ACT,
  },
  {
    name: "undo_build",
    method: "world.undoBuild",
    title: "Undo a region edit",
    description:
      "Queue restoration of blocks written by this job, including partial edits. Skip later changes. Poll build_edit_status for restored and conflicts. Only the last eight completed write jobs on the server are retained, for up to 10 minutes.",
    inputSchema: editId,
    annotations: WRITE,
  },
  {
    name: "set_block",
    method: "world.setBlock",
    title: "Set a block",
    description:
      "Place/replace the block at an exact position with the given block id (optionally with blockstate properties as a string like 'minecraft:oak_log[axis=y]'). Properties left out take their defaults. 'state' is the block read back afterwards, with all its properties. Requires a server (integrated client or dedicated).",
    inputSchema: { ...vec3(), blockId: z.string().describe('Block id, optionally with state, e.g. "minecraft:stone" or "minecraft:oak_stairs[facing=east]".'), ...dimensionOpt },
    annotations: OVERWRITE,
  },
  {
    name: "fill_blocks",
    method: "world.fill",
    title: "Fill a region with a block",
    description:
      "Fill the cuboid between two corners with one block id. Volume is capped for safety. Requires a server.",
    inputSchema: {
      from: z.object(vec3()),
      to: z.object(vec3()),
      blockId: z.string().describe("Block id to fill with."),
      ...dimensionOpt,
    },
    annotations: OVERWRITE,
  },
  {
    name: "set_time",
    method: "world.setTime",
    title: "Set time of day",
    description: "Set the day-time (0-24000; 0=dawn, 6000=noon, 12000=dusk, 18000=midnight). Requires a server.",
    inputSchema: { time: z.number().int().min(0).max(24000).describe("Day-time in ticks (0-24000).") },
    annotations: OVERWRITE,
  },
  {
    name: "set_weather",
    method: "world.setWeather",
    title: "Set weather",
    description: "Set the weather. Requires a server.",
    inputSchema: {
      weather: z.enum(["clear", "rain", "thunder"]).describe("Target weather."),
      durationSeconds: z.number().int().min(1).optional().describe("How long the weather should last."),
    },
    annotations: OVERWRITE,
  },

  // ===== entities ============================================================================
  {
    name: "query_entities",
    method: "entities.query",
    title: "Query entities",
    description:
      "List entities, optionally filtered by a sphere (center+radius), entity type ids, living-only, and whether to include players. Returns position, type, name, health and key flags for each.",
    inputSchema: {
      center: z.object(vec3()).optional().describe("Center of the search sphere; omit to use the position of the only player in that dimension (the world spawn when there is none or several; centerSource says which)."),
      radius: z.number().min(1).max(256).optional().default(32).describe("Search radius in blocks."),
      types: z.array(z.string()).optional().describe('Entity type ids to match, e.g. ["minecraft:zombie","minecraft:cow"].'),
      includePlayers: z.boolean().optional().default(true),
      onlyLiving: z.boolean().optional().default(false),
      maxResults: z.number().int().min(1).max(1000).optional().default(100),
      ...dimensionOpt,
    },
    annotations: READ,
    untrusted: true,
  },
  {
    name: "get_entity",
    method: "entities.get",
    title: "Get entity details",
    description: "Get detailed info about a single entity by UUID: type, position, velocity, health, equipment, NBT-derived attributes.",
    inputSchema: { uuid: z.string().describe("Entity UUID.") },
    annotations: READ,
    untrusted: true,
  },
  {
    name: "summon_entity",
    method: "entities.summon",
    title: "Summon entity",
    description: "Summon an entity of the given type at a position, optionally with SNBT data. Requires a server.",
    inputSchema: {
      type: z.string().describe('Entity type id, e.g. "minecraft:armor_stand".'),
      ...vec3(),
      nbt: z.string().optional().describe("Optional SNBT, e.g. '{NoGravity:1b}'."),
      ...dimensionOpt,
    },
    annotations: WRITE,
  },
  {
    name: "remove_entity",
    method: "entities.remove",
    title: "Remove entity",
    description: "Discard (remove) a non-player entity by UUID. Requires a server.",
    inputSchema: { uuid: z.string().describe("Entity UUID to remove.") },
    annotations: OVERWRITE,
  },

  // ===== players (admin, server-side) ========================================================
  {
    name: "list_players",
    method: "players.list",
    title: "List online players",
    description: "List all online players with name, UUID, position, dimension, health, food, game mode and ping. Requires a server.",
    inputSchema: {},
    annotations: READ,
  },
  {
    name: "get_player",
    method: "players.get",
    title: "Get player details",
    description: "Get detailed state for one online player. Requires a server.",
    inputSchema: { ...playerRef },
    annotations: READ,
  },
  {
    name: "teleport_player",
    method: "players.teleport",
    title: "Teleport player",
    description: "Teleport a player to coordinates (and optionally another dimension / facing). Requires a server.",
    inputSchema: { ...playerRef, ...vec3(), yaw: z.number().optional(), pitch: z.number().optional(), ...dimensionOpt },
    annotations: OVERWRITE,
  },
  {
    name: "set_gamemode",
    method: "players.setGameMode",
    title: "Set player game mode",
    description: "Set a player's game mode. Requires a server.",
    inputSchema: { ...playerRef, mode: z.enum(["survival", "creative", "adventure", "spectator"]) },
    annotations: OVERWRITE,
  },
  {
    name: "give_item",
    method: "players.give",
    title: "Give item to player",
    description: "Give an item stack to a player. Requires a server.",
    inputSchema: {
      ...playerRef,
      itemId: z.string().describe('Item id, e.g. "minecraft:diamond".'),
      count: z.number().int().min(1).max(6400).optional().default(1),
      nbt: z.string().optional().describe("Optional SNBT components."),
    },
    annotations: WRITE,
  },
  {
    name: "apply_effect",
    method: "players.applyEffect",
    title: "Apply status effect",
    description: "Apply a potion/status effect to a player. Requires a server.",
    inputSchema: {
      ...playerRef,
      effectId: z.string().describe('Effect id, e.g. "minecraft:speed".'),
      durationSeconds: z.number().int().min(1).optional().default(30),
      amplifier: z.number().int().min(0).max(255).optional().default(0),
      showParticles: z.boolean().optional().default(true),
    },
    annotations: WRITE,
  },
  {
    name: "message_player",
    method: "players.message",
    title: "Send system message",
    description: 'Send a system/chat message to a player ("@all" to broadcast). Requires a server.',
    inputSchema: { ...playerRef, text: z.string() },
    annotations: { ...ACT, openWorldHint: true },
  },
  {
    name: "kick_player",
    method: "players.kick",
    title: "Kick player",
    description: "Kick a player from the server. Requires a dedicated server.",
    inputSchema: { ...playerRef, reason: z.string().optional() },
    annotations: { ...OVERWRITE, openWorldHint: true },
  },

  // ===== structured administration ===========================================================
  {
    name: "list_scoreboards",
    method: "admin.listScoreboards",
    title: "List objectives",
    description: "List scoreboard objective IDs, dummy and read-only flags. Omits player entries and display text. Requires enableVision.",
    inputSchema: adminPage,
    annotations: READ,
  },
  {
    name: "get_score",
    method: "admin.getScore",
    title: "Read a synthetic score",
    description: "Read one explicitly named #holder in a scoreboard objective. Returns present=false for an unset score. Requires enableVision.",
    inputSchema: { objective, holder: scoreHolder },
    annotations: READ,
  },
  {
    name: "edit_scoreboard",
    method: "admin.editScoreboard",
    title: "Edit a dummy objective",
    description: "Create or remove a dummy scoreboard objective, or set, add to or reset a #holder score. Remove deletes the whole objective. Set and add need a signed integer value. Requires admin_write.",
    inputSchema: {
      objective,
      action: z.enum(["create", "remove", "set", "add", "reset"]),
      holder: scoreHolder.optional(),
      value: z.int32().optional(),
    },
    annotations: WRITE,
  },
  {
    name: "list_bossbars",
    method: "admin.listBossbars",
    title: "List custom boss bars",
    description: "List custom boss bar IDs, progress, color, style, visibility and online viewer counts. Requires enableVision.",
    inputSchema: adminPage,
    annotations: READ,
  },
  {
    name: "edit_bossbar",
    method: "admin.editBossbar",
    title: "Edit a custom boss bar",
    description: "Create a boss bar titled with its ID, remove it or set its appearance and progress. Show or hide adds or removes one online player by UUID. Requires admin_write.",
    inputSchema: {
      id: resourceId,
      action: z.enum(["create", "remove", "set", "show", "hide"]),
      uuid: z.uuid().optional(),
      value: z.int32().nonnegative().optional(),
      max: z.int32().positive().optional(),
      visible: z.boolean().optional(),
      color: z.enum(["pink", "blue", "red", "green", "yellow", "purple", "white"]).optional(),
      style: z.enum(["progress", "notched_6", "notched_10", "notched_12", "notched_20"]).optional(),
    },
    annotations: { ...WRITE, openWorldHint: true },
  },
  {
    name: "list_datapacks",
    method: "admin.listDatapacks",
    title: "List installed data packs",
    description: "List opaque pack IDs, enabled, required, compatible and editable flags. Optionally match an exact known world pack file name. Requires enableVision.",
    inputSchema: { ...adminPage, fileName: z.string().regex(/^[a-zA-Z0-9_. -]{1,96}$/).optional() },
    annotations: READ,
  },
  {
    name: "set_datapack",
    method: "admin.setDatapack",
    title: "Enable or disable an installed data pack",
    description: "Change one compatible, optional world file pack by opaque ID. A reload may run pack functions and affect all players. Confirm the result with list_datapacks. Requires admin_write.",
    inputSchema: { id: z.string().regex(/^[a-f0-9]{16}$/), enabled: z.boolean() },
    annotations: { ...WRITE, openWorldHint: true },
  },
  {
    name: "list_loot_tables",
    method: "admin.listLootTables",
    title: "List loot tables",
    description: "List registered loot table IDs. Use a prefix such as minecraft:chests/ to filter. Requires enableVision.",
    inputSchema: adminPage,
    annotations: READ,
  },
  {
    name: "grant_loot",
    method: "admin.grantLoot",
    title: "Grant loot to one player",
    description: "Roll a registered table once and give its drops to the online player with this UUID. Repeating rolls again. Requires admin_world.",
    inputSchema: { uuid: z.uuid(), table: resourceId },
    annotations: { ...WRITE, openWorldHint: true },
  },
  {
    name: "list_biomes",
    method: "admin.listBiomes",
    title: "List registered biomes",
    description: "List biome IDs in this server's registry. Requires enableVision.",
    inputSchema: adminPage,
    annotations: READ,
  },
  {
    name: "get_biome",
    method: "admin.getBiome",
    title: "Read a stored biome cell",
    description: "Read the stored biome and cell bounds in a loaded chunk. Cells are 4x4x4 before 26.4, one block from 26.4. Requires enableVision.",
    inputSchema: { pos: regionCorner, ...dimensionOpt },
    annotations: READ,
  },
  {
    name: "fill_biome",
    method: "admin.fillBiome",
    title: "Change stored biomes",
    description: "Change stored biomes immediately. Before 26.4 use whole 4x4x4 cells with minimum coordinates divisible by four. From 26.4 use any inclusive box. Loaded chunks, at most 32768 blocks. No undo. Requires admin_world.",
    inputSchema: { ...region, biome: resourceId },
    annotations: OVERWRITE,
  },
  {
    name: "get_mob_nbt",
    method: "admin.getMobNbt",
    title: "Read selected mob flags",
    description: "Read only the NoAI, Silent, Glowing and NoGravity booleans of a living mob. Excludes players and raw NBT. Requires enableVision.",
    inputSchema: { uuid: mobId },
    annotations: READ,
  },
  {
    name: "set_mob_nbt",
    method: "admin.setMobNbt",
    title: "Set one mob flag",
    description: "Set one approved boolean on a loaded living mob by UUID. Returns all four supported flags. Requires admin_world.",
    inputSchema: { uuid: mobId, field: z.enum(["NoAI", "Silent", "Glowing", "NoGravity"]), value: z.boolean() },
    annotations: OVERWRITE,
  },

  // ===== command =============================================================================
  {
    name: "run_command",
    method: "command.run",
    title: "Run a server command",
    description:
      "Execute an arbitrary Minecraft command at operator permission level 4 (do NOT include the leading slash) and capture its feedback output. This is extremely powerful (/setblock, /summon, /give, /tp, /gamerule, /execute, datapacks, ...). Requires a server.",
    inputSchema: { command: z.string().describe('Command without the leading slash, e.g. "time set day".') },
    annotations: { ...WRITE, openWorldHint: true },
    untrusted: true,
  },

  // ===== chat ================================================================================
  {
    name: "send_chat",
    method: "chat.send",
    title: "Send chat message",
    description:
      "Send a chat message. On a client this is sent as the local player (a leading '/' runs a command as that player, and needs enableCommands); on a dedicated server it is broadcast.",
    inputSchema: { message: z.string() },
    annotations: { ...WRITE, openWorldHint: true },
  },
  {
    name: "show_message",
    method: "chat.showLocal",
    title: "Show a message to the player",
    description:
      "Client only. Show the local player a message from you, prefixed [AI], in their chat or on the action bar. Nothing is sent to the server or other players, so use it rather than send_chat to talk to the player. It works while the player has paused you (get_status reports aiPaused); formatting codes are removed and text is cut at 512 characters.",
    inputSchema: {
      text: z.string().min(1).max(2000).describe("The message."),
      actionBar: z.boolean().optional().describe("Show it briefly above the hotbar instead of in chat."),
    },
    annotations: ACT,
  },
  {
    name: "get_recent_chat",
    method: "chat.getRecent",
    title: "Get recent chat",
    description: "Return recently observed chat & system messages (most recent last).",
    inputSchema: { limit: z.number().int().min(1).max(500).optional().default(50) },
    annotations: READ,
    untrusted: true,
  },

  // ===== player (client local player) ========================================================
  {
    name: "get_self",
    method: "player.getState",
    title: "Get local player state",
    description:
      "Client-only. Full state of YOUR player: position, yaw/pitch, motion, health, food, saturation, air, XP, game mode, on-ground, in-fluid, selected hotbar slot, dimension. Also reports `tick` (the client tick count, for correlating a state change with the call that caused it), `botTick` (the bot controller's own tick count — the clock sequence receipts are stamped with, monotonic across respawns and dimension changes) and `windowFocused` — check `windowFocused` before relying on a held use (start_using_item): a held use behaves differently when the window is not focused.",
    inputSchema: {},
    annotations: READ,
  },
  {
    name: "get_inventory",
    method: "player.getInventory",
    title: "Get inventory",
    description: "Client-only. Full inventory: main slots, hotbar, armor, offhand, and the selected slot. Each item reports id, count and durability.",
    inputSchema: {},
    annotations: READ,
    untrusted: true,
  },
  {
    name: "get_equipment",
    method: "player.getEquipment",
    title: "Get equipment",
    description: "Client-only. Currently equipped items: main hand, off hand, helmet, chestplate, leggings, boots.",
    inputSchema: {},
    annotations: READ,
    untrusted: true,
  },
  {
    name: "get_status_effects",
    method: "player.getStatusEffects",
    title: "Get active effects",
    description: "Client-only. Active status effects on your player with amplifier and remaining duration.",
    inputSchema: {},
    annotations: READ,
  },

  // ===== control (client) ====================================================================
  {
    name: "set_movement",
    method: "control.setInput",
    title: "Set movement input",
    description:
      "Client-only. Set held movement inputs as booleans; they persist until changed (like holding keys). Any omitted field is left unchanged. Combine with look/look_at to walk somewhere. Use stop_movement to release everything.",
    inputSchema: {
      forward: z.boolean().optional(),
      back: z.boolean().optional(),
      left: z.boolean().optional(),
      right: z.boolean().optional(),
      jump: z.boolean().optional(),
      sneak: z.boolean().optional(),
      sprint: z.boolean().optional(),
    },
    annotations: STEER,
  },
  {
    name: "stop_movement",
    method: "control.stop",
    title: "Release all movement",
    description: "Client-only. Release all movement inputs (stop walking/jumping/sneaking/sprinting).",
    inputSchema: {},
    annotations: STEER,
  },
  {
    name: "look",
    method: "control.look",
    title: "Set/adjust look angles",
    description:
      "Client-only. Set absolute yaw/pitch, or apply relative deltas. Yaw: 0=south,-90=east,90=west,180=north. Pitch: -90=up, 90=down.",
    inputSchema: {
      yaw: z.number().optional().describe("Absolute yaw in degrees."),
      pitch: z.number().optional().describe("Absolute pitch in degrees (-90..90)."),
      deltaYaw: z.number().optional().describe("Relative yaw change in degrees."),
      deltaPitch: z.number().optional().describe("Relative pitch change in degrees."),
    },
    annotations: ACT,
  },
  {
    name: "look_at",
    method: "control.lookAt",
    title: "Look at a point",
    description: "Client-only. Rotate the player to face a world coordinate.",
    inputSchema: { ...vec3() },
    annotations: STEER,
  },
  {
    name: "run_sequence",
    method: "control.sequence",
    title: "Run a timed input sequence",
    description:
      "Client-only. Run a short timed sequence of input steps in the client tick loop, so each press lasts an exact number of ticks and bridge latency stays out of the timing. Each step is either {input, down} (set one of forward/back/left/right/jump/sneak/sprint/use/attack down or up), {input, tap: true} (down for two ticks, then up), or {waitTicks} (1-1200). At most 64 steps after tap expansion; timeoutTicks (default 200, max 2400) bounds the whole sequence, and anything held is released when it ends, times out, is stopped, or the game pauses. Answers with the sequence receipt; poll sequence_status for the actual key transitions with tick stamps.",
    inputSchema: {
      steps: z
        .array(
          z.object({
            input: z.enum(["forward", "back", "left", "right", "jump", "sneak", "sprint", "use", "attack"]).optional().describe("Input to set; omit for a wait step."),
            down: z.boolean().optional().describe("Set the input down (true) or up (false). Exactly one of down/tap per input step."),
            tap: z.boolean().optional().describe("Tap the input: down for two ticks, then up. Exactly one of down/tap per input step."),
            waitTicks: z.number().int().min(1).max(1200).optional().describe("Wait this many ticks (a wait step has no input)."),
          }),
        )
        .min(1)
        .describe("The steps, in order."),
      timeoutTicks: z.number().int().min(1).max(2400).optional().default(200).describe("Overall bound for the sequence, in ticks."),
    },
    annotations: ACT,
  },
  {
    name: "sequence_status",
    method: "control.sequenceStatus",
    title: "Timed sequence status",
    description:
      "Client-only. The receipt of the current or last timed input sequence (run_sequence): whether it is active, its id, start/end ticks, whether it timed out, and the actual key transitions with tick stamps.",
    inputSchema: {},
    annotations: READ,
  },
  {
    name: "jump",
    method: "control.jumpOnce",
    title: "Jump once",
    description: "Client-only. Perform a single jump.",
    inputSchema: {},
    annotations: ACT,
  },
  {
    name: "start_using_item",
    method: "control.startUsing",
    title: "Start using held item",
    description: "Client-only. Begin using/holding the right-click action of the held item (eat, draw bow, block with shield, etc.). Waits up to a second for the use to start: answers 'using' once it holds, or ok:false with result NOT_STARTED when the item has no hold action or the server cancelled the use (the use key is then released). Food and potions keep being consumed until stop_using_item is called.",
    inputSchema: {},
    annotations: WRITE,
  },
  {
    name: "stop_using_item",
    method: "control.stopUsing",
    title: "Stop using held item",
    description: "Client-only. Let go of the right-click use action like releasing the use key: a drawn bow looses its arrow, a fully charged crossbow is loaded, eating stops. Answers 'not using an item' when nothing was in use.",
    inputSchema: {},
    annotations: STEER,
  },

  // ===== interact (client) ===================================================================
  {
    name: "break_block",
    method: "interact.breakBlock",
    title: "Break a block",
    description:
      "Client-only. Break the block at a position. mode 'instant' breaks it at once: in creative through the normal break packet; in survival only on an integrated server with world writes enabled (the server breaks it). 'broke' is what the integrated server reports (null on a remote server). 'survival' performs realistic timed mining (must be reachable, ~within 5 blocks); it stops by itself when the block cannot break and reports a mining_finished event (see poll_events).",
    inputSchema: { ...vec3(), mode: z.enum(["instant", "survival"]).optional().default("survival") },
    annotations: WRITE,
  },
  {
    name: "place_block",
    method: "interact.placeBlock",
    title: "Place held block",
    description:
      "Client-only. Place the currently held block against the given position/face. Out of reach, nothing is sent (result OUT_OF_REACH). 'result' is the client's prediction; 'placed' is what the integrated server did (null on a remote server); target.serverState is the placed block with its properties (facing, half, ...), which follow the player's look direction and the clicked spot, so check them. Equip the desired block first with select_hotbar_slot.",
    inputSchema: { ...vec3(), face: z.enum(["up", "down", "north", "south", "east", "west"]).optional().default("up") },
    annotations: WRITE,
  },
  {
    name: "place_block_at",
    method: "interact.placeAt",
    title: "Place held block with a given state",
    description:
      "Client-only. Place the held block INTO the given cell so that it gets the properties you ask for (facing, half, axis, hinge, type...): the bridge tries every click within reach (which neighbour and face, which spot on it, which way to turn) against the block's own placement rules and uses one that gives that state, turning the player first. Properties left out are free. Answers with NO_SUPPORT (nothing next to the cell to place against), OUT_OF_REACH, OCCUPIED, CANNOT_PLACE, or NO_CLICK_GIVES_THAT_STATE with 'reachable' (the states possible from here: walk around or add a support block); on an integrated server 'matches' says whether the placed block has the wanted properties. Hold the item first (select_hotbar_slot); a torch item places wall_torch on walls. A stair climbs toward its facing (a roof's stairs face the ridge).",
    inputSchema: {
      ...vec3(),
      state: z.string().max(256).describe('Wanted block with the properties that matter, e.g. "oak_stairs[facing=north,half=top]" or "wall_torch[facing=east]".'),
    },
    annotations: WRITE,
  },
  {
    name: "use_item",
    method: "interact.useItem",
    title: "Use item / right-click",
    description: "Client-only. Perform a right-click with the held item like the use key does: on the entity or block under the crosshair first, then the item on its own (e.g. eat, throw). 'target' says which one acted (entity, block or air).",
    inputSchema: {},
    annotations: WRITE,
  },
  {
    name: "attack_entity",
    method: "interact.attackEntity",
    title: "Attack entity",
    description: "Client-only. Attack (left-click) an entity by UUID. Out of reach, nothing is sent (result OUT_OF_REACH). With an integrated server, the answer reports what the server did: removed, and for living targets damaged and serverHealth.",
    inputSchema: { uuid: z.string() },
    annotations: WRITE,
    untrusted: true,
  },
  {
    name: "use_entity",
    method: "interact.useEntity",
    title: "Interact with entity",
    description: "Client-only. Right-click/interact with an entity by UUID (e.g. trade with a villager, mount a horse, open a plugin NPC's menu). Like a player, it turns to look at the middle of the entity and clicks the spot it looks at. Out of reach, nothing is sent (result OUT_OF_REACH); otherwise 'result' is the client's prediction. Plugin NPCs often have a separate name-tag armor stand or text display above them: use the UUID of the NPC itself.",
    inputSchema: { uuid: z.string() },
    annotations: WRITE,
    untrusted: true,
  },
  {
    name: "drop_held_item",
    method: "interact.dropItem",
    title: "Drop held item",
    description: "Client-only. Drop the held item (one, or the whole stack).",
    inputSchema: { wholeStack: z.boolean().optional().default(false) },
    annotations: ACT,
  },

  // ===== inventory (client) ==================================================================
  {
    name: "select_hotbar_slot",
    method: "inventory.selectHotbar",
    title: "Select hotbar slot",
    description: "Client-only. Select a hotbar slot (0-8) as the held item. Returns the resulting selected slot ({selectedSlot}), read back after the change.",
    inputSchema: { slot: z.number().int().min(0).max(8) },
    annotations: STEER,
  },
  {
    name: "drop_slot",
    method: "inventory.dropSlot",
    title: "Drop a specific slot",
    description: "Client-only. Drop the contents of a specific inventory slot.",
    inputSchema: { slot: z.number().int().min(0).max(40).describe("Inventory slot index (0-8 hotbar, 9-35 main, 36-39 armor, 40 offhand)."), wholeStack: z.boolean().optional().default(true) },
    annotations: ACT,
  },
  {
    name: "swap_slots",
    method: "inventory.swapSlots",
    title: "Swap two inventory slots",
    description: "Client-only. Swap the items in two inventory slots via container clicks (player inventory must be the active screen-less context).",
    inputSchema: { slotA: z.number().int().min(0).max(45), slotB: z.number().int().min(0).max(45) },
    annotations: ACT,
  },

  // ===== vision (client) =====================================================================
  {
    name: "screenshot",
    method: "vision.screenshot",
    title: "Capture screenshot",
    description:
      "Client-only. Capture the current game framebuffer as a PNG image (at the game's current resolution) so a vision-capable model can literally see what the player sees. With marks: true, mobs and players in view get numbered labels (#1, #2, ...) on the image and a legend maps each number to its entity uuid, type and distance, so you can act on \"#2\" with attack_entity or use_entity.",
    inputSchema: {
      marks: z.boolean().optional().describe("Label the mobs and players in view with numbers and list them."),
    },
    annotations: READ,
    kind: "image",
  },
  {
    name: "describe_scene",
    method: "vision.describeScene",
    title: "Describe visible scene",
    description:
      "Client-only. Produce a structured, text description of what is visible: the block/entity directly under the crosshair, a grid of raycasts across the field of view, and nearby visible entities. A cheap alternative to a screenshot for non-vision models.",
    inputSchema: {
      maxDistance: z.number().min(1).max(128).optional().default(48),
      rayColumns: z.number().int().min(1).max(33).optional().default(9),
      rayRows: z.number().int().min(1).max(33).optional().default(5),
    },
    annotations: READ,
    untrusted: true,
  },

  // ===== navigation (client, A*) =============================================================
  {
    name: "navigate_to",
    method: "nav.pathTo",
    title: "Navigate to a position",
    description:
      "Client-only. Asynchronously move the player to a target position using A* pathfinding: walks, jumps up 1 block, drops down (at most 3 blocks unless into water), swims at the surface, climbs ladders and vines, and opens wooden doors and fence gates. Unless turned off it also digs through blocks with the best hotbar tool when going around is longer (never next to water or lava, never under its own feet, never bedrock or containers), and pillars up by jumping and placing cobblestone, dirt or similar from the hotbar. Returns immediately with the path's move counts; poll navigation_status (it reports the current move) and stop_navigation to cancel.",
    inputSchema: {
      ...vec3(),
      reachRadius: z.number().min(0).max(16).optional().default(1).describe("Stop when within this many blocks of the target."),
      sprint: z.boolean().optional().default(false),
      timeoutSeconds: z.number().int().min(1).max(600).optional().default(60),
      allowDig: z.boolean().optional().default(true).describe("Break blocks in the way when that is shorter than going around."),
      allowPillar: z.boolean().optional().default(true).describe("Pillar up on throwaway blocks (cobblestone, dirt, netherrack...) from the hotbar."),
      allowSwim: z.boolean().optional().default(true).describe("Swim across deep water."),
    },
    annotations: WRITE,
  },
  {
    name: "navigation_status",
    method: "nav.status",
    title: "Navigation status",
    description:
      "Client-only. Report whether navigation is active, the target, remaining distance/steps, the current move (walk, jump, fall, swim, climb, door, dig, pillar), and whether the bot appears stuck. When it ended, `state` says why (reached, timeout, dig_failed, unsafe_dig, no_blocks, pillar_failed, step_timeout, stopped).",
    inputSchema: {},
    annotations: READ,
  },
  {
    name: "start_recording",
    method: "recorder.start",
    title: "Record the player",
    description:
      "Client-only; needs enablePlayerControl. Start recording what the player does by hand: where they walk, hotbar choices, blocks broken and placed, blocks, items and entities used, containers opened (and what the inventory gained or lost) and their own chat. The player is told in chat. Ask the player to show you a task, then call stop_recording to get the steps (learn by demonstration) and a draft test. Stops by itself after 500 steps, 30 minutes or on leaving the world.",
    inputSchema: {},
    annotations: ACT,
  },
  {
    name: "stop_recording",
    method: "recorder.stop",
    title: "Stop recording",
    description:
      "Client-only. Stop the recording and return its steps (kind: start, move, select, break, place, use_block, use_item, use_entity, attack, open_container, close_container, chat, end; with positions, block states, items and t in ms) and `draft`, a mcpfabric-test file that replays them. Commands the player typed and clicks inside menus are not recorded.",
    inputSchema: {
      name: z.string().max(200).optional().describe("Name of the test in the draft."),
    },
    annotations: ACT,
    untrusted: true,
    post: (result, args) => withDraft(result, typeof args.name === "string" ? args.name : undefined),
  },
  {
    name: "recording_status",
    method: "recorder.status",
    title: "Recording status",
    description: "Client-only. Whether a recording runs, how many steps it has, for how long, and why it stopped.",
    inputSchema: {},
    annotations: READ,
  },
  {
    name: "stop_navigation",
    method: "nav.stop",
    title: "Stop navigation",
    description: "Client-only. Cancel any active navigation and release movement.",
    inputSchema: {},
    annotations: STEER,
  },

  // ===== session / menus (client) ============================================================
  {
    name: "get_screen",
    method: "screen.get",
    title: "Current screen",
    description:
      "Client-only. Report where the client is: inWorld, the open screen as a coarse kind (none, pause, chat, container, death, title, multiplayer, singleplayer, disconnected, connecting, loading, other), whether the game is paused, whether join_world can run now (canJoin), and the id of the world joined last in this game run. Call it when client tools fail with no_client_player or the player stops reacting.",
    inputSchema: {},
    annotations: READ,
    untrusted: true,
  },
  {
    name: "close_screen",
    method: "screen.close",
    title: "Close the open screen",
    description:
      "Client-only, in a world. Close the open screen: leaves the pause menu, chat or a container, and respawns the player on the death screen. Fails while a world is loading and outside a world (use join_world there).",
    inputSchema: {},
    annotations: ACT,
  },
  {
    name: "list_worlds",
    method: "session.worlds",
    title: "List worlds and servers",
    description:
      "Client-only. List what join_world can join: saved singleplayer worlds (worldId sp:<folder>, name, lastPlayed in ms, joinable), newest first, and the server list entries as opaque mp: ids (the same ids session/agent memory uses; addresses and entry names are never returned). Also returns lastWorldId, the world joined last in this game run.",
    inputSchema: {},
    annotations: READ,
  },
  {
    name: "join_world",
    method: "session.join",
    title: "Join a world or server",
    description:
      "Client-only, from the menus (title, multiplayer, disconnected, ... screens). Open a singleplayer world or connect to a server by worldId from list_worlds; without worldId, rejoin the world played last in this game run (after a kick, a server restart or a lost connection). Only servers in the server list, or the one played last, can be joined. Returns immediately: poll get_screen until inWorld is true.",
    inputSchema: {
      worldId: z.string().optional().describe('World id from list_worlds or get_screen, e.g. "sp:New World" or "mp:3f2a...". Omit to rejoin the last world.'),
    },
    annotations: { ...ACT, openWorldHint: true },
  },

  // ===== ui (client, needs enableUiControl) ==================================================
  {
    name: "get_ui",
    method: "ui.widgets",
    title: "List the widgets of the open screen",
    description:
      "Client-only, needs enableUiControl. List the widgets of the open screen in focus order: id, type (button, checkbox, cycle, slider, text_field, text, other), text, active, checked (checkboxes), value (text fields) and position in GUI coordinates. Works on the pause, title, death, options, advancements, statistics and confirmation screens, container screens and screens added by other mods; with enableMenuUiControl also on the first-start accessibility screen, the world list and the create world screen. The server, chat, link, command block and other sensitive screens are refused (ui_refused). Custom-drawn parts such as inventory slots are not widgets: use the container tools for those.",
    inputSchema: {},
    annotations: READ,
    untrusted: true,
  },
  {
    name: "click_widget",
    method: "ui.click",
    title: "Click a widget",
    description:
      "Client-only, needs enableUiControl. Left-click a widget of the open screen, by id from get_ui or by its exact label (case-insensitive, must be unique). Returns the screen after the click. Refuses disabled widgets and the Quit Game, Realms and Reset Demo World buttons, and the world list's Delete, Edit and Re-Create. For sliders, fraction picks the position (0 = left, 1 = right).",
    inputSchema: {
      widget: z.union([z.number().int().min(0), z.string()]).describe("Widget id from get_ui, or its exact label."),
      fraction: z.number().min(0).max(1).optional().describe("Where to click across the widget, 0..1 (default 0.5); sets a slider's value."),
    },
    annotations: ACT,
    untrusted: true,
  },
  {
    name: "set_text_field",
    method: "ui.setText",
    title: "Type into a text field",
    description:
      "Client-only, needs enableUiControl. Replace the text of a text field on the open screen (by id from get_ui or by label), for example a search box or an anvil's name field. Returns the value the field accepted (fields can cut or filter text).",
    inputSchema: {
      widget: z.union([z.number().int().min(0), z.string()]).describe("Widget id from get_ui, or its exact label."),
      text: z.string().max(256),
    },
    annotations: STEER,
    untrusted: true,
  },

  // ===== supervised (needs enableSupervisedControl) ==========================================
  {
    name: "supervised_status",
    method: "supervised.status",
    title: "Supervised mode status",
    description:
      "Needs enableSupervisedControl. Report the supervised mode: which operations can run on this side right now (with the reason when one cannot), open actions that must be reconciled before anything else, the latest actions and their outcomes, the approved saves, the allowed command roots, the keys supervised input holds, and the limits (grant lifetime, longest input sample).",
    inputSchema: {},
    annotations: READ,
  },
  {
    name: "supervised_stop",
    method: "supervised.stop",
    title: "Stop supervised actions",
    description:
      "STOP for the supervised mode; always available. No grant issued before this call admits anything any more, and any supervised input is released. It does not roll back effects that were already admitted.",
    inputSchema: {},
    annotations: STEER,
  },
  {
    name: "supervised_input",
    method: "supervised.input",
    title: "One supervised input sample",
    description:
      "Client-only, needs enableSupervisedControl. Hold one movement key (forward, back, left or right) for a few ticks (1-10, 20 ticks = 1 s), then release it. One call is one approved action: a new move needs a new call. Refused while the player holds that key, a screen is open, or movement/navigation runs. Answers with outcome applied, not_applied, interrupted (STOP, the key was released, the world or dimension changed) or uncertain, plus the position before and after.",
    inputSchema: {
      direction: z.enum(["forward", "back", "left", "right"]),
      ticks: z.number().int().min(1).max(10).optional().default(4).describe("How long to hold the key, in client ticks."),
    },
    annotations: ACT,
    supervised: true,
  },
  {
    name: "supervised_read_block",
    method: "supervised.readBlock",
    title: "Supervised block readback",
    description:
      "Needs enableSupervisedControl and an integrated or dedicated server. Read one block at an exact position as one supervised action. Answers with outcome applied and the block, or not_applied with the reason (for example an unloaded chunk).",
    inputSchema: {
      x: z.number().int(),
      y: z.number().int(),
      z: z.number().int(),
      ...dimensionOpt,
    },
    annotations: READ,
    supervised: true,
  },
  {
    name: "supervised_set_block",
    method: "supervised.setBlock",
    title: "Supervised block change",
    description:
      "Needs enableSupervisedControl and an integrated or dedicated server. Replace one block at an exact position, only if the block there is `expect` right now. Block state is allowed (oak_stairs[facing=north]), block data ({...}) is not. Answers with outcome applied (read back), not_applied (precondition failed, nothing changed) or uncertain (call supervised_reconcile, which reads the block again; the change is never retried automatically).",
    inputSchema: {
      x: z.number().int(),
      y: z.number().int(),
      z: z.number().int(),
      ...dimensionOpt,
      block: z.string().max(256).describe('The new block, e.g. "minecraft:stone" or "oak_stairs[facing=north]".'),
      expect: z.string().max(128).describe('The block id that must be there now, e.g. "minecraft:air".'),
    },
    annotations: WRITE,
    supervised: true,
  },
  {
    name: "supervised_command",
    method: "supervised.command",
    title: "Supervised command",
    description:
      "Needs enableSupervisedControl and an integrated or dedicated server. Run one server command whose first word is in supervisedCommands in mcpfabric.config.json (time and weather by default); see supervised_status for the list. Command data ({...}) is refused. Answers with outcome applied or not_applied and the command output; uncertain if the server did not answer in time.",
    inputSchema: {
      command: z.string().max(256).describe('The command without or with a leading slash, e.g. "time set day".'),
    },
    annotations: { ...WRITE, openWorldHint: true },
    supervised: true,
    untrusted: true,
  },
  {
    name: "supervised_enter_world",
    method: "supervised.enterWorld",
    title: "Enter an approved save",
    description:
      "Client-only, from the menus, needs enableSupervisedControl. Open a singleplayer save listed in supervisedWorlds in mcpfabric.config.json (worldId sp:<folder>, see supervised_status). Joining runs in the background: the outcome is pending, so call supervised_reconcile once get_screen shows inWorld (or after a few seconds) before doing anything else.",
    inputSchema: {
      worldId: z.string().describe('An approved save, e.g. "sp:Test World".'),
    },
    annotations: ACT,
    supervised: true,
  },
  {
    name: "supervised_leave_world",
    method: "supervised.leaveWorld",
    title: "Save and leave the world",
    description:
      "Client-only, needs enableSupervisedControl. Save and quit the singleplayer world the player is in, like the pause menu's Save and Quit; worldId must name that world. The outcome is pending until supervised_reconcile sees the title screen; that the save reached the disk is not verified.",
    inputSchema: {
      worldId: z.string().describe("The world the player is in, as get_screen reports it (lastWorldId)."),
    },
    annotations: ACT,
    supervised: true,
  },
  {
    name: "supervised_reconcile",
    method: "supervised.reconcile",
    title: "Reconcile a supervised action",
    description:
      "Needs enableSupervisedControl. Settle a supervised action whose outcome is pending or uncertain: reads the game again (the block, the world joined or left, the finished input sample) and reports the outcome. While any action is open, no other supervised action runs. If the outcome cannot be read back (a command), pass acknowledge: true to accept that it is unknown.",
    inputSchema: {
      actionId: z.string().describe('The actionId of the open action, e.g. "a3".'),
      acknowledge: z.boolean().optional().default(false).describe("Close the action as acknowledged when the readback cannot settle it."),
    },
    annotations: STEER,
    supervised: true,
  },
  // ===== events ==============================================================================
  {
    name: "poll_events",
    method: "events.getRecent",
    title: "Poll recent game events",
    description:
      "Return recently observed game events from the in-mod ring buffer (damage taken, entity spawn/death, block break/place, chat, dimension change, etc.). Filter by type and/or pass sinceId to get only events newer than one you've already seen.",
    inputSchema: {
      limit: z.number().int().min(1).max(500).optional().default(50),
      types: z.array(z.string()).optional().describe('Event type filter, e.g. ["chat","player_damage","entity_death"].'),
      sinceId: z.number().int().min(0).optional().describe("Only return events with id greater than this."),
    },
    annotations: READ,
    untrusted: true,
  },

  // ===== devtools (off by default: enableDevTools) ============================================
  {
    name: "list_mods",
    method: "dev.mods",
    title: "List loaded mods",
    description: "Needs enableDevTools. The mods the loader has loaded (the game and the loader included): id, name and version, sorted by id.",
    inputSchema: {},
    annotations: READ,
    untrusted: true,
  },
  {
    name: "list_registry",
    method: "dev.registry",
    title: "List registry ids",
    description:
      "Needs enableDevTools. Without a registry: every built-in registry with its size. With one (item, block, entity_type, mymod:machine...): its ids, sorted, filtered by namespace (a mod id) and/or a substring. Data-driven registries (biomes, enchantments) are not included.",
    inputSchema: {
      registry: z.string().max(128).optional().describe('Registry id, e.g. "item" or "minecraft:block". Leave out to list the registries.'),
      namespace: z.string().max(64).optional().describe('Only ids of this namespace, e.g. a mod id ("create").'),
      contains: z.string().max(128).optional().describe("Only ids containing this text."),
      limit: z.number().int().min(1).max(5000).optional().default(500),
    },
    annotations: READ,
  },
  {
    name: "read_log",
    method: "dev.log",
    title: "Read the game log",
    description:
      "Needs enableDevTools. The newest entries of logs/latest.log (or debug.log) of this game: an entry is a log line with its stack trace. Filter by minimum level (WARN keeps WARN, ERROR and FATAL) and/or a substring. IP addresses, server addresses and the home folder are replaced; the log can still hold chat and player names.",
    inputSchema: {
      file: z.enum(["latest", "debug"]).optional().default("latest"),
      level: z.enum(["TRACE", "DEBUG", "INFO", "WARN", "ERROR", "FATAL"]).optional(),
      contains: z.string().max(256).optional().describe('Only entries containing this text, e.g. a mod id or "Exception".'),
      lines: z.number().int().min(1).max(1000).optional().default(100).describe("How many of the newest matching entries."),
    },
    annotations: READ,
    untrusted: true,
    fullToken: true,
  },
  {
    name: "read_crash_report",
    method: "dev.crash",
    title: "Read a crash report",
    description:
      "Needs enableDevTools. The newest crash report of this game folder (index 0; 1 is the one before), with the list of the ten newest. Addresses and the home folder are replaced.",
    inputSchema: {
      index: z.number().int().min(0).optional().default(0),
      maxChars: z.number().int().min(1000).max(200000).optional().default(20000),
    },
    annotations: READ,
    untrusted: true,
    fullToken: true,
  },
  {
    name: "tick_control",
    method: "dev.tick",
    title: "Freeze, step or speed up the game",
    description:
      "Needs enableDevTools; changing it also needs enableCommands (it is what /tick does), and an integrated or dedicated server. query: rate, frozen, sprinting. freeze / unfreeze the world; step N ticks while frozen; sprint N ticks as fast as possible (crops grow, furnaces finish), stop_sprint; rate sets ticks per second (20 is normal). Affects every player on the server.",
    inputSchema: {
      action: z.enum(["query", "freeze", "unfreeze", "step", "sprint", "stop_sprint", "rate"]).optional().default("query"),
      ticks: z.number().int().min(1).max(72000).optional().describe("For step and sprint."),
      rate: z.number().min(1).max(10000).optional().describe("For rate: ticks per second."),
    },
    annotations: { ...WRITE, idempotentHint: true },
  },
  {
    name: "watch_blocks",
    method: "dev.watch",
    title: "Watch blocks change",
    description:
      "Needs enableDevTools and an integrated or dedicated server. Samples a region (up to 32x32x32) once per tick for the given number of ticks (at most 10 seconds of real time) and lists every block that changed: position, state before and after, and the tick it was seen. Use it to see what a redstone circuit, a farm or a machine from a mod actually does. A change undone within the same tick is not seen.",
    inputSchema: {
      from: z.object(vec3()).describe("One corner of the region."),
      to: z.object(vec3()).describe("The opposite corner."),
      ...dimensionOpt,
      ticks: z.number().int().min(1).max(200).optional().default(40),
      maxChanges: z.number().int().min(1).max(1000).optional().default(200),
    },
    annotations: READ,
  },
  {
    name: "inspect_mob_brain",
    method: "dev.brain",
    title: "Inspect a mob's AI",
    description:
      "Needs enableDevTools and an integrated or dedicated server. What a living entity is thinking: its target, where it is walking, its goals by priority (running or not) and target goals, and for brain-driven mobs (villagers, piglins, axolotls...) the active activities, running behaviors and current memories. Get the uuid from query_entities. On Fabric before Minecraft 26.1, vanilla goal names appear as obfuscated class names (class_1234).",
    inputSchema: { uuid: z.string().describe("Entity UUID.") },
    annotations: READ,
    untrusted: true,
  },
];

/** Adds the draft test to a recorder.stop answer. */
export function withDraft(result: unknown, name?: string): unknown {
  if (!result || typeof result !== "object" || !Array.isArray((result as { steps?: unknown }).steps)) return result;
  const steps = (result as { steps: RecordedStep[] }).steps;
  return { ...(result as object), draft: draftTest(steps, { name }) };
}
