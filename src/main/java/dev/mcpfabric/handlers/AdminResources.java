package dev.mcpfabric.handlers;

import com.google.gson.JsonObject;
import dev.mcpfabric.McpFabric;
import dev.mcpfabric.bridge.RpcContext;
import dev.mcpfabric.bridge.RpcException;
import dev.mcpfabric.handlers.support.CommandRunner;
import dev.mcpfabric.handlers.support.OpaqueIds;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;

import java.util.HashSet;
import java.util.stream.Stream;

/** Registry IDs and opaque pack handles. Never return pack file names, descriptions or command output. */
final class AdminResources {
	private AdminResources() {}

	static String key(ResourceKey<?> key) {
		//? if <1.21.11 {
		return key.location().toString();
		//?} else
		/*return key.identifier().toString();*/
	}

	private static Stream<String> lootIds(MinecraftServer server) {
		//? if >=1.21.6 {
		return server.reloadableRegistries().lookup().lookupOrThrow(Registries.LOOT_TABLE).listElementIds().map(AdminResources::key);
		//?} else
		/*return server.reloadableRegistries().getKeys(Registries.LOOT_TABLE).stream().map(Object::toString);*/
	}

	static JsonObject loot(MinecraftServer server, RpcContext ctx) throws RpcException {
		AdminInput.keys(ctx, "prefix", "offset", "limit");
		return AdminInput.page(ctx, "lootTables", lootIds(server).filter(AdminInput::validResource).map(AdminInput::id));
	}

	static JsonObject grant(MinecraftServer server, RpcContext ctx) throws RpcException {
		AdminInput.keys(ctx, "uuid", "table");
		String id = AdminInput.resource(ctx, "table");
		var uuid = AdminInput.uuid(ctx);
		if (lootIds(server).noneMatch(id::equals)) throw RpcException.notFound("Unknown loot table.");
		var player = server.getPlayerList().getPlayer(uuid);
		if (player == null) throw RpcException.notFound("The requested player is offline.");
		var result = CommandRunner.run(server, "loot give " + uuid + " loot " + id);
		if (!result.success()) throw RpcException.unavailable("The server did not grant the loot.");
		JsonObject out = AdminInput.id(id);
		out.addProperty("stacks", result.resultValue());
		return out;
	}

	private static String handle(Pack pack) {
		return OpaqueIds.of(McpFabric.config().worldIdKey, "datapack:" + pack.getId());
	}

	private static boolean editable(Pack pack) {
		return pack.getPackSource() == PackSource.WORLD && !pack.isRequired() && pack.getCompatibility().isCompatible()
				&& pack.getId().matches("file/[a-zA-Z0-9_. -]{1,96}");
	}

	static JsonObject packs(MinecraftServer server, RpcContext ctx) throws RpcException {
		AdminInput.keys(ctx, "prefix", "offset", "limit", "fileName");
		String fileName = ctx.has("fileName") ? AdminInput.text(ctx, "fileName") : null;
		if (fileName != null && !fileName.matches("[a-zA-Z0-9_. -]{1,96}")) {
			throw RpcException.badRequest("Use a single installed pack file name.");
		}
		var repo = server.getPackRepository();
		var selected = new HashSet<>(repo.getSelectedIds());
		return AdminInput.page(ctx, "datapacks", repo.getAvailablePacks().stream()
				.filter(pack -> fileName == null || pack.getId().equals("file/" + fileName)).map(pack -> {
					JsonObject item = AdminInput.id(handle(pack));
					item.addProperty("enabled", selected.contains(pack.getId()));
					item.addProperty("required", pack.isRequired());
					item.addProperty("compatible", pack.getCompatibility().isCompatible());
					item.addProperty("editable", editable(pack));
					return item;
				}));
	}

	static JsonObject setPack(MinecraftServer server, RpcContext ctx) throws RpcException {
		AdminInput.keys(ctx, "id", "enabled");
		String id = AdminInput.text(ctx, "id");
		if (!id.matches("[a-f0-9]{16}")) throw RpcException.badRequest("Expected a pack handle from list_datapacks.");
		boolean enabled = AdminInput.flag(ctx, "enabled");
		var repo = server.getPackRepository();
		var pack = repo.getAvailablePacks().stream().filter(p -> handle(p).equals(id)).findFirst()
				.orElseThrow(() -> RpcException.notFound("Unknown pack handle."));
		if (!editable(pack)) throw RpcException.badRequest("Only compatible, optional world file packs can be changed.");
		boolean reload = repo.getSelectedIds().contains(pack.getId()) != enabled;
		if (reload) {
			String command = "datapack " + (enabled ? "enable" : "disable") + " \"" + pack.getId() + "\"";
			var result = CommandRunner.run(server, command);
			if (!result.success()) throw RpcException.unavailable("The server refused the pack change.");
		}
		JsonObject out = AdminInput.id(id);
		out.addProperty("requestedEnabled", enabled);
		out.addProperty("reloadRequested", reload);
		return out;
	}
}
