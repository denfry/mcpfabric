package dev.mcpfabric.handlers;

import com.google.gson.JsonObject;
import dev.mcpfabric.McpFabric;
import dev.mcpfabric.ServerHolder;
import dev.mcpfabric.bridge.MainThread;
import dev.mcpfabric.bridge.RpcContext;
import dev.mcpfabric.bridge.RpcException;
import dev.mcpfabric.bridge.RpcRouter;
import dev.mcpfabric.handlers.EditRequest.Point;
import dev.mcpfabric.handlers.support.Gates;
import dev.mcpfabric.handlers.support.Levels;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** One active job per server keeps the tick budget global. All mutable state belongs to its server thread. */
public final class EditJobs {
	private static final int RETAINED = 8;
	private static final long LIFETIME = TimeUnit.MINUTES.toNanos(10);
	private static final Map<String, Entry> jobs = new LinkedHashMap<>();
	private static Entry active;
	private static MinecraftServer owner;

	private record Entry(EditJob job, long started) {}

	private EditJobs() {}

	public static void register(RpcRouter router) {
		router.register("world.previewTerrain", ctx -> {
			Gates.vision();
			return start(ctx, new TerrainProgram(TerrainRequest.parse(ctx)), false);
		});
		router.register("world.previewBuild", ctx -> submit(ctx, false));
		router.register("world.fillBatch", ctx -> submit(ctx, true));
		router.register("world.replaceBlocks", ctx -> submit(ctx, true));
		router.register("world.cloneRegion", ctx -> submit(ctx, true));
		router.register("world.applyBuild", ctx -> change(ctx, false));
		router.register("world.undoBuild", ctx -> change(ctx, true));
		router.register("world.buildStatus", ctx -> {
			Gates.vision();
			return onServer(server -> lookup(ctx.getString("jobId")).status());
		});
		router.register("world.cancelBuild", ctx -> {
			// A stop never places a block. It remains usable during takeover and requires a full token.
			Gates.vision();
			return onServer(server -> {
				EditJob job = lookup(ctx.getString("jobId"));
				job.cancel("Cancelled by caller.");
				if (active != null && active.job == job) finish();
				else trim(false);
				return job.status();
			});
		});
	}

	private static JsonObject submit(RpcContext ctx, boolean commit) throws RpcException {
		if (commit) Gates.worldEdit();
		else Gates.vision();
		EditRequest request = EditRequest.parse(ctx);
		return start(ctx, new BlockProgram(request), commit);
	}

	static JsonObject start(RpcContext ctx, EditJob.Program program, boolean commit) throws RpcException {
		String dimension = ctx.optString("dimension", null);
		return onServer(server -> {
			if (commit) Gates.worldEdit();
			else Gates.vision();
			requireIdle();
			ServerLevel level = Levels.resolve(server, dimension);
			EditJob job = new EditJob(Levels.dimensionId(level), ctx.method(), new LevelEditor(level), program, commit);
			// Read-only previews cannot evict write history, or the last preview a player approved.
			if (!commit && jobs.values().stream().filter(e -> e.job.stage() == EditJob.Stage.READY).count() >= 4) {
				throw RpcException.unavailable("Four previews are pending. Cancel one or wait for expiry.");
			}
			activate(job);
			return job.status();
		});
	}

	private static JsonObject change(RpcContext ctx, boolean undo) throws RpcException {
		Gates.worldEdit();
		String id = ctx.getString("jobId");
		return onServer(server -> {
			Gates.worldEdit();
			requireIdle();
			EditJob job = lookup(id);
			if (undo) job.undo();
			else job.apply();
			activate(job);
			return job.status();
		});
	}

	private static void requireIdle() throws RpcException {
		if (active != null) throw new RpcException("busy", "Another region job is active. Wait for it to finish.");
	}

	private static void activate(EditJob job) {
		active = new Entry(job, System.nanoTime());
		jobs.put(job.id, active);
	}

	private static EditJob lookup(String id) throws RpcException {
		Entry entry = jobs.get(id);
		if (entry == null) throw RpcException.notFound("Unknown or expired region job in this world.");
		return entry.job;
	}

	/** Overlay changed cells on the requested, loaded view. No writes and no cross-dimension copies. */
	static EditJob preview(ServerLevel level, String id) throws RpcException {
		if (id == null) return null;
		EditJob job = lookup(id);
		if (job.stage() != EditJob.Stage.READY || !job.dimension.equals(Levels.dimensionId(level))) {
			throw RpcException.badRequest("Use a ready preview in the requested dimension.");
		}
		return job;
	}

	static BlockState projected(ServerLevel level, BlockPos pos, EditJob job) {
		if (job != null) {
			EditJob.Value value = job.preview(new Point(pos.getX(), pos.getY(), pos.getZ()));
			if (value != null) return ((LevelEditor) job.world).state(value);
		}
		return level.getBlockState(pos);
	}

	private interface Work {
		JsonObject run(MinecraftServer server) throws RpcException;
	}

	private static JsonObject onServer(Work work) throws RpcException {
		MinecraftServer server = ServerHolder.get();
		if (server == null) throw RpcException.noServer();
		return MainThread.call(server, McpFabric.config().callTimeoutMs, () -> {
			if (server != owner) throw RpcException.noServer();
			expire(System.nanoTime());
			return work.run(server);
		});
	}

	public static void started(MinecraftServer server) {
		owner = server;
	}

	public static void stopping(MinecraftServer server) {
		if (server != owner) return;
		if (active != null) {
			active.job.cancel("Server stopping.");
			finish();
		}
		jobs.clear();
		owner = null;
	}

	private static void expire(long now) {
		jobs.values().removeIf(e -> e != active && now - e.started >= LIFETIME);
	}

	private static void finish() {
		EditJob job = active.job;
		if (job.needsWrite()) McpFabric.auditEdit(job.status(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - active.started));
		jobs.remove(job.id);
		jobs.put(job.id, new Entry(job, System.nanoTime()));
		active = null;
		trim(true);
		trim(false);
	}

	private static void trim(boolean write) {
		var completed = jobs.values().stream().map(Entry::job)
				.filter(j -> j.needsWrite() == write && j.stage() != EditJob.Stage.READY).toList();
		for (int i = 0; i < completed.size() - RETAINED; i++) jobs.remove(completed.get(i).id);
	}

	public static void tick(MinecraftServer server) {
		if (owner != server) return;
		if (!jobs.isEmpty() && server.getTickCount() % 200 == 0) expire(System.nanoTime());
		if (active == null) return;
		EditJob job = active.job;
		try {
			if (job.needsWrite()) Gates.worldEdit();
			else Gates.vision();
			if (System.nanoTime() - active.started >= LIFETIME) job.cancel("Job time limit reached.");
			else job.tick();
		} catch (RpcException e) {
			job.cancel(e.getMessage());
		} catch (RuntimeException e) {
			job.fail("internal", "Region job stopped after a server error.");
			McpFabric.LOGGER.error("[mcpfabric] region job failed", e);
		}
		if (!job.active()) finish();
	}
}
