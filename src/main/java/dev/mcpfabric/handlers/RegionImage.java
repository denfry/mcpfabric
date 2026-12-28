package dev.mcpfabric.handlers;

import dev.mcpfabric.bridge.RpcException;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/** ARGB voxels in Y/Z/X order. Zero is transparent. */
final class RegionImage {
	private RegionImage() {}

	record Box(int x, int y, int z, int width, int height, int depth) {}

	static Box bounds(double[] a, double[] b) throws RpcException {
		int[] min = new int[3], size = new int[3];
		for (int i = 0; i < 3; i++) {
			int limit = i == 1 ? 2048 : 30_000_000;
			for (double c : new double[] {a[i], b[i]}) {
				if (c != Math.rint(c) || c < -limit || c >= limit) {
					throw RpcException.badRequest("Use integer block coordinates within world bounds.");
				}
			}
			min[i] = (int) Math.min(a[i], b[i]);
			size[i] = (int) Math.abs(a[i] - b[i]) + 1;
			if (size[i] > 128) throw RpcException.badRequest("Each edge is limited to 128 blocks.");
		}
		if (size[0] * size[1] * size[2] > 131072) {
			throw RpcException.badRequest("Render at most 131072 blocks per call.");
		}
		return new Box(min[0], min[1], min[2], size[0], size[1], size[2]);
	}

	static BufferedImage draw(int[] colors, int w, int h, int d, String view) {
		boolean iso = view.equals("iso");
		int width = iso ? 4 * (w + d) : 4 * (view.equals("side") ? d : w);
		int height = iso ? 2 * (w + d) + 4 * h : 4 * (view.equals("top") ? d : h);
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		try {
			if (view.equals("top")) {
				drawSurface(g, colors, w, h, d);
				return image;
			}
			// Paint far to near. The camera is above the south-east corner for iso.
			int i = 0;
			for (int y = 0; y < h; y++) {
				for (int z = 0; z < d; z++) {
					for (int x = 0; x < w; x++) {
						int rgb = colors[i++];
						if (rgb == 0) continue;
						// A voxel hidden behind all three adjacent faces cannot contribute to iso.
						if (iso && x + 1 < w && z + 1 < d && y + 1 < h
								&& colors[i] != 0 && colors[i - 1 + w] != 0 && colors[i - 1 + w * d] != 0) continue;
						int row = 4 * (h - y - 1);
						g.setColor(new Color(rgb));
						switch (view) {
							case "front" -> g.fillRect(4 * x, row, 4, 4);
							case "side" -> g.fillRect(4 * (d - z - 1), row, 4, 4);
							case "iso" -> cube(g, 4 * (d + x - z), row + 2 * (x + z));
							default -> throw new IllegalArgumentException(view);
						}
					}
				}
			}
		} finally {
			g.dispose();
		}
		return image;
	}

	// Light from the northwest keeps steps visible even on a single-material surface.
	private static void drawSurface(Graphics2D g, int[] colors, int w, int h, int d) {
		int[] north = new int[w];
		for (int z = 0; z < d; z++) {
			int west = -1;
			for (int x = 0; x < w; x++) {
				int y = h - 1;
				while (y >= 0 && colors[(y * d + z) * w + x] == 0) y--;
				if (y >= 0) {
					Color c = new Color(colors[(y * d + z) * w + x]);
					if (north[x] > y) c = c.darker();
					if (west > y) c = c.darker();
					g.setColor(c);
					g.fillRect(4 * x, 4 * z, 4, 4);
				}
				west = north[x] = y;
			}
		}
	}

	private static void cube(Graphics2D g, int x, int y) {
		g.fillPolygon(new int[]{x, x + 4, x, x - 4}, new int[]{y, y + 2, y + 4, y + 2}, 4);
		g.setColor(g.getColor().darker());
		g.fillPolygon(new int[]{x - 4, x, x, x - 4}, new int[]{y + 2, y + 4, y + 8, y + 6}, 4);
		g.setColor(g.getColor().darker());
		g.fillPolygon(new int[]{x, x + 4, x + 4, x}, new int[]{y + 4, y + 2, y + 6, y + 8}, 4);
	}
}
