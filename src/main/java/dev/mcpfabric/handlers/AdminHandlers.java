package dev.mcpfabric.handlers;

import com.google.gson.JsonObject;
import dev.mcpfabric.McpFabric;
import dev.mcpfabric.ServerHolder;
import dev.mcpfabric.bridge.MainThread;
import dev.mcpfabric.bridge.RpcContext;
import dev.mcpfabric.bridge.RpcException;
import dev.mcpfabric.bridge.RpcRouter;
import dev.mcpfabric.handlers.support.Gates;
import net.minecraft.server.MinecraftServer;

/** Server-only structured actions. Check permissions again after any wait for the game thread. */
public final class AdminHandlers {
	private AdminHandlers() {}

	private enum Access {
		READ, ADMIN, WORLD;

		void check() throws RpcException {
			Gates.vision();
			if (this != READ) {
				Gates.commands();
				if (this == WORLD) Gates.worldEdit();
				else Gates.notPaused();
			}
		}
	}

	@FunctionalInterface
	private interface Action {
		JsonObject run(MinecraftServer server, RpcContext ctx) throws RpcException;
	}

	private static JsonObject call(RpcContext ctx, Access access, Action action) throws RpcException {
		access.check();
		MinecraftServer server = ServerHolder.get();
		if (server == null) throw RpcException.noServer();
		return MainThread.call(server, McpFabric.config().callTimeoutMs, () -> {
			access.check();
			if (ServerHolder.get() != server) throw RpcException.noServer();
			try {
				return action.run(server, ctx);
			} catch (RuntimeException e) {
				// Never include pack paths, command output or entity data in bridge errors.
				throw new RpcException("internal", "The server could not complete this administrative operation.");
			}
		});
	}

	public static void register(RpcRouter router) {
		router.register("admin.listScoreboards", ctx -> call(ctx, Access.READ, AdminDisplays::objectives));
		router.register("admin.getScore", ctx -> call(ctx, Access.READ, AdminDisplays::score));
		router.register("admin.editScoreboard", ctx -> call(ctx, Access.ADMIN, AdminDisplays::editScoreboard));
		router.register("admin.listBossbars", ctx -> call(ctx, Access.READ, AdminDisplays::bars));
		router.register("admin.editBossbar", ctx -> call(ctx, Access.ADMIN, AdminDisplays::editBossbar));
		router.register("admin.listDatapacks", ctx -> call(ctx, Access.READ, AdminResources::packs));
		router.register("admin.setDatapack", ctx -> call(ctx, Access.ADMIN, AdminResources::setPack));
		router.register("admin.listLootTables", ctx -> call(ctx, Access.READ, AdminResources::loot));
		router.register("admin.grantLoot", ctx -> call(ctx, Access.WORLD, AdminResources::grant));
		router.register("admin.listBiomes", ctx -> call(ctx, Access.READ, AdminWorld::biomes));
		router.register("admin.getBiome", ctx -> call(ctx, Access.READ, AdminWorld::biome));
		router.register("admin.fillBiome", ctx -> call(ctx, Access.WORLD, AdminWorld::fillBiome));
		router.register("admin.getMobNbt", ctx -> call(ctx, Access.READ, AdminWorld::mobFields));
		router.register("admin.setMobNbt", ctx -> call(ctx, Access.WORLD, AdminWorld::setMobField));
	}
}
