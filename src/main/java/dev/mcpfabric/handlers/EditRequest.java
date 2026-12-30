package dev.mcpfabric.handlers;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mcpfabric.bridge.RpcContext;
import dev.mcpfabric.bridge.RpcException;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Validate the whole request on the bridge thread before reserving a server job. */
record EditRequest(List<Operation> operations, int volume) {
	static final int MAX_OPERATIONS = 2048;
	static final int MAX_CELLS = 32_768;

	record Point(int x, int y, int z) {
		static Point at(RegionBox box, int index) {
			return new Point(box.x() + index % box.width(), box.y() + index / box.area(),
					box.z() + index / box.width() % box.depth());
		}

		JsonObject json() {
			JsonObject result = new JsonObject();
			result.addProperty("x", x);
			result.addProperty("y", y);
			result.addProperty("z", z);
			return result;
		}
	}

	/** A copy reads the entire source as it was at the start of this operation, even on overlap. */
	record Operation(RegionBox source, RegionBox target, String block, String filter, boolean keep, boolean masked) {}

	static EditRequest parse(RpcContext ctx) throws RpcException {
		List<Operation> ops = new ArrayList<>();
		int volume = 0;
		switch (ctx.method()) {
			case "world.replaceBlocks", "world.cloneRegion" -> {
				Operation op = parseOp(ctx, ctx.method().equals("world.cloneRegion") ? "clone" : "replace", true);
				ops.add(op);
				volume = op.target.volume();
			}
			case "world.fillBatch", "world.previewBuild" -> {
				boolean batch = ctx.method().equals("world.fillBatch");
				String key = batch ? "fills" : "operations";
				checkKeys(ctx, Set.of("dimension", key));
				JsonElement input = ctx.params().get(key);
				if (input == null || !input.isJsonArray()) throw RpcException.badRequest(key + " must be an array.");
				JsonArray array = input.getAsJsonArray();
				if (array.isEmpty() || array.size() > MAX_OPERATIONS) {
					throw RpcException.badRequest("Expected 1-" + MAX_OPERATIONS + " operations.");
				}
				for (JsonElement element : array) {
					if (!element.isJsonObject()) throw RpcException.badRequest("Each entry must be an object.");
					RpcContext entry = new RpcContext(ctx.method(), element.getAsJsonObject());
					Operation op = parseOp(entry, batch ? "fill" : entry.getString("type"), false);
					ops.add(op);
					volume += op.target.volume();
				}
			}
			default -> throw RpcException.badRequest("Unknown edit operation.");
		}
		if (volume > MAX_CELLS) throw RpcException.badRequest("Edit volume exceeds " + MAX_CELLS + " cells.");
		return new EditRequest(List.copyOf(ops), volume);
	}

	private static Operation parseOp(RpcContext ctx, String type, boolean single) throws RpcException {
		RegionBox box = RegionBox.read(ctx);
		if (!single && ctx.has("dimension")) throw RpcException.badRequest("Set dimension once for the whole edit.");
		if (!ctx.method().equals("world.previewBuild") && ctx.has("type")) {
			throw RpcException.badRequest("Only preview operations take a type.");
		}
		return switch (type) {
			case "fill" -> {
				checkKeys(ctx, Set.of("type", "from", "to", "blockId", "keep"));
				yield new Operation(null, box, block(ctx, "blockId"), null, ctx.optBool("keep", false), false);
			}
			case "replace" -> {
				checkKeys(ctx, Set.of("type", "from", "to", "blockId", "match", "dimension"));
				String filter = block(ctx, "match");
				if (filter.contains("[")) throw RpcException.badRequest("match takes a block id without properties.");
				yield new Operation(null, box, block(ctx, "blockId"), filter, false, false);
			}
			case "clone" -> {
				checkKeys(ctx, Set.of("type", "from", "to", "destination", "masked", "dimension"));
				double[] p = ctx.getVec3("destination");
				RegionBox dest = RegionBox.bounds(p, new double[]{
						p[0] + box.width() - 1, p[1] + box.height() - 1, p[2] + box.depth() - 1});
				yield new Operation(box, dest, null, null, false, ctx.optBool("masked", false));
			}
			default -> throw RpcException.badRequest("type must be fill, replace or clone.");
		};
	}

	static String block(RpcContext ctx, String key) throws RpcException {
		String text = ctx.getString(key);
		if (text.length() > 256 || !text.matches("(?:[a-z0-9_.-]+:)?[a-z0-9_./-]+(?:\\[[a-z0-9_=,.-]+\\])?")) {
			throw RpcException.badRequest("Expected a block id with optional properties and no NBT.");
		}
		return text;
	}

	static void checkKeys(RpcContext ctx, Set<String> keys) throws RpcException {
		if (!keys.containsAll(ctx.params().keySet())) throw RpcException.badRequest("Unexpected fields in " + ctx.method() + ".");
	}
}
