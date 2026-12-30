package dev.mcpfabric.handlers;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mcpfabric.bridge.RpcException;
import dev.mcpfabric.handlers.EditRequest.Point;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * One server-thread job. Planning reads an overlay, then every source and target is checked again
 * before the first write. Each subsequent write is conditional too. The undo log contains only
 * successful changes and is consumed in reverse order, including after cancellation.
 */
final class EditJob {
	static final int READ_STEPS = 1024;
	static final int WRITE_STEPS = 128;
	private static final int MAX_EXAMPLES = 8;
	private static final long TICK_NANOS = 3_000_000L;

	record Value(String id, String state, boolean air, boolean blockEntity, boolean liquid) {}
	record Change(Point pos, Value before, Value after) {}

	interface Access {
		Value parse(String text) throws RpcException;
		Value get(Point pos) throws RpcException;
		void put(Point pos, Value value) throws RpcException;
	}

	interface Program {
		/** One unit of planning. True when the preview is complete. */
		boolean step(EditJob job) throws RpcException;
		default boolean waiting() { return false; }
		default void cancel() {}
		default void describe(JsonObject result) {}
	}

	enum Stage { PLANNING, READY, VALIDATING, WRITING, UNDOING, DONE, CANCELLED, CONFLICT, FAILED }

	final String id = UUID.randomUUID().toString();
	final String dimension;
	final String kind;
	final Access world;
	private final Program program;
	private final Map<Point, Value> original = new LinkedHashMap<>();
	private final Map<Point, Change> changes = new LinkedHashMap<>();
	private final List<Change> applied = new ArrayList<>();
	private final JsonArray examples = new JsonArray();
	private Iterator<Map.Entry<Point, Value>> validate;
	private Iterator<Change> write;
	private Stage stage = Stage.PLANNING;
	private boolean commit;
	private int checked, written, restored, overwritten, conflicts;
	private String error, message;
	private boolean undoStarted;

	EditJob(String dimension, String kind, Access world, Program program, boolean commit) {
		this.dimension = dimension;
		this.kind = kind;
		this.world = world;
		this.program = program;
		this.commit = commit;
	}

	Stage stage() {
		return stage;
	}

	boolean active() {
		return switch (stage) {
			case PLANNING, VALIDATING, WRITING, UNDOING -> true;
			default -> false;
		};
	}

	boolean needsWrite() {
		return commit;
	}

	boolean canUndo() {
		return !active() && !applied.isEmpty();
	}

	Value read(Point pos) throws RpcException {
		Value value = original.get(pos);
		if (value == null) {
			if (original.size() >= RegionBox.MAX_VOLUME) throw RpcException.badRequest("Snapshot limit exceeded.");
			value = world.get(pos);
			original.put(pos, value);
		}
		return value;
	}

	Value projected(Point pos) throws RpcException {
		Change change = changes.get(pos);
		return change == null ? read(pos) : change.after;
	}

	Value preview(Point pos) {
		Change change = changes.get(pos);
		return change == null ? null : change.after;
	}

	void propose(Point pos, Value target) throws RpcException {
		Value before = read(pos);
		if (before.blockEntity || target.blockEntity) {
			conflict(pos, "Block entities cannot be edited or restored by this operation.");
			return;
		}
		if (changes.remove(pos) != null && !before.air) overwritten--;
		if (before.equals(target)) return;
		if (changes.size() >= EditRequest.MAX_CELLS) throw RpcException.badRequest("More than 32768 blocks would change.");
		changes.put(pos, new Change(pos, before, target));
		if (!before.air) overwritten++;
	}

	void conflict(Point pos, String reason) {
		conflicts++;
		if (examples.size() < MAX_EXAMPLES) {
			JsonObject item = pos.json();
			item.addProperty("reason", reason);
			examples.add(item);
		}
	}

	void apply() throws RpcException {
		if (stage != Stage.READY) throw RpcException.badRequest("Only a ready preview can be applied.");
		commit = true;
		validate = original.entrySet().iterator();
		stage = Stage.VALIDATING;
	}

	void undo() throws RpcException {
		if (!canUndo()) throw RpcException.badRequest("No completed writes remain to undo.");
		undoStarted = true;
		stage = Stage.UNDOING;
		error = null;
		message = null;
		conflicts = 0;
		// Keep the original failure separate from restoration conflicts.
		while (examples.size() > 0) examples.remove(examples.size() - 1);
	}

	void cancel(String reason) {
		if (!active() && stage != Stage.READY) return;
		program.cancel();
		stage = Stage.CANCELLED;
		message = reason;
	}

	void fail(String code, String detail) {
		program.cancel();
		stage = Stage.FAILED;
		error = code;
		message = detail;
	}

	void tick() {
		tick(READ_STEPS, WRITE_STEPS, System.nanoTime() + TICK_NANOS);
	}

	void tick(int readBudget, int writeBudget, long deadline) {
		try {
			Stage phase = stage;
			int budget = phase == Stage.WRITING || phase == Stage.UNDOING ? writeBudget : readBudget;
			for (int i = 0; i < budget && active() && stage == phase; i++) {
				if (i != 0 && System.nanoTime() - deadline >= 0) break;
				switch (stage) {
					case PLANNING -> {
						if (program.step(this)) {
							stage = conflicts == 0 ? Stage.READY : Stage.CONFLICT;
							if (commit && stage == Stage.READY) apply();
						} else if (program.waiting()) return;
					}
					case VALIDATING -> validateOne();
					case WRITING -> writeOne();
					case UNDOING -> undoOne();
					default -> throw new IllegalStateException("Inactive edit");
				}
			}
		} catch (RpcException e) {
			fail(e.code(), e.getMessage());
		}
	}

	private void validateOne() throws RpcException {
		if (!validate.hasNext()) {
			stage = conflicts == 0 ? Stage.WRITING : Stage.CONFLICT;
			write = changes.values().iterator();
			return;
		}
		var entry = validate.next();
		checked++;
		if (!world.get(entry.getKey()).equals(entry.getValue())) {
			conflict(entry.getKey(), "Block changed since the snapshot.");
		}
	}

	private void writeOne() throws RpcException {
		if (!write.hasNext()) {
			stage = Stage.DONE;
			return;
		}
		Change change = write.next();
		if (!world.get(change.pos).equals(change.before)) {
			conflict(change.pos, "Block changed during the edit.");
			stage = Stage.CONFLICT;
			return;
		}
		world.put(change.pos, change.after);
		applied.add(change);
		written++;
	}

	private void undoOne() throws RpcException {
		if (applied.isEmpty()) {
			stage = conflicts == 0 ? Stage.DONE : Stage.CONFLICT;
			return;
		}
		Change last = applied.getLast();
		if (world.get(last.pos).equals(last.after)) {
			world.put(last.pos, last.before);
			restored++;
		} else {
			conflict(last.pos, "Later change preserved.");
		}
		applied.removeLast();
	}

	JsonObject status() {
		JsonObject o = new JsonObject();
		o.addProperty("jobId", id);
		o.addProperty("kind", kind);
		o.addProperty("dimension", dimension);
		o.addProperty("state", program.waiting() && stage == Stage.PLANNING ? "simulating" : stage.name().toLowerCase(Locale.ROOT));
		o.addProperty("scanned", original.size());
		o.addProperty("affected", changes.size());
		o.addProperty("overwritten", overwritten);
		o.addProperty("checked", checked);
		o.addProperty("written", written);
		o.addProperty("restored", restored);
		o.addProperty("undoStarted", undoStarted);
		o.addProperty("canUndo", canUndo());
		o.addProperty("conflicts", conflicts);
		o.add("conflictExamples", examples.deepCopy());
		if (error != null) o.addProperty("error", error);
		if (message != null) o.addProperty("message", message);
		JsonArray sample = new JsonArray();
		for (Change c : changes.values()) {
			JsonObject item = c.pos.json();
			item.addProperty("before", c.before.state);
			item.addProperty("after", c.after.state);
			sample.add(item);
			if (sample.size() == MAX_EXAMPLES) break;
		}
		o.add("sample", sample);
		program.describe(o);
		return o;
	}
}
