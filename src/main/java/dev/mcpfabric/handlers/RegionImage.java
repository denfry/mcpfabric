package dev.mcpfabric.handlers;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/** ARGB voxels in Y/Z/X order. Zero is transparent. */
final class RegionImage {
	private RegionImage() {}

	static BufferedImage draw(int[] colors, int w, int h, int d, String view) {
		boolean iso = view.equals("iso");
		int width = iso ? 4 * (w + d) : 4 * (view.equals("side") ? d : w);
		int height = iso ? 2 * (w + d) + 4 * h : 4 * (view.equals("top") || view.equals("hillshade") ? d : h);
		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		try {
			if (view.equals("hillshade")) {
				drawRelief(g, colors, w, h, d);
				return image;
			}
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

	/** A central difference normal lit from the northwest. Empty columns stay transparent. */
	private static void drawRelief(Graphics2D g, int[] colors, int w, int h, int d) {
		int[] heights = new int[w * d];
		for (int i = 0; i < colors.length; i++) {
			if (colors[i] != 0) heights[i % heights.length] = 1 + i / heights.length;
		}
		for (int i = 0; i < heights.length; i++) {
			int y = heights[i], x = i % w, z = i / w;
			if (y == 0) continue;
			int left = x == 0 || heights[i - 1] == 0 ? y : heights[i - 1];
			int right = x == w - 1 || heights[i + 1] == 0 ? y : heights[i + 1];
			int north = z == 0 || heights[i - w] == 0 ? y : heights[i - w];
			int south = z == d - 1 || heights[i + w] == 0 ? y : heights[i + w];
			double dx = (right - left) * 0.5, dz = (south - north) * 0.5;
			double light = (dx + dz + 2) / Math.sqrt(6 * (1 + dx * dx + dz * dz));
			int value = (int) Math.round(48 + 207 * Math.max(0, light));
			g.setColor(new Color(value, value, value));
			g.fillRect(x * 4, z * 4, 4, 4);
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
