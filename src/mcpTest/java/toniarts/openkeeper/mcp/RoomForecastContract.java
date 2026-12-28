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

import com.simsilica.es.EntityData;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.GameWorldController;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.utils.Point;

/**
 * level_room_forecast against the room the game then builds, and the used/maximum of level_summary against
 * level_status. The same for every source of a game, on level 1 of the user's Dungeon Keeper II files; the floor for
 * the rooms is made in the rock, as if dug out and claimed.
 */
abstract class RoomForecastContract {

    static final short KEEPER = 3;

    final McpJsonMapper json = McpWorldServer.jsonMapper();
    private final List<int[]> used = new ArrayList<>();
    private short claimed;
    private short earth;

    abstract WorldTools tools();

    abstract WorldSource source();

    abstract EntityData entities();

    abstract void run(int ticks);

    // ------------------------------------------------------------ helpers
    private McpSchema.CallToolResult raw(String name, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return tools().call(name, arguments);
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

    private void unlock(String room) {
        var type = source().buildableRooms().stream().filter(r -> r.getName().equalsIgnoreCase(room)).findFirst().orElseThrow();
        source().game().getPlayerController(KEEPER).getRoomControl().setTypeAvailable(type, true, true);
    }

    private IMapTileController mapTile(int x, int y) {
        return (IMapTileController) source().map().getMapData().getTile(new Point(x, y));
    }

    private Terrain terrain(int x, int y) {
        return source().level().getTerrain(mapTile(x, y).getTerrainId());
    }

    /**
     * A rectangle of rock that takes walls, with a ring of the same round it: made of a place where nobody and nothing
     * is and no room, away from the other places of the test
     */
    private int[] rock(int width, int height) {
        for (int y = 2; y < source().height() - height - 2; y++) {
            for (int x = 2; x < source().width() - width - 2; x++) {
                if (isEmpty(x - 1, y - 1, width + 2, height + 2) && !taken(x - 1, y - 1, width + 2, height + 2)) {
                    used.add(new int[]{x - 1, y - 1, width + 2, height + 2});
                    short earth = earth();
                    for (int i = x - 1; i <= x + width; i++) {
                        for (int j = y - 1; j <= y + height; j++) {
                            mapTile(i, j).setTerrainId(earth);
                            mapTile(i, j).setOwnerId((short) 0);
                        }
                    }
                    return new int[]{x, y};
                }
            }
        }
        throw new AssertionError("no place of " + width + "x" + height);
    }

    private boolean taken(int x, int y, int width, int height) {
        return used.stream().anyMatch(u -> x < u[0] + u[2] && u[0] < x + width && y < u[1] + u[3] && u[1] < y + height);
    }

    private boolean isEmpty(int x, int y, int width, int height) {
        for (int i = x; i < x + width; i++) {
            for (int j = y; j < y + height; j++) {
                if (terrain(i, j).getFlags().contains(Terrain.TerrainFlag.ROOM) || mapTile(i, j).getOwnerId() == KEEPER
                        || toniarts.openkeeper.game.controller.KeeperActions.constructionBlocked(source()).test(new Point(i, j))) {
                    return false;
                }
            }
        }
        return true;
    }

    /** The diggable rock most of the level is made of, it takes room walls */
    private short earth() {
        if (earth == 0) {
            Map<Short, Integer> counts = new HashMap<>();
            for (int x = 0; x < source().width(); x++) {
                for (int y = 0; y < source().height(); y++) {
                    var flags = terrain(x, y).getFlags();
                    if (flags.contains(Terrain.TerrainFlag.SOLID) && flags.contains(Terrain.TerrainFlag.ALLOW_ROOM_WALLS)
                            && mapTile(x, y).getOwnerId() != KEEPER) {
                        counts.merge(mapTile(x, y).getTerrainId(), 1, Integer::sum);
                    }
                }
            }
            earth = counts.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
        }
        return earth;
    }

    /** Claimed floor of the keeper, as if it had been dug out and claimed: the terrain of floor it has already */
    private void carve(int x, int y, int width, int height) {
        short floor = ownFloor();
        for (int i = x; i < x + width; i++) {
            for (int j = y; j < y + height; j++) {
                mapTile(i, j).setTerrainId(floor);
                mapTile(i, j).setOwnerId(KEEPER);
            }
        }
    }

    private short ownFloor() {
        if (claimed == 0) {
            for (int x = 0; x < source().width() && claimed == 0; x++) {
                for (int y = 0; y < source().height() && claimed == 0; y++) {
                    var flags = terrain(x, y).getFlags();
                    if (mapTile(x, y).getOwnerId() == KEEPER && !flags.contains(Terrain.TerrainFlag.SOLID)
                            && !flags.contains(Terrain.TerrainFlag.ROOM)) {
                        claimed = mapTile(x, y).getTerrainId();
                    }
                }
            }
        }
        return claimed;
    }

    private void gold() {
        ((GameWorldController) source().game().getGameWorldController()).addGold(KEEPER, 30000);
    }

    private static Object[] rect(String type, int x, int y, int width, int height) {
        return new Object[]{"type", type, "x1", x, "y1", y, "x2", x + width - 1, "y2", y + height - 1};
    }

    /**
     * Builds row by row, the keeper can't pay a large room at once, waits until it stands and returns the maximum by
     * what is counted of the room on the first tile
     */
    private Map<String, Integer> build(String type, int x, int y, int width, int height) {
        for (int row = 0; row < height; row++) {
            gold();
            ok("level_build_room", rect(type, x, y + row, width, 1));
            run(width + 4);
        }
        return places(x, y);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Integer> places(int x, int y) {
        Map<String, Object> room = (Map<String, Object>) ok("level_tile", "x", x, "y", y).get("room");
        Map<String, Integer> places = new LinkedHashMap<>();
        ((Map<String, String>) room.get("use")).forEach((type, use) -> places.put(type, Integer.parseInt(use.split("/")[1])));
        return places;
    }

    private static int tiles(Map<String, Object> answer) {
        return ((Number) answer.get("tiles")).intValue();
    }

    /** Forecasts and builds the shape in fresh rock, with a floor margin around it if there are to be no walls */
    private Map<String, Integer> forecastEqualsBuilt(String type, int width, int height, int margin) {
        unlock(type);
        int[] at = rock(width + 2 * margin, height + 2 * margin);
        carve(at[0], at[1], width + 2 * margin, height + 2 * margin);
        int x = at[0] + margin;
        int y = at[1] + margin;
        Map<String, Object> forecast = ok("level_room_forecast", rect(type, x, y, width, height));
        assertEquals(width * height, tiles(forecast), forecast::toString);
        assertNull(forecast.get("joins"), forecast::toString);
        Map<String, Integer> built = build(type, x, y, width, height);
        assertEquals(built, forecast.get("places"), () -> type + " " + width + "x" + height + " margin " + margin + ": " + forecast);
        // The level is small, the place is used again
        ok("level_sell", "x1", at[0], "y1", at[1], "x2", at[0] + width + 2 * margin - 1, "y2", at[1] + height + 2 * margin - 1);
        run(width + height + 8);
        used.remove(used.size() - 1);
        for (int i = at[0]; i < at[0] + width + 2 * margin; i++) {
            for (int j = at[1]; j < at[1] + height + 2 * margin; j++) {
                assertFalse(terrain(i, j).getFlags().contains(Terrain.TerrainFlag.ROOM), "not sold");
                mapTile(i, j).setTerrainId(earth());
                mapTile(i, j).setOwnerId((short) 0);
            }
        }
        return built;
    }

    private String json(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ------------------------------------------------------------ the forecast
    @Test
    void theForecastIsWhatTheBuiltRoomHoldsInAllShapesWithAndWithoutWalls() {
        List<String> differences = new ArrayList<>();
        for (String type : List.of("Training Room", "Library", "Work Shop")) {
            for (int[] size : new int[][]{{3, 3}, {5, 5}, {6, 5}, {3, 6}}) {
                Map<String, Integer> walls = forecastEqualsBuilt(type, size[0], size[1], 0);
                Map<String, Integer> open = forecastEqualsBuilt(type, size[0], size[1], 1);
                System.out.println("forecast " + type + " " + size[0] + "x" + size[1] + " walls " + walls + " open " + open);
                if (!walls.equals(open)) {
                    differences.add(type);
                }
            }
        }
        // Walls do matter, so the comparison with them is not the one without them
        assertFalse(differences.isEmpty());
    }

    @Test
    void theForecastIsWhatOtherRoomTypesHold() {
        for (String type : List.of("Lair", "Guard Room", "Hatchery", "Treasury")) {
            forecastEqualsBuilt(type, 5, 5, 0);
            forecastEqualsBuilt(type, 4, 3, 1);
        }
        for (String type : List.of("Prison", "Torture Chamber", "Casino", "Temple")) {
            System.out.println("forecast " + type + " 5x5 " + forecastEqualsBuilt(type, 5, 5, 0));
        }
    }

    @Test
    void anExtensionIsForecastAsTheJoinedRoom() {
        for (String type : List.of("Training Room", "Lair", "Work Shop")) {
            unlock(type);
            int[] at = rock(8, 6);
            int x = at[0];
            int y = at[1];
            carve(x, y, 8, 6);
            Map<String, Integer> before = build(type, x, y, 4, 4);
            // An L: beside the lower part of the first room
            Map<String, Object> forecast = ok("level_room_forecast", rect(type, x + 4, y + 1, 4, 5));
            assertEquals(1, ((List<?>) forecast.get("joins")).size(), forecast::toString);
            assertEquals(36, ((Number) forecast.get("tilesAfter")).intValue(), forecast::toString);
            assertEquals(before, forecast.get("placesBefore"), forecast::toString);
            System.out.println("EXAMPLE " + type + " " + json(forecast));
        Map<String, Integer> after = build(type, x + 4, y + 1, 4, 5);
            assertEquals(after, forecast.get("places"), forecast::toString);
            after.forEach((counted, max) -> assertEquals(max - before.get(counted),
                    ((Number) ((Map<?, ?>) forecast.get("newPlaces")).get(counted)).intValue(), forecast::toString));
        }
    }

    @Test
    void aGraveyardWithRandomCryptsIsForecastAsARange() {
        unlock("Graveyard");
        Map<String, Integer> small = forecastEqualsBuilt("Graveyard", 5, 5, 0);
        assertEquals(Map.of("corpse", 8), small);

        int[] at = rock(7, 7);
        carve(at[0], at[1], 7, 7);
        Map<String, Object> forecast = ok("level_room_forecast", rect("Graveyard", at[0], at[1], 7, 7));
        assertEquals(Map.of("corpse", "21..24"), forecast.get("places"), forecast::toString);
        assertEquals(forecast, ok("level_room_forecast", rect("Graveyard", at[0], at[1], 7, 7)));
        int built = build("Graveyard", at[0], at[1], 7, 7).get("corpse");
        assertTrue(built >= 21 && built <= 24, "built " + built);
    }

    @Test
    void theForecastChangesNothing() {
        unlock("Training Room");
        unlock("Graveyard");
        int[] at = rock(7, 7);
        carve(at[0], at[1], 7, 3);
        gold();
        run(2);
        Map<String, Object> status = ok("level_status");
        String events = ok("level_events").toString();
        int things = entities().findEntities(null, Position.class).size();
        List<Short> terrain = terrainOf(at);
        long first = entities().createEntity().getId();

        for (String type : List.of("Training Room", "Graveyard")) {
            ok("level_room_forecast", rect(type, at[0], at[1], 7, 7));
        }

        assertEquals(first + 1, entities().createEntity().getId(), "the game's entities were used");
        assertEquals(things, entities().findEntities(null, Position.class).size());
        assertEquals(terrain, terrainOf(at));
        assertEquals(status, ok("level_status"));
        assertEquals(events, ok("level_events").toString());
    }

    private List<Short> terrainOf(int[] at) {
        List<Short> terrain = new ArrayList<>();
        for (int x = at[0]; x < at[0] + 7; x++) {
            for (int y = at[1]; y < at[1] + 7; y++) {
                terrain.add(mapTile(x, y).getTerrainId());
            }
        }
        return terrain;
    }

    @Test
    void rockIsForecastAsDrawn() {
        unlock("Training Room");
        int[] at = rock(6, 5);
        Map<String, Object> forecast = ok("level_room_forecast", rect("Training Room", at[0], at[1], 6, 5));
        assertEquals(0, tiles(forecast), forecast::toString);
        assertEquals(30, ((Number) forecast.get("tilesLeftOut")).intValue(), forecast::toString);
        assertNull(forecast.get("places"), forecast::toString);
        Object drawn = forecast.get("asDrawn");
        // Dug out and claimed later, with the walls it has now
        carve(at[0], at[1], 6, 5);
        assertEquals(build("Training Room", at[0], at[1], 6, 5), ((Map<?, ?>) drawn).get("places"), forecast::toString);

        // Half of it floor: what is built now, and the whole as drawn
        int[] half = rock(6, 5);
        carve(half[0], half[1], 3, 5);
        Map<String, Object> partly = ok("level_room_forecast", rect("Training Room", half[0], half[1], 6, 5));
        assertEquals(15, tiles(partly), partly::toString);
        assertNotEquals(partly.get("places"), ((Map<?, ?>) partly.get("asDrawn")).get("places"), partly::toString);
        assertEquals(build("Training Room", half[0], half[1], 6, 5), partly.get("places"), partly::toString);
    }

    @Test
    void badArgumentsAndRoomsTheKeeperCantBuildAreRefused() {
        assertTrue(error("level_room_forecast", rect("Training Room", 3, 3, 3, 3)).contains("Training Room"));
        unlock("Lair");
        assertTrue(error("level_room_forecast", rect("Bathroom", 3, 3, 3, 3)).contains("unknown room type"));
        assertTrue(error("level_room_forecast", "type", "Lair", "x1", 1, "y1", 1, "x2", 1000, "y2", 1).contains("x2"));
        assertTrue(error("level_room_forecast", rect("Lair", 0, 0, 21, 20)).contains("at most 400"));
        assertTrue(error("level_room_forecast", "type", "Lair", "x1", 1, "y1", 1, "x2", 1).contains("y2"));
    }

    // ------------------------------------------------------------ level_summary
    @Test
    @SuppressWarnings("unchecked")
    void theSummaryTellsUsedAndMaximumAsTheStatusDoes() {
        for (String type : List.of("Training Room", "Library", "Lair")) {
            unlock(type);
        }
        int[] one = rock(5, 5);
        carve(one[0], one[1], 5, 5);
        build("Training Room", one[0], one[1], 5, 5);
        int[] two = rock(3, 3);
        carve(two[0], two[1], 3, 3);
        build("Training Room", two[0], two[1], 3, 3);
        int[] three = rock(4, 4);
        carve(three[0], three[1], 4, 4);
        build("Library", three[0], three[1], 4, 4);

        Map<String, List<String>> expected = new LinkedHashMap<>();
        List<Map<String, Object>> rooms = new ArrayList<>((List<Map<String, Object>>) ok("level_status").get("rooms"));
        rooms.removeIf(room -> ((Number) room.get("owner")).intValue() != KEEPER);
        rooms.sort((a, b) -> Integer.compare(((Number) b.get("tiles")).intValue(), ((Number) a.get("tiles")).intValue()));
        for (Map<String, Object> room : rooms) {
            Map<String, String> use = (Map<String, String>) room.get("use");
            expected.computeIfAbsent((String) room.get("type"), k -> new ArrayList<>()).add(use.isEmpty() ? "-"
                    : String.join(", ", use.entrySet().stream().map(e -> e.getKey() + " " + e.getValue()).toList()));
        }
        Map<String, Object> summary = ok("level_summary");
        System.out.println("EXAMPLE summary " + json(summary));
        System.out.println("level_summary rooms " + summary.get("rooms") + " roomUse " + summary.get("roomUse"));
        assertEquals(expected, summary.get("roomUse"));
        assertEquals(List.of(25, 9), ((Map<?, ?>) summary.get("rooms")).get("Training Room"));
        assertEquals(2, ((List<?>) ((Map<?, ?>) summary.get("roomUse")).get("Training Room")).size());
    }
}
