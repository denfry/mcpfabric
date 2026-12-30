package dev.mcpfabric.handlers.support;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApprovalsTest {
	private static JsonObject json(String s) {
		return JsonParser.parseString(s).getAsJsonObject();
	}

	@Test
	void groupsCoverCommandsWorldEditsAndPlayerAdmin() {
		assertEquals("command", Approvals.groupOf("command.run", json("{\"command\":\"kill @e\"}")));
		assertEquals("command", Approvals.groupOf("chat.send", json("{\"message\":\"/op Steve\"}")));
		assertNull(Approvals.groupOf("chat.send", json("{\"message\":\"hello\"}")));
		assertEquals("world_write", Approvals.groupOf("world.fill", json("{}")));
		for (String method : new String[]{"fillBatch", "replaceBlocks", "cloneRegion", "applyBuild", "undoBuild"}) {
			assertEquals("world_write", Approvals.groupOf("world." + method, json("{}")));
		}
		assertNull(Approvals.groupOf("world.previewBuild", json("{}")));
		assertNull(Approvals.groupOf("world.cancelBuild", json("{}")));
		assertEquals("players_admin", Approvals.groupOf("players.kick", json("{}")));
		assertNull(Approvals.groupOf("control.look", json("{}")));
		assertEquals("command", Approvals.groupOf("dev.tick", json("{\"action\":\"freeze\"}")));
		assertNull(Approvals.groupOf("dev.tick", json("{\"action\":\"query\"}")));
		assertNull(Approvals.groupOf("dev.tick", json("{}")));
		assertEquals("command", Approvals.groupOf("dev.tick", json("{\"action\":\"SPRINT\"}")));
		for (String g : new String[] {"command", "world_write", "players_admin"}) assertTrue(Approvals.GROUPS.contains(g));
	}

	@Test
	void everyApplicableAdminApprovalGroupWorksIndependently() {
		for (String action : List.of("editScoreboard", "editBossbar", "setDatapack", "grantLoot", "fillBiome", "setMobNbt")) {
			String method = "admin." + action;
			assertEquals("command", Approvals.requiredGroup(method, null, List.of("command")));
			assertNull(Approvals.requiredGroup(method, null, List.of()));
		}
		for (String action : List.of("grantLoot", "fillBiome", "setMobNbt")) {
			assertEquals("world_write", Approvals.requiredGroup("admin." + action, null, List.of("world_write")));
		}
		assertEquals("players_admin", Approvals.requiredGroup("admin.grantLoot", null, List.of("players_admin")));
		assertNull(Approvals.requiredGroup("admin.listDatapacks", null, List.copyOf(Approvals.GROUPS)));
		assertNull(Approvals.requiredGroup("world.previewTerrain", null, List.copyOf(Approvals.GROUPS)));
	}

	@Test
	void theSummaryShowsTheCommandAndCannotBeDisguised() {
		assertEquals("/kill @e", Approvals.summary("command.run", json("{\"command\":\"kill @e\"}")));
		assertEquals("/op Steve", Approvals.summary("chat.send", json("{\"message\":\"/op Steve\"}")));
		// The formatting code sign and the newline are dropped, so the text cannot pretend to be something else.
		assertEquals("/say hikclick", Approvals.summary("command.run", json("{\"command\":\"say hi\\u00a7kclick\\n\"}")));
		String longCmd = "say " + "x".repeat(400);
		assertEquals(163, Approvals.summary("command.run", json("{\"command\":\"" + longCmd + "\"}")).length());
		assertTrue(Approvals.summary("players.kick", json("{\"player\":\"Alex\"}")).startsWith("players.kick {\"player\":\"Alex\"}"));
	}

	@Test
	void answeringWithoutAnythingWaitingReturnsNull() {
		assertNull(Approvals.answer(0, true));
		assertNull(Approvals.answer(99, false));
		Approvals.denyAll();
		assertTrue(Approvals.pending().isEmpty());
	}
}
