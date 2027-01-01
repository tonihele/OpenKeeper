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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jme3.math.Vector2f;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.RoomPlacementValidator;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Room;

/**
 * What the action tools do, the same for every source of a game: the headless world and the running game each
 * run these tests (see the subclasses), so the names, arguments and answers are the same. They play level 1 of the
 * user's Dungeon Keeper II files: dig the first seam, build a lair, move an imp.
 */
abstract class ActionToolsContract {

    static final long KEEPER = 3;
    /** The first seam of the tutorial, and the cave for the lair, as in RealLevelTest */
    static final int SEAM_X = 14;
    static final int SEAM_Y = 24;

    final McpJsonMapper json = McpWorldServer.jsonMapper();

    /** The tools to test, on the game of the test */
    abstract WorldTools tools();

    /** The game the tools work on, to ask the game's own validators what a tool is asked to say */
    abstract WorldSource source();

    /** The entities of the game, to put something on the map that a test needs */
    abstract EntityData entities();

    /** Lets the game run, without a tool: the headless world steps, the running game is ticked */
    abstract void run(int ticks);

    // ------------------------------------------------------------ helpers
    McpSchema.CallToolResult raw(String name, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return tools().call(name, arguments);
    }

    static String text(McpSchema.CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }

    Map<String, Object> ok(String name, Object... keysAndValues) {
        McpSchema.CallToolResult result = raw(name, keysAndValues);
        assertFalse(result.isError(), () -> name + " failed: " + text(result));
        try {
            return json.readValue(text(result), new TypeRef<Map<String, Object>>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    Map<String, Object> parse(McpSchema.CallToolResult result) {
        try {
            return json.readValue(text(result), new TypeRef<Map<String, Object>>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A tool error: an {@code isError} answer with the reason, never an exception */
    String error(String name, Object... keysAndValues) {
        McpSchema.CallToolResult result = raw(name, keysAndValues);
        assertTrue(result.isError(), () -> name + " should fail: " + text(result));
        return text(result);
    }

    @SuppressWarnings("unchecked")
    static <T> T get(Object map, String key) {
        return (T) ((Map<String, Object>) map).get(key);
    }

    List<Map<String, Object>> creatures(Object... filter) {
        return get(ok("level_creatures", filter), "creatures");
    }

    int gold() {
        List<Map<String, Object>> players = get(ok("level_status"), "players");
        return ((Number) players.stream().filter(p -> ((Number) p.get("id")).longValue() == KEEPER).findFirst().orElseThrow().get("gold")).intValue();
    }

    Map<String, Object> imp() {
        return creatures("owner", KEEPER).stream().filter(c -> c.get("type").equals("Imp") && c.get("tile") != null).findFirst().orElseThrow();
    }

    // ------------------------------------------------------------ the tools
    @Test
    void theActionToolsAreThere() {
        List<String> names = tools().definitions().stream().map(McpSchema.Tool::name).toList();
        assertTrue(names.containsAll(List.of("level_tag_tiles", "level_build_room", "level_pick_up", "level_drop", "level_slap", "level_wait")), names::toString);
        for (McpSchema.Tool tool : tools().definitions()) {
            assertEquals("object", tool.inputSchema().get("type"));
            assertEquals(false, tool.inputSchema().get("additionalProperties"));
            assertFalse(tool.description().isBlank(), tool.name());
        }
    }

    @Test
    void tagsAndUntagsARectangleLikeTheDigTool() {
        Map<String, Object> tagged = ok("level_tag_tiles", "x1", SEAM_X, "y1", SEAM_Y, "x2", SEAM_X, "y2", SEAM_Y);
        assertEquals(1, ((Number) tagged.get("tagged")).intValue());
        assertEquals(List.of(SEAM_X, SEAM_Y, SEAM_X, SEAM_Y), tagged.get("rectangle"));
        assertEquals(true, ok("level_tile", "x", SEAM_X, "y", SEAM_Y).get("tagged"));
        Map<String, Object> untagged = ok("level_tag_tiles", "x1", SEAM_X, "y1", SEAM_Y, "x2", SEAM_X, "y2", SEAM_Y, "tag", false);
        assertEquals(0, ((Number) untagged.get("tagged")).intValue());
        assertEquals(false, ok("level_tile", "x", SEAM_X, "y", SEAM_Y).get("tagged"));

        // The corners may come in any order
        int ordered = ((Number) ok("level_tag_tiles", "x1", 13, "y1", 23, "x2", 15, "y2", 25).get("tagged")).intValue();
        assertTrue(ordered > 0, "the rectangle around the first seam has tiles to dig");
        ok("level_tag_tiles", "x1", 13, "y1", 23, "x2", 15, "y2", 25, "tag", false);
        Map<String, Object> reversed = ok("level_tag_tiles", "x1", 15, "y1", 25, "x2", 13, "y2", 23);
        assertEquals(ordered, ((Number) reversed.get("tagged")).intValue());
        assertEquals(List.of(13, 23, 15, 25), reversed.get("rectangle"));
    }

    @Test
    void theArgumentsOfTheActionsAreChecked() {
        assertTrue(error("level_tag_tiles", "x1", 1, "y1", 1, "x2", 2).contains("missing argument 'y2'"));
        assertTrue(error("level_tag_tiles", "x1", 1, "y1", 1, "x2", 2, "y2", 100000).contains("'y2' must be from 0 to"));
        assertTrue(error("level_tag_tiles", "x1", 1, "y1", 1, "x2", 2, "y2", 2, "tag", "yes").contains("'tag' must be true or false"));
        assertTrue(error("level_pick_up", "id", -1).contains("'id' must be from 0"));
        assertTrue(error("level_pick_up", "id", 999999999).contains("no creature with id 999999999"));
        assertTrue(error("level_drop", "id", 999999999, "x", 1, "y", 1).contains("no creature"));
        assertTrue(error("level_build_room", "type", "Nothing", "x1", 1, "y1", 1, "x2", 2, "y2", 2).contains("unknown room type 'Nothing'"));
        assertTrue(error("level_wait").contains("give how long to wait"));
        assertTrue(error("level_wait", "ticks", 1, "seconds", 1).contains("either 'ticks' or 'seconds'"));
        assertTrue(error("level_wait", "ticks", 0).contains("'ticks' must be from 1"));
        assertTrue(error("level_wait", "ticks", 1, "untilUntagged", true).contains("missing argument 'x1'"));
        assertTrue(error("level_wait", "ticks", 1, "untilGold", -1).contains("'untilGold' must be from 0"));
        assertTrue(error("level_wait", "ticks", 1, "timeoutSeconds", 0).contains("'timeoutSeconds' must be from 1"));
        assertTrue(error("level_wait", "ticks", 1, "tag", true).contains("unknown argument 'tag'"));
    }

    @Test
    void theHandPicksAnImpUpAndDropsItOnItsOwnLand() {
        run(4);
        Map<String, Object> imp = imp();
        long id = ((Number) imp.get("id")).longValue();
        List<Number> at = get(imp, "tile");
        assertTrue(error("level_drop", "id", id, "x", at.get(0), "y", at.get(1)).contains("not in the hand"));

        Map<String, Object> picked = ok("level_pick_up", "id", id);
        assertEquals(true, picked.get("inHand"));
        assertEquals(id, ((Number) picked.get("id")).longValue());
        assertEquals(null, picked.get("tile"));
        assertTrue(error("level_pick_up", "id", id).contains("in the hand already"));
        // The creature stays in the hand while time runs
        run(4);
        assertEquals(true, creatures("owner", KEEPER).stream().filter(c -> ((Number) c.get("id")).longValue() == id).findFirst().orElseThrow().get("inHand"));

        // Rock is no place for it, its own land is
        assertTrue(error("level_drop", "id", id, "x", 0, "y", 0).contains("can't drop there"));
        Map<String, Object> dropped = ok("level_drop", "id", id, "x", at.get(0), "y", at.get(1));
        assertEquals(false, dropped.get("inHand"));
        assertEquals(at, dropped.get("tile"));
        assertTrue(error("level_drop", "id", id, "x", at.get(0), "y", at.get(1)).contains("not in the hand"));
    }

    @Test
    void onlyTheKeepersOwnCreaturesCanBePickedUp() {
        List<Map<String, Object>> others = creatures().stream().filter(c -> ((Number) c.get("owner")).longValue() != KEEPER).toList();
        org.junit.jupiter.api.Assumptions.assumeFalse(others.isEmpty(), "level 1 has no creature of another player at its start");
        long id = ((Number) others.get(0).get("id")).longValue();
        assertTrue(error("level_pick_up", "id", id).contains("only the keeper's own creatures"));
    }

    @Test
    void theKeeperSlapsItsOwnCreature() {
        run(4);
        long id = ((Number) imp().get("id")).longValue();
        com.simsilica.es.EntityId entity = new com.simsilica.es.EntityId(id);
        assertEquals(null, entities().getComponent(entity, toniarts.openkeeper.game.component.Slapped.class));

        Map<String, Object> slapped = ok("level_slap", "id", id);
        assertEquals(id, ((Number) slapped.get("id")).longValue());
        assertEquals(KEEPER, ((Number) slapped.get("owner")).longValue());
        // The game's own slap marks the creature, the damage and the anger come with the ticks that run after it
        assertNotNull(entities().getComponent(entity, toniarts.openkeeper.game.component.Slapped.class), "the creature is slapped");
        run(4);
    }

    @Test
    void theHandRefusesWhatCannotBeSlapped() {
        assertTrue(error("level_slap", "id", 999999999).contains("no creature with id 999999999"));

        run(4);
        long id = ((Number) imp().get("id")).longValue();
        ok("level_pick_up", "id", id);
        assertTrue(error("level_slap", "id", id).contains("the creature is in the hand"));

        List<Map<String, Object>> others = creatures().stream().filter(c -> ((Number) c.get("owner")).longValue() != KEEPER).toList();
        org.junit.jupiter.api.Assumptions.assumeFalse(others.isEmpty(), "level 1 has no creature of another player at its start");
        long foreign = ((Number) others.get(0).get("id")).longValue();
        assertTrue(error("level_slap", "id", foreign).contains("only the keeper's own creatures can be slapped"));
    }

    @Test
    void aRoomIsRefusedWithoutGoldOrOnTheWrongLand() {
        // Rock is not floor of the keeper. The cave of the lair is still rock at the start, the land is checked before the gold
        // (a claimed floor without gold is aRoomOnTheKeepersFloorNeedsGoldAndFreeGround)
        String corner = error("level_build_room", "type", "Lair", "x1", 1, "y1", 1, "x2", 2, "y2", 2);
        assertTrue(corner.contains("can't build there: every tile must be the keeper's own claimed floor"), corner);
        assertEquals(0, gold());
        String cave = error("level_build_room", "type", "Lair", "x1", 8, "y1", 26, "x2", 10, "y2", 28);
        assertTrue(cave.contains("can't build there: every tile must be the keeper's own claimed floor"), cave);
    }

    @Test
    void theReasonOfARefusedRoomIsTheOneTheGamesValidatorGives() {
        // The tool asks RoomPlacementValidator and words what it says, it builds no check of its own
        WorldSource game = source();
        Room lair = game.buildableRooms().stream().filter(r -> r.getName().equals("Lair")).findFirst().orElseThrow();
        int gold = gold();
        RoomPlacementValidator.Result placement = game.read(() -> RoomPlacementValidator.validate(game.level(), game.map(), tile -> false,
                new Vector2f(1, 1), new Vector2f(2, 2), (short) KEEPER, lair.getRoomId(), gold));
        assertEquals(RoomPlacementValidator.Failure.INVALID_TERRAIN, placement.failure());
        assertEquals(Rejections.roomPlacement(placement.failure(), lair, gold),
                error("level_build_room", "type", "Lair", "x1", 1, "y1", 1, "x2", 2, "y2", 2));
    }

    @Test
    void aTileShowsWhetherItFlashesForTheKeeper() {
        assertEquals(false, ok("level_tile", "x", SEAM_X, "y", SEAM_Y).get("flashed"));
        // What MapController.flashTiles sets on the tile
        EntityId tile = null;
        for (EntityId id : entities().findEntities(null, toniarts.openkeeper.game.component.MapTile.class)) {
            toniarts.openkeeper.game.component.MapTile component = entities().getComponent(id, toniarts.openkeeper.game.component.MapTile.class);
            if (component.p.x == SEAM_X && component.p.y == SEAM_Y) {
                tile = id;
            }
        }
        assertNotNull(tile);
        new toniarts.openkeeper.game.map.MapTileController(tile, entities()).setFlashed(true, (short) KEEPER);
        assertEquals(true, ok("level_tile", "x", SEAM_X, "y", SEAM_Y).get("flashed"));
        new toniarts.openkeeper.game.map.MapTileController(tile, entities()).setFlashed(false, (short) KEEPER);
        assertEquals(false, ok("level_tile", "x", SEAM_X, "y", SEAM_Y).get("flashed"));
    }

    @Test
    void theStatusListsExactlyTheTilesThatFlashForTheKeeper() {
        assertEquals(List.of(), ok("level_status").get("flashedTiles"));
        assertEquals(0, ((Number) ok("level_status").get("flashedCount")).intValue());
        EntityId keeperTile = tileEntity(SEAM_X, SEAM_Y);
        EntityId nextTile = tileEntity(SEAM_X + 1, SEAM_Y);
        EntityId otherTile = tileEntity(SEAM_X, SEAM_Y + 1);
        // The second row first, the list is sorted by row and then by column all the same
        new toniarts.openkeeper.game.map.MapTileController(otherTile, entities()).setFlashed(true, (short) KEEPER);
        new toniarts.openkeeper.game.map.MapTileController(nextTile, entities()).setFlashed(true, (short) KEEPER);
        new toniarts.openkeeper.game.map.MapTileController(keeperTile, entities()).setFlashed(true, (short) KEEPER);
        // A tile that flashes for another player is not in the list
        EntityId rivalTile = tileEntity(SEAM_X + 2, SEAM_Y);
        new toniarts.openkeeper.game.map.MapTileController(rivalTile, entities()).setFlashed(true, (short) (KEEPER + 1));

        Map<String, Object> status = ok("level_status");
        assertEquals(List.of(List.of(SEAM_X, SEAM_Y), List.of(SEAM_X + 1, SEAM_Y), List.of(SEAM_X, SEAM_Y + 1)), status.get("flashedTiles"));
        assertEquals(3, ((Number) status.get("flashedCount")).intValue());
        // The same tiles level_tile calls flashed
        assertEquals(true, ok("level_tile", "x", SEAM_X + 1, "y", SEAM_Y).get("flashed"));
        assertEquals(false, ok("level_tile", "x", SEAM_X + 2, "y", SEAM_Y).get("flashed"));

        new toniarts.openkeeper.game.map.MapTileController(keeperTile, entities()).setFlashed(false, (short) KEEPER);
        assertEquals(2, ((Number) ok("level_status").get("flashedCount")).intValue());
    }

    private EntityId tileEntity(int x, int y) {
        for (EntityId id : entities().findEntities(null, toniarts.openkeeper.game.component.MapTile.class)) {
            toniarts.openkeeper.game.component.MapTile component = entities().getComponent(id, toniarts.openkeeper.game.component.MapTile.class);
            if (component.p.x == x && component.p.y == y) {
                return id;
            }
        }
        throw new AssertionError("no tile " + x + "," + y);
    }

    @Test
    void waitingForARectangleThatWasNeverTaggedIsRefused() {
        String refused = error("level_wait", "ticks", 5, "untilUntagged", true, "x1", 8, "y1", 26, "x2", 10, "y2", 30);
        assertTrue(refused.contains("nothing is tagged in the rectangle"), refused);
    }

    @Test
    void diggingEarnsGoldAndALairIsBuilt() {
        // Tag the seam and wait for it to be dug, like a player does
        ok("level_tag_tiles", "x1", SEAM_X, "y1", SEAM_Y, "x2", SEAM_X, "y2", SEAM_Y);
        Map<String, Object> dug = ok("level_wait", "ticks", 2400, "untilUntagged", true, "x1", SEAM_X, "y1", SEAM_Y, "x2", SEAM_X, "y2", SEAM_Y);
        assertEquals("condition", dug.get("reason"), () -> String.valueOf(dug));
        assertTrue(((Number) dug.get("ticks")).intValue() > 0);
        assertEquals(false, ok("level_tile", "x", SEAM_X, "y", SEAM_Y).get("tagged"));

        ok("level_wait", "ticks", 2400, "untilGold", 1);
        assertTrue(gold() > 0);

        // The cave for the lair
        ok("level_tag_tiles", "x1", 8, "y1", 26, "x2", 10, "y2", 30);
        ok("level_wait", "ticks", 2400, "untilUntagged", true, "x1", 8, "y1", 26, "x2", 10, "y2", 30);
        ok("level_wait", "ticks", 2400, "untilGold", 2700);
        // The imps claim the floor of the cave after they dug it, build as soon as they have claimed all of it
        ok("level_wait", "ticks", 2400, "untilBuildable", "Lair", "x1", 8, "y1", 26, "x2", 10, "y2", 28);
        Map<String, Object> built = null;
        for (int tries = 0; built == null && tries < 60; tries++) {
            McpSchema.CallToolResult attempt = raw("level_build_room", "type", "Lair", "x1", 8, "y1", 26, "x2", 10, "y2", 28);
            if (!attempt.isError()) {
                built = parse(attempt);
            } else {
                assertTrue(text(attempt).contains("every tile must be the keeper's own claimed floor"), () -> text(attempt));
                ok("level_wait", "ticks", 20);
            }
        }
        assertNotNull(built, "the lair was not built");
        assertEquals("Lair", built.get("room"));
        assertEquals(2700, ((Number) built.get("cost")).intValue());
        assertEquals(9, ((Number) built.get("tilesOrdered")).intValue());
        assertTrue(built.containsKey("gold") && built.containsKey("note"));
        ok("level_wait", "ticks", 400);
        List<Map<String, Object>> rooms = get(ok("level_status"), "rooms");
        assertTrue(rooms.stream().anyMatch(r -> r.get("type").equals("Lair")), () -> String.valueOf(rooms));
    }

    @Test
    void waitingLetsTheGameRunForTheTicksAskedFor() {
        long before = ((Number) ok("level_status").get("ticks")).longValue();
        Map<String, Object> waited = ok("level_wait", "ticks", 8);
        assertEquals(8, ((Number) waited.get("ticks")).intValue());
        assertEquals("ticks", waited.get("reason"));
        assertEquals(before + 8, ((Number) ok("level_status").get("ticks")).longValue());
        assertTrue(waited.containsKey("time") && waited.containsKey("newEvents") && waited.containsKey("events"));
        assertFalse(waited.containsKey("capped"));

        // Seconds are game seconds
        Map<String, Object> seconds = ok("level_wait", "seconds", 2);
        assertEquals(8, ((Number) seconds.get("ticks")).intValue());

        // More than a call may wait is capped
        Map<String, Object> capped = ok("level_wait", "ticks", WorldTools.MAX_STEP_TICKS + 1, "untilGold", 1_000_000);
        assertEquals(true, capped.get("capped"));
        assertEquals("ticks", capped.get("reason"));
    }

    @Test
    void waitingEndsWhenTheLevelTellsThePlayerSomething() {
        Map<String, Object> waited = ok("level_wait", "ticks", 2400, "untilEvent", "speech, message");
        assertEquals("condition", waited.get("reason"), () -> String.valueOf(waited));
        assertTrue(((Number) waited.get("newEvents")).intValue() > 0);
        List<Map<String, Object>> events = get(waited, "events");
        assertTrue(events.stream().anyMatch(e -> e.get("type").equals("speech") || e.get("type").equals("message")));
        // The condition holds already when nothing new has to happen: it is checked before the first tick
        assertNotEquals(0, ((Number) ok("level_events").get("last")).intValue());
        Map<String, Object> never = ok("level_wait", "ticks", 4, "untilEvent", "end");
        assertEquals("ticks", never.get("reason"));
        // A condition that already holds ends the wait at once
        Map<String, Object> at_once = ok("level_wait", "ticks", 40, "untilGold", 0);
        assertEquals(0, ((Number) at_once.get("ticks")).intValue());
        assertEquals("condition", at_once.get("reason"));
    }

    /** A tile of the keeper's own claimed floor without a room, near its dungeon */
    List<Integer> ownFloor() {
        for (int y = 24; y < 36; y++) {
            for (int x = 8; x < 22; x++) {
                Map<String, Object> tile = ok("level_tile", "x", x, "y", y);
                if (((Number) tile.get("owner")).longValue() == KEEPER && tile.get("solid").equals(false) && tile.get("room") == null
                        && ((List<?>) tile.get("entities")).isEmpty()) {
                    return List.of(x, y);
                }
            }
        }
        throw new AssertionError("no claimed floor of the keeper");
    }

    @Test
    void aRoomOnTheKeepersFloorNeedsGoldAndFreeGround() {
        List<Integer> floor = ownFloor();
        int x = floor.get(0);
        int y = floor.get(1);
        assertEquals(0, gold());
        assertTrue(error("level_build_room", "type", "Lair", "x1", x, "y1", y, "x2", x, "y2", y).contains("not enough gold: "),
                "no gold for a room");

        // A door (a real one, not a blueprint) on the tile is in the way, with or without gold
        EntityId door = entities().createEntity();
        entities().setComponents(door, new toniarts.openkeeper.game.component.Position(0, new com.jme3.math.Vector3f(x, 0, y)),
                new toniarts.openkeeper.game.component.DoorComponent((short) 1, false, false));
        run(1);
        String blocked = error("level_build_room", "type", "Lair", "x1", x, "y1", y, "x2", x, "y2", y);
        assertTrue(blocked.contains("a door, trap or obstacle stands on the rectangle"), blocked);
    }

    @Test
    void theEventLogCanBeLimitedToTheNewestEvents() {
        run(8);
        Map<String, Object> all = ok("level_events");
        assertTrue(((List<?>) all.get("events")).size() > 1, () -> String.valueOf(all));
        Map<String, Object> one = ok("level_events", "limit", 1);
        assertEquals(1, ((List<?>) one.get("events")).size());
        assertEquals(((List<?>) all.get("events")).size() - 1, ((Number) one.get("skipped")).intValue());
    }

    /** A creature that is nobody's business: the keeper's own but without a hand to pick it up by, or another player's */
    EntityId strayCreature(short owner, int x, int y) {
        EntityId id = entities().createEntity();
        entities().setComponents(id, new toniarts.openkeeper.game.component.CreatureComponent(),
                new toniarts.openkeeper.game.component.Owner(owner, owner),
                new toniarts.openkeeper.game.component.Position(0, new com.jme3.math.Vector3f(x, 0, y)));
        return id;
    }

    @Test
    void aCreatureThatCantBePickedUpOrIsNotTheKeepersIsAToolError() {
        EntityId foreign = strayCreature((short) 4, 1, 1);
        assertTrue(error("level_pick_up", "id", foreign.getId()).contains("only the keeper's own creatures"));
        EntityId stray = strayCreature((short) 3, 1, 1);
        assertTrue(error("level_pick_up", "id", stray.getId()).contains("can't pick the creature up"));
    }

    @Test
    void theTileShowsWhatStandsOnIt() {
        List<Integer> floor = ownFloor();
        com.jme3.math.Vector3f at = new com.jme3.math.Vector3f(floor.get(0), 0, floor.get(1));
        EntityId door = entities().createEntity();
        entities().setComponents(door, new toniarts.openkeeper.game.component.Position(0, at),
                new toniarts.openkeeper.game.component.DoorComponent((short) 1, false, true));
        EntityId trap = entities().createEntity();
        entities().setComponents(trap, new toniarts.openkeeper.game.component.Position(0, at),
                new toniarts.openkeeper.game.component.TrapComponent((short) 2));
        EntityId other = entities().createEntity();
        entities().setComponents(other, new toniarts.openkeeper.game.component.Position(0, at));
        EntityId gold = entities().createEntity();
        entities().setComponents(gold, new toniarts.openkeeper.game.component.Position(0, at),
                new toniarts.openkeeper.game.component.ObjectComponent(), new toniarts.openkeeper.game.component.Gold(7, 7));
        EntityId creature = strayCreature((short) 3, floor.get(0), floor.get(1));
        run(1);
        List<Map<String, Object>> entities = get(ok("level_tile", "x", floor.get(0), "y", floor.get(1)), "entities");
        List<Object> kinds = entities.stream().map(e -> e.get("kind")).toList();
        assertTrue(kinds.containsAll(List.of("door", "trap", "other", "object", "creature")), kinds::toString);
        assertEquals(7, ((Number) entities.stream().filter(e -> e.get("kind").equals("object")).findFirst().orElseThrow().get("gold")).intValue());
    }

    // ------------------------------------------------------------ level_cast_spell
    KeeperSpell spellNamed(String name) {
        return source().level().getKeeperSpells().stream().filter(s -> s.getName().replace(" ", "").equalsIgnoreCase(name.replace(" ", "")))
                .findFirst().orElse(null);
    }

    /** The keeper has researched the spell and has the mana for it, as a game that is a bit on needs */
    void unlockSpell(KeeperSpell spell, int mana) {
        var control = source().game().getPlayerController((short) KEEPER).getSpellControl();
        control.getTypes().computeIfAbsent(spell, s -> new toniarts.openkeeper.game.data.PlayerSpell(s.getId()));
        control.setSpellDiscovered(spell, true);
        source().game().getLevelInfo().getPlayer((short) KEEPER).setMana(mana);
    }

    int mana() {
        return source().game().getLevelInfo().getPlayer((short) KEEPER).getMana();
    }

    long impCount() {
        return creatures("owner", KEEPER).stream().filter(c -> c.get("type").equals("Imp")).count();
    }

    @Test
    void theArgumentsOfCastSpellAreChecked() {
        List<Integer> floor = ownFloor();
        assertTrue(error("level_cast_spell").contains("missing argument 'spell'"));
        assertTrue(error("level_cast_spell", "spell", "Nothing", "x", 1, "y", 1).contains("unknown spell 'Nothing'"));
        assertTrue(error("level_cast_spell", "spell", "Call to Arms", "x", 1, "y", 1).contains("level_call_to_arms"));
        assertTrue(error("level_cast_spell", "spell", "Create Imp").contains("give the place of the cast"));
        assertTrue(error("level_cast_spell", "spell", "Create Imp", "x", floor.get(0)).contains("give the place of the cast"));
        assertTrue(error("level_cast_spell", "spell", "Create Imp", "x", 1, "y", 1, "id", 5).contains("not both"));
        assertTrue(error("level_cast_spell", "spell", "Create Imp", "id", 999999999).contains("no creature with id 999999999"));
        assertTrue(error("level_cast_spell", "spell", "Create Imp", "x", 1, "y", 1, "z", 1).contains("unknown argument 'z'"));
    }

    @Test
    void aSpellThatIsNotResearchedOrNotPaidIsRefusedWithoutCosts() {
        KeeperSpell imp = spellNamed("Create Imp");
        List<Integer> floor = ownFloor();
        source().game().getPlayerController((short) KEEPER).getSpellControl().getTypes().remove(imp);
        source().game().getLevelInfo().getPlayer((short) KEEPER).setMana(100000);
        String notResearched = error("level_cast_spell", "spell", "create imp", "x", floor.get(0), "y", floor.get(1));
        assertTrue(notResearched.contains("not available") && notResearched.contains("not researched"), notResearched);
        assertEquals(100000, mana());

        unlockSpell(imp, 0);
        String noMana = error("level_cast_spell", "spell", "Create Imp", "x", floor.get(0), "y", floor.get(1));
        assertTrue(noMana.contains("not enough mana") && noMana.contains("costs "), noMana);
        assertEquals(0, mana());
    }

    @Test
    void aSpellOnRockOrOutsideTheMapIsRefused() {
        unlockSpell(spellNamed("Create Imp"), 100000);
        String rock = error("level_cast_spell", "spell", "Create Imp", "x", 0, "y", 0);
        assertTrue(rock.contains("can't cast Create Imp there"), rock);
        assertTrue(error("level_cast_spell", "spell", "Create Imp", "x", 100000, "y", 0).contains("'x' must be from 0 to"));
        assertEquals(100000, mana());
    }

    @Test
    void createImpAddsAnImpAndPaysTheMana() {
        KeeperSpell spell = spellNamed("Create Imp");
        unlockSpell(spell, 100000);
        List<Integer> floor = ownFloor();
        long before = impCount();

        Map<String, Object> cast = ok("level_cast_spell", "spell", "Create Imp", "x", floor.get(0), "y", floor.get(1));
        assertEquals("Create Imp", cast.get("spell"));
        assertEquals(floor, cast.get("tile"));
        assertEquals(null, cast.get("target"));
        int cost = ((Number) cast.get("cost")).intValue();
        assertTrue(cost > 0, () -> String.valueOf(cast));
        assertEquals(100000 - cost, ((Number) cast.get("mana")).intValue(), () -> String.valueOf(cast));
        run(40);
        assertEquals(before + 1, impCount(), "the spell makes one imp");

        // Not again before it has recharged
        if (spell.getRechargeTime() > 0) {
            source().game().getLevelInfo().getPlayer((short) KEEPER).setMana(100000);
            assertTrue(error("level_cast_spell", "spell", "Create Imp", "x", floor.get(0), "y", floor.get(1)).contains("recharging"));
            assertEquals(100000, mana());
        }
    }

    @Test
    void aSpellForCreaturesNeedsOneAndOnlyTheKeepersOwnWillDo() {
        KeeperSpell spell = spellNamed("Chicken");
        org.junit.jupiter.api.Assumptions.assumeTrue(spell != null, "no Chicken in the level");
        unlockSpell(spell, 100000);
        run(4);
        long id = ((Number) imp().get("id")).longValue();
        List<Integer> floor = ownFloor();

        String tile = error("level_cast_spell", "spell", spell.getName(), "x", floor.get(0), "y", floor.get(1));
        assertTrue(tile.contains("needs a creature"), tile);

        List<Map<String, Object>> others = creatures().stream().filter(c -> ((Number) c.get("owner")).longValue() != KEEPER).toList();
        if (!others.isEmpty()) {
            long foreign = ((Number) others.get(0).get("id")).longValue();
            assertTrue(error("level_cast_spell", "spell", spell.getName(), "id", foreign).contains("on this creature"));
        }
        assertTrue(mana() >= 100000, "nothing was paid");

        Map<String, Object> cast = ok("level_cast_spell", "spell", spell.getName(), "id", id);
        assertEquals(id, ((Number) cast.get("target")).longValue());
        assertEquals(spell.getManaCost(), ((Number) cast.get("cost")).intValue());
        assertTrue(((Number) cast.get("mana")).intValue() < 100000, () -> String.valueOf(cast));
        run(4);
    }

    @Test
    void healIsRefusedOnACreatureAtFullHealth() {
        KeeperSpell heal = spellNamed("Heal");
        org.junit.jupiter.api.Assumptions.assumeTrue(heal != null, "no Heal in the level");
        unlockSpell(heal, 100000);
        run(4);
        long id = ((Number) imp().get("id")).longValue();
        String message = error("level_cast_spell", "spell", "Heal", "id", id);
        assertTrue(message.contains("can't cast Heal on this creature"), message);
        assertTrue(mana() >= 100000, "nothing was paid");
    }

    @Test
    void aCreatureInTheHandCantBeTheTargetOfASpell() {
        KeeperSpell spell = spellNamed("Chicken");
        org.junit.jupiter.api.Assumptions.assumeTrue(spell != null, "no Chicken in the level");
        unlockSpell(spell, 100000);
        run(4);
        long id = ((Number) imp().get("id")).longValue();
        ok("level_pick_up", "id", id);
        assertTrue(error("level_cast_spell", "spell", spell.getName(), "id", id).contains("in the hand"));
    }

    // ------------------------------------------------------------ level_place_door, level_place_trap, level_sell
    toniarts.openkeeper.tools.convert.map.Door doorNamed(String name) {
        return source().level().getDoors().stream().filter(d -> d.getName().replace(" ", "").equalsIgnoreCase(name.replace(" ", ""))).findFirst().orElse(null);
    }

    toniarts.openkeeper.tools.convert.map.Trap trapNamed(String name) {
        return source().level().getTraps().stream().filter(t -> t.getName().replace(" ", "").equalsIgnoreCase(name.replace(" ", ""))).findFirst().orElse(null);
    }

    void setGold(int gold) {
        source().game().getLevelInfo().getPlayer((short) KEEPER).setGold(gold);
    }

    /** A door of the level that is not a barricade, researched, and the gold for it */
    toniarts.openkeeper.tools.convert.map.Door unlockedDoor(int gold) {
        toniarts.openkeeper.tools.convert.map.Door door = source().level().getDoors().stream()
                .filter(d -> !d.getFlags().contains(toniarts.openkeeper.tools.convert.map.Door.DoorFlag.IS_BARRICADE)).findFirst().orElse(null);
        org.junit.jupiter.api.Assumptions.assumeTrue(door != null, "the level has no door");
        source().game().getPlayerController((short) KEEPER).getDoorControl().setTypeAvailable(door, true, true);
        setGold(gold);
        return door;
    }

    private boolean isFloorOfTheKeeper(toniarts.openkeeper.utils.Point p) {
        var tile = source().map().getMapData().getTile(p);
        return tile != null && tile.getOwnerId() == KEEPER && !source().map().isSolid(p) && source().level().getRoomByTerrain(tile.getTerrainId()) == null;
    }

    /** A tile of the keeper's own floor with a wall on two opposite sides, where a door can go, or with none, where it can't */
    toniarts.openkeeper.utils.Point doorSpot(boolean betweenWalls) {
        var map = source().map();
        for (int y = 1; y < map.getMapData().getHeight() - 1; y++) {
            for (int x = 1; x < map.getMapData().getWidth() - 1; x++) {
                var p = new toniarts.openkeeper.utils.Point(x, y);
                if (!isFloorOfTheKeeper(p) || !placedAt(p).isEmpty()) {
                    continue;
                }
                boolean ew = map.isSolid(new toniarts.openkeeper.utils.Point(x - 1, y)) && map.isSolid(new toniarts.openkeeper.utils.Point(x + 1, y));
                boolean ns = map.isSolid(new toniarts.openkeeper.utils.Point(x, y - 1)) && map.isSolid(new toniarts.openkeeper.utils.Point(x, y + 1));
                if ((ew || ns) == betweenWalls) {
                    return p;
                }
            }
        }
        org.junit.jupiter.api.Assumptions.assumeTrue(false, "the level has no such tile for a door");
        return null;
    }

    /** The doors and traps (blueprints too) on a tile */
    List<EntityId> placedAt(toniarts.openkeeper.utils.Point p) {
        List<EntityId> result = new java.util.ArrayList<>();
        for (Class<? extends com.simsilica.es.EntityComponent> c : List.of(toniarts.openkeeper.game.component.DoorComponent.class,
                toniarts.openkeeper.game.component.TrapComponent.class)) {
            for (EntityId id : entities().findEntities(null, c, toniarts.openkeeper.game.component.Position.class)) {
                if (toniarts.openkeeper.utils.WorldUtils.vectorToPoint(entities().getComponent(id, toniarts.openkeeper.game.component.Position.class).position).equals(p)) {
                    result.add(id);
                }
            }
        }
        return result;
    }

    @Test
    void theArgumentsOfPlacingAndSellingAreChecked() {
        assertTrue(error("level_place_door", "x", 1, "y", 1).contains("missing argument 'door'"));
        assertTrue(error("level_place_door", "door", "Nothing", "x", 1, "y", 1).contains("unknown door 'Nothing'"));
        assertTrue(error("level_place_trap", "trap", "Nothing", "x", 1, "y", 1).contains("unknown trap 'Nothing'"));
        assertTrue(error("level_sell").contains("missing argument 'x1'"));
        assertTrue(error("level_sell", "x1", 1, "y1", 1, "x2", 2).contains("both 'x2' and 'y2'"));
        assertTrue(error("level_sell", "x1", 1, "y1", 1, "x2", 100000, "y2", 2).contains("'x2' must be from 0 to"));
    }

    @Test
    void aDoorThatIsNotResearchedOrNotPaidOrOnTheWrongTileIsRefused() {
        toniarts.openkeeper.tools.convert.map.Door door = unlockedDoor(0);
        source().game().getPlayerController((short) KEEPER).getDoorControl().setTypeAvailable(door, false, false);
        var spot = doorSpot(true);
        String notResearched = error("level_place_door", "door", door.getName().toLowerCase(), "x", spot.x, "y", spot.y);
        assertTrue(notResearched.contains("not available") && notResearched.contains("not researched"), notResearched);

        source().game().getPlayerController((short) KEEPER).getDoorControl().setTypeAvailable(door, true, true);
        String poor = error("level_place_door", "door", door.getName(), "x", spot.x, "y", spot.y);
        assertTrue(poor.contains("not enough gold") && poor.contains("costs " + door.getGoldCost()), poor);

        setGold(100000);
        String rock = error("level_place_door", "door", door.getName(), "x", 0, "y", 0);
        assertTrue(rock.contains("can't place a door there"), rock);
        assertEquals(100000, gold());
        assertTrue(placedAt(spot).isEmpty());
    }

    @Test
    void aDoorNeedsAWallOnTwoOppositeSides() {
        toniarts.openkeeper.tools.convert.map.Door door = unlockedDoor(100000);
        var open = doorSpot(false);
        String walls = error("level_place_door", "door", door.getName(), "x", open.x, "y", open.y);
        assertTrue(walls.contains("needs a wall on two opposite sides"), walls);
        assertTrue(placedAt(open).isEmpty());
    }

    @Test
    void aDoorIsPlacedAndSoldAgain() {
        toniarts.openkeeper.tools.convert.map.Door door = unlockedDoor(100000);
        var spot = doorSpot(true);

        Map<String, Object> placed = ok("level_place_door", "door", door.getName(), "x", spot.x, "y", spot.y);
        assertEquals(door.getName(), placed.get("door"));
        assertEquals(List.of(spot.x, spot.y), placed.get("tile"));
        assertEquals(door.getGoldCost(), ((Number) placed.get("cost")).intValue());
        // Level 1 has no treasury, so the game has no store to take the gold from: the keeper's gold stays, the tool says what it is
        assertEquals(gold(), ((Number) placed.get("gold")).intValue());
        assertEquals(1, placedAt(spot).size(), "the blueprint stands on the tile");
        run(1); // the game finds what stands on a tile by its position lookup, which a tick updates
        assertTrue(error("level_place_door", "door", door.getName(), "x", spot.x, "y", spot.y).contains("stands on the tile already"));

        Map<String, Object> sold = ok("level_sell", "x1", spot.x, "y1", spot.y);
        assertEquals("door", sold.get("sold"));
        assertEquals(1, ((Number) sold.get("tiles")).intValue());
        assertTrue(placedAt(spot).isEmpty(), "the door is gone");
        assertTrue(error("level_sell", "x1", spot.x, "y1", spot.y).contains("nothing to sell on this tile"));
    }

    @Test
    void aTrapNeedsAWorkshopAndIsPlacedAndSoldWithOne() {
        toniarts.openkeeper.tools.convert.map.Trap trap = source().level().getTraps().stream().findFirst().orElse(null);
        org.junit.jupiter.api.Assumptions.assumeTrue(trap != null, "the level has no trap");
        source().game().getPlayerController((short) KEEPER).getTrapControl().setTypeAvailable(trap, true, true);
        setGold(100000);
        var spot = doorSpot(true);

        String none = error("level_place_trap", "trap", trap.getName(), "x", spot.x, "y", spot.y);
        assertTrue(none.contains("needs a Workshop"), none);
        assertEquals(100000, gold());

        // A Workshop that only counts: the game asks the keeper's rooms how many it has
        toniarts.openkeeper.tools.convert.map.Room workshop = source().level().getRoomById(toniarts.openkeeper.game.controller.TrapPlacementValidator.WORKSHOP_ROOM_ID);
        toniarts.openkeeper.game.controller.room.IRoomController fake = (toniarts.openkeeper.game.controller.room.IRoomController) java.lang.reflect.Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[]{toniarts.openkeeper.game.controller.room.IRoomController.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getRoom" ->
                workshop;
            case "isDungeonHeart" ->
                false;
            case "hashCode" ->
                System.identityHashCode(proxy);
            case "equals" ->
                proxy == args[0];
            default ->
                null;
        });
        var rooms = source().game().getPlayerController((short) KEEPER).getRoomControl();
        rooms.onBuild(fake);
        try {
            setGold(100000);
            Map<String, Object> placed = ok("level_place_trap", "trap", trap.getName().toUpperCase(), "x", spot.x, "y", spot.y);
            assertEquals(trap.getName(), placed.get("trap"));
            assertEquals(trap.getGoldCost(), ((Number) placed.get("cost")).intValue());
            assertEquals(1, placedAt(spot).size());
            run(1);
            assertTrue(error("level_place_trap", "trap", trap.getName(), "x", spot.x, "y", spot.y).contains("stands on the tile already"));
            Map<String, Object> sold = ok("level_sell", "x1", spot.x, "y1", spot.y);
            assertEquals("trap", sold.get("sold"));
            assertTrue(placedAt(spot).isEmpty(), "the trap is gone");
        } finally {
            rooms.onSold(fake);
        }
    }

    @Test
    void nothingIsSoldOnRockOrOnTheHeartAndARoomTileIsSoldByTheImps() {
        assertTrue(error("level_sell", "x1", 0, "y1", 0).contains("nothing to sell on this tile"));
        assertTrue(error("level_sell", "x1", 0, "y1", 0, "x2", 3, "y2", 3).contains("no room tile of the keeper that can be sold"));

        // A room of the keeper: built by the imps on its own floor, then sold again
        var spot = doorSpot(true);
        setGold(100000);
        ok("level_build_room", "type", "Lair", "x1", spot.x, "y1", spot.y, "x2", spot.x, "y2", spot.y);
        int guard = 0;
        while (ok("level_tile", "x", spot.x, "y", spot.y).get("room") == null && guard++ < 100) {
            run(20);
        }
        assertNotNull(ok("level_tile", "x", spot.x, "y", spot.y).get("room"), "the imps built the room");

        Map<String, Object> sold = ok("level_sell", "x1", spot.x, "y1", spot.y, "x2", spot.x, "y2", spot.y);
        assertEquals("room", sold.get("sold"));
        assertEquals(1, ((Number) sold.get("tiles")).intValue());
        guard = 0;
        while (ok("level_tile", "x", spot.x, "y", spot.y).get("room") != null && guard++ < 100) {
            run(20);
        }
        assertEquals(null, ok("level_tile", "x", spot.x, "y", spot.y).get("room"), "the imps sold the room");
    }

    @Test
    void theResearchOrderIsRead() {
        Map<String, Object> research = ok("level_research");
        List<?> order = (List<?>) research.get("order");
        assertEquals(source().level().getResearchOrder().stream().filter(o -> o.getType() != null).count(), order.size());
        assertTrue(order.stream().allMatch(o -> ((Map<?, ?>) o).get("name") != null), () -> String.valueOf(order));
        long researched = order.stream().filter(o -> Boolean.TRUE.equals(((Map<?, ?>) o).get("researched"))).count();
        assertEquals(researched, ((Number) research.get("researchedCount")).longValue());
        Object current = research.get("current");
        if (current != null) {
            assertEquals(Boolean.FALSE, ((Map<?, ?>) current).get("researched"));
            assertEquals(1, order.stream().filter(o -> Boolean.TRUE.equals(((Map<?, ?>) o).get("current"))).count());
            // The progress of the game's own research entity shows
            toniarts.openkeeper.game.data.ResearchableEntity target = source().game().getLevelInfo().getPlayer((short) KEEPER).getCurrentResearch();
            target.setResearch(7);
            try {
                assertEquals(7, ((Number) ((Map<?, ?>) ok("level_research").get("current")).get("progress")).intValue());
            } finally {
                target.setResearch(0);
            }
        }
    }

    // ------------------------------------------------------------ level_lock_door
    private toniarts.openkeeper.game.controller.IDoorsController doors() {
        return ((toniarts.openkeeper.game.controller.GameWorldController) source().game().getGameWorldController()).getDoorsController();
    }

    /** A built door (not a barricade) of a player on a spot between two walls, with floor on both sides of it */
    private EntityId builtDoor(toniarts.openkeeper.utils.Point spot, long owner) {
        // The game drops a door on a tile that is not its owner's, so another owner is put on it afterwards
        EntityId door = doors().addDoor(unlockedDoor(100000).getDoorId(), spot, (short) KEEPER);
        entities().setComponent(door, new toniarts.openkeeper.game.component.Owner((short) owner, (short) owner));
        run(1);
        assertNotNull(entities().getComponent(door, toniarts.openkeeper.game.component.DoorComponent.class), "the door stands");
        return door;
    }

    private boolean isLocked(EntityId door) {
        return entities().getComponent(door, toniarts.openkeeper.game.component.DoorComponent.class).locked;
    }

    private Object lockedInLevelTile(toniarts.openkeeper.utils.Point p, EntityId door) {
        List<Map<String, Object>> found = get(ok("level_tile", "x", p.x, "y", p.y), "entities");
        return found.stream().filter(e -> ((Number) e.get("id")).longValue() == door.getId()).findFirst().orElseThrow().get("locked");
    }

    @Test
    void aDoorIsLockedAndUnlockedAndLevelTileShowsIt() {
        var spot = doorSpot(true);
        EntityId door = builtDoor(spot, KEEPER);
        assertEquals(false, lockedInLevelTile(spot, door));

        Map<String, Object> locked = ok("level_lock_door", "x", spot.x, "y", spot.y, "locked", true);
        assertEquals(unlockedDoor(100000).getName(), locked.get("door"));
        assertEquals(List.of(spot.x, spot.y), locked.get("tile"));
        assertEquals(true, locked.get("locked"));
        assertEquals(true, locked.get("changed"));
        assertTrue(isLocked(door));
        assertEquals(true, lockedInLevelTile(spot, door));

        Map<String, Object> again = ok("level_lock_door", "x", spot.x, "y", spot.y, "locked", true);
        assertEquals(false, again.get("changed"));
        assertTrue(again.get("note").toString().contains("nothing changed"), again::toString);
        assertTrue(isLocked(door));

        Map<String, Object> unlocked = ok("level_lock_door", "x", spot.x, "y", spot.y, "locked", false);
        assertEquals(true, unlocked.get("changed"));
        assertFalse(isLocked(door));
        assertEquals(false, lockedInLevelTile(spot, door));
        assertEquals(false, ok("level_lock_door", "x", spot.x, "y", spot.y, "locked", false).get("changed"));
        assertFalse(isLocked(door));
    }

    @Test
    void lockingNeedsADoorAndTheWantedState() {
        var spot = doorSpot(true);
        assertTrue(error("level_lock_door", "x", spot.x, "y", spot.y).contains("locked"));
        String none = error("level_lock_door", "x", spot.x, "y", spot.y, "locked", true);
        assertTrue(none.contains("there is no door on this tile"), none);
    }

    @Test
    void aDoorOfAnotherKeeperIsRefused() {
        var spot = doorSpot(true);
        EntityId door = builtDoor(spot, 1);
        String foreign = error("level_lock_door", "x", spot.x, "y", spot.y, "locked", true);
        assertTrue(foreign.contains("not the keeper's"), foreign);
        assertFalse(foreign.contains(unlockedDoor(100000).getName()), foreign);
        assertFalse(isLocked(door));
    }

    @Test
    void aBlueprintCantBeLocked() {
        var spot = doorSpot(true);
        var type = unlockedDoor(100000);
        ok("level_place_door", "door", type.getName(), "x", spot.x, "y", spot.y);
        String blueprint = error("level_lock_door", "x", spot.x, "y", spot.y, "locked", true);
        assertTrue(blueprint.contains("only a blueprint"), blueprint);
        assertFalse(isLocked(placedAt(spot).get(0)));
    }

    @Test
    void aBarricadeHasNoLock() {
        var barricade = source().level().getDoors().stream()
                .filter(d -> d.getFlags().contains(toniarts.openkeeper.tools.convert.map.Door.DoorFlag.IS_BARRICADE)).findFirst().orElse(null);
        assertNotNull(barricade, "the game data has a barricade");
        var spot = doorSpot(true);
        EntityId door = doors().addDoor(barricade.getDoorId(), spot, (short) KEEPER);
        run(1);
        String refused = error("level_lock_door", "x", spot.x, "y", spot.y, "locked", true);
        assertTrue(refused.contains("has no lock"), refused);
        assertFalse(isLocked(door));
        assertEquals(false, ok("level_lock_door", "x", spot.x, "y", spot.y, "locked", false).get("changed"));
    }

    // ------------------------------------------------------------ level_prison_intake
    /** A Prison of a player on own ground, away from the dungeon, returns its middle */
    private toniarts.openkeeper.utils.Point prison(toniarts.openkeeper.utils.Point corner, int size, long owner) {
        var map = source().map();
        short terrain = map.getMapData().getTile(ownFloorPoint()).getTerrainId();
        for (int y = corner.y; y < corner.y + size; y++) {
            for (int x = corner.x; x < corner.x + size; x++) {
                map.alterTerrain(new toniarts.openkeeper.utils.Point(x, y), terrain, (short) owner);
            }
        }
        setGold(100000);
        source().game().getLevelInfo().getPlayer((short) owner).setGold(100000);
        source().game().getPlayerController((short) owner).getRoomControl().setTypeAvailable(roomType("Prison"), true);
        source().game().getGameWorldController().build(new com.jme3.math.Vector2f(corner.x, corner.y),
                new com.jme3.math.Vector2f(corner.x + size - 1, corner.y + size - 1), (short) owner, roomType("Prison").getRoomId());
        run(4);
        var middle = new toniarts.openkeeper.utils.Point(corner.x + size / 2, corner.y + size / 2);
        assertTrue(map.getRoomControllerByCoordinates(middle) instanceof toniarts.openkeeper.game.controller.room.PrisonController,
                "the Prison stands");
        return middle;
    }

    private boolean isOpen(toniarts.openkeeper.utils.Point p) {
        return ((toniarts.openkeeper.game.controller.room.PrisonController) source().map().getRoomControllerByCoordinates(p)).isPrisonOpen();
    }

    private Object openInLevelTile(toniarts.openkeeper.utils.Point p) {
        return ((Map<?, ?>) ok("level_tile", "x", p.x, "y", p.y).get("room")).get("open");
    }

    private Object openInLevelSummary() {
        List<Map<String, Object>> prisons = get(ok("level_summary"), "prisons");
        assertEquals(1, prisons.size(), prisons::toString);
        return prisons.get(0).get("open");
    }

    private Object openInLevelMap(toniarts.openkeeper.utils.Point p, boolean details) {
        Map<String, Object> answer = ok("level_map", "x1", p.x, "y1", p.y, "x2", p.x, "y2", p.y, details ? "details" : "room",
                details ? true : "Prison");
        List<Map<String, Object>> groups = get(answer, details ? "groups" : "hits");
        assertEquals(1, groups.size(), answer::toString);
        return groups.get(0).get("open");
    }

    @Test
    void aPrisonIsClosedAndOpenedAndTheStateShown() {
        var spot = prison(new toniarts.openkeeper.utils.Point(2, 2), 5, KEEPER);
        assertTrue(isOpen(spot));
        assertEquals(true, openInLevelTile(spot));
        assertEquals(true, openInLevelSummary());

        Map<String, Object> closed = ok("level_prison_intake", "x", spot.x, "y", spot.y, "open", false);
        assertEquals(List.of(spot.x, spot.y), closed.get("tile"));
        assertEquals(false, closed.get("open"));
        assertEquals(true, closed.get("changed"));
        assertFalse(isOpen(spot));
        assertEquals(false, openInLevelTile(spot));
        assertEquals(false, openInLevelSummary());
        assertEquals(false, openInLevelMap(spot, false));
        assertEquals(false, openInLevelMap(spot, true));

        Map<String, Object> again = ok("level_prison_intake", "x", spot.x, "y", spot.y, "open", false);
        assertEquals(false, again.get("changed"));
        assertTrue(again.get("note").toString().contains("nothing changed"), again::toString);
        assertFalse(isOpen(spot));

        // Any tile of the Prison will do
        Map<String, Object> opened = ok("level_prison_intake", "x", spot.x - 2, "y", spot.y - 2, "open", true);
        assertEquals(true, opened.get("changed"));
        assertTrue(isOpen(spot));
        assertEquals(true, openInLevelTile(spot));
        assertEquals(false, ok("level_prison_intake", "x", spot.x, "y", spot.y, "open", true).get("changed"));
        assertTrue(isOpen(spot));
    }

    @Test
    void thePrisonIntakeNeedsAPrisonAndTheWantedState() {
        var floor = ownFloorPoint();
        assertTrue(error("level_prison_intake", "x", floor.x, "y", floor.y).contains("open"));
        String none = error("level_prison_intake", "x", floor.x, "y", floor.y, "open", false);
        assertTrue(none.contains("there is no Prison on this tile"), none);
    }

    @Test
    void aPrisonTooSmallForACageHasNoDoorBar() {
        var spot = prison(new toniarts.openkeeper.utils.Point(2, 2), 2, KEEPER);
        String refused = error("level_prison_intake", "x", spot.x, "y", spot.y, "open", false);
        assertTrue(refused.contains("no door bar"), refused);
        assertTrue(isOpen(spot));
    }

    @Test
    void aPrisonOfAnotherKeeperIsRefusedAndNotShownUnexplored() {
        var spot = prison(new toniarts.openkeeper.utils.Point(2, 2), 5, HEROES);
        String unseen = error("level_prison_intake", "x", spot.x, "y", spot.y, "open", false);
        assertTrue(unseen.contains("there is no Prison on this tile"), unseen);
        assertNull(openInLevelTile(spot));
        assertFalse(ok("level_summary").containsKey("prisons"));
        assertNull(openInLevelMap(spot, false));
        assertNull(openInLevelMap(spot, true));
        assertTrue(isOpen(spot));
    }

    @Test
    void aPrisonOfAnotherKeeperThatTheKeeperSeesIsNotTheKeepers() {
        var spot = prison(new toniarts.openkeeper.utils.Point(2, 2), 5, HEROES);
        // An imp of the keeper beside it sees it
        short imp = source().level().getImp().getCreatureId();
        source().game().getGameWorldController().getCreaturesController().spawnCreature(imp, (short) KEEPER, 1,
                new com.jme3.math.Vector2f(7, 4), toniarts.openkeeper.game.controller.ICreaturesController.SpawnType.PLACE);
        var map = source().map();
        map.alterTerrain(new toniarts.openkeeper.utils.Point(7, 4), map.getMapData().getTile(ownFloorPoint()).getTerrainId(), (short) KEEPER);
        run(4);
        String foreign = error("level_prison_intake", "x", spot.x, "y", spot.y, "open", false);
        assertTrue(foreign.contains("not the keeper's"), foreign);
        assertTrue(isOpen(spot));
    }

    /** Whether the path an own imp would take from one tile to another goes over a tile */
    private boolean impPathCrosses(toniarts.openkeeper.utils.Point from, toniarts.openkeeper.utils.Point to, toniarts.openkeeper.utils.Point over) {
        var creature = ((toniarts.openkeeper.game.controller.GameWorldController) source().game().getGameWorldController())
                .getCreaturesController().createController(new EntityId(((Number) imp().get("id")).longValue()));
        var path = source().game().getNavigationService().findPath(from, to, creature);
        if (path == null) {
            return false;
        }
        for (var tile : path) {
            if (tile.getX() == over.x && tile.getY() == over.y) {
                return true;
            }
        }
        return false;
    }

    /** Makes a tile floor of the keeper, as if it had been dug out and claimed */
    private void carve(toniarts.openkeeper.utils.Point p, toniarts.openkeeper.utils.Point floor) {
        var tile = (toniarts.openkeeper.game.map.IMapTileController) source().map().getMapData().getTile(p);
        tile.setTerrainId(source().map().getMapData().getTile(floor).getTerrainId());
        tile.setOwnerId((short) KEEPER);
    }

    @Test
    void anOwnImpCantPassALockedDoorAndCanAfterUnlocking() {
        // Level 1 starts without a passage, so the floor on both sides of a door spot is made
        var spot = doorSpot(true);
        boolean eastWest = source().map().isSolid(new toniarts.openkeeper.utils.Point(spot.x, spot.y - 1))
                && source().map().isSolid(new toniarts.openkeeper.utils.Point(spot.x, spot.y + 1));
        if (source().map().isSolid(new toniarts.openkeeper.utils.Point(spot.x - 1, spot.y))
                && source().map().isSolid(new toniarts.openkeeper.utils.Point(spot.x + 1, spot.y))) {
            eastWest = false;
        }
        var from = new toniarts.openkeeper.utils.Point(spot.x - (eastWest ? 1 : 0), spot.y - (eastWest ? 0 : 1));
        var to = new toniarts.openkeeper.utils.Point(spot.x + (eastWest ? 1 : 0), spot.y + (eastWest ? 0 : 1));
        carve(from, spot);
        carve(to, spot);
        builtDoor(spot, KEEPER);
        assertTrue(impPathCrosses(from, to, spot), "an unlocked own door lets the imp through");

        ok("level_lock_door", "x", spot.x, "y", spot.y, "locked", true);
        run(1); // the reachable areas are cached for a tick
        assertFalse(impPathCrosses(from, to, spot), "a locked door stops the keeper's own imp");

        ok("level_lock_door", "x", spot.x, "y", spot.y, "locked", false);
        run(1);
        assertTrue(impPathCrosses(from, to, spot), "unlocked, the imp passes again");
    }

    // ------------------------------------------------------------ what the keeper has, level_build_room and level_available
    private toniarts.openkeeper.game.controller.IPlayerController player() {
        return source().game().getPlayerController((short) KEEPER);
    }

    /**
     * Takes every room, door, trap and spell from the keeper, runs the test and puts back what the keeper had
     */
    private void withNothingAvailable(Runnable test) {
        withNothing(player().getRoomControl(), source().level().getRooms(), () -> withNothing(player().getDoorControl(),
                source().level().getDoors(), () -> withNothing(player().getTrapControl(), source().level().getTraps(),
                        () -> withNothing(player().getSpellControl(), source().level().getKeeperSpells(), test))));
    }

    private static <K extends toniarts.openkeeper.game.data.IIndexable & Comparable<K>> void withNothing(
            toniarts.openkeeper.game.controller.player.AbstractResearchablePlayerControl<K, toniarts.openkeeper.game.data.ResearchableEntity, ?> control,
            java.util.Collection<K> types, Runnable test) {
        Map<K, Boolean> before = new java.util.LinkedHashMap<>();
        control.getTypes().forEach((type, entity) -> before.put(type, entity.isDiscovered()));
        types.forEach(type -> control.setTypeAvailable(type, false, false));
        try {
            test.run();
        } finally {
            types.forEach(type -> control.setTypeAvailable(type, before.containsKey(type), before.getOrDefault(type, false)));
        }
    }

    private void unlock(String room, boolean discovered) {
        player().getRoomControl().setTypeAvailable(roomType(room), true, discovered);
    }

    private List<String> names(Map<String, Object> available, String section) {
        List<Map<String, Object>> entries = get(available, section);
        return entries.stream().map(e -> (String) e.get("name")).toList();
    }

    private Map<String, Object> only(Map<String, Object> available, String section) {
        List<Map<String, Object>> entries = get(available, section);
        assertEquals(1, entries.size(), entries::toString);
        return entries.get(0);
    }

    private static int number(Object map, String key) {
        return ((Number) get(map, key)).intValue();
    }

    @Test
    void onlyWhatTheKeeperHasIsListedAndAnEmptySectionIsAnEmptyList() {
        withNothingAvailable(() -> {
            Map<String, Object> nothing = ok("level_available");
            for (String section : List.of("rooms", "doors", "traps", "spells")) {
                assertEquals(List.of(), names(nothing, section), nothing::toString);
            }

            unlock("Treasury", true);
            unlock("Library", false);
            // The Dungeon Heart is not built by a player, whatever is set
            player().getRoomControl().setTypeAvailable(source().level().getDungeonHeart(), true, true);
            Map<String, Object> some = ok("level_available");
            assertEquals(List.of("Treasury"), names(some, "rooms"), some::toString);
            assertFalse(some.toString().contains("Library"), some::toString);
        });
    }

    @Test
    void aTypeThatComesDuringTheLevelIsListedUntilItIsTakenAway() {
        withNothingAvailable(() -> {
            assertEquals(List.of(), names(ok("level_available"), "rooms"));
            unlock("Lair", true);
            assertEquals(List.of("Lair"), names(ok("level_available"), "rooms"));
            player().getRoomControl().setTypeAvailable(roomType("Lair"), false, false);
            assertEquals(List.of(), names(ok("level_available"), "rooms"));
        });
    }

    @Test
    void whatIsAffordableIsToldApartFromWhatIsAvailable() {
        withNothingAvailable(() -> {
            unlock("Lair", true);
            var door = source().level().getDoors().stream().findFirst().orElseThrow();
            var trap = source().level().getTraps().stream()
                    .filter(t -> !t.getFlags().contains(toniarts.openkeeper.tools.convert.map.Trap.TrapFlag.DOOR_TRAP))
                    .findFirst().orElseThrow();
            KeeperSpell spell = source().level().getKeeperSpellById((short) 2);
            player().getDoorControl().setTypeAvailable(door, true, true);
            player().getTrapControl().setTypeAvailable(trap, true, true);
            player().getSpellControl().setTypeAvailable(spell, true, true);
            int perTile = roomType("Lair").getCost();

            setGold(perTile * 3 + 1);
            Map<String, Object> rich = ok("level_available");
            assertEquals(perTile * 3 + 1, number(rich, "gold"));
            assertEquals(perTile, number(only(rich, "rooms"), "goldPerTile"));
            assertEquals(3, number(only(rich, "rooms"), "tiles"));
            Map<String, Object> doorEntry = only(rich, "doors");
            assertEquals(door.getName(), doorEntry.get("name"));
            assertEquals(door.getGoldCost(), number(doorEntry, "gold"));
            assertEquals(door.getGoldCost() <= perTile * 3 + 1, doorEntry.get("affordable"));
            assertEquals(0, number(doorEntry, "stock"));
            assertEquals(List.of(trap.getName()), names(rich, "traps"));
            Map<String, Object> spellEntry = only(rich, "spells");
            assertEquals(spell.getName(), spellEntry.get("name"));
            var keeper = source().game().getLevelInfo().getPlayer((short) KEEPER);
            assertEquals(number(spellEntry, "mana") <= keeper.getMana() - keeper.getManaLoose(), spellEntry.get("affordable"));

            setGold(0);
            Map<String, Object> poor = ok("level_available");
            assertEquals(0, number(only(poor, "rooms"), "tiles"));
            assertEquals(false, only(poor, "doors").get("affordable"));

            // A crate that no blueprint waits for is stock, another keeper's is not
            for (short owner : new short[]{(short) KEEPER, 4}) {
                EntityId crate = entities().createEntity();
                entities().setComponents(crate, new toniarts.openkeeper.game.component.Owner(owner, owner),
                        new toniarts.openkeeper.game.component.Crate(toniarts.openkeeper.game.data.ResearchableType.DOOR, door.getDoorId()));
            }
            assertEquals(1, number(only(ok("level_available"), "doors"), "stock"));
        });
    }

    @Test
    void aLockedRoomIsNotBuiltAndTheAnswerNamesTheRoomsThereAre() {
        withNothingAvailable(() -> {
            unlock("Treasury", true);
            unlock("Hatchery", true);
            // Still to be researched, so not there yet
            unlock("Library", false);
            List<Integer> floor = ownFloor();
            int x = floor.get(0);
            int y = floor.get(1);
            // Gold that is in the dungeon, only that can be spent
            ((toniarts.openkeeper.game.controller.GameWorldController) source().game().getGameWorldController()).addGold((short) KEEPER, 1000);
            run(1);
            int before = gold();
            assertTrue(before >= roomType("Lair").getCost(), () -> "gold " + before);
            short terrain = mapTile(x, y).getTerrainId();
            for (String name : List.of("Lair", "Library")) {
                String refused = error("level_build_room", "type", name, "x1", x, "y1", y, "x2", x, "y2", y);
                assertTrue(refused.startsWith("the " + name + " is not available to the keeper yet"), refused);
                assertTrue(refused.contains("available rooms now: Hatchery, Treasury ("), refused);
            }
            run(20);
            assertEquals(before, gold());
            assertEquals(terrain, mapTile(x, y).getTerrainId());

            unlock("Lair", true);
            ok("level_build_room", "type", "Lair", "x1", x, "y1", y, "x2", x, "y2", y);
            run(20);
            assertEquals(roomType("Lair").getTerrainId(), mapTile(x, y).getTerrainId());
            assertEquals(before - roomType("Lair").getCost(), gold());
        });
    }

    // ------------------------------------------------------------ level_wait untilBuildable, the tiles of level_build_room
    /** The tools on the game, with something that happens once, before the given tick of a wait is checked */
    private WorldTools meanwhile(int ticks, Runnable what) {
        WorldSource game = source();
        long at = game.ticks() + ticks;
        boolean[] done = {false};
        Object proxy = java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{WorldSource.class, Vigil.Watched.class}, (self, method, args) -> {
                    if (method.getName().equals("advance")) {
                        java.util.function.BooleanSupplier until = (java.util.function.BooleanSupplier) args[1];
                        args[1] = (java.util.function.BooleanSupplier) () -> {
                            if (!done[0] && game.ticks() >= at) {
                                done[0] = true;
                                what.run();
                            }
                            return until.getAsBoolean();
                        };
                    }
                    try {
                        return method.invoke(game, args);
                    } catch (java.lang.reflect.InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
        return WorldTools.forGame(json, () -> (WorldSource) proxy);
    }

    private Map<String, Object> waitMeanwhile(int ticks, Runnable what, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        McpSchema.CallToolResult result = meanwhile(ticks, what).call("level_wait", arguments);
        assertFalse(result.isError(), () -> text(result));
        return parse(result);
    }

    private static Object[] lair(int x1, int y1, int x2, int y2, Object... more) {
        Object[] base = {"untilBuildable", "Lair", "x1", x1, "y1", y1, "x2", x2, "y2", y2};
        Object[] all = java.util.Arrays.copyOf(base, base.length + more.length);
        System.arraycopy(more, 0, all, base.length, more.length);
        return all;
    }

    private toniarts.openkeeper.game.map.IMapTileController mapTile(int x, int y) {
        return source().map().getMapData().getTile(new toniarts.openkeeper.utils.Point(x, y));
    }

    private Room roomType(String name) {
        return source().buildableRooms().stream().filter(r -> r.getName().equals(name)).findFirst().orElseThrow();
    }

    private static List<String> missing(Map<String, Object> waited) {
        return get(get(waited, "buildable"), "missing");
    }

    /** A tile of the keeper's own floor with a solid tile east of it */
    private List<Integer> floorByAWall() {
        var map = source().map();
        for (int y = 20; y < 40; y++) {
            for (int x = 5; x < 25; x++) {
                var p = new toniarts.openkeeper.utils.Point(x, y);
                if (isFloorOfTheKeeper(p) && placedAt(p).isEmpty() && map.isSolid(new toniarts.openkeeper.utils.Point(x + 1, y))
                        && !map.isBuildable(new toniarts.openkeeper.utils.Point(x + 1, y), (short) KEEPER, roomType("Lair").getRoomId())) {
                    return List.of(x, y);
                }
            }
        }
        throw new AssertionError("no floor by a wall");
    }

    @Test
    void waitingForARoomEndsAtOnceWhenItCanBeBuiltAlready() {
        List<Integer> floor = ownFloor();
        setGold(1000);
        Map<String, Object> waited = ok("level_wait", lairArgs(floor, 400));
        assertEquals("condition", waited.get("reason"), waited::toString);
        assertEquals(0, ((Number) waited.get("ticks")).intValue());
        Object buildable = waited.get("buildable");
        assertEquals(true, get(buildable, "ready"), waited::toString);
        assertEquals(List.of(), get(buildable, "missing"));
        assertEquals(1, ((Number) get(buildable, "tiles")).intValue());
    }

    private static Object[] lairArgs(List<Integer> floor, int ticks, Object... more) {
        Object[] base = lair(floor.get(0), floor.get(1), floor.get(0), floor.get(1), "ticks", ticks);
        Object[] all = java.util.Arrays.copyOf(base, base.length + more.length);
        System.arraycopy(more, 0, all, base.length, more.length);
        return all;
    }

    @Test
    void waitingForARoomEndsWhenTheTileIsClaimed() {
        List<Integer> floor = ownFloor();
        setGold(1000);
        mapTile(floor.get(0), floor.get(1)).setOwnerId((short) 0);
        Map<String, Object> waited = waitMeanwhile(3, () -> mapTile(floor.get(0), floor.get(1)).setOwnerId((short) KEEPER),
                lairArgs(floor, 400));
        assertEquals("condition", waited.get("reason"), waited::toString);
        assertTrue(((Number) waited.get("ticks")).intValue() >= 3, waited::toString);
        assertEquals(true, get(waited.get("buildable"), "ready"), waited::toString);
    }

    @Test
    void waitingForARoomLetsTheImpsDigAndClaimIt() {
        ok("level_tag_tiles", "x1", 8, "y1", 26, "x2", 10, "y2", 28);
        Map<String, Object> waited = ok("level_wait", lair(8, 26, 10, 28, "ticks", 2400, "waitForGold", false));
        assertEquals("condition", waited.get("reason"), waited::toString);
        assertEquals(true, get(waited.get("buildable"), "ready"), waited::toString);
        assertEquals(List.of("2700 gold missing"), missing(waited), waited::toString);
        setGold(2700);
        Map<String, Object> built = ok("level_build_room", "type", "Lair", "x1", 8, "y1", 26, "x2", 10, "y2", 28);
        assertEquals(9, ((Number) built.get("tilesOrdered")).intValue(), built::toString);
    }

    @Test
    void waitingForARoomAlsoWaitsForTheGold() {
        List<Integer> floor = ownFloor();
        setGold(0);
        Map<String, Object> waited = waitMeanwhile(3, () -> setGold(300), lairArgs(floor, 400));
        assertEquals("condition", waited.get("reason"), waited::toString);
        assertTrue(((Number) waited.get("ticks")).intValue() >= 3, waited::toString);
        assertEquals(List.of(), missing(waited), waited::toString);
    }

    @Test
    void theWaitForARoomThatRunsOutSaysWhatIsMissing() {
        List<Integer> floor = ownFloor();
        setGold(100);
        Map<String, Object> gold = ok("level_wait", lairArgs(floor, 1));
        assertEquals("ticks", gold.get("reason"), gold::toString);
        assertEquals(List.of("200 gold missing"), missing(gold));
        assertEquals(false, get(gold.get("buildable"), "ready"));

        // Rock that is tagged can still become floor
        ok("level_tag_tiles", "x1", 8, "y1", 26, "x2", 9, "y2", 26);
        Map<String, Object> dug = ok("level_wait", lair(8, 26, 9, 26, "ticks", 1));
        assertEquals("ticks", dug.get("reason"), dug::toString);
        assertEquals(List.of("2 of 2 tiles still to be dug", "500 gold missing"), missing(dug), dug::toString);
        List<Map<String, Object>> tiles = get(dug.get("buildable"), "missingTiles");
        assertEquals("[[8, 26, 9, 26]]", String.valueOf(tiles.get(0).get("rects")));

        setGold(1000);
        mapTile(floor.get(0), floor.get(1)).setOwnerId((short) 0);
        Map<String, Object> claimed = ok("level_wait", lairArgs(floor, 1));
        assertEquals(List.of("1 of 1 tiles not claimed yet"), missing(claimed), claimed::toString);
        mapTile(floor.get(0), floor.get(1)).setOwnerId((short) KEEPER);

        EntityId door = entities().createEntity();
        entities().setComponents(door, new toniarts.openkeeper.game.component.Position(0, new com.jme3.math.Vector3f(floor.get(0), 0, floor.get(1))),
                new toniarts.openkeeper.game.component.DoorComponent((short) 1, false, false));
        run(1);
        Map<String, Object> blocked = ok("level_wait", lairArgs(floor, 1));
        assertEquals("ticks", blocked.get("reason"), blocked::toString);
        assertTrue(missing(blocked).get(0).startsWith("1 of 1 tiles blocked (door "), blocked::toString);
    }

    @Test
    void anAttackWakesTheWaitForARoomEarlierAndItSaysWhatIsMissing() {
        List<Integer> floor = ownFloor();
        setGold(0);
        EntityId imp = new EntityId(((Number) imp().get("id")).longValue());
        Map<String, Object> waited = waitMeanwhile(3, () -> {
            var tile = source().tileOf(imp);
            EntityId attacker = entities().createEntity();
            entities().setComponents(attacker, new toniarts.openkeeper.game.component.Owner((short) 4, (short) 4),
                    new toniarts.openkeeper.game.component.Position(0, toniarts.openkeeper.utils.WorldUtils.pointToVector3f(tile.x, tile.y)),
                    new toniarts.openkeeper.game.component.AttackTarget(imp));
        }, lairArgs(floor, 400));
        assertEquals("attack", waited.get("reason"), waited::toString);
        assertTrue(((Number) waited.get("ticks")).intValue() < 400, waited::toString);
        assertEquals(List.of("300 gold missing"), missing(waited), waited::toString);
    }

    @Test
    void anotherConditionStillEndsTheWaitForARoom() {
        List<Integer> floor = ownFloor();
        setGold(100);
        Map<String, Object> waited = ok("level_wait", lairArgs(floor, 400, "untilGold", 50));
        assertEquals("condition", waited.get("reason"), waited::toString);
        assertEquals(List.of("200 gold missing"), missing(waited));
    }

    @Test
    void aRoomThatCanNeverBeBuiltIsRefusedAtOnce() {
        // Solid and not tagged
        String rock = error("level_wait", lair(8, 26, 9, 26, "ticks", 400));
        assertTrue(rock.contains("can never be built"), rock);
        assertTrue(rock.contains("2 of 2 tiles solid") || rock.contains("2 of 2 tiles impenetrable"), rock);
        assertTrue(rock.contains("[[8, 26, 9, 26]]"), rock);

        // A room is there already
        var map = source().map();
        toniarts.openkeeper.utils.Point heart = null;
        for (int y = 0; heart == null && y < map.getMapData().getHeight(); y++) {
            for (int x = 0; heart == null && x < map.getMapData().getWidth(); x++) {
                var p = new toniarts.openkeeper.utils.Point(x, y);
                if (mapTile(x, y).getOwnerId() == KEEPER && map.getRoomControllerByCoordinates(p) != null) {
                    heart = p;
                }
            }
        }
        String room = error("level_wait", lair(heart.x, heart.y, heart.x, heart.y, "ticks", 400));
        assertTrue(room.contains("already a room (Dungeon Heart)"), room);

        String outside = error("level_wait", lair(1, 1, 100000, 1, "ticks", 400));
        assertTrue(outside.contains("'x2' must be from 0 to"), outside);

        source().game().getPlayerController((short) KEEPER).getRoomControl().setTypeAvailable(roomType("Lair"), false, false);
        List<Integer> floor = ownFloor();
        String unavailable = error("level_wait", lairArgs(floor, 400));
        assertTrue(unavailable.contains("the Lair is not available to the keeper"), unavailable);
    }

    @Test
    void theWaitEndsWhenTheRoomCanNoLongerBeBuilt() {
        List<Integer> floor = ownFloor();
        setGold(0);
        Map<String, Object> waited = waitMeanwhile(3, () -> mapTile(floor.get(0), floor.get(1)).setTerrainId(roomType("Lair").getTerrainId()),
                lairArgs(floor, 400));
        assertEquals("impossible", waited.get("reason"), waited::toString);
        assertTrue(((Number) waited.get("ticks")).intValue() < 400, waited::toString);
        assertTrue(missing(waited).get(0).startsWith("1 of 1 tiles already a room"), waited::toString);
    }

    @Test
    void aBridgeGoesOnWaterNextToTheKeepersLand() {
        Room bridge = source().buildableRooms().stream().filter(r -> r.getFlags().contains(Room.RoomFlag.PLACEABLE_ON_WATER))
                .findFirst().orElse(null);
        org.junit.jupiter.api.Assumptions.assumeTrue(bridge != null, "no bridge in the level");
        short water = source().level().getTerrainList().stream()
                .filter(t -> t.getFlags().contains(toniarts.openkeeper.tools.convert.map.Terrain.TerrainFlag.WATER)).findFirst().orElseThrow().getTerrainId();
        source().game().getPlayerController((short) KEEPER).getRoomControl().setTypeAvailable(bridge, true, true);
        setGold(100000);
        List<Integer> floor = ownFloor();
        String land = error("level_wait", "ticks", 1, "untilBuildable", bridge.getName(), "x1", floor.get(0), "y1", floor.get(1),
                "x2", floor.get(0), "y2", floor.get(1));
        assertTrue(land.contains("not water or lava"), land);

        mapTile(floor.get(0), floor.get(1)).setTerrainId(water);
        Map<String, Object> next = ok("level_wait", "ticks", 1, "untilBuildable", bridge.getName(), "x1", floor.get(0), "y1", floor.get(1),
                "x2", floor.get(0), "y2", floor.get(1));
        assertEquals("condition", next.get("reason"), next::toString);

        mapTile(1, 1).setTerrainId(water);
        Map<String, Object> far = ok("level_wait", "ticks", 1, "untilBuildable", bridge.getName(), "x1", 1, "y1", 1, "x2", 1, "y2", 1);
        assertEquals(List.of("1 of 1 tiles not connected to your land"), missing(far), far::toString);
    }

    @Test
    void theArgumentsOfTheWaitForARoomAreChecked() {
        assertTrue(error("level_wait", "ticks", 1, "untilBuildable", "Lair").contains("needs the rectangle"));
        assertTrue(error("level_wait", "ticks", 1, "untilBuildable", "Lair", "x1", 1, "y1", 1, "x2", 2).contains("needs the rectangle"));
        assertTrue(error("level_wait", "ticks", 1, "waitForGold", true).contains("belongs to 'untilBuildable'"));
        assertTrue(error("level_wait", "ticks", 1, "x1", 1, "y1", 1, "x2", 2, "y2", 2).contains("give one of them"));
        assertTrue(error("level_wait", lair(1, 1, 2, 2, "ticks", 1, "untilUntagged", true)).contains("not both"));
        assertTrue(error("level_wait", "ticks", 1, "untilBuildable", "Ballroom", "x1", 1, "y1", 1, "x2", 2, "y2", 2).contains("unknown room type 'Ballroom'"));
        assertTrue(error("level_wait", "untilBuildable", "Lair", "x1", 1, "y1", 1, "x2", 2, "y2", 2).contains("give how long to wait"));
    }

    @Test
    void aBuiltRoomNamesTheTilesThatWereOrderedOnly() {
        List<Integer> floor = floorByAWall();
        setGold(1000);
        Map<String, Object> built = ok("level_build_room", "type", "Lair", "x1", floor.get(0), "y1", floor.get(1),
                "x2", floor.get(0) + 1, "y2", floor.get(1));
        assertEquals(1, ((Number) built.get("tilesOrdered")).intValue(), built::toString);
        assertEquals(1, ((Number) built.get("tilesLeftOut")).intValue(), built::toString);
        assertEquals(300, ((Number) built.get("cost")).intValue(), built::toString);
    }

    // ------------------------------------------------------------ what a spell does, and the mana per second
    private Map<String, Object> spellEntry(KeeperSpell spell) {
        List<Map<String, Object>> spells = get(ok("level_available"), "spells");
        return spells.stream().filter(e -> spell.getName().equals(e.get("name"))).findFirst()
                .orElseThrow(() -> new AssertionError(spell.getName() + " not in " + spells));
    }

    private void upgrade(KeeperSpell spell, boolean upgraded) {
        player().getSpellControl().getTypes().get(spell).setUpgraded(upgraded);
    }

    @Test
    void theSpellsTellTheDamageAndHealingOfTheirLevel() {
        withNothingAvailable(() -> {
            Map<String, String> fields = Map.of("Thunderbolt", "damage", "Inferno", "damagePerTick", "Heal", "healing",
                    "Create Imp", "", "Chicken", "", "Turncoat", "", "Tremor", "");
            fields.forEach((name, field) -> {
                KeeperSpell spell = spellNamed(name);
                player().getSpellControl().setTypeAvailable(spell, true, true);
                for (boolean upgraded : new boolean[]{false, true}) {
                    upgrade(spell, upgraded);
                    Map<String, Object> entry = spellEntry(spell);
                    for (String other : List.of("damage", "damagePerTick", "healing")) {
                        if (other.equals(field)) {
                            assertEquals(upgraded ? spell.getBonusShotData1() : spell.getShotData1(), number(entry, other),
                                    () -> name + " " + entry);
                        } else {
                            assertFalse(entry.containsKey(other), () -> name + " " + entry);
                        }
                    }
                }
                upgrade(spell, false);
            });
        });
    }

    @Test
    void theDamageOfThunderboltIsWhatACastTakes() {
        KeeperSpell bolt = spellNamed("Thunderbolt");
        player().getSpellControl().setTypeAvailable(bolt, true, true);
        unlockSpell(bolt, 100000);
        List<Integer> floor = ownFloor();
        EntityId enemy = source().game().getGameWorldController().getCreaturesController().spawnCreature(
                source().level().getCreatureList().stream().filter(c -> c.getName().equals("Knight")).findFirst().orElseThrow()
                        .getCreatureId(), (short) 1, 10, new com.jme3.math.Vector2f(floor.get(0), floor.get(1)),
                toniarts.openkeeper.game.controller.ICreaturesController.SpawnType.PLACE);
        run(1);
        int damage = number(spellEntry(bolt), "damage");
        var health = toniarts.openkeeper.game.component.Health.class;
        int before = entities().getComponent(enemy, health).health;

        ok("level_cast_spell", "spell", bolt.getName(), "id", enemy.getId());
        run(1);

        assertEquals(before - damage, entities().getComponent(enemy, health).health);
    }

    private int perSecond(Map<String, Object> answer, String key) {
        Map<String, Object> mana = get(answer, "manaPerSecond");
        return mana == null || mana.get(key) == null ? 0 : number(mana, key);
    }

    /** What the mana grows by at the game's next update of it, once a second */
    private int nextManaStep() {
        int from = mana();
        for (int i = 0; i < 40 && mana() == from; i++) {
            run(1);
        }
        return mana() - from;
    }

    @Test
    void theSummaryTellsTheManaPerSecondOfTheGame() {
        source().game().getLevelInfo().getPlayer((short) KEEPER).setMana(0);
        nextManaStep();
        Map<String, Object> summary = ok("level_summary");
        var keeper = source().game().getLevelInfo().getPlayer((short) KEEPER);
        assertTrue(keeper.getManaGain() > 0, "the heart gives mana");
        assertEquals(keeper.getManaGain(), perSecond(summary, "income"), summary::toString);
        assertEquals(keeper.getManaLoose(), perSecond(summary, "expense"), summary::toString);

        EntityId drain = entities().createEntity();
        entities().setComponents(drain, new toniarts.openkeeper.game.component.Mana(-7),
                new toniarts.openkeeper.game.component.Owner((short) KEEPER, (short) KEEPER));
        nextManaStep();
        Map<String, Object> drained = ok("level_summary");
        assertEquals(perSecond(summary, "expense") + 7, perSecond(drained, "expense"), drained::toString);
        assertEquals(perSecond(drained, "income") - perSecond(drained, "expense"), nextManaStep(), drained::toString);

        List<Map<String, Object>> players = get(ok("level_status"), "players");
        Map<String, Object> own = players.stream().filter(p -> ((Number) p.get("id")).longValue() == KEEPER).findFirst().orElseThrow();
        assertEquals(keeper.getManaGain(), number(own, "manaIncome"));
        assertEquals(keeper.getManaLoose(), number(own, "manaExpense"));
    }

    // ------------------------------------------------------------ level_move_creature
    private static List<Number> tileOfCreature(Map<String, Object> creature) {
        return get(creature, "tile");
    }

    private Map<String, Object> creature(long id) {
        return creatures().stream().filter(c -> ((Number) c.get("id")).longValue() == id).findFirst().orElseThrow();
    }

    @Test
    void movingPicksACreatureUpAndDropsItInOneCall() {
        run(4);
        long id = ((Number) imp().get("id")).longValue();
        int[] spot = dropSpot();

        Map<String, Object> answer = ok("level_move_creature", "id", id, "x", spot[0], "y", spot[1]);

        List<Map<String, Object>> moved = get(answer, "moved");
        assertEquals(List.of(id), movedIds(answer), answer::toString);
        assertEquals("Imp", moved.get(0).get("type"));
        assertEquals(List.of(spot[0], spot[1]), moved.get(0).get("tile"), answer::toString);
        assertFalse(answer.containsKey("refused"), answer::toString);
        assertEquals(false, creature(id).get("inHand"));
        assertEquals(0, handSize());
    }

    @Test
    void aMoveToAPlaceThatTakesNoDropDoesNotPickUp() {
        run(4);
        long id = ((Number) imp().get("id")).longValue();
        List<Number> at = tileOfCreature(creature(id));

        String why = error("level_move_creature", "id", id, "x", 0, "y", 0);

        assertTrue(why.contains("can't drop there"), why);
        assertEquals(at, tileOfCreature(creature(id)), why);
        assertEquals(0, handSize(), why);
    }

    @Test
    void aFighterIsNotMovedIntoTheMiddleOfTheHeartAndStaysWhereItWas() {
        EntityId fighter = spawnFighters(1).get(0);
        List<Number> at = tileOfCreature(creature(fighter.getId()));
        var heart = heartTile();

        String why = error("level_move_creature", "id", fighter.getId(), "x", heart.x, "y", heart.y);

        assertTrue(why.contains("middle 3x3") && why.contains("Nearest tile where it works"), why);
        assertEquals(at, tileOfCreature(creature(fighter.getId())), why);
        assertEquals(0, handSize(), why);
    }

    @Test
    void aListIsMovedAsFarAsItGoesAndSaysWhyNot() {
        List<EntityId> fighters = spawnFighters(2);
        EntityId enemy = captive(ownFloorPoint(), HEROES, HEROES);
        int[] spot = dropSpot();

        Map<String, Object> answer = ok("level_move_creature",
                "ids", List.of(fighters.get(0).getId(), enemy.getId(), 999999999, fighters.get(1).getId()), "x", spot[0], "y", spot[1]);

        assertEquals(List.of(fighters.get(0).getId(), fighters.get(1).getId()), movedIds(answer), answer::toString);
        List<Map<String, Object>> refused = get(answer, "refused");
        assertEquals(2, refused.size(), answer::toString);
        assertTrue(((String) refused.get(0).get("why")).contains("only the keeper's own creatures"), answer::toString);
        assertTrue(((String) refused.get(1).get("why")).contains("no creature with id 999999999"), answer::toString);
        assertEquals(0, handSize(), answer::toString);
    }

    @Test
    void movingMoreThanTheHandHoldsWorks() {
        int size = handCapacity();
        List<EntityId> fighters = spawnFighters(size + 2);
        int[] spot = dropSpot();

        Map<String, Object> answer = ok("level_move_creature", "ids", fighters.stream().map(EntityId::getId).toList(),
                "x", spot[0], "y", spot[1]);

        assertEquals(size + 2, movedIds(answer).size(), answer::toString);
        assertEquals(0, handSize(), answer::toString);
    }

    @Test
    void whatIsInTheHandStaysThereWhenAnotherCreatureIsMoved() {
        List<EntityId> fighters = spawnFighters(2);
        long held = fighters.get(0).getId();
        ok("level_pick_up", "id", held);
        int[] spot = dropSpot();

        String why = error("level_move_creature", "id", held, "x", spot[0], "y", spot[1]);
        assertTrue(why.contains("in the hand already"), why);

        Map<String, Object> answer = ok("level_move_creature", "id", fighters.get(1).getId(), "x", spot[0], "y", spot[1]);

        assertEquals(List.of(fighters.get(1).getId()), movedIds(answer), answer::toString);
        assertEquals(1, handSize(), answer::toString);
        assertEquals(true, creature(held).get("inHand"));
    }

    @Test
    void aFullHandMovesNobody() {
        List<EntityId> fighters = spawnFighters(handCapacity() + 1);
        for (int i = 0; i < handCapacity(); i++) {
            ok("level_pick_up", "id", fighters.get(i).getId());
        }
        long last = fighters.get(handCapacity()).getId();
        int[] spot = dropSpot();

        String why = error("level_move_creature", "id", last, "x", spot[0], "y", spot[1]);

        assertTrue(why.contains("the hand is full"), why);
        assertEquals(handCapacity(), handSize());
        assertEquals(false, creature(last).get("inHand"));
    }

    @Test
    void movingNeedsEitherIdOrIds() {
        assertTrue(error("level_move_creature", "x", 1, "y", 1).contains("either 'id' or 'ids'"));
        assertTrue(error("level_move_creature", "id", 1, "ids", List.of(1), "x", 1, "y", 1).contains("either 'id' or 'ids'"));
        assertTrue(error("level_move_creature", "ids", List.of(), "x", 1, "y", 1).contains("non-empty array"));
        assertTrue(error("level_move_creature", "id", 999999999, "x", 1, "y", 1).contains("no creature with id 999999999"));
    }

    /** The tools on a game whose drop fails on the tiles that {@code refuses} names, after the check said yes */
    private WorldTools toolsWithFailingDrop(java.util.function.BiPredicate<Integer, Integer> refuses) {
        WorldSource real = source();
        WorldSource failing = (WorldSource) java.lang.reflect.Proxy.newProxyInstance(WorldSource.class.getClassLoader(),
                new Class<?>[]{WorldSource.class}, (proxy, method, args) -> {
                    if (method.getName().equals("drop") && refuses.test((Integer) args[1], (Integer) args[2])) {
                        return "the game said no";
                    }
                    try {
                        return method.invoke(real, args);
                    } catch (java.lang.reflect.InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
        return WorldTools.forGame(json, () -> failing);
    }

    @Test
    void aDropTheGameRefusesPutsTheCreatureBackWhereItWas() {
        // The second one stands on another floor tile than the drop spot
        EntityId fighter = spawnFighters(2).get(1);
        List<Number> at = tileOfCreature(creature(fighter.getId()));
        int[] spot = dropSpot();
        assertNotEquals(at, List.of(spot[0], spot[1]), "the test needs another tile");

        McpSchema.CallToolResult result = toolsWithFailingDrop((x, y) -> x == spot[0] && y == spot[1])
                .call("level_move_creature", Map.of("id", fighter.getId(), "x", spot[0], "y", spot[1]));

        assertTrue(result.isError(), () -> text(result));
        assertTrue(text(result).contains("the game said no") && text(result).contains("back at"), text(result));
        assertEquals(0, handSize(), text(result));
    }

    @Test
    void aCreatureLeftInTheHandIsSaidPlainly() {
        List<EntityId> fighters = spawnFighters(2);
        int[] spot = dropSpot();
        WorldTools failing = toolsWithFailingDrop((x, y) -> true);

        McpSchema.CallToolResult single = failing.call("level_move_creature",
                Map.of("id", fighters.get(0).getId(), "x", spot[0], "y", spot[1]));
        assertTrue(single.isError() && text(single).contains("STILL IN THE HAND"), text(single));

        Map<String, Object> answer = parse(failing.call("level_move_creature",
                Map.of("ids", List.of(fighters.get(1).getId()), "x", spot[0], "y", spot[1])));
        List<Map<String, Object>> refused = get(answer, "refused");
        assertEquals("hand", refused.get(0).get("nowAt"), answer::toString);
        assertEquals(2, handSize(), answer::toString);
    }

    // ------------------------------------------------------------ level_gather_fighters
    /** Fighters of the keeper on its own floor, on the floor tiles of the keeper one after the other */
    private List<EntityId> spawnFighters(int n) {
        List<toniarts.openkeeper.utils.Point> floor = new ArrayList<>();
        for (int y = 0; y < source().height(); y++) {
            for (int x = 0; x < source().width(); x++) {
                var p = new toniarts.openkeeper.utils.Point(x, y);
                if (isFloorOfTheKeeper(p)) {
                    floor.add(p);
                }
            }
        }
        var goblin = source().level().getCreatureList().stream().filter(c -> c.getName().equals("Goblin")).findFirst().orElseThrow();
        List<EntityId> result = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            var p = floor.get(i % floor.size());
            result.add(source().game().getGameWorldController().getCreaturesController().spawnCreature(goblin.getCreatureId(),
                    (short) KEEPER, 1, new com.jme3.math.Vector2f(p.x, p.y),
                    toniarts.openkeeper.game.controller.ICreaturesController.SpawnType.PLACE));
        }
        return result;
    }

    private int[] dropSpot() {
        List<Integer> floor = floorByAWall();
        return new int[]{floor.get(0), floor.get(1)};
    }

    private int handCapacity() {
        return (int) source().level().getVariables().get(toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType.MAX_NUMBER_OF_THINGS_IN_HAND).getValue();
    }

    private int handSize() {
        return ((List<?>) ok("level_status").get("hand")).size();
    }

    private void hurt(EntityId id, int percent) {
        var health = entities().getComponent(id, toniarts.openkeeper.game.component.Health.class);
        entities().setComponent(id, new toniarts.openkeeper.game.component.Health(health.health * percent / 100, health.maxHealth));
    }

    private static List<Long> movedIds(Map<String, Object> answer) {
        List<Map<String, Object>> moved = get(answer, "moved");
        return moved.stream().map(m -> ((Number) m.get("id")).longValue()).toList();
    }

    private static List<Long> leftOut(Map<String, Object> answer, String why) {
        Map<String, List<Number>> leftOut = get(answer, "leftOut");
        return leftOut.getOrDefault(why, List.of()).stream().map(Number::longValue).toList();
    }

    @Test
    void gatheringBringsTheFitFightersAndSaysWhoStays() {
        List<EntityId> fighters = spawnFighters(3);
        hurt(fighters.get(0), 40);
        entities().setComponent(fighters.get(1), new toniarts.openkeeper.game.component.Unconscious(0));
        int[] spot = dropSpot();

        Map<String, Object> answer = ok("level_gather_fighters", "x", spot[0], "y", spot[1]);

        assertEquals(List.of(fighters.get(2).getId()), movedIds(answer), answer::toString);
        assertEquals(List.of(fighters.get(0).getId()), leftOut(answer, "injured"), answer::toString);
        assertEquals(List.of(fighters.get(1).getId()), leftOut(answer, "unconscious"), answer::toString);
        assertTrue(((Number) answer.get("workers")).intValue() > 0, answer::toString);
        assertEquals(0, handSize(), answer::toString);
    }

    @Test
    void theHealthThresholdIsAnArgument() {
        List<EntityId> fighters = spawnFighters(1);
        hurt(fighters.get(0), 40);
        int[] spot = dropSpot();

        Map<String, Object> answer = ok("level_gather_fighters", "x", spot[0], "y", spot[1], "minHealth", 30);

        assertEquals(List.of(fighters.get(0).getId()), movedIds(answer), answer::toString);
    }

    @Test
    void aHomeGuardNearestTheHeartStays() {
        spawnFighters(3);
        int[] spot = dropSpot();

        Map<String, Object> answer = ok("level_gather_fighters", "x", spot[0], "y", spot[1], "guard", 2);

        assertEquals(2, leftOut(answer, "homeGuard").size(), answer::toString);
        assertEquals(1, movedIds(answer).size(), answer::toString);
    }

    @Test
    void moreFightersThanTheHandHoldsGoInRounds() {
        int size = (int) source().level().getVariables().get(toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType.MAX_NUMBER_OF_THINGS_IN_HAND).getValue();
        List<EntityId> fighters = spawnFighters(size + 2);
        int[] spot = dropSpot();

        Map<String, Object> answer = ok("level_gather_fighters", "x", spot[0], "y", spot[1]);

        assertEquals(size + 2, movedIds(answer).size(), answer::toString);
        assertEquals(2, ((Number) answer.get("rounds")).intValue(), answer::toString);
        assertEquals(0, handSize());
        assertEquals(fighters.stream().map(EntityId::getId).sorted().toList(), movedIds(answer).stream().sorted().toList());
    }

    @Test
    void aRefusedDropLeavesNobodyInTheHandAndIsReported() {
        List<EntityId> fighters = spawnFighters(2);

        // The corner of the map is rock, with no floor of ours near
        Map<String, Object> answer = ok("level_gather_fighters", "x", 0, "y", 0);

        assertEquals(List.of(), movedIds(answer), answer::toString);
        List<Map<String, Object>> refused = get(answer, "refused");
        assertEquals(fighters.size(), refused.size(), answer::toString);
        assertTrue(refused.stream().allMatch(r -> r.get("nowAt") instanceof List), answer::toString);
        assertNotNull(answer.get("stopped"));
        assertEquals(0, handSize(), answer::toString);
    }

    // ------------------------------------------------------------ prisoners in the keeper's hand
    private static final short HEROES = 1;

    /** A Knight held captive: it belongs to one keeper and {@code control} decides over it */
    private EntityId captive(toniarts.openkeeper.utils.Point p, short owner, short control) {
        var knight = source().level().getCreatureList().stream().filter(c -> c.getName().equals("Knight")).findFirst().orElseThrow();
        EntityId id = source().game().getGameWorldController().getCreaturesController().spawnCreature(knight.getCreatureId(), owner, 1,
                new com.jme3.math.Vector2f(p.x, p.y), toniarts.openkeeper.game.controller.ICreaturesController.SpawnType.PLACE);
        entities().setComponent(id, new toniarts.openkeeper.game.component.Owner(owner, control));
        entities().setComponent(id, new toniarts.openkeeper.game.component.CreatureImprisoned(0, 0));
        return id;
    }

    private toniarts.openkeeper.utils.Point ownFloorPoint() {
        List<Integer> floor = ownFloor();
        return new toniarts.openkeeper.utils.Point(floor.get(0), floor.get(1));
    }

    @Test
    void aPrisonerTheKeeperHoldsIsCarriedToTheTortureChamber() {
        var floor = ownFloorPoint();
        // Ground for a Torture Chamber, away from the dungeon
        var corner = new toniarts.openkeeper.utils.Point(2, 2);
        short terrain = source().map().getMapData().getTile(floor).getTerrainId();
        for (int y = corner.y; y < corner.y + 5; y++) {
            for (int x = corner.x; x < corner.x + 5; x++) {
                source().map().alterTerrain(new toniarts.openkeeper.utils.Point(x, y), terrain, (short) KEEPER);
            }
        }
        setGold(100000);
        unlock("Torture Chamber", true);
        source().game().getGameWorldController().build(new com.jme3.math.Vector2f(corner.x, corner.y),
                new com.jme3.math.Vector2f(corner.x + 4, corner.y + 4), (short) KEEPER, roomType("Torture Chamber").getRoomId());
        run(40);
        EntityId prisoner = captive(floor, HEROES, (short) KEEPER);

        Map<String, Object> picked = ok("level_pick_up", "id", prisoner.getId());
        assertEquals(true, picked.get("inHand"));
        ok("level_drop", "id", prisoner.getId(), "x", corner.x + 2, "y", corner.y + 2);

        assertNotNull(entities().getComponent(prisoner, toniarts.openkeeper.game.component.CreatureTortured.class),
                "the prisoner is tortured");
        assertEquals((short) KEEPER, entities().getComponent(prisoner, toniarts.openkeeper.game.component.Owner.class).controlId);
    }

    @Test
    void aPrisonerIsNoFighterOfTheKeeper() {
        var floor = ownFloorPoint();
        EntityId prisoner = captive(floor, HEROES, (short) KEEPER);

        Map<String, Object> gathered = ok("level_gather_fighters", "x", floor.x, "y", floor.y);
        assertFalse(movedIds(gathered).contains(prisoner.getId()), gathered::toString);

        ok("level_pick_up", "id", prisoner.getId());
        Map<String, Object> answer = ok("level_drop_all", "x", floor.x, "y", floor.y, "fighters", true);

        assertEquals(List.of(), answer.get("dropped"), answer::toString);
        assertTrue(((String) answer.get("stopped")).contains("prisoner"), answer::toString);
        assertEquals(1, handSize(), answer::toString);
        // Without the flag the whole hand is dropped, the prisoner too
        Map<String, Object> all = ok("level_drop_all", "x", floor.x, "y", floor.y);
        assertEquals(1, ((List<?>) all.get("dropped")).size(), all::toString);
        assertEquals(0, handSize(), all::toString);
    }

    @Test
    void anOwnCreatureHeldByAnotherKeeperCannotBePickedUp() {
        EntityId taken = captive(ownFloorPoint(), (short) KEEPER, HEROES);
        assertTrue(error("level_pick_up", "id", taken.getId()).contains("only the keeper's own creatures"));
    }

    // ------------------------------------------------------------ level_wait untilEnemyNearHeart
    private toniarts.openkeeper.utils.Point heartTile() {
        return source().tileOf(Attacks.heartOf(source(), (short) KEEPER));
    }

    /** Floor of the keeper about this far from its heart */
    private toniarts.openkeeper.utils.Point floorFromHeart(int least, int most) {
        for (int y = 0; y < source().height(); y++) {
            for (int x = 0; x < source().width(); x++) {
                var p = new toniarts.openkeeper.utils.Point(x, y);
                if (isFloorOfTheKeeper(p) && Vigil.distance(p, heartTile()) >= least && Vigil.distance(p, heartTile()) <= most) {
                    return p;
                }
            }
        }
        throw new AssertionError("no floor " + least + " to " + most + " from the heart");
    }

    private void spawnEnemy(toniarts.openkeeper.utils.Point p) {
        var knight = source().level().getCreatureList().stream().filter(c -> c.getName().equals("Knight")).findFirst().orElseThrow();
        source().game().getGameWorldController().getCreaturesController().spawnCreature(knight.getCreatureId(), (short) 1, 1,
                new com.jme3.math.Vector2f(p.x, p.y), toniarts.openkeeper.game.controller.ICreaturesController.SpawnType.PLACE);
    }

    @Test
    void theHeartAlarmHoldsAtOnceAndNamesTheEnemies() {
        var near = floorFromHeart(3, 6);
        spawnEnemy(near);
        spawnEnemy(near);
        run(1);

        Map<String, Object> answer = ok("level_wait", "ticks", 600, "untilEnemyNearHeart", true, "wakeOnAttack", false);

        assertEquals("condition", answer.get("reason"), answer::toString);
        assertEquals(0, ((Number) answer.get("ticks")).intValue(), answer::toString);
        List<Map<String, Object>> enemies = get(answer, "enemiesNearHeart");
        assertEquals("Knight", enemies.get(0).get("type"), answer::toString);
        assertEquals(2, ((Number) enemies.get(0).get("count")).intValue(), answer::toString);
        assertTrue(((Number) enemies.get(0).get("distance")).intValue() <= 6, answer::toString);
    }

    @Test
    void theHeartAlarmEndsTheWaitWhenAnEnemyComes() {
        var near = floorFromHeart(3, 6);

        Map<String, Object> answer = waitMeanwhile(5, () -> spawnEnemy(near), "ticks", 600, "untilEnemyNearHeart", true,
                "wakeOnAttack", false);

        assertEquals("condition", answer.get("reason"), answer::toString);
        assertTrue(((Number) answer.get("ticks")).intValue() < 600, answer::toString);
        assertNotNull(answer.get("enemiesNearHeart"));
    }

    @Test
    void theHeartAlarmRunsOutWithoutAnEnemyInReach() {
        spawnEnemy(floorFromHeart(3, 6));
        run(1);

        Map<String, Object> answer = ok("level_wait", "ticks", 3, "untilEnemyNearHeart", true, "heartDistance", 1,
                "wakeOnAttack", false);

        assertEquals("ticks", answer.get("reason"), answer::toString);
        assertEquals(null, answer.get("enemiesNearHeart"), answer::toString);
    }

    @Test
    void theDistanceBelongsToTheHeartAlarm() {
        assertTrue(error("level_wait", "ticks", 3, "heartDistance", 5).contains("untilEnemyNearHeart"));
    }
}
