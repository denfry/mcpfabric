package dev.mcpfabric.handlers;

import com.google.gson.JsonObject;
import dev.mcpfabric.bridge.RpcContext;
import dev.mcpfabric.bridge.RpcException;

/** Inclusive coordinates with X varying fastest, then Z and Y. Validate before multiplying. */
record RegionBox(int x, int y, int z, int width, int height, int depth) {
	static final int MAX_EDGE = 128;
	static final int MAX_VOLUME = 131_072;

	static RegionBox read(RpcContext ctx) throws RpcException {
		return bounds(ctx.getVec3("from"), ctx.getVec3("to"));
	}

	static RegionBox bounds(double[] a, double[] b) throws RpcException {
		int[] min = new int[3], size = new int[3];
		for (int i = 0; i < 3; i++) {
			int limit = i == 1 ? 2048 : 30_000_000;
			for (double c : new double[]{a[i], b[i]}) {
				if (c != Math.rint(c) || c < -limit || c >= limit) {
					throw RpcException.badRequest("Use integer block coordinates within world bounds.");
				}
			}
			min[i] = (int) Math.min(a[i], b[i]);
			size[i] = (int) Math.abs(a[i] - b[i]) + 1;
			if (size[i] > MAX_EDGE) throw RpcException.badRequest("Each edge is limited to " + MAX_EDGE + " blocks.");
		}
		if (size[0] * size[1] * size[2] > MAX_VOLUME) {
			throw RpcException.badRequest("Use at most " + MAX_VOLUME + " blocks per region.");
		}
		return new RegionBox(min[0], min[1], min[2], size[0], size[1], size[2]);
	}

	int area() {
		return width * depth;
	}

	int volume() {
		return area() * height;
	}

	JsonObject describe() {
		JsonObject o = new JsonObject();
		o.addProperty("x", x);
		o.addProperty("y", y);
		o.addProperty("z", z);
		o.addProperty("width", width);
		o.addProperty("height", height);
		o.addProperty("depth", depth);
		o.addProperty("volume", volume());
		return o;
	}
}
