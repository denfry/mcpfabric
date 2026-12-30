package dev.mcpfabric.handlers;

import com.google.gson.JsonObject;
import dev.mcpfabric.bridge.RpcContext;
import dev.mcpfabric.bridge.RpcException;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.bossevents.CustomBossEvent;
import net.minecraft.world.BossEvent;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.util.Arrays;

/** No player lists, free-form titles, chat components or scores of actual players cross the bridge. */
final class AdminDisplays {
	private AdminDisplays() {}

	static JsonObject objectives(MinecraftServer server, RpcContext ctx) throws RpcException {
		AdminInput.keys(ctx, "prefix", "limit", "offset");
		return AdminInput.page(ctx, "objectives", server.getScoreboard().getObjectives().stream()
				.filter(o -> AdminInput.OBJECTIVE.matcher(o.getName()).matches()).map(AdminDisplays::objective));
	}

	private static JsonObject objective(Objective objective) {
		JsonObject out = AdminInput.id(objective.getName());
		out.addProperty("dummy", objective.getCriteria() == ObjectiveCriteria.DUMMY);
		out.addProperty("readOnly", objective.getCriteria().isReadOnly());
		return out;
	}

	static JsonObject score(MinecraftServer server, RpcContext ctx) throws RpcException {
		AdminInput.keys(ctx, "objective", "holder");
		var board = server.getScoreboard();
		var target = board.getObjective(AdminInput.objective(ctx));
		if (target == null) throw RpcException.notFound("No such objective.");
		String name = AdminInput.holder(ctx);
		var score = board.getPlayerScoreInfo(ScoreHolder.forNameOnly(name), target);
		JsonObject out = objective(target);
		out.addProperty("holder", name);
		out.addProperty("present", score != null);
		if (score != null) out.addProperty("value", score.value());
		return out;
	}

	static JsonObject editScoreboard(MinecraftServer server, RpcContext ctx) throws RpcException {
		var board = server.getScoreboard();
		String id = AdminInput.objective(ctx);
		String action = AdminInput.text(ctx, "action");
		var target = board.getObjective(id);
		if ("create".equals(action)) {
			AdminInput.keys(ctx, "action", "objective");
			if (target != null) throw RpcException.badRequest("Objective already exists.");
			var dummy = ObjectiveCriteria.DUMMY;
			return objective(board.addObjective(id, dummy, Component.literal(id), dummy.getDefaultRenderType(), false, null));
		}
		if (target == null) throw RpcException.notFound("No such objective.");
		if (target.getCriteria() != ObjectiveCriteria.DUMMY) throw RpcException.badRequest("Only dummy objectives can be edited.");
		JsonObject out = objective(target);
		if ("remove".equals(action)) {
			AdminInput.keys(ctx, "action", "objective");
			board.removeObjective(target);
			out.addProperty("removed", true);
			return out;
		}
		String name = AdminInput.holder(ctx);
		var holder = ScoreHolder.forNameOnly(name);
		out.addProperty("holder", name);
		switch (action) {
			case "reset" -> {
				AdminInput.keys(ctx, "action", "objective", "holder");
				board.resetSinglePlayerScore(holder, target);
				out.addProperty("present", false);
			}
			case "set", "add" -> {
				AdminInput.keys(ctx, "action", "objective", "holder", "value");
				int value = AdminInput.number(ctx, "value");
				var existing = board.getPlayerScoreInfo(holder, target);
				if ("add".equals(action) && existing != null) {
					try {
						value = Math.addExact(existing.value(), value);
					} catch (ArithmeticException e) {
						throw RpcException.badRequest("Score exceeds the signed 32-bit range.");
					}
				}
				board.getOrCreatePlayerScore(holder, target).set(value);
				out.addProperty("present", true);
				out.addProperty("value", value);
			}
			default -> throw RpcException.badRequest("Unknown scoreboard action.");
		}
		return out;
	}

	static JsonObject bars(MinecraftServer server, RpcContext ctx) throws RpcException {
		AdminInput.keys(ctx, "prefix", "limit", "offset");
		var bars = server.getCustomBossEvents();
		return AdminInput.page(ctx, "bossbars", bars.getIds().stream()
				.filter(id -> AdminInput.validResource(id.toString())).map(id -> bar(id.toString(), bars.get(id))));
	}

	private static int value(CustomBossEvent event) {
		//? if <26.1 {
		return event.getValue();
		//?} else
		/*return event.value();*/
	}

	private static int max(CustomBossEvent event) {
		//? if <26.1 {
		return event.getMax();
		//?} else
		/*return event.max();*/
	}

	private static JsonObject bar(String id, CustomBossEvent event) {
		JsonObject out = AdminInput.id(id);
		out.addProperty("value", value(event));
		out.addProperty("max", max(event));
		out.addProperty("color", event.getColor().getName());
		out.addProperty("style", event.getOverlay().getName());
		out.addProperty("visible", event.isVisible());
		out.addProperty("onlineViewers", event.getPlayers().size());
		return out;
	}

	static JsonObject editBossbar(MinecraftServer server, RpcContext ctx) throws RpcException {
		String id = AdminInput.resource(ctx, "id");
		String action = AdminInput.text(ctx, "action");
		//? if <1.21.11 {
		var key = net.minecraft.resources.ResourceLocation.tryParse(id);
		//?} else
		/*var key = net.minecraft.resources.Identifier.tryParse(id);*/
		if (key == null) throw RpcException.badRequest("Invalid boss bar id.");
		var bars = server.getCustomBossEvents();
		CustomBossEvent event = bars.get(key);
		if ("create".equals(action)) {
			AdminInput.keys(ctx, "action", "id");
			if (event != null) throw RpcException.badRequest("Boss bar already exists.");
			//? if <26.1 {
			event = bars.create(key, Component.literal(id));
			//?} else
			/*event = bars.create(server.overworld().getRandom(), key, Component.literal(id));*/
			return bar(id, event);
		}
		if (event == null) throw RpcException.notFound("No such boss bar.");
		switch (action) {
			case "remove" -> {
				AdminInput.keys(ctx, "action", "id");
				event.removeAllPlayers();
				bars.remove(event);
				JsonObject out = AdminInput.id(id);
				out.addProperty("removed", true);
				return out;
			}
			case "show", "hide" -> {
				AdminInput.keys(ctx, "action", "id", "uuid");
				var player = server.getPlayerList().getPlayer(AdminInput.uuid(ctx));
				if (player == null) throw RpcException.notFound("The requested player is offline.");
				if ("show".equals(action)) event.addPlayer(player);
				else event.removePlayer(player);
			}
			case "set" -> update(ctx, event);
			default -> throw RpcException.badRequest("Unknown boss bar action.");
		}
		return bar(id, event);
	}

	private static void update(RpcContext ctx, CustomBossEvent event) throws RpcException {
		AdminInput.keys(ctx, "action", "id", "value", "max", "color", "style", "visible");
		if (ctx.params().size() == 2) throw RpcException.badRequest("Give at least one boss bar setting.");
		int value = ctx.has("value") ? AdminInput.number(ctx, "value") : value(event);
		int max = ctx.has("max") ? AdminInput.number(ctx, "max") : max(event);
		if (max < 1 || value < 0 || value > max) throw RpcException.badRequest("Use a positive max and a value from 0 to max.");
		boolean visible = ctx.has("visible") ? AdminInput.flag(ctx, "visible") : event.isVisible();
		String color = ctx.has("color") ? AdminInput.text(ctx, "color") : event.getColor().getName();
		String style = ctx.has("style") ? AdminInput.text(ctx, "style") : event.getOverlay().getName();
		var tint = Arrays.stream(BossEvent.BossBarColor.values()).filter(c -> c.getName().equals(color)).findFirst()
				.orElseThrow(() -> RpcException.badRequest("Unknown boss bar color."));
		var overlay = Arrays.stream(BossEvent.BossBarOverlay.values()).filter(s -> s.getName().equals(style)).findFirst()
				.orElseThrow(() -> RpcException.badRequest("Unknown boss bar style."));
		event.setMax(max);
		event.setValue(value);
		event.setColor(tint);
		event.setOverlay(overlay);
		event.setVisible(visible);
	}
}
