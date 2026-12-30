package dev.mcpfabric.handlers;

import com.google.gson.JsonParser;
import dev.mcpfabric.bridge.RpcContext;
import dev.mcpfabric.bridge.RpcException;
import dev.mcpfabric.handlers.EditJob.Stage;
import dev.mcpfabric.handlers.EditRequest.Point;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class TerrainTest {
	private final EditJobTest.Fake world = new EditJobTest.Fake();

	private static TerrainRequest request(int x, int z, String args) throws RpcException {
		String json = """
				{"from":{"x":0,"y":0,"z":0},"to":{"x":%d,"y":15,"z":%d},%s}
				""".formatted(x - 1, z - 1, args);
		return TerrainRequest.parse(new RpcContext("world.previewTerrain", JsonParser.parseString(json).getAsJsonObject()));
	}

	private EditJob job(TerrainRequest request) {
		return new EditJob("test", "terrain", world, new TerrainProgram(request), false);
	}

	private static void finish(EditJob job) throws InterruptedException {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
		while (job.active() && System.nanoTime() - deadline < 0) {
			job.tick(1024, 128, Long.MAX_VALUE);
			if (job.status().get("state").getAsString().equals("simulating")) Thread.sleep(1);
		}
		assertFalse(job.active());
	}

	@Test
	void reproducibleRainAndGeneratorsRespectProtectedColumns() throws Exception {
		int w = 25, d = 19;
		int[] original = new int[w * d];
		Arrays.fill(original, 5);
		boolean[] protectedCells = new boolean[w * d];
		protectedCells[13] = true;
		for (String preset : new String[]{"mountain", "island", "river"}) {
			String args = """
					"preset":"%s","amplitude":9,"seed":51,"smooth":1,"thermal":2,"droplets":310,
					"protect":[{"from":{"x":1,"y":0,"z":2},"to":{"x":2,"y":0,"z":4}}],"apron":2
					""".formatted(preset);
			var req = request(w, d, args);
			var a = new TerrainSimulation(req, original, protectedCells).run();
			var b = new TerrainSimulation(req, original, protectedCells).run();
			var c = request(w, d, args.replace("51", "77"));
			assertArrayEquals(a.heights(), b.heights());
			assertFalse(Arrays.equals(a.heights(), new TerrainSimulation(c, original, protectedCells).run().heights()));
			assertEquals(7, a.protectedCount());
			assertEquals(5, a.heights()[13]);
			assertEquals(5, a.heights()[4 * w + 2]);
			assertTrue(Arrays.stream(a.heights()).allMatch(y -> y >= 0 && y < 16));
		}
		assertTrue(Arrays.stream(original).allMatch(y -> y == 5));
		assertFalse(protectedCells[4 * w + 2]);
	}

	@Test
	void eachErosionModeReducesThePeakAndAPaddedReservationSoftensSteps() throws Exception {
		int[] terrain = {0, 0, 15, 0, 0};
		for (String args : new String[]{"\"smooth\":1", "\"thermal\":2", "\"droplets\":32"}) {
			var result = new TerrainSimulation(request(5, 1, args), terrain, new boolean[5]).run();
			assertTrue(result.heights()[2] < 15, args);
			assertTrue(result.raised() > 0);
			assertTrue(result.lowered() > 0);
		}
		var req = request(5, 1, "\"heights\":[[null,12,12,12,12]],\"apron\":2");
		var result = new TerrainSimulation(req, new int[5], new boolean[5]).run();
		assertArrayEquals(new int[]{0, 3, 9, 12, 12}, result.heights());
		var tiny = request(1, 1, "\"heights\":[[12]],\"apron\":16");
		assertEquals(12, new TerrainSimulation(tiny, new int[1], new boolean[1]).run().heights()[0]);
	}

	@Test
	void importLayersAndUndoRespectHolesAndBlockEntities() throws Exception {
		world.set(1, "chest");
		world.set(2, "glass");
		world.set(3, "stone");
		var job = job(request(4, 2, """
				"heights":[[4,4,4,null],[0,1,2,3]],
				"layers":[{"blockId":"grass_block"},{"blockId":"dirt","thickness":2}]
				"""));
		finish(job);
		assertEquals(Stage.READY, job.stage());
		assertEquals(0, world.writes);
		assertEquals(3, job.status().getAsJsonObject("terrain").get("protectedColumns").getAsInt());
		assertEquals(15, job.status().get("affected").getAsInt());
		assertEquals("dirt", job.preview(new Point(0, 0, 0)).id());
		assertEquals("grass_block", job.preview(new Point(0, 4, 0)).id());
		job.apply();
		finish(job);
		assertEquals("dcgs", world.row());
		assertEquals("grass_block", world.get(new Point(1, 1, 1)).id());
		job.undo();
		finish(job);
		assertEquals("acgs", world.row());
		assertEquals(15, job.status().get("restored").getAsInt());
	}

	@Test
	void existingEmptyColumnsCanFillWithWaterAndChangesStopTheCommit() throws Exception {
		world.set(0, "chest");
		world.set(1, "glass");
		var job = job(request(3, 1, "\"waterLevel\":2,\"protectStructures\":false"));
		finish(job);
		assertEquals(1, job.status().getAsJsonObject("terrain").get("protectedColumns").getAsInt());
		assertEquals(5, job.status().get("affected").getAsInt());
		assertEquals("water", job.preview(new Point(2, 0, 0)).id());
		world.set(1, "stone");
		job.apply();
		finish(job);
		assertEquals(Stage.CONFLICT, job.stage());
		assertEquals(0, world.writes);
	}

	@Test
	void boundedInputsAndUnsupportedLayers() throws Exception {
		for (String args : new String[]{"\"smooth\":33", "\"thermal\":65", "\"droplets\":50001",
				"\"baseY\":18,\"preset\":\"river\"", "\"preset\":\"heightmap\"", "\"heights\":[[3]]",
				"\"heights\":[[0.5,2]]", "\"preset\":\"existing\",\"heights\":[[0,2]]",
				"\"layers\":[{\"blockId\":\"stone\",\"thickness\":17}]", "\"layers\":[{\"blockId\":\"stone{}\"}]"}) {
			assertThrows(RpcException.class, () -> request(2, 1, args), args);
		}
		for (String block : new String[]{"unknown", "water", "air", "chest"}) {
			var job = job(request(2, 1, "\"layers\":[{\"blockId\":\"" + block + "\"}]"));
			finish(job);
			assertEquals(Stage.FAILED, job.stage());
		}
		assertEquals(0, world.writes);
	}

	@Test
	void interruptAndCancelReturnWithoutWriting() throws Exception {
		var req = request(64, 64, "\"preset\":\"mountain\",\"droplets\":50000");
		Thread.currentThread().interrupt();
		try {
			assertThrows(CancellationException.class, () -> new TerrainSimulation(req, new int[4096], new boolean[4096]).run());
		} finally {
			Thread.interrupted();
		}
		var job = job(req);
		job.tick(req.box().volume(), 1, Long.MAX_VALUE);
		job.cancel("cancel");
		finish(job);
		assertEquals(Stage.CANCELLED, job.stage());
		assertEquals(0, world.writes);
	}
}
