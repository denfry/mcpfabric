package dev.mcpfabric.handlers;

import com.google.gson.JsonObject;
import dev.mcpfabric.McpFabric;
import dev.mcpfabric.ServerHolder;
import dev.mcpfabric.bridge.MainThread;
import dev.mcpfabric.bridge.RpcContext;
import dev.mcpfabric.bridge.RpcException;
import dev.mcpfabric.handlers.support.Gates;
import dev.mcpfabric.handlers.support.Levels;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.IdentityHashMap;
import java.util.Map;

/** Shared bounds and chunk checks for read-only region captures. */
final class RegionAccess {
	private RegionAccess() {}

	static JsonObject summary(RpcContext ctx) throws RpcException {
		Gates.vision();
		int max = ctx.optInt("maxKinds", 64);
		if (max < 1 || max > 512) throw RpcException.badRequest("maxKinds must be 1-512.");
		return survey(ctx).summary(max);
	}

	static JsonObject heightmap(RpcContext ctx) throws RpcException {
		Gates.vision();
		boolean fluids = ctx.optBool("includeFluids", true);
		return survey(ctx).heightmap(fluids);
	}

	private static RegionSurvey survey(RpcContext ctx) throws RpcException {
		MinecraftServer server = ServerHolder.get();
		if (server == null) throw RpcException.noServer();
		RegionBox box = RegionBox.read(ctx);
		String dimension = ctx.optString("dimension", null);
		String previewId = ctx.optString("previewId", null);
		return MainThread.call(server, McpFabric.config().callTimeoutMs, () -> {
			Gates.vision();
			ServerLevel level = Levels.resolve(server, dimension);
			check(level, box);
			EditJob preview = EditJobs.preview(level, previewId);
			BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
			RegionSurvey.Cell[] cells = new RegionSurvey.Cell[box.volume()];
			Map<BlockState, RegionSurvey.Cell> palette = new IdentityHashMap<>();
			for (int i = 0; i < cells.length; i++) {
				BlockState state = EditJobs.projected(level, at(pos, box, i), preview);
				cells[i] = palette.computeIfAbsent(state, s -> new RegionSurvey.Cell(Levels.blockId(s),
						s.isAir(), !s.getFluidState().isEmpty(), s.getBlock() instanceof LiquidBlock));
			}
			return new RegionSurvey(box, Levels.dimensionId(level), cells);
		});
	}

	static BlockPos.MutableBlockPos at(BlockPos.MutableBlockPos pos, RegionBox box, int index) {
		return pos.set(box.x() + index % box.width(), box.y() + index / box.area(),
				box.z() + index / box.width() % box.depth());
	}

	static void check(ServerLevel level, RegionBox b) throws RpcException {
		if (level.isOutsideBuildHeight(b.y()) || level.isOutsideBuildHeight(b.y() + b.height() - 1)) {
			throw RpcException.badRequest("Region extends outside the dimension's build height.");
		}
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int cx = b.x() >> 4; cx <= (b.x() + b.width() - 1) >> 4; cx++) {
			for (int cz = b.z() >> 4; cz <= (b.z() + b.depth() - 1) >> 4; cz++) {
				if (!level.hasChunkAt(pos.set(cx << 4, b.y(), cz << 4))) {
					throw RpcException.notFound("Region includes an unloaded chunk.");
				}
			}
		}
	}
}
