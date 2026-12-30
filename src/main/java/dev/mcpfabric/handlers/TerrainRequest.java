package dev.mcpfabric.handlers;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import dev.mcpfabric.bridge.RpcContext;
import dev.mcpfabric.bridge.RpcException;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Inputs to the terrain worker, with heights relative to the bottom of the box. */
record TerrainRequest(RegionBox box, String preset, int[] heights, int base, int amplitude, int water,
		int seed, int smooth, int thermal, int droplets, List<Layer> layers, List<RegionBox> protect,
		int apron, boolean protectStructures) {
	record Layer(String block, int thickness) {}

	static TerrainRequest parse(RpcContext ctx) throws RpcException {
		EditRequest.checkKeys(ctx, Set.of("from", "to", "dimension", "preset", "heights", "baseY", "amplitude",
				"waterLevel", "seed", "smooth", "thermal", "droplets", "layers", "protect", "apron", "protectStructures"));
		RegionBox box = RegionBox.read(ctx);
		String preset = ctx.optString("preset", ctx.has("heights") ? "heightmap" : "existing");
		if (!Set.of("existing", "heightmap", "mountain", "island", "river").contains(preset)) {
			throw RpcException.badRequest("Unknown terrain preset.");
		}
		if (ctx.has("heights") != preset.equals("heightmap")) {
			throw RpcException.badRequest("Use heights with the heightmap preset only.");
		}
		if ((preset.equals("existing") || preset.equals("heightmap")) && (ctx.has("baseY") || ctx.has("amplitude"))) {
			throw RpcException.badRequest("baseY and amplitude are for generated terrain.");
		}
		int base = relative(box, ctx.optInt("baseY", box.y() + box.height() / 2));
		int amplitude = bound(ctx, "amplitude", Math.max(1, box.height() / 3), 1, 128);
		int water = ctx.has("waterLevel") ? relative(box, ctx.getInt("waterLevel")) : -1;
		int smooth = bound(ctx, "smooth", 0, 0, 32);
		int thermal = bound(ctx, "thermal", 0, 0, 64);
		int droplets = bound(ctx, "droplets", 0, 0, 50_000);
		List<Layer> layers = new ArrayList<>();
		int thickness = 0;
		for (JsonElement e : array(ctx, "layers", 16)) {
			RpcContext layer = child(e, "layers");
			EditRequest.checkKeys(layer, Set.of("blockId", "thickness"));
			int size = bound(layer, "thickness", 1, 1, 128);
			thickness += size;
			layers.add(new Layer(EditRequest.block(layer, "blockId"), size));
		}
		if (thickness > box.height()) throw RpcException.badRequest("Layers exceed the selected height.");
		List<RegionBox> protect = new ArrayList<>();
		for (JsonElement e : array(ctx, "protect", 32)) {
			RpcContext entry = child(e, "protect");
			EditRequest.checkKeys(entry, Set.of("from", "to"));
			protect.add(RegionBox.read(entry));
		}
		if (preset.equals("existing") && layers.isEmpty() && smooth + thermal + droplets == 0 && water < 0) {
			throw RpcException.badRequest("Choose a generator, erosion, smoothing, water level or material layers.");
		}
		return new TerrainRequest(box, preset, ctx.has("heights") ? heights(ctx, box) : null,
				base, amplitude, water, ctx.optInt("seed", 0), smooth, thermal, droplets,
				List.copyOf(layers), List.copyOf(protect), bound(ctx, "apron", 0, 0, 16),
				ctx.optBool("protectStructures", true));
	}

	private static int bound(RpcContext ctx, String key, int fallback, int low, int high) throws RpcException {
		int value = ctx.optInt(key, fallback);
		if (value < low || value > high) throw RpcException.badRequest(key + " must be " + low + "-" + high + ".");
		return value;
	}

	private static int relative(RegionBox box, int y) throws RpcException {
		if (y < box.y() || y >= box.y() + box.height()) {
			throw RpcException.badRequest("Height outside the selected Y interval.");
		}
		return y - box.y();
	}

	private static JsonArray array(RpcContext ctx, String name, int limit) throws RpcException {
		if (!ctx.has(name)) return new JsonArray();
		JsonElement input = ctx.params().get(name);
		if (!input.isJsonArray() || input.getAsJsonArray().size() > limit) {
			throw RpcException.badRequest(name + " must be an array of at most " + limit + " entries.");
		}
		return input.getAsJsonArray();
	}

	private static RpcContext child(JsonElement e, String key) throws RpcException {
		if (!e.isJsonObject()) throw RpcException.badRequest("Each " + key + " entry must be an object.");
		return new RpcContext(key, e.getAsJsonObject());
	}

	private static int[] heights(RpcContext ctx, RegionBox box) throws RpcException {
		JsonArray rows = array(ctx, "heights", box.depth());
		if (rows.size() != box.depth()) throw RpcException.badRequest("Expected one height row per Z.");
		int[] result = new int[box.area()];
		int i = 0;
		for (JsonElement row : rows) {
			if (!row.isJsonArray() || row.getAsJsonArray().size() != box.width()) {
				throw RpcException.badRequest("Expected one height per X in each row.");
			}
			for (JsonElement e : row.getAsJsonArray()) {
				if (e.isJsonNull()) {
					result[i++] = -1; // Explicit holes in imported height maps are protected.
				} else {
					if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()
							|| e.getAsDouble() != e.getAsInt()) throw RpcException.badRequest("Use integer heights or null.");
					result[i++] = relative(box, e.getAsInt());
				}
			}
		}
		return result;
	}
}
