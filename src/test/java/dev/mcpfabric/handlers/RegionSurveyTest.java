package dev.mcpfabric.handlers;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RegionSurveyTest {
	private static final RegionSurvey.Cell AIR = new RegionSurvey.Cell("air", true, false, false);
	private static final RegionSurvey.Cell WATER = new RegionSurvey.Cell("water", false, true, true);
	private static final RegionSurvey.Cell STONE = new RegionSurvey.Cell("stone", false, false, false);
	private static final RegionSurvey.Cell STAIRS = new RegionSurvey.Cell("stairs", false, true, false);
	private static final RegionSurvey SURVEY = new RegionSurvey(new RegionBox(-2, -1, 20, 3, 2, 2),
			"overworld", new RegionSurvey.Cell[]{
					STONE, AIR, WATER, AIR, STONE, STONE,
					WATER, AIR, AIR, AIR, STAIRS, STONE});

	@Test
	void emptyColumnsAndZeroHeightAreDistinct() {
		assertEquals("[[0,null,-1],[null,0,0]]", SURVEY.heightmap(true).get("heights").toString());
		assertEquals("[[-1,null,null],[null,0,0]]", SURVEY.heightmap(false).get("heights").toString());
	}

	@Test
	void totalsIncludeAllCellsEvenWhenTruncated() {
		var summary = SURVEY.summary(2);
		assertEquals(12, summary.get("volume").getAsInt());
		assertEquals(5, summary.get("air").getAsInt());
		assertEquals(3, summary.get("fluid").getAsInt());
		assertEquals(4, summary.get("kinds").getAsInt());
		assertTrue(summary.get("truncated").getAsBoolean());
		assertEquals("[{\"id\":\"air\",\"count\":5},{\"id\":\"stone\",\"count\":4}]", summary.get("blocks").toString());
	}

	@Test
	void hillshadeUsesSurfaceGradientAndPreservesHoles() {
		var image = RegionImage.draw(new int[]{-1, -1, -1, 0, 0, -1, 0, 0}, 4, 2, 1, "hillshade");
		assertTrue((image.getRGB(1, 1) & 255) > (image.getRGB(9, 1) & 255));
		assertEquals(0, image.getRGB(13, 1));
		assertEquals(4, image.getHeight());
	}
}
