package dev.mcpfabric.handlers;

import com.google.gson.JsonParser;
import dev.mcpfabric.bridge.RpcContext;
import dev.mcpfabric.bridge.RpcException;
import org.junit.jupiter.api.Test;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class AdminInputTest {
	private static RpcContext input(String json) {
		return new RpcContext("admin.test", JsonParser.parseString(json).getAsJsonObject());
	}

	@Test
	void useMachineIdsOnly() throws Exception {
		assertTrue(AdminInput.validResource("foo:chests/temple"));
		for (String id : new String[]{"@a", "minecraft:", ":desert", "minecraft:desert ", "a:b\n", "custom:a {}", "x:" + "x".repeat(191)}) {
			assertFalse(AdminInput.validResource(id));
		}
		assertEquals("#round", AdminInput.holder(input("{\"holder\":\"#round\"}")));
		for (String name : new String[]{"Steve", "@a", "*", "#", "#p run", "#p{}"}) {
			assertThrows(RpcException.class, () -> AdminInput.holder(input("{\"holder\":\"" + name + "\"}")));
		}
		assertThrows(RpcException.class, () -> AdminInput.objective(input("{\"objective\":\"foo bar\"}")));
		assertThrows(RpcException.class, () -> AdminInput.uuid(input("{\"uuid\":\"0-0-0-0-0\"}")));
		assertThrows(RpcException.class, () -> AdminInput.uuid(input("{\"uuid\":\"@p\"}")));
		assertEquals("0f8fad5b-d9cb-469f-a165-70867728950e",
				AdminInput.uuid(input("{\"uuid\":\"0f8fad5b-d9cb-469f-a165-70867728950e\"}")).toString());
	}

	@Test
	void lootRunsAtTheRequestedPlayerAndGivesOnlyToSelf() throws Exception {
		String id = "0f8fad5b-d9cb-469f-a165-70867728950e";
		String json = """
				{"uuid":"%s","table":"minecraft:chests/spawn_bonus_chest"}
				""".formatted(id);
		var grant = AdminInput.lootGrant(input(json));
		assertEquals("execute as " + id + " at @s run loot give @s loot minecraft:chests/spawn_bonus_chest", grant.command());
		assertThrows(RpcException.class, () -> AdminInput.lootGrant(input(json.replace(id, "@a"))));
		assertThrows(RpcException.class, () -> AdminInput.lootGrant(input(json.replace("chests/", "invalid argument/"))));
	}

	@Test
	void typedMobFlagsExcludeOtherFieldsAndRawTags() throws Exception {
		for (String field : new String[]{"NoAI", "Silent", "Glowing", "NoGravity"}) {
			var ctx = input("{\"field\":\"" + field + "\",\"value\":true}");
			assertEquals(field, AdminInput.nbtField(ctx));
			assertTrue(AdminInput.flag(ctx, "value"));
		}
		for (String other : new String[]{"Inventory", "Tags", "CustomName", "Command", "UUID", "Pos[0]", "Silent.foo"}) {
			assertThrows(RpcException.class, () -> AdminInput.nbtField(input("{\"field\":\"" + other + "\"}")));
		}
		for (String value : new String[]{"null", "\"true\"", "\"1b\"", "1", "{}", "[]"}) {
			assertThrows(RpcException.class, () -> AdminInput.flag(input("{\"value\":" + value + "}"), "value"));
		}
		assertThrows(RpcException.class, () -> AdminInput.keys(input("{\"value\":false,\"nbt\":\"{}\"}"), "value"));
		assertThrows(RpcException.class, () -> AdminInput.keys(input("{\"value\":null}"), "value"));
		assertThrows(RpcException.class, () -> AdminInput.number(input("{\"value\":\"1\"}"), "value"));
		assertThrows(RpcException.class, () -> AdminInput.text(input("{\"value\":1}"), "value"));
	}

	@Test
	void alignNegativeAndPositiveCoordinatesToStoredBiomeCells() throws Exception {
		String negative = """
				{"from":{"x":-1,"y":63,"z":3},"to":{"x":-4,"y":60,"z":0}}
				""";
		assertEquals(new RegionBox(-4, 60, 0, 4, 4, 4), AdminInput.biomeBox(input(negative), 4));
		assertThrows(RpcException.class, () -> AdminInput.biomeBox(input(negative.replace("-4", "-3")), 4));
		assertThrows(RpcException.class, () -> AdminInput.biomeBox(input(negative.replace("63", "64")), 4));
		assertThrows(RpcException.class, () -> AdminInput.biomeBox(input("""
				{"from":{"x":0,"y":0,"z":0},"to":{"x":31,"y":31,"z":35}}
				"""), 4));
		assertEquals(3, AdminInput.biomeBox(input(negative.replace("-4", "-3")), 1).width());
	}

	@Test
	void pageFiltersSortsAndResumes() throws Exception {
		var result = AdminInput.page(input("{\"prefix\":\"a\",\"limit\":1,\"offset\":1}"), "results",
				Stream.of("b", "ab", "ac", "aa").map(AdminInput::id));
		assertEquals(2, result.get("nextOffset").getAsInt());
		assertEquals("ab", result.getAsJsonArray("results").get(0).getAsJsonObject().get("id").getAsString());
		var last = AdminInput.page(input("{\"limit\":1}"), "results", Stream.of(AdminInput.id("only")));
		assertFalse(last.get("truncated").getAsBoolean());
		assertFalse(last.has("nextOffset"));
		assertThrows(RpcException.class, () -> AdminInput.page(input("{\"limit\":257}"), "test", Stream.empty()));
		assertThrows(RpcException.class, () -> AdminInput.page(input("{\"offset\":-1}"), "test", Stream.empty()));
	}
}
