package dev.mcpfabric.handlers;

import java.util.Arrays;
import java.util.SplittableRandom;
import java.util.concurrent.CancellationException;

/** Deterministic height-field operations on a snapshot. No game references or I/O on this thread. */
final class TerrainSimulation {
	record Result(int[] heights, boolean[] protectedCells, int protectedCount, int raised, int lowered, int maxDelta) {}

	private final TerrainRequest input;
	private final int w, d;
	private final int[] original;
	private final boolean[] locked;
	private final double[] heights;
	private final SplittableRandom random;

	TerrainSimulation(TerrainRequest input, int[] original, boolean[] reserved) {
		this.input = input;
		this.original = original.clone();
		this.locked = reserved.clone();
		this.heights = new double[original.length];
		this.w = input.box().width();
		this.d = input.box().depth();
		this.random = new SplittableRandom(input.seed());
	}

	Result run() {
		checkCancelled();
		generate();
		for (int pass = 0; pass < input.smooth(); pass++) relax(false);
		for (int pass = 0; pass < input.thermal(); pass++) relax(true);
		rain(input.droplets());

		int[] distance = distanceToProtection();
		int[] result = new int[heights.length];
		int count = 0, raised = 0, lowered = 0, maxDelta = 0;
		for (int i = 0; i < result.length; i++) {
			if (locked[i] || heights[i] < 0) {
				result[i] = original[i];
				if (locked[i]) count++;
				continue;
			}
			double weight = smoothStep(Math.min(1.0, distance[i] / (input.apron() + 1.0)));
			result[i] = (int) Math.round(original[i] + weight * (clamp(heights[i]) - original[i]));
			int delta = result[i] - original[i];
			if (delta > 0) raised++;
			if (delta < 0) lowered++;
			maxDelta = Math.max(maxDelta, Math.abs(delta));
		}
		return new Result(result, locked, count, raised, lowered, maxDelta);
	}

	private static void checkCancelled() {
		if (Thread.currentThread().isInterrupted()) throw new CancellationException();
	}

	private double clamp(double y) {
		return Math.clamp(y, 0, input.box().height() - 1);
	}

	private void generate() {
		double phase = random.nextDouble(2 * Math.PI);
		double[][] noise = new double[18][18];
		for (double[] row : noise) Arrays.setAll(row, j -> random.nextDouble(-1, 1));
		for (int i = 0; i < heights.length; i++) {
			if (i % w == 0) checkCancelled();
			int x = i % w, z = i / w;
			for (RegionBox box : input.protect()) {
				int dx = input.box().x() + x - box.x();
				int dz = input.box().z() + z - box.z();
				if (dx >= 0 && dx < box.width() && dz >= 0 && dz < box.depth()) locked[i] = true;
			}
			if (input.heights() != null && input.heights()[i] < 0) locked[i] = true;
			if (input.preset().equals("existing") && original[i] < 0 && input.water() < 0) locked[i] = true;
			if (locked[i]) {
				heights[i] = original[i];
				continue;
			}
			double u = (x + 0.5) / w, v = (z + 0.5) / d;
			double ridge = noise(noise, 4 * u, 4 * v) * 0.22 + noise(noise, 9 * u, 9 * v) * 0.11
					+ noise(noise, 16 * u, 16 * v) * 0.055;
			double r = 2 * Math.hypot(u - 0.5, v - 0.5);
			double channel = Math.abs(2 * u - 1 - 0.30 * Math.sin(7 * v + phase) - ridge * 0.45);
			double a = input.amplitude(), base = input.base();
			heights[i] = switch (input.preset()) {
				case "heightmap" -> input.heights()[i];
				case "mountain" -> clamp(base + a * Math.max(0, 1 - r + ridge));
				case "island" -> clamp(base + a * (0.8 - r * r + ridge));
				case "river" -> clamp(base + a * (ridge * 0.45 - Math.exp(-22 * channel * channel)));
				default -> original[i];
			};
		}
	}

	private static double smoothStep(double t) {
		return t * t * (3 - 2 * t);
	}

	private static double noise(double[][] field, double x, double z) {
		int ix = (int) x, iz = (int) z;
		double u = smoothStep(x - ix), v = smoothStep(z - iz);
		double north = field[iz][ix] * (1 - u) + field[iz][ix + 1] * u;
		double south = field[iz + 1][ix] * (1 - u) + field[iz + 1][ix + 1] * u;
		return north * (1 - v) + south * v;
	}

	/** Pairwise transfers conserve material. Thermal creep moves only slopes steeper than one block. */
	private void relax(boolean thermal) {
		checkCancelled();
		double[] delta = new double[heights.length];
		for (int i = 0; i < heights.length; i++) {
			if (locked[i] || heights[i] < 0) continue;
			if (i % w > 0) transfer(delta, i, i - 1, thermal);
			if (i >= w) transfer(delta, i, i - w, thermal);
		}
		for (int i = 0; i < heights.length; i++) heights[i] += delta[i];
	}

	private void transfer(double[] delta, int a, int b, boolean thermal) {
		if (locked[b] || heights[b] < 0) return;
		double slope = heights[a] - heights[b];
		double flux = thermal ? Math.copySign(Math.max(0, Math.abs(slope) - 1) / 8, slope) : slope / 7;
		delta[a] -= flux;
		delta[b] += flux;
	}

	/** Rain follows the steepest of eight neighbours, carrying sediment until it slows or evaporates. */
	private void rain(int droplets) {
		for (int drop = 0; drop < droplets; drop++) {
			if ((drop & 63) == 0) checkCancelled();
			int i = random.nextInt(heights.length);
			if (locked[i] || heights[i] < 0) continue;
			double water = 1, speed = 0, sediment = 0;
			for (int step = 0; step < 48 && water > 0.03; step++) {
				int next = i;
				double slope = 0;
				int x = i % w, z = i / w;
				for (int dz = -1; dz <= 1; dz++) {
					for (int dx = -1; dx <= 1; dx++) {
						if (x + dx < 0 || x + dx >= w || z + dz < 0 || z + dz >= d) continue;
						int j = i + dz * w + dx;
						if (j == i || locked[j] || heights[j] < 0) continue;
						double gradient = (heights[i] - heights[j]) * (dx * dz == 0 ? 1 : Math.sqrt(0.5));
						if (gradient > slope) {
							next = j;
							slope = gradient;
						}
					}
				}
				if (next == i) break;
				speed = Math.sqrt(0.65 * speed * speed + slope);
				double capacity = 0.18 * speed * slope * water;
				double erosion = Math.min(Math.min(slope * 0.3, heights[i]), (capacity - sediment) * 0.35);
				heights[i] -= erosion;
				sediment += erosion;
				water *= 0.91;
				i = next;
			}
			heights[i] += sediment;
		}
	}

	/** Manhattan distance transform for the smooth transition around a protected footprint. */
	private int[] distanceToProtection() {
		int[] distance = new int[heights.length];
		for (int i = 0; i < distance.length; i++) {
			distance[i] = locked[i] ? 0 : RegionBox.MAX_EDGE * 2;
			if (i >= w) distance[i] = Math.min(distance[i], distance[i - w] + 1);
			if (i % w != 0) distance[i] = Math.min(distance[i], distance[i - 1] + 1);
		}
		for (int i = distance.length - 1; i >= 0; i--) {
			if (i + w < distance.length) distance[i] = Math.min(distance[i], distance[i + w] + 1);
			if (i % w + 1 < w) distance[i] = Math.min(distance[i], distance[i + 1] + 1);
		}
		return distance;
	}
}
