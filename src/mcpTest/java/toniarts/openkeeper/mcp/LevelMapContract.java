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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jme3.math.Vector2f;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.KeeperActions;
import toniarts.openkeeper.game.controller.RoomPlacementValidator;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.utils.Point;

/**
 * level_map, the same for the headless world and the running game (see the subclasses), on level 1 of the user's
 * Dungeon Keeper II files. What it lists is compared with the map tile by tile.
 */
abstract class LevelMapContract {

    static final short KEEPER = 3;

    final McpJsonMapper json = McpWorldServer.jsonMapper();

    abstract WorldTools tools();

    abstract WorldSource source();

    // ------------------------------------------------------------ helpers
    private McpSchema.CallToolResult raw(WorldTools tools, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return tools.call("level_map", arguments);
    }

    private static String text(McpSchema.CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }

    private Map<String, Object> parse(McpSchema.CallToolResult result) {
        assertFalse(result.isError(), () -> "level_map failed: " + text(result));
        try {
            return json.readValue(text(result), new TypeRef<Map<String, Object>>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Map<String, Object> ok(Object... keysAndValues) {
        return parse(raw(tools(), keysAndValues));
    }

    private String error(Object... keysAndValues) {
        McpSchema.CallToolResult result = raw(tools(), keysAndValues);
        assertTrue(result.isError(), () -> "level_map should fail: " + text(result));
        return text(result);
    }

    @SuppressWarnings("unchecked")
    static <T> T get(Object map, String key) {
        return (T) ((Map<String, Object>) map).get(key);
    }

    private static List<Map<String, Object>> list(Object map, String key) {
        return get(map, key);
    }

    /** The tiles of the rectangles of a group, none twice, as many as it says */
    static Set<Point> tilesOf(Map<String, Object> group) {
        Set<Point> result = new HashSet<>();
        List<List<Number>> rects = get(group, "rects");
        for (List<Number> r : rects) {
            for (int y = r.get(1).intValue(); y <= r.get(3).intValue(); y++) {
                for (int x = r.get(0).intValue(); x <= r.get(2).intValue(); x++) {
                    assertTrue(result.add(new Point(x, y)), () -> "a tile twice in " + group);
                }
            }
        }
        assertEquals(((Number) group.get("tiles")).intValue(), result.size(), group::toString);
        return result;
    }

    /** The tiles of all hits of an answer, none in two groups */
    private Set<Point> hitTiles(Object... keysAndValues) {
        Object[] all = java.util.Arrays.copyOf(keysAndValues, keysAndValues.length + 2);
        all[keysAndValues.length] = "limit";
        all[keysAndValues.length + 1] = 100000;
        Map<String, Object> answer = ok(all);
        Set<Point> result = new HashSet<>();
        for (Map<String, Object> group : list(answer, "hits")) {
            for (Point p : tilesOf(group)) {
                assertTrue(result.add(p), () -> "in two groups: " + p);
            }
        }
        assertEquals(((Number) answer.get("tiles")).intValue(), result.size());
        return result;
    }

    private IMapTileController tile(Point p) {
        return source().map().getMapData().getTile(p);
    }

    private Set<Point> tilesWhere(Predicate<Point> wanted) {
        Set<Point> result = new HashSet<>();
        for (int y = 0; y < source().height(); y++) {
            for (int x = 0; x < source().width(); x++) {
                Point p = new Point(x, y);
                if (wanted.test(p)) {
                    result.add(p);
                }
            }
        }
        return result;
    }

    private Terrain terrain(Point p) {
        return source().map().getTerrain(tile(p));
    }

    // ------------------------------------------------------------ the overview
    @Test
    void theOverviewHasOneCharacterATileAndTheLegendOfTheOnesThatOccur() {
        Map<String, Object> answer = ok();
        assertEquals("off", answer.get("fog"));
        List<String> rows = get(answer, "map");
        Map<String, String> legend = get(answer, "legend");
        int width = source().width();
        int digits = String.valueOf(width - 1).length();
        int label = String.valueOf(source().height() - 1).length();
        assertEquals(source().height() + digits, rows.size());
        rows.forEach(row -> assertEquals(label + 1 + width, row.length(), row));
        // the ruler reads top down
        for (int x : new int[]{0, 7, 13, width - 1}) {
            StringBuilder column = new StringBuilder();
            for (int i = 0; i < digits; i++) {
                column.append(rows.get(i).charAt(label + 1 + x));
            }
            assertEquals(String.valueOf(x), column.toString().trim());
        }
        Set<String> used = new HashSet<>();
        for (int y = 0; y < source().height(); y++) {
            String row = rows.get(digits + y);
            assertEquals(String.valueOf(y), row.substring(0, label).trim());
            for (char c : row.substring(label + 1).toCharArray()) {
                used.add(String.valueOf(c));
            }
        }
        assertEquals(used, legend.keySet());
        assertEquals(legend.size(), new HashSet<>(legend.values()).size(), legend::toString);

        Map<String, Object> part = ok("x1", 20, "y1", 12, "x2", 10, "y2", 8);
        assertEquals(List.of(10, 8, 20, 12), part.get("area"));
        List<String> small = get(part, "map");
        assertEquals(2 + 5, small.size());
        assertEquals("   11111111112", small.get(0));
        assertEquals("   01234567890", small.get(1));
        assertTrue(small.get(2).startsWith(" 8 "), small.get(2));
    }

    // ------------------------------------------------------------ the filters
    @Test
    void goldSeamsComeAsGroupsWithTheirGold() {
        Set<Point> seams = tilesWhere(p -> terrain(p).getGoldValue() != 0
                && !terrain(p).getFlags().contains(Terrain.TerrainFlag.IMPENETRABLE) && tile(p).getGold() > 0);
        assertFalse(seams.isEmpty());
        assertEquals(seams, hitTiles("has", "gold"));
        int gold = seams.stream().mapToInt(p -> tile(p).getGold()).sum();
        Map<String, Object> count = ok("has", "gold", "countOnly", true);
        assertEquals(gold, count.get("gold"));
        assertNull(count.get("hits"));
        List<Map<String, Object>> hits = list(ok("has", "gold", "limit", 1000), "hits");
        assertEquals(count.get("groups"), hits.size());
        assertEquals(gold, hits.stream().mapToInt(h -> ((Number) h.get("gold")).intValue()).sum());
        for (int i = 1; i < hits.size(); i++) {
            assertTrue((int) hits.get(i - 1).get("tiles") >= (int) hits.get(i).get("tiles"), "largest first");
        }
    }

    @Test
    void aRoomIsOneGroupAsTheStatusListsIt() throws IOException {
        Map<String, Object> status = json.readValue(text(tools().call("level_status", Map.of())), new TypeRef<Map<String, Object>>() {
        });
        List<Map<String, Object>> rooms = list(status, "rooms");
        Map<Object, Object> expected = new HashMap<>();
        rooms.forEach(r -> expected.put(r.get("id"), r.get("tiles")));
        List<Map<String, Object>> hits = list(ok("has", "room", "limit", 1000), "hits");
        Map<Object, Object> found = new HashMap<>();
        hits.forEach(h -> found.put(h.get("id"), h.get("tiles")));
        assertEquals(expected, found);
        Map<String, Object> heart = list(ok("room", "dungeon heart", "owner", "me"), "hits").get(0);
        assertEquals("Dungeon Heart", heart.get("room"));
        assertEquals((int) KEEPER, heart.get("owner"));
        assertEquals(tilesWhere(p -> {
            var room = source().map().getRoomControllerByCoordinates(p);
            return room != null && room.getRoom().getName().equals("Dungeon Heart") && tile(p).getOwnerId() == KEEPER;
        }), tilesOf(heart));
    }

    @Test
    void buildableIsWhatTheRoomPlacementOfTheGameAccepts() {
        short lair = source().buildableRooms().stream().filter(r -> r.getName().equals("Lair")).map(Room::getRoomId).findFirst().orElseThrow();
        Predicate<Point> blocked = KeeperActions.constructionBlocked(source());
        Set<Point> expected = tilesWhere(p -> RoomPlacementValidator.validate(source().level(), source().map(), blocked,
                new Vector2f(p.x, p.y), new Vector2f(p.x, p.y), KEEPER, lair, Integer.MAX_VALUE).isValid());
        assertFalse(expected.isEmpty());
        assertEquals(expected, hitTiles("buildable", true));
    }

    @Test
    void claimableAndDiggableAreTheRulesOfTheGame() {
        assertEquals(tilesWhere(p -> source().map().isClaimableTile(p, KEEPER)), hitTiles("claimable", true));
        Set<Point> diggable = tilesWhere(p -> LevelAdviceTools.diggable(terrain(p), tile(p).getOwnerId()));
        assertEquals(diggable, hitTiles("diggable", true));
    }

    @Test
    void filtersCombineAndNearSortsAndCuts() {
        Set<Point> gold = hitTiles("has", "gold");
        int right = source().width() / 2, bottom = source().height() / 2;
        Set<Point> area = hitTiles("has", "gold", "x1", 0, "y1", 0, "x2", right, "y2", bottom);
        assertEquals(gold.stream().filter(p -> p.x <= right && p.y <= bottom).collect(java.util.stream.Collectors.toSet()), area);
        assertEquals(Set.of(), hitTiles("has", "gold", "owner", "me"));

        Point from = gold.iterator().next();
        List<Integer> near = List.of(from.x, from.y);
        List<Map<String, Object>> hits = list(ok("has", "gold", "near", near, "limit", 100), "hits");
        assertEquals(0, hits.get(0).get("distance"));
        for (int i = 1; i < hits.size(); i++) {
            assertTrue((int) hits.get(i - 1).get("distance") <= (int) hits.get(i).get("distance"), hits::toString);
        }
        assertEquals(gold.stream().filter(p -> Vigil.distance(p, from) <= 2).collect(java.util.stream.Collectors.toSet()),
                hitTiles("has", "gold", "near", near, "radius", 2));

        Map<String, Object> cut = ok("has", "gold", "limit", 1);
        assertEquals(1, list(cut, "hits").size());
        assertTrue(((String) cut.get("cut")).startsWith(((int) cut.get("groups") - 1) + " more groups"), cut::toString);
        assertNull(ok("has", "gold", "limit", 1000).get("cut"));
    }

    // ------------------------------------------------------------ details
    @Test
    void detailsGroupEqualTilesAndCoverTheArea() {
        var heart = source().map().getRoomControllers().stream()
                .filter(r -> r.getRoom().getName().equals("Dungeon Heart")).findFirst().orElseThrow();
        Point at = heart.getRoomInstance().getCoordinates().get(0);
        int x1 = Math.max(0, at.x - 2), y1 = Math.max(0, at.y - 2);
        Map<String, Object> answer = ok("x1", x1, "y1", y1, "x2", x1 + 9, "y2", y1 + 9, "details", true);
        List<Map<String, Object>> groups = list(answer, "groups");
        Set<Point> all = new HashSet<>();
        groups.forEach(g -> tilesOf(g).forEach(p -> assertTrue(all.add(p), () -> "twice: " + p)));
        assertEquals(100, all.size());
        assertTrue(groups.size() < 100, "equal tiles are grouped: " + groups.size());
        for (Map<String, Object> group : groups) {
            for (Point p : tilesOf(group)) {
                assertEquals(terrain(p).getName(), group.get("terrain"));
                assertEquals(source().map().isClaimableTile(p, KEEPER), group.containsKey("claimable"), p::toString);
            }
        }
    }

    // ------------------------------------------------------------ arguments
    @Test
    void badArgumentsAreToolErrorsThatHelp() {
        assertTrue(error("terrain", "cheese").contains("this level has"));
        assertTrue(error("room", "cellar").contains("Lair"));
        assertTrue(error("has", "beer").contains("gold, gems, trap, door, room"));
        assertTrue(error("owner", "you").contains("me, enemy, neutral"));
        assertTrue(error("radius", 3).contains("near"));
        assertTrue(error("near", List.of(1)).contains("[x, y]"));
        assertTrue(error("near", List.of(1000, 1)).contains("[x, y]"));
        assertTrue(error("details", true).contains("at most 100 tiles"));
        assertTrue(error("x1", 0, "y1", 0, "x2", 10, "y2", 10, "details", true).contains("this one has 121"));
        assertTrue(error("x1", 0, "y1", 0, "x2", 5, "y2", 5, "details", true, "limit", 2).contains("limit"));
        assertTrue(error("limit", 3).contains("need a filter"));
        assertTrue(error("countOnly", true).contains("need a filter"));
        assertTrue(error("x1", 1).contains("y1"));
        assertTrue(error("x1", 0, "y1", 0, "x2", 1000, "y2", 3).contains("x2"));
    }

    // ------------------------------------------------------------ reading only
    @Test
    void itChangesNothing() throws IOException {
        Vigil vigil = ((Vigil.Watched) source()).vigil();
        long event = vigil.summaryEvent;
        long ticks = source().ticks();
        String before = text(tools().call("level_status", Map.of()));
        ok();
        ok("has", "gold");
        ok("buildable", true);
        ok("x1", 20, "y1", 20, "x2", 29, "y2", 29, "details", true);
        assertEquals(event, vigil.summaryEvent);
        assertEquals(ticks, source().ticks());
        assertEquals(before, text(tools().call("level_status", Map.of())));
    }

    // ------------------------------------------------------------ the fog
    /** The tools of a game that was started with the fog */
    private WorldTools foggy() {
        System.setProperty(LevelMapTools.FOG_PROPERTY, "");
        try {
            Supplier<WorldSource> source = this::source;
            return WorldTools.forGame(json, source);
        } finally {
            System.clearProperty(LevelMapTools.FOG_PROPERTY);
        }
    }

    @Test
    void withTheFogOfTheStartOnlyWhatTheKeeperSeesIsListed() {
        WorldTools foggy = foggy();
        Vigil vigil = ((Vigil.Watched) source()).vigil();

        Map<String, Object> overview = parse(raw(foggy));
        assertEquals("on", overview.get("fog"));
        Map<String, String> legend = get(overview, "legend");
        assertEquals("not seen (fog)", legend.get("?"));

        Set<Point> diggable = hitTiles("diggable", true);
        Map<String, Object> answer = parse(raw(foggy, "diggable", true, "limit", 100000));
        assertEquals("on", answer.get("fog"));
        Set<Point> seen = new HashSet<>();
        list(answer, "hits").forEach(g -> seen.addAll(tilesOf(g)));
        assertEquals(diggable.stream().filter(vigil::sees).collect(java.util.stream.Collectors.toSet()), seen);
        assertTrue(seen.size() < diggable.size(), "the fog hides something");

        Point dark = tilesWhere(p -> !vigil.sees(p)).iterator().next();
        Map<String, Object> details = parse(raw(foggy, "x1", dark.x, "y1", dark.y, "x2", dark.x, "y2", dark.y, "details", true));
        Map<String, Object> group = list(details, "groups").get(0);
        assertEquals(Set.of("notExplored", "tiles", "rects"), group.keySet());
        // no call switches it off
        assertTrue(text(raw(foggy, "fog", false)).contains("unknown argument 'fog'"));
        assertNotNull(ok().get("fog"));
    }
}
