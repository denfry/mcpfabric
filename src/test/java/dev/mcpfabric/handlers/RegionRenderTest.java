package dev.mcpfabric.handlers;

import dev.mcpfabric.bridge.RpcException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RegionRenderTest {
	@Test
	void inclusiveBounds() throws Exception {
		assertEquals(new RegionImage.Box(-1, 0, -2, 128, 8, 128),
				RegionImage.bounds(new double[]{126, 7, -2}, new double[]{-1, 0, 125}));
		for (double[] end : new double[][]{{128, 0, 0}, {127, 8, 127}, {0.5, 0, 0}, {1e20, 1, 1}}) {
			assertThrows(RpcException.class, () -> RegionImage.bounds(new double[3], end));
		}
	}

	@Test
	void nearestBlockWinsAndAirStaysTransparent() {
		int red = 0xffff0000, blue = 0xff0000ff, green = 0xff00ff00;
		int[] blocks = {red, blue, green, 0, blue, 0, 0, 0};
		var top = RegionImage.draw(blocks, 2, 2, 2, "top");
		assertEquals(blue, top.getRGB(0, 0));
		assertEquals(new java.awt.Color(green).darker().getRGB(), top.getRGB(0, 4));
		assertEquals(0, top.getRGB(4, 4));
		var front = RegionImage.draw(blocks, 2, 2, 2, "front");
		assertEquals(green, front.getRGB(0, 4));
		assertEquals(blue, front.getRGB(0, 0));
		var side = RegionImage.draw(blocks, 2, 2, 2, "side");
		assertEquals(green, side.getRGB(0, 4));
		assertEquals(blue, side.getRGB(4, 4));
	}

	@Test
	void snowStepsCastShadows() {
		var top = RegionImage.draw(new int[]{-1, -1, -1, -1, 0, 0}, 3, 2, 1, "top");
		assertEquals(-1, top.getRGB(0, 0));
		assertEquals(0xffb2b2b2, top.getRGB(4, 0));
		assertEquals(-1, top.getRGB(8, 0));
	}

	@Test
	void isoShowsThreeFaces() {
		var image = RegionImage.draw(new int[]{0xffeeeeee}, 1, 1, 1, "iso");
		assertEquals(8, image.getWidth());
		assertEquals(8, image.getHeight());
		assertEquals(0xffeeeeee, image.getRGB(4, 2));
		assertNotEquals(0, image.getRGB(2, 5));
		assertNotEquals(0, image.getRGB(6, 5));
		assertNotEquals(image.getRGB(2, 5), image.getRGB(6, 5));
	}
}
