package dev.mcpfabric.handlers;

import com.google.gson.JsonObject;
import dev.mcpfabric.bridge.RpcException;
import dev.mcpfabric.handlers.EditJob.Value;
import dev.mcpfabric.handlers.EditRequest.Point;

import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

/** Read and materialize one cell per step on the server thread. Only the height field leaves it. */
final class TerrainProgram implements EditJob.Program {
	private static final Set<String> NATURAL = Set.of(
			"stone", "deepslate", "andesite", "diorite", "granite", "tuff", "calcite", "dripstone_block",
			"dirt", "coarse_dirt", "rooted_dirt", "grass_block", "podzol", "mycelium", "mud", "clay",
			"gravel", "sand", "red_sand", "sandstone", "red_sandstone", "terracotta", "snow_block",
			"ice", "packed_ice", "blue_ice", "moss_block", "netherrack", "soul_sand", "soul_soil",
			"basalt", "blackstone", "end_stone", "water");

	private final TerrainRequest request;
	private final RegionBox box;
	private final int[] original;
	private final boolean[] reserved;
	private final Value[] tops;
	private final Value[] layers;
	private Value air, stone, water, bottomLayer;
	private int scanned, planned;
	private FutureTask<TerrainSimulation.Result> task;
	private TerrainSimulation.Result result;

	TerrainProgram(TerrainRequest request) {
		this.request = request;
		box = request.box();
		original = new int[box.area()];
		Arrays.fill(original, -1);
		reserved = new boolean[box.area()];
		tops = new Value[box.area()];
		layers = new Value[box.height()];
	}

	@Override
	public boolean step(EditJob job) throws RpcException {
		if (scanned == 0) prepare(job);
		if (scanned < box.volume()) {
			snapshot(job, scanned++);
			if (scanned == box.volume()) {
				var simulation = new TerrainSimulation(request, original, reserved);
				task = new FutureTask<>(simulation::run);
				Thread.ofPlatform().daemon().name("mcpfabric-terrain").start(task);
			}
			return false;
		}
		if (result == null) {
			if (waiting()) return false;
			try {
				result = task.get();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw RpcException.unavailable("Terrain calculation interrupted.");
			} catch (ExecutionException e) {
				throw new RpcException("internal", "Terrain calculation failed.");
			}
		}
		materialize(job, planned++);
		return planned == box.volume();
	}

	private void prepare(EditJob job) throws RpcException {
		air = job.world.parse("air");
		stone = job.world.parse("stone");
		water = job.world.parse("water");
		int depth = 0;
		for (var layer : request.layers()) {
			Value value = job.world.parse(layer.block());
			if (value.blockEntity() || value.air() || value.liquid()) {
				throw RpcException.badRequest("Use terrain layers without air, liquids or block entities.");
			}
			Arrays.fill(layers, depth, depth + layer.thickness(), value);
			depth += layer.thickness();
			bottomLayer = value;
		}
	}

	private void snapshot(EditJob job, int index) throws RpcException {
		int column = index % box.area();
		Value value = job.read(Point.at(box, index));
		if (value.air()) return;
		String id = value.id();
		if (id.startsWith("minecraft:")) id = id.substring("minecraft:".length());
		if (value.blockEntity() || (request.protectStructures() && !NATURAL.contains(id))) reserved[column] = true;
		if (!value.liquid()) {
			original[column] = index / box.area();
			tops[column] = value;
		}
	}

	private void materialize(EditJob job, int index) throws RpcException {
		int column = index % box.area();
		if (result.protectedCells()[column]) return;
		int height = result.heights()[column], y = index / box.area();
		Point pos = Point.at(box, index);
		Value before = job.read(pos);
		if (y > height) {
			if (request.water() >= 0 && y <= request.water()) job.propose(pos, water);
			else if (!before.air() && (!before.liquid() || request.water() >= 0)) job.propose(pos, air);
		} else if (layers[height - y] != null) {
			job.propose(pos, layers[height - y]);
		} else if (y > original[column]) {
			Value fill = bottomLayer == null ? tops[column] : bottomLayer;
			job.propose(pos, fill == null ? stone : fill);
		}
	}

	@Override
	public boolean waiting() {
		return task != null && !task.isDone();
	}

	@Override
	public void cancel() {
		if (task != null) task.cancel(true);
	}

	@Override
	public void describe(JsonObject status) {
		JsonObject terrain = new JsonObject();
		terrain.add("bounds", box.describe());
		terrain.addProperty("preset", request.preset());
		terrain.addProperty("seed", request.seed());
		terrain.addProperty("planned", planned);
		if (result != null) {
			terrain.addProperty("protectedColumns", result.protectedCount());
			terrain.addProperty("raised", result.raised());
			terrain.addProperty("lowered", result.lowered());
			terrain.addProperty("maxDelta", result.maxDelta());
		}
		status.add("terrain", terrain);
	}
}
