package dev.mcpfabric.handlers;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mcpfabric.bridge.RpcContext;
import dev.mcpfabric.bridge.RpcException;

import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Narrow inputs for the structured admin tools. Commands only receive checked, canonical tokens. */
final class AdminInput {
	static final Pattern OBJECTIVE = Pattern.compile("[a-zA-Z0-9_.+-]{1,16}");
	static final Pattern RESOURCE = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
	static final Set<String> NBT = Set.of("NoAI", "Silent", "Glowing", "NoGravity");

	private AdminInput() {}

	static void keys(RpcContext ctx, String... allowed) throws RpcException {
		EditRequest.checkKeys(ctx, Set.of(allowed));
		for (var entry : ctx.params().entrySet()) {
			if (entry.getValue().isJsonNull()) throw RpcException.badRequest("Omit unused fields instead of null.");
		}
	}

	static String text(RpcContext ctx, String field) throws RpcException {
		String value = ctx.getString(field);
		if (!ctx.params().getAsJsonPrimitive(field).isString()) throw RpcException.badRequest("Expected text for " + field + ".");
		return value;
	}

	static int number(RpcContext ctx, String field) throws RpcException {
		int value = ctx.getInt(field);
		if (!ctx.params().getAsJsonPrimitive(field).isNumber()) throw RpcException.badRequest("Expected an integer for " + field + ".");
		return value;
	}

	static boolean flag(RpcContext ctx, String field) throws RpcException {
		if (!ctx.has(field) || !ctx.params().get(field).isJsonPrimitive()
				|| !ctx.params().getAsJsonPrimitive(field).isBoolean()) throw RpcException.badRequest("Expected a boolean for " + field + ".");
		return ctx.params().get(field).getAsBoolean();
	}

	static UUID uuid(RpcContext ctx) throws RpcException {
		String text = text(ctx, "uuid");
		try {
			UUID uuid = UUID.fromString(text);
			if (uuid.toString().equalsIgnoreCase(text)) return uuid;
		} catch (IllegalArgumentException ignored) {
		}
		throw RpcException.badRequest("Expected a canonical UUID.");
	}

	static String resource(RpcContext ctx, String field) throws RpcException {
		String id = text(ctx, field);
		if (!validResource(id)) throw RpcException.badRequest("Use a namespaced resource id for " + field + ".");
		return id;
	}

	static boolean validResource(String id) {
		return id.length() <= 192 && RESOURCE.matcher(id).matches();
	}

	static String objective(RpcContext ctx) throws RpcException {
		String id = text(ctx, "objective");
		if (!OBJECTIVE.matcher(id).matches()) throw RpcException.badRequest("Invalid scoreboard objective.");
		return id;
	}

	static String holder(RpcContext ctx) throws RpcException {
		String id = text(ctx, "holder");
		if (!id.matches("#[a-zA-Z0-9_.+-]{1,39}")) throw RpcException.badRequest("Use a synthetic holder starting with #.");
		return id;
	}

	record LootGrant(UUID recipient, String table) {
		String command() {
			// Vanilla accepts a UUID as an entity target. The player-only loot argument requires @s.
			return "execute as " + recipient + " at @s run loot give @s loot " + table;
		}
	}

	static LootGrant lootGrant(RpcContext ctx) throws RpcException {
		keys(ctx, "uuid", "table");
		return new LootGrant(uuid(ctx), resource(ctx, "table"));
	}

	static String nbtField(RpcContext ctx) throws RpcException {
		String field = text(ctx, "field");
		if (!NBT.contains(field)) throw RpcException.badRequest("Use NoAI, Silent, Glowing or NoGravity.");
		return field;
	}

	static RegionBox biomeBox(RpcContext ctx, int edge) throws RpcException {
		RegionBox box = RegionBox.read(ctx);
		int bits = box.x() | box.y() | box.z() | box.width() | box.height() | box.depth();
		if (box.volume() > EditRequest.MAX_CELLS) throw RpcException.badRequest("Biome edits are limited to 32768 blocks.");
		if ((bits & (edge - 1)) != 0) {
			throw RpcException.badRequest("Use whole 4x4x4 biome cells, aligned at multiples of four, up to 32768 blocks.");
		}
		return box;
	}

	/** Sort by machine ID and include a continuation offset only when more results exist. */
	static JsonObject page(RpcContext ctx, String key, Stream<JsonObject> stream) throws RpcException {
		String prefix = ctx.has("prefix") ? text(ctx, "prefix") : "";
		int offset = ctx.has("offset") ? number(ctx, "offset") : 0;
		int limit = ctx.has("limit") ? number(ctx, "limit") : 64;
		if (prefix.length() > 192 || offset < 0 || limit < 1 || limit > 256) {
			throw RpcException.badRequest("Use a prefix of up to 192 characters, offset >= 0 and limit 1-256.");
		}
		var rows = stream.filter(o -> o.get("id").getAsString().startsWith(prefix))
				.sorted(java.util.Comparator.comparing(o -> o.get("id").getAsString()))
				.skip(offset).limit(limit + 1L).toList();
		JsonObject out = new JsonObject();
		JsonArray items = new JsonArray();
		rows.stream().limit(limit).forEach(items::add);
		out.add(key, items);
		out.addProperty("truncated", rows.size() > limit);
		if (rows.size() > limit) out.addProperty("nextOffset", (long) offset + limit);
		return out;
	}

	static JsonObject id(String id) {
		JsonObject out = new JsonObject();
		out.addProperty("id", id);
		return out;
	}
}
