package dev.mcpfabric.client.handlers;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mcpfabric.bridge.Json;
import dev.mcpfabric.bridge.RpcRouter;
import dev.mcpfabric.bridge.RpcException;
import dev.mcpfabric.handlers.support.Gates;
import dev.mcpfabric.handlers.support.Takeover;
import dev.mcpfabric.client.BotController;
import dev.mcpfabric.client.ClientMc;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/** Movement and look control for the local player. */
public final class ControlHandlers {
	/** How long start_using_item waits for the use to start and survive the server's answer. */
	private static final long START_WAIT_MS = 1000;
	private static final long START_POLL_MS = 50;
	/** Consecutive polls the use must hold (about four ticks) to count as started. */
	private static final int START_HELD_POLLS = 4;

	private ControlHandlers() {}

	public static void register(RpcRouter router) {
		router.register("control.setInput", ctx -> {
			Gates.playerControl();
			BotController.get().setMovement(
					ctx.optBoolean("forward"),
					ctx.optBoolean("back"),
					ctx.optBoolean("left"),
					ctx.optBoolean("right"),
					ctx.optBoolean("jump"),
					ctx.optBoolean("sneak"),
					ctx.optBoolean("sprint"));
			return Json.ok("input updated");
		});

		router.register("control.stop", ctx -> {
			BotController.get().stopAllMovement();
			return Json.ok("stopped");
		});

		router.register("control.sequence", ctx -> ClientMc.call(() -> {
			Gates.playerControl();
			if (!ctx.has("steps") || !ctx.params().get("steps").isJsonArray()) {
				throw RpcException.badRequest("Param 'steps' must be an array of steps.");
			}
			JsonArray arr = ctx.params().getAsJsonArray("steps");
			if (arr.isEmpty()) {
				throw RpcException.badRequest("Param 'steps' must not be empty.");
			}
			List<BotController.SeqStep> steps = new ArrayList<>();
			for (int i = 0; i < arr.size(); i++) {
				JsonElement e = arr.get(i);
				if (!e.isJsonObject()) {
					throw RpcException.badRequest("Param 'steps[" + i + "]' must be an object.");
				}
				JsonObject s = e.getAsJsonObject();
				boolean hasWait = s.has("waitTicks") && !s.get("waitTicks").isJsonNull();
				boolean hasInput = s.has("input") && !s.get("input").isJsonNull();
				if (hasWait == hasInput) {
					throw RpcException.badRequest("Param 'steps[" + i + "]' must have exactly one of 'waitTicks' or 'input'.");
				}
				if (hasWait) {
					JsonElement w = s.get("waitTicks");
					if (!w.isJsonPrimitive() || !w.getAsJsonPrimitive().isNumber()) {
						throw RpcException.badRequest("Param 'steps[" + i + "].waitTicks' must be an integer.");
					}
					double d = w.getAsDouble();
					if (d != Math.rint(d) || d < 1 || d > BotController.SEQ_MAX_WAIT_TICKS) {
						throw RpcException.badRequest("Param 'steps[" + i + "].waitTicks' must be 1.." + BotController.SEQ_MAX_WAIT_TICKS + ".");
					}
					steps.add(new BotController.SeqStep(null, null, (int) d));
					continue;
				}
				JsonElement in = s.get("input");
				if (!in.isJsonPrimitive() || !in.getAsJsonPrimitive().isString()) {
					throw RpcException.badRequest("Param 'steps[" + i + "].input' must be a string.");
				}
				String input = in.getAsString();
				if (!BotController.SEQUENCE_INPUTS.contains(input)) {
					throw RpcException.badRequest("Param 'steps[" + i + "].input' must be one of " + BotController.SEQUENCE_INPUTS + ".");
				}
				boolean hasTap = s.has("tap") && !s.get("tap").isJsonNull();
				boolean tap = false;
				if (hasTap) {
					JsonElement t = s.get("tap");
					if (!t.isJsonPrimitive() || !t.getAsJsonPrimitive().isBoolean()) {
						throw RpcException.badRequest("Param 'steps[" + i + "].tap' must be a boolean.");
					}
					tap = t.getAsBoolean();
				}
				boolean hasDown = s.has("down") && !s.get("down").isJsonNull();
				if (tap == hasDown) {
					throw RpcException.badRequest("Param 'steps[" + i + "]' must have exactly one of 'down' or 'tap'.");
				}
				if (tap) {
					// A tap is down, two ticks, up: two full input samples, so the game
					// cannot miss it the way a sub-tick OS-level press is missed.
					steps.add(new BotController.SeqStep(input, true, 0));
					steps.add(new BotController.SeqStep(null, null, 2));
					steps.add(new BotController.SeqStep(input, false, 0));
				} else {
					JsonElement dn = s.get("down");
					if (!dn.isJsonPrimitive() || !dn.getAsJsonPrimitive().isBoolean()) {
						throw RpcException.badRequest("Param 'steps[" + i + "].down' must be a boolean.");
					}
					steps.add(new BotController.SeqStep(input, dn.getAsBoolean(), 0));
				}
			}
			if (steps.size() > BotController.SEQ_MAX_STEPS) {
				throw RpcException.badRequest("Param 'steps' expands to at most " + BotController.SEQ_MAX_STEPS + " steps.");
			}
			int timeoutTicks = ctx.optInt("timeoutTicks", 200);
			if (timeoutTicks < 1 || timeoutTicks > BotController.SEQ_MAX_TIMEOUT_TICKS) {
				throw RpcException.badRequest("Param 'timeoutTicks' must be 1.." + BotController.SEQ_MAX_TIMEOUT_TICKS + ".");
			}
			BotController.get().startSequence(steps, timeoutTicks);
			return BotController.get().sequenceStatusJson();
		}));

		router.register("control.sequenceStatus", ctx -> ClientMc.call(() -> {
			Gates.playerControl();
			return BotController.get().sequenceStatusJson();
		}));

		router.register("control.jumpOnce", ctx -> {
			Gates.playerControl();
			BotController.get().jumpOnce();
			return Json.ok("jump");
		});

		router.register("control.look", ctx -> ClientMc.call(() -> {
			Gates.playerControl();
			LocalPlayer p = ClientMc.player();
			float yaw = p.getYRot();
			float pitch = p.getXRot();
			if (ctx.has("yaw")) yaw = (float) ctx.getDouble("yaw");
			if (ctx.has("pitch")) pitch = (float) ctx.getDouble("pitch");
			if (ctx.has("deltaYaw")) yaw += (float) ctx.getDouble("deltaYaw");
			if (ctx.has("deltaPitch")) pitch += (float) ctx.getDouble("deltaPitch");
			pitch = Math.clamp(pitch, -90.0F, 90.0F);
			applyLook(p, yaw, pitch);
			return look(p);
		}));

		router.register("control.lookAt", ctx -> ClientMc.call(() -> {
			Gates.playerControl();
			LocalPlayer p = ClientMc.player();
			double dx = ctx.getDouble("x") - p.getX();
			double dy = ctx.getDouble("y") - p.getEyeY();
			double dz = ctx.getDouble("z") - p.getZ();
			double horiz = Math.sqrt(dx * dx + dz * dz);
			float yaw = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
			float pitch = (float) (-(Mth.atan2(dy, horiz) * (180.0 / Math.PI)));
			applyLook(p, yaw, Math.clamp(pitch, -90.0F, 90.0F));
			return look(p);
		}));

		router.register("control.startUsing", ctx -> {
			// Gate and press together on the client thread, so a pause cannot slip in between.
			ClientMc.call(() -> {
				Gates.playerControl();
				// Hold through the tick loop, not a one-shot setDown: the client re-derives key
				// state from the physical keyboard and drops a lone setDown within ~100 ms when
				// the window is focused. BotController re-asserts the key every tick until
				// stopUsing.
				BotController.get().startUseHold();
				ClientMc.mc().options.keyUse.setDown(true);
				return null;
			});
			// Holding the key only asks for the use: the game starts it on a later tick, and the server
			// (or a plugin on it) can refuse or cancel it, which the client learns a few ticks after.
			// So report what happened rather than that the key is down.
			long deadline = System.nanoTime() + START_WAIT_MS * 1_000_000L;
			int held = 0;
			while (held < START_HELD_POLLS && System.nanoTime() < deadline) {
				pause(START_POLL_MS);
				// Pausing hands the use key and the item in use to the player: stop watching.
				held = ClientMc.call(() -> {
					Gates.notPaused();
					return ClientMc.player().isUsingItem();
				}) ? held + 1 : 0;
			}
			if (held > 0) return Json.ok("using");
			ClientMc.call(() -> {
				// Do not leave the key held for nothing; once paused, the key is the player's.
				if (!Takeover.paused()) {
					BotController.get().stopUseHold();
					ClientMc.mc().options.keyUse.setDown(false);
				}
				return null;
			});
			JsonObject o = new JsonObject();
			o.addProperty("ok", false);
			o.addProperty("result", "NOT_STARTED");
			o.addProperty("note", "The held item did not start being used (it has no hold action, or the server cancelled the use); the use key was released.");
			return o;
		});

		router.register("control.stopUsing", ctx -> ClientMc.call(() -> {
			// Gated: releasing fires a drawn bow or crossbow charge, and while the AI is paused the
			// use key and the item in use are the player's (pausing already let go of them).
			Gates.playerControl();
			BotController.get().stopUseHold();
			ClientMc.mc().options.keyUse.setDown(false);
			LocalPlayer p = ClientMc.player();
			if (!p.isUsingItem()) return Json.ok("not using an item");
			// Let go like the use key does: the game mode finishes the use and tells the server, so a
			// bow looses its arrow. stopUsingItem() would cancel the use and discard the draw.
			ClientMc.gameMode().releaseUsingItem(p);
			return Json.ok("released");
		}));
	}

	private static void pause(long ms) throws RpcException {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new RpcException("interrupted", "Interrupted while waiting for the item use to start.");
		}
	}

	private static void applyLook(LocalPlayer p, float yaw, float pitch) {
		p.setYRot(yaw);
		p.setXRot(pitch);
		p.setYHeadRot(yaw);
		p.setYBodyRot(yaw);
	}

	private static JsonObject look(LocalPlayer p) {
		JsonObject o = new JsonObject();
		o.addProperty("yaw", p.getYRot());
		o.addProperty("pitch", p.getXRot());
		return o;
	}
}
