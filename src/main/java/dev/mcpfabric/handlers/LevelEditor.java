package dev.mcpfabric.handlers;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mcpfabric.bridge.RpcException;
import dev.mcpfabric.handlers.EditJob.Value;
import dev.mcpfabric.handlers.EditRequest.Point;
import dev.mcpfabric.handlers.support.Levels;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/** Server thread only. Workers receive plain values, never this adapter or a level. */
final class LevelEditor implements EditJob.Access {
	private final ServerLevel level;
	private final Map<BlockState, Value> palette = new IdentityHashMap<>();
	private final Map<String, BlockState> states = new HashMap<>();

	LevelEditor(ServerLevel level) {
		this.level = level;
	}

	private Value value(BlockState state) {
		return palette.computeIfAbsent(state, s -> {
			String text = Levels.blockState(s);
			states.put(text, s);
			return new Value(Levels.blockId(s), text, s.isAir(), s.hasBlockEntity(), s.getBlock() instanceof LiquidBlock);
		});
	}

	@Override
	public Value parse(String text) throws RpcException {
		BlockState state = states.get(text);
		if (state != null) return value(state);
		try {
			StringReader reader = new StringReader(text);
			state = BlockStateParser.parseForBlock(level.registryAccess().lookupOrThrow(Registries.BLOCK), reader, false).blockState();
			if (reader.canRead()) throw RpcException.badRequest("Unexpected input after block state.");
			states.put(text, state);
			return value(state);
		} catch (CommandSyntaxException e) {
			throw RpcException.badRequest("Unknown block or invalid properties: " + text);
		}
	}

	private BlockPos checked(Point p) throws RpcException {
		BlockPos pos = new BlockPos(p.x(), p.y(), p.z());
		if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos)) {
			throw RpcException.badRequest("Edit outside the world border or build height.");
		}
		if (!level.hasChunkAt(pos)) throw RpcException.notFound("Edit includes an unloaded chunk.");
		return pos;
	}

	@Override
	public Value get(Point p) throws RpcException {
		return value(level.getBlockState(checked(p)));
	}

	BlockState state(Value v) {
		return states.get(v.state());
	}

	@Override
	public void put(Point p, Value v) throws RpcException {
		BlockPos pos = checked(p);
		BlockState desired = state(v);
		if (desired == null || desired.hasBlockEntity() || level.getBlockState(pos).hasBlockEntity()) {
			throw RpcException.badRequest("Cannot change a block entity.");
		}
		// Preserve the requested states. Suppress neighbour shape changes and item drops outside the log.
		int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
		if (!level.setBlock(pos, desired, flags) || level.getBlockState(pos) != desired) {
			throw new RpcException("write_failed", "The world did not retain the requested block state.");
		}
	}
}
