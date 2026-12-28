package dev.mcpfabric.handlers;

import com.google.gson.JsonObject;
import dev.mcpfabric.bridge.RpcException;
import dev.mcpfabric.handlers.EditJob.Value;
import dev.mcpfabric.handlers.EditRequest.Operation;
import dev.mcpfabric.handlers.EditRequest.Point;

/** Ordered operations share an overlay. Copy sources are buffered before touching their destinations. */
final class BlockProgram implements EditJob.Program {
	private final EditRequest request;
	private int opIndex, index;
	private Value[] source;
	private int copied;
	private Value material;
	private String filter;

	BlockProgram(EditRequest request) {
		this.request = request;
	}

	@Override
	public boolean step(EditJob job) throws RpcException {
		Operation op = request.operations().get(opIndex);
		if (index == 0 && source == null) {
			if (op.source() != null) {
				source = new Value[op.source().volume()];
				copied = 0;
			} else {
				material = job.world.parse(op.block());
				if (material.blockEntity()) throw RpcException.badRequest("Cannot place a block entity.");
				filter = op.filter() == null ? null : job.world.parse(op.filter()).id();
			}
		}
		if (source != null && copied < source.length) {
			Point from = Point.at(op.source(), copied);
			Value value = job.projected(from);
			if (value.blockEntity()) job.conflict(from, "Cannot copy a block entity.");
			source[copied++] = value;
			return false;
		}
		Point target = Point.at(op.target(), index);
		Value current = job.projected(target);
		if (source != null) {
			Value desired = source[index];
			if (!desired.blockEntity() && (!op.masked() || !desired.air())) job.propose(target, desired);
		} else if ((!op.keep() || current.air()) && (filter == null || filter.equals(current.id()))) {
			job.propose(target, material);
		}
		if (++index == op.target().volume()) {
			opIndex++;
			source = null;
			index = 0;
		}
		return opIndex == request.operations().size();
	}

	@Override
	public void describe(JsonObject result) {
		result.addProperty("operations", request.operations().size());
		result.addProperty("processedOperations", opIndex);
		result.addProperty("volume", request.volume());
	}
}
