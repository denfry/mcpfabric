package dev.mcpfabric.handlers;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** No Minecraft objects cross the thread boundary. A palette entry may be shared by many cells. */
record RegionSurvey(RegionBox box, String dimension, Cell[] cells) {
	record Cell(String id, boolean air, boolean fluid, boolean liquidBlock) {}

	private JsonObject description() {
		JsonObject result = box.describe();
		result.addProperty("dimension", dimension);
		return result;
	}

	JsonObject summary(int maxKinds) {
		Map<String, Integer> counts = new HashMap<>();
		int air = 0, fluid = 0;
		for (Cell cell : cells) {
			counts.merge(cell.id, 1, Integer::sum);
			if (cell.air) air++;
			if (cell.fluid) fluid++;
		}
		JsonObject result = description();
		result.addProperty("air", air);
		result.addProperty("fluid", fluid);
		result.addProperty("kinds", counts.size());
		result.addProperty("truncated", counts.size() > maxKinds);
		JsonArray blocks = new JsonArray();
		counts.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()
				.thenComparing(Map.Entry.comparingByKey())).limit(maxKinds).forEach(e -> {
			JsonObject item = new JsonObject();
			item.addProperty("id", e.getKey());
			item.addProperty("count", e.getValue());
			blocks.add(item);
		});
		result.add("blocks", blocks);
		return result;
	}

	/** -1 means no surface within the box. All other values are relative to its minimum Y. */
	int[] surface(boolean includeFluids) {
		int[] heights = new int[box.area()];
		Arrays.fill(heights, -1);
		for (int i = 0; i < cells.length; i++) {
			Cell c = cells[i];
			if (!c.air && (includeFluids || !c.liquidBlock)) heights[i % box.area()] = i / box.area();
		}
		return heights;
	}

	JsonObject heightmap(boolean includeFluids) {
		JsonObject result = description();
		result.addProperty("includeFluids", includeFluids);
		result.add("heights", rows(box, surface(includeFluids)));
		return result;
	}

	static JsonArray rows(RegionBox box, int[] heights) {
		JsonArray rows = new JsonArray();
		for (int z = 0; z < box.depth(); z++) {
			JsonArray row = new JsonArray();
			for (int x = 0; x < box.width(); x++) {
				int y = heights[z * box.width() + x];
				if (y < 0) row.add(JsonNull.INSTANCE);
				else row.add(y + box.y());
			}
			rows.add(row);
		}
		return rows;
	}
}
