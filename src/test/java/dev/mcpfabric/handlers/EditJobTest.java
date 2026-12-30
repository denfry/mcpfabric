package dev.mcpfabric.handlers;

import com.google.gson.JsonParser;
import dev.mcpfabric.bridge.RpcContext;
import dev.mcpfabric.bridge.RpcException;
import dev.mcpfabric.handlers.EditJob.Stage;
import dev.mcpfabric.handlers.EditJob.Value;
import dev.mcpfabric.handlers.EditRequest.Point;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EditJobTest {
	private static final String FILL = """
			{"type":"fill","from":{"x":0,"y":0,"z":0},"to":{"x":3,"y":0,"z":0},"blockId":"stone"}
			""";
	private static final String COPY = """
			{"type":"clone","from":{"x":0,"y":0,"z":0},"to":{"x":2,"y":0,"z":0},"destination":{"x":1,"y":0,"z":0}}
			""";
	private static final String REPLACE = """
			{"type":"replace","from":{"x":2,"y":0,"z":0},"to":{"x":1,"y":0,"z":0},"match":"stone","blockId":"dirt"}
			""";

	static final class Fake implements EditJob.Access {
		final Map<Point, Value> blocks = new HashMap<>();
		int writes;

		@Override
		public Value parse(String id) throws RpcException {
			if (id.equals("unknown")) throw RpcException.badRequest("Unknown block.");
			return new Value(id, id, id.equals("air"), id.equals("chest"), id.equals("water"));
		}

		@Override
		public Value get(Point p) throws RpcException {
			return blocks.getOrDefault(p, parse("air"));
		}

		@Override
		public void put(Point p, Value value) {
			writes++;
			blocks.put(p, value);
		}

		void set(int x, String block) throws RpcException {
			blocks.put(new Point(x, 0, 0), parse(block));
		}

		String row() throws RpcException {
			StringBuilder row = new StringBuilder();
			for (int x = 0; x < 4; x++) row.append(get(new Point(x, 0, 0)).id().charAt(0));
			return row.toString();
		}
	}

	static EditRequest request(String method, String json) throws RpcException {
		return EditRequest.parse(new RpcContext(method, JsonParser.parseString(json).getAsJsonObject()));
	}

	private final Fake world = new Fake();

	private EditJob job(boolean commit, String... ops) throws RpcException {
		var req = request("world.previewBuild", "{\"operations\":[" + String.join(",", ops) + "]}");
		return new EditJob("test", "blocks", world, new BlockProgram(req), commit);
	}

	static void finish(EditJob job) {
		for (int i = 0; i < 100 && job.active(); i++) job.tick(1024, 128, Long.MAX_VALUE);
		assertFalse(job.active());
	}

	@Test
	void previewUsesTheOverlayAndPreservesOverlappingCloneSources() throws Exception {
		var job = job(false, FILL, REPLACE, COPY);
		finish(job);
		assertEquals(Stage.READY, job.stage());
		assertEquals(0, world.writes);
		assertEquals(4, job.status().get("affected").getAsInt());
		assertEquals("dirt", job.preview(new Point(3, 0, 0)).state());
		job.apply();
		finish(job);
		assertEquals("ssdd", world.row());
		assertThrows(RpcException.class, job::apply);
		job.undo();
		finish(job);
		assertEquals("aaaa", world.row());
		assertEquals(4, job.status().get("restored").getAsInt());
		assertThrows(RpcException.class, job::undo);
	}

	@Test
	void validateTheLastEntryAndAllBlockEntitiesBeforeWriting() throws Exception {
		for (String id : new String[]{"chest", "unknown"}) {
			var job = job(true, FILL, REPLACE.replace("dirt", id));
			finish(job);
			assertEquals(Stage.FAILED, job.stage());
			assertEquals(0, world.writes);
		}
		world.set(3, "chest");
		var blocked = job(true, FILL);
		finish(blocked);
		assertEquals(Stage.CONFLICT, blocked.stage());
		assertEquals(1, blocked.status().get("conflicts").getAsInt());
		assertEquals(0, world.writes);
		world.set(0, "chest");
		var copy = job(true, COPY);
		finish(copy);
		assertEquals(Stage.CONFLICT, copy.stage());
		assertEquals(0, world.writes);
	}

	@Test
	void noWritesWhenACopySourceChangedSincePreview() throws Exception {
		world.set(0, "stone");
		var job = job(false, COPY);
		finish(job);
		world.set(0, "dirt");
		job.apply();
		finish(job);
		assertEquals(Stage.CONFLICT, job.stage());
		assertEquals(0, world.writes);
		assertEquals("daaa", world.row());
	}

	@Test
	void cancellationAndUndoRespectPerTickBudgetAndLaterChanges() throws Exception {
		var job = job(true, FILL);
		job.tick(1, 1, Long.MAX_VALUE);
		assertEquals(1, job.status().get("scanned").getAsInt());
		job.tick(1024, 128, Long.MAX_VALUE);
		job.tick(1024, 128, Long.MAX_VALUE);
		assertEquals(Stage.WRITING, job.stage());
		job.tick(1, 2, Long.MAX_VALUE);
		job.cancel("test");
		finish(job);
		assertEquals("ssaa", world.row());
		assertEquals(2, job.status().get("written").getAsInt());
		world.set(1, "dirt");
		job.undo();
		finish(job);
		assertEquals(Stage.CONFLICT, job.stage());
		assertEquals("adaa", world.row());
		assertEquals(1, job.status().get("restored").getAsInt());
		assertEquals(1, job.status().get("conflicts").getAsInt());
	}

	@Test
	void concurrentChangeDuringWritesStopsTheRest() throws Exception {
		var job = job(true, FILL);
		job.tick(100, 1, Long.MAX_VALUE);
		job.tick(100, 1, Long.MAX_VALUE);
		job.tick(100, 1, Long.MAX_VALUE);
		world.set(1, "dirt");
		finish(job);
		assertEquals(Stage.CONFLICT, job.stage());
		assertTrue(job.canUndo());
		assertEquals("sdaa", world.row());
	}

	@Test
	void keepAndMaskedRespectExistingBlocks() throws Exception {
		world.set(1, "dirt");
		var job = job(true, COPY.replace("\"type\"", "\"masked\":true,\"type\""),
				FILL.replace("\"type\"", "\"keep\":true,\"type\""));
		finish(job);
		assertEquals("sdds", world.row());
		assertEquals(3, world.writes);
	}

	@Test
	void rejectDataTagsExtraneousFieldsOutOfBoundsCopiesAndOversizedEdits() {
		for (String bad : new String[]{
				FILL.replace("stone", "stone{}"), FILL.replace("stone", "stone run"),
				FILL.replace("blockId", "blockTypo"), FILL.replace("\"x\":3", "\"x\":127").replace("\"y\":0,\"z\":0},\"block", "\"y\":127,\"z\":2},\"block"),
				COPY.replace("\"x\":1", "\"x\":29999999"), REPLACE.replace("stone", "stone[a=b]")}) {
			assertThrows(RpcException.class, () -> job(true, bad), bad);
		}
		assertThrows(RpcException.class, () -> job(true));
	}
}
