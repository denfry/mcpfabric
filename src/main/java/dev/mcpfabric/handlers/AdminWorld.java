package dev.mcpfabric.handlers;

import com.google.gson.JsonObject;
import dev.mcpfabric.bridge.RpcContext;
import dev.mcpfabric.bridge.RpcException;
import dev.mcpfabric.handlers.support.CommandRunner;
import dev.mcpfabric.handlers.support.Levels;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;

/** Stored biome cells and the small subset of mob NBT with typed vanilla accessors. */
final class AdminWorld {
	// In 26.4 the palette expanded from quart positions to individual blocks.
	//? if <26.4 {
	private static final int EDGE = 4;
	//?} else
	/*private static final int EDGE = 1;*/

	private AdminWorld() {}

	static JsonObject biomes(MinecraftServer server, RpcContext ctx) throws RpcException {
		AdminInput.keys(ctx, "prefix", "offset", "limit");
		return AdminInput.page(ctx, "biomes", server.registryAccess().lookupOrThrow(Registries.BIOME)
				.listElementIds().map(AdminResources::key).filter(AdminInput::validResource).map(AdminInput::id));
	}

	static JsonObject biome(MinecraftServer server, RpcContext ctx) throws RpcException {
		AdminInput.keys(ctx, "pos", "dimension");
		double[] point = ctx.getVec3("pos");
		RegionBox box = RegionBox.bounds(point, point);
		ServerLevel level = Levels.resolve(server, ctx.optString("dimension", null));
		RegionAccess.check(level, box);
		var pos = new BlockPos(box.x(), box.y(), box.z());
		int x = box.x() & -EDGE, y = box.y() & -EDGE, z = box.z() & -EDGE;
		var section = level.getChunkAt(pos).getSection(level.getSectionIndex(pos.getY()));
		var cell = section.getBiomes().get((x & 15) / EDGE, (y & 15) / EDGE, (z & 15) / EDGE);
		var key = cell.unwrapKey().orElseThrow(() -> RpcException.notFound("This biome has no registry key."));
		JsonObject out = AdminInput.id(AdminResources.key(key));
		out.addProperty("dimension", Levels.dimensionId(level));
		out.add("cell", new RegionBox(x, y, z, EDGE, EDGE, EDGE).describe());
		return out;
	}

	static JsonObject fillBiome(MinecraftServer server, RpcContext ctx) throws RpcException {
		AdminInput.keys(ctx, "from", "to", "dimension", "biome");
		String id = AdminInput.resource(ctx, "biome");
		RegionBox b = AdminInput.biomeBox(ctx, EDGE);
		ServerLevel level = Levels.resolve(server, ctx.optString("dimension", null));
		RegionAccess.check(level, b);
		if (!level.getWorldBorder().isWithinBounds(new BlockPos(b.x(), b.y(), b.z()))
				|| !level.getWorldBorder().isWithinBounds(new BlockPos(b.x() + b.width() - 1, b.y(), b.z() + b.depth() - 1))) {
			throw RpcException.badRequest("Biome region outside the world border.");
		}
		if (level.registryAccess().lookupOrThrow(Registries.BIOME).listElementIds().map(AdminResources::key).noneMatch(id::equals)) {
			throw RpcException.notFound("Unknown biome id.");
		}
		String command = "fillbiome " + b.x() + " " + b.y() + " " + b.z() + " "
				+ (b.x() + b.width() - 1) + " " + (b.y() + b.height() - 1) + " " + (b.z() + b.depth() - 1) + " " + id;
		var result = CommandRunner.run(server, level, command);
		if (!result.success()) throw RpcException.unavailable("The server did not apply the biome fill.");
		JsonObject out = AdminInput.id(id);
		out.addProperty("dimension", Levels.dimensionId(level));
		out.add("bounds", b.describe());
		out.addProperty("cells", b.volume() / (EDGE * EDGE * EDGE));
		return out;
	}

	private static Mob mob(MinecraftServer server, RpcContext ctx) throws RpcException {
		var uuid = AdminInput.uuid(ctx);
		for (ServerLevel level : server.getAllLevels()) {
			if (level.getEntity(uuid) instanceof Mob mob && mob.isAlive()) return mob;
		}
		throw RpcException.notFound("No loaded, living mob with that UUID.");
	}

	static JsonObject mobFields(MinecraftServer server, RpcContext ctx) throws RpcException {
		AdminInput.keys(ctx, "uuid");
		return fields(mob(server, ctx));
	}

	private static JsonObject fields(Mob mob) {
		JsonObject fields = new JsonObject();
		fields.addProperty("NoAI", mob.isNoAi());
		fields.addProperty("Silent", mob.isSilent());
		fields.addProperty("Glowing", mob.hasGlowingTag());
		fields.addProperty("NoGravity", mob.isNoGravity());
		return fields;
	}

	static JsonObject setMobField(MinecraftServer server, RpcContext ctx) throws RpcException {
		AdminInput.keys(ctx, "uuid", "field", "value");
		String field = AdminInput.nbtField(ctx);
		boolean value = AdminInput.flag(ctx, "value");
		Mob target = mob(server, ctx);
		switch (field) {
			case "NoAI" -> target.setNoAi(value);
			case "Silent" -> target.setSilent(value);
			case "Glowing" -> target.setGlowingTag(value);
			case "NoGravity" -> target.setNoGravity(value);
			default -> throw RpcException.badRequest("Unknown mob field.");
		}
		return fields(target);
	}
}
