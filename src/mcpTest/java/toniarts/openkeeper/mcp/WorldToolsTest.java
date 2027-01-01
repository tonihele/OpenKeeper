/*
 * Copyright (C) 2014-2026 OpenKeeper
 *
 * OpenKeeper is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * OpenKeeper is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with OpenKeeper.  If not, see <http://www.gnu.org/licenses/>.
 */
package toniarts.openkeeper.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Each tool through the dispatcher, on the default world
 */
class WorldToolsTest {

    private final McpJsonMapper json = McpWorldServer.jsonMapper();
    private WorldTools tools;

    @BeforeEach
    void setUp() {
        tools = new WorldTools(json);
    }

    // ------------------------------------------------------------ helpers
    private McpSchema.CallToolResult raw(String name, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return tools.call(name, arguments);
    }

    private static String text(McpSchema.CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }

    private Map<String, Object> ok(String name, Object... keysAndValues) {
        McpSchema.CallToolResult result = raw(name, keysAndValues);
        assertFalse(result.isError(), () -> name + " failed: " + text(result));
        try {
            return json.readValue(text(result), new TypeRef<Map<String, Object>>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private String error(String name, Object... keysAndValues) {
        McpSchema.CallToolResult result = raw(name, keysAndValues);
        assertTrue(result.isError(), () -> name + " should fail: " + text(result));
        return text(result);
    }

    @SuppressWarnings("unchecked")
    private static <T> T get(Object map, String key) {
        return (T) ((Map<String, Object>) map).get(key);
    }

    private List<Map<String, Object>> creatures(Object... filter) {
        return get(ok("list_creatures", filter), "creatures");
    }

    private int creatureId(String type, int owner) {
        return creatures("owner", owner).stream().filter(c -> c.get("type").equals(type))
                .map(c -> ((Number) c.get("id")).intValue()).findFirst().orElseThrow();
    }

    // ------------------------------------------------------------ the tools
    @Test
    void theToolsHaveSchemas() {
        List<McpSchema.Tool> definitions = tools.definitions();
        assertEquals(List.of("new_world", "reset", "step", "world_summary", "list_creatures", "creature_info", "tile_info",
                "spawn_creature", "drop_creature", "build_room"), definitions.stream().map(McpSchema.Tool::name).limit(10).toList());
        assertEquals(List.of("load_level", "level_step", "level_status", "level_summary", "level_creatures", "level_map", "level_loose_gold", "level_boxes", "level_tile", "level_attacks", "level_research", "level_tasks", "level_compare_strength", "level_can_dig", "level_dig_path", "level_line_of_sight", "level_portal_creatures", "level_available", "level_room_forecast", "level_tag_tiles",
                "level_build_room", "level_pick_up", "level_drop", "level_move_creature", "level_open_box", "level_drop_gold", "level_drop_chicken", "level_drop_all", "level_gather_fighters", "level_dismiss", "level_slap", "level_camera", "level_pause", "level_resume", "level_call_to_arms", "level_cancel_call_to_arms", "level_cast_spell", "level_place_door", "level_place_trap", "level_sell", "level_lock_door", "level_prison_intake", "level_wait", "level_events", "level_heal_fighters", "level_thunderbolt", "level_lightning_guard", "level_orders", "level_possess", "level_possessed", "level_release", "level_possessed_walk", "level_possessed_attack", "level_possessed_cast"),
                definitions.stream().map(McpSchema.Tool::name).skip(10).toList());
        for (McpSchema.Tool tool : definitions) {
            assertEquals("object", tool.inputSchema().get("type"));
            assertEquals(false, tool.inputSchema().get("additionalProperties"));
            assertFalse(tool.description().isBlank());
        }
        assertEquals(definitions.size(), tools.specifications().size());
    }

    @Test
    void newWorld() {
        Map<String, Object> world = ok("new_world");
        assertEquals(Map.of("width", 32, "height", 24), world.get("map"));
        assertEquals(1, world.get("seed"));
        List<Map<String, Object>> keepers = get(world, "keepers");
        assertEquals(2, keepers.size());
        assertEquals(Map.of("id", 3, "role", "keeper", "gold", 5000, "mana", 0, "creatures", 7), keepers.get(0));
        assertEquals(4, keepers.get(1).get("id"));
        List<Map<String, Object>> rooms = get(world, "rooms");
        List<Object> types = rooms.stream().map(r -> r.get("type")).toList();
        for (String type : List.of("Treasury", "Lair", "Hatchery", "Library", "Training Room", "Work Shop", "Prison",
                "Torture Chamber", "Graveyard", "Casino")) {
            assertTrue(types.contains(type), type);
        }
        Map<String, Object> treasury = rooms.get(0);
        assertEquals("Treasury", treasury.get("type"));
        assertEquals(9, treasury.get("tiles"));
        assertEquals(List.of(2, 2, 4, 4), treasury.get("bounds"));
        assertEquals("5000/9000", get(treasury.get("use"), "gold"));
        assertEquals(List.of("Goblin", "Imp", "Troll", "Warlock"), world.get("creatureTypes"));
        assertEquals(10, ((List<?>) world.get("roomTypes")).size());
    }

    @Test
    void newWorldTakesASeedAndASize() {
        Map<String, Object> world = ok("new_world", "seed", 42, "width", 12, "height", 10);
        assertEquals(42, world.get("seed"));
        assertEquals(Map.of("width", 12, "height", 10), world.get("map"));
        // reset keeps them
        ok("step", "ticks", 8);
        Map<String, Object> reset = ok("reset");
        assertEquals(42, reset.get("seed"));
        assertEquals(Map.of("width", 12, "height", 10), reset.get("map"));
        assertEquals(0.0, ((Number) ok("world_summary").get("time")).doubleValue());
    }

    @Test
    void newWorldChecksItsArguments() {
        assertTrue(error("new_world", "width", 8).contains("'width' must be from 9 to 64"));
        assertTrue(error("new_world", "height", 65).contains("'height' must be from 9 to 64"));
        assertTrue(error("new_world", "seed", 1.5).contains("whole number"));
        assertTrue(error("new_world", "seed", "x").contains("whole number"));
        assertTrue(error("new_world", "size", 3).contains("unknown argument 'size'"));
        assertTrue(error("reset", "seed", 3).contains("this tool takes none"));
        // A whole number in any form is fine
        assertEquals(7, ok("new_world", "seed", 7.0).get("seed"));
        assertEquals(8, ok("new_world", "seed", 8L).get("seed"));
        assertEquals(9, ok("new_world", "seed", new java.math.BigInteger("9")).get("seed"));
        assertTrue(error("new_world", "seed", new java.math.BigInteger("99999999999999999999")).contains("whole number"));
    }

    @Test
    void step() {
        ok("new_world");
        Map<String, Object> step = ok("step", "ticks", 100);
        assertEquals(100, step.get("ticks"));
        assertEquals(25.0, ((Number) step.get("elapsed")).doubleValue());
        assertEquals(25.0, ((Number) step.get("time")).doubleValue());
        assertTrue(step.get("events") instanceof Map);
        assertNull(step.get("capped"));
        assertNull(step.get("errors"));

        step = ok("step", "seconds", 2.5);
        assertEquals(10, step.get("ticks"));
        assertEquals(27.5, ((Number) step.get("time")).doubleValue());

        assertEquals(1, ok("step").get("ticks"));
        assertEquals(1, ok("step", "seconds", 0.01).get("ticks"));
    }

    @Test
    void stepIsCapped() {
        Map<String, Object> step = ok("step", "ticks", WorldTools.MAX_STEP_TICKS + 1);
        assertEquals(WorldTools.MAX_STEP_TICKS, step.get("ticks"));
        assertEquals(true, step.get("capped"));
    }

    @Test
    void stepChecksItsArguments() {
        assertTrue(error("step", "ticks", 0).contains("'ticks' must be from 1"));
        assertTrue(error("step", "seconds", -1).contains("'seconds' must be from 0"));
        assertTrue(error("step", "seconds", "soon").contains("'seconds' must be a number"));
        assertTrue(error("step", "ticks", 1, "seconds", 1).contains("not both"));
    }

    @Test
    void stepReportsTheEventsOfTheStep() {
        int goblin = creatureId("Goblin", 3);
        ok("drop_creature", "id", goblin, "x", 7, "y", 3);
        Map<String, Integer> events = get(ok("step", "ticks", 20), "events");
        assertEquals(1, events.get("CREATURE_LAND"));
        assertTrue(((Map<?, ?>) ok("step", "ticks", 1).get("events")).isEmpty());
    }

    @Test
    void worldSummary() {
        ok("step", "ticks", 40);
        Map<String, Object> summary = ok("world_summary");
        assertEquals(10.0, ((Number) summary.get("time")).doubleValue());
        assertEquals(40, summary.get("ticks"));
        List<Map<String, Object>> keepers = get(summary, "keepers");
        assertEquals(5000, keepers.get(0).get("gold"));
        assertEquals(4000, keepers.get(1).get("gold"));
        assertEquals(3, keepers.get(1).get("creatures"));
        List<Map<String, Object>> rooms = get(summary, "rooms");
        assertEquals(12, rooms.size());
        assertTrue(rooms.stream().anyMatch(r -> r.get("owner").equals(4) && r.get("type").equals("Lair")));
        assertNull(summary.get("errors"));
    }

    @Test
    void listCreatures() {
        Map<String, Object> all = ok("list_creatures");
        assertEquals(10, all.get("count"));
        List<Map<String, Object>> rival = creatures("owner", 4);
        assertEquals(3, rival.size());
        Map<String, Object> imp = rival.get(0);
        assertEquals("Imp", imp.get("type"));
        assertEquals(4, imp.get("owner"));
        assertEquals(List.of(18, 21), imp.get("tile"));
        assertEquals("IDLE", imp.get("state"));
        assertEquals(100, imp.get("health"));
        assertEquals(0, imp.get("gold"));
        assertTrue(imp.containsKey("task"));
        assertEquals(0, ok("list_creatures", "owner", 2).get("count"));

        // The imps go to work
        ok("step", "ticks", 40);
        assertTrue(creatures("owner", 3).stream().anyMatch(c -> c.get("task") != null && c.get("task").toString().startsWith("CLAIM_WALL@")));
    }

    @Test
    void creatureInfo() {
        int troll = creatureId("Troll", 3);
        Map<String, Object> info = ok("creature_info", "id", troll);
        assertEquals(troll, info.get("id"));
        assertEquals("Troll", info.get("type"));
        assertEquals(false, info.get("worker"));
        assertEquals(1, info.get("level"));
        assertEquals(0, info.get("experience"));
        assertEquals(100, info.get("maxHealth"));
        assertEquals(1000, info.get("maxGold"));
        assertEquals(false, info.get("inHand"));
        assertEquals(2, ((List<?>) info.get("position")).size());
        assertTrue(info.containsKey("room"));

        assertTrue(error("creature_info", "id", 1).contains("no creature with id 1"));
        assertTrue(error("creature_info").contains("missing argument 'id'"));
        assertTrue(error("creature_info", "id", -1).contains("'id' must be from 0"));
    }

    @Test
    void theCreaturesDoNotLevelUpOnTheirOwn() {
        ok("step", "ticks", 40);
        for (Map<String, Object> creature : creatures()) {
            assertEquals(1, ok("creature_info", "id", creature.get("id")).get("level"));
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void tileInfo() {
        // The things on the tiles are known as of the last tick
        ok("step", "ticks", 1);
        Map<String, Object> treasury = ok("tile_info", "x", 3, "y", 3);
        assertEquals(List.of(3, 3), treasury.get("tile"));
        assertEquals("Treasury", treasury.get("terrain"));
        assertEquals(false, treasury.get("solid"));
        assertEquals(3, treasury.get("owner"));
        assertEquals("Treasury", get(treasury.get("room"), "type"));
        List<Map<String, Object>> entities = get(treasury, "entities");
        assertEquals(Map.of("id", entities.get(0).get("id"), "kind", "object", "type", "gold", "gold", 1000, "owner", 3), entities.get(0));

        Map<String, Object> rock = ok("tile_info", "x", 0, "y", 0);
        assertEquals("Earth", rock.get("terrain"));
        assertEquals(true, rock.get("solid"));
        assertNull(rock.get("room"));

        Map<String, Object> imp = creatures("owner", 4).get(0);
        List<Integer> tile = get(imp, "tile");
        Map<String, Object> withImp = ok("tile_info", "x", tile.get(0), "y", tile.get(1));
        Map<String, Object> entity = ((List<Map<String, Object>>) get(withImp, "entities")).get(0);
        assertEquals("creature", entity.get("kind"));
        assertEquals("Imp", entity.get("type"));
        assertEquals(4, entity.get("owner"));

        // The room furniture
        Map<String, Object> prison = ((List<Map<String, Object>>) get(ok("world_summary"), "rooms")).stream()
                .filter(r -> r.get("type").equals("Prison")).findFirst().orElseThrow();
        List<Integer> bounds = get(prison, "bounds");
        boolean furniture = false;
        for (int x = bounds.get(0); x <= bounds.get(2); x++) {
            for (int y = bounds.get(1); y <= bounds.get(3); y++) {
                List<Map<String, Object>> things = get(ok("tile_info", "x", x, "y", y), "entities");
                furniture |= things.stream().anyMatch(t -> t.get("kind").equals("object"));
            }
        }
        assertTrue(furniture, "the prison has its door");

        assertTrue(error("tile_info", "x", 32, "y", 0).contains("'x' must be from 0 to 31"));
        assertTrue(error("tile_info", "x", 0).contains("missing argument 'y'"));
    }

    @Test
    void spawnCreature() {
        Map<String, Object> goblin = ok("spawn_creature", "type", "goblin", "owner", 3, "x", 12, "y", 20);
        assertEquals("Goblin", goblin.get("type"));
        assertEquals(3, goblin.get("owner"));
        assertEquals(List.of(12, 20), goblin.get("tile"));
        assertEquals(1, goblin.get("level"));
        assertEquals(11, ok("list_creatures").get("count"));
        ok("step", "ticks", 4);
        assertNotEquals(null, ok("creature_info", "id", goblin.get("id")).get("state"));

        assertTrue(error("spawn_creature", "type", "Dragon", "owner", 3, "x", 12, "y", 20).contains("unknown creature type 'Dragon'"));
        assertTrue(error("spawn_creature", "type", "Imp", "owner", 3, "x", 0, "y", 0).contains("is solid (Earth)"));
        assertTrue(error("spawn_creature", "type", "Imp", "owner", 1, "x", 12, "y", 20).contains("'owner' must be a keeper"));
        assertTrue(error("spawn_creature", "type", " ", "owner", 3, "x", 12, "y", 20).contains("non-empty string"));
        assertTrue(error("spawn_creature", "type", 5, "owner", 3, "x", 12, "y", 20).contains("non-empty string"));
        assertTrue(error("spawn_creature", "owner", 3, "x", 12, "y", 20).contains("missing argument 'type'"));
    }

    @Test
    void dropCreature() {
        int goblin = creatureId("Goblin", 3);
        Map<String, Object> dropped = ok("drop_creature", "id", goblin, "x", 7, "y", 3);
        assertEquals(List.of(7, 3), dropped.get("tile"));
        assertEquals("Lair", dropped.get("room"));
        assertEquals(false, dropped.get("inHand"));

        // Not on the rival's land, not on rock, not the rival's creature
        assertTrue(error("drop_creature", "id", goblin, "x", 20, "y", 3).contains("can't drop there"));
        assertTrue(error("drop_creature", "id", goblin, "x", 0, "y", 3).contains("can't drop there"));
        int rivalGoblin = creatureId("Goblin", 4);
        assertTrue(error("drop_creature", "id", rivalGoblin, "x", 7, "y", 3).contains("can't drop there"));
        assertTrue(error("drop_creature", "id", 1, "x", 7, "y", 3).contains("no creature with id 1"));
        assertTrue(error("drop_creature", "id", goblin, "x", 99, "y", 3).contains("'x' must be from 0 to 31"));
    }

    @Test
    void theRivalDropsItsOwnCreatures() {
        int rivalGoblin = creatureId("Goblin", 4);
        assertEquals(List.of(20, 10), ok("drop_creature", "id", rivalGoblin, "x", 20, "y", 10).get("tile"));
    }

    @Test
    void buildRoom() {
        Map<String, Object> built = ok("build_room", "type", "lair", "owner", 3, "x1", 11, "y1", 17, "x2", 10, "y2", 16);
        assertEquals(400, built.get("cost"));
        assertEquals(4600, built.get("gold"));
        Map<String, Object> room = get(built, "room");
        assertEquals("Lair", room.get("type"));
        assertEquals(3, room.get("owner"));
        assertEquals(4, room.get("tiles"));
        assertEquals(List.of(10, 16, 11, 17), room.get("bounds"));
        assertEquals("Lair", get(ok("tile_info", "x", 10, "y", 16).get("room"), "type"));

        assertTrue(error("build_room", "type", "Lair", "owner", 3, "x1", 10, "y1", 16, "x2", 10, "y2", 16).contains("own claimed floor"));
        assertTrue(error("build_room", "type", "Lair", "owner", 3, "x1", 20, "y1", 16, "x2", 20, "y2", 16).contains("own claimed floor"));
        assertTrue(error("build_room", "type", "Lair", "owner", 4, "x1", 17, "y1", 8, "x2", 26, "y2", 12).contains("not enough gold: 100 a tile, the keeper has 4000"));
        assertTrue(error("build_room", "type", "Temple", "owner", 3, "x1", 10, "y1", 16, "x2", 10, "y2", 16).contains("unknown room type 'Temple'"));
        assertTrue(error("build_room", "type", "Lair", "owner", 3, "x1", 10, "y1", 16, "x2", 10, "y2", 24).contains("'y2' must be from 0 to 23"));
    }

    @Test
    void unknownToolsAndNoArguments() {
        assertTrue(text(tools.call("fly", Map.of())).contains("unknown tool 'fly'"));
        assertTrue(tools.call("fly", Map.of()).isError());
        assertFalse(tools.call("world_summary", null).isError());
    }
}
