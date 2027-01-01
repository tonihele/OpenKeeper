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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityComponent;
import com.simsilica.es.EntityId;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.utils.Point;

/**
 * level_map on larger campaign levels of the user's Dungeon Keeper II files, skipped without them: its hits against
 * level_tile asked tile by tile, and a room of another keeper that the fog shows only in part.
 */
@ExtendWith(Dk2SettingGuard.class)
class LevelMapRealLevelsTest {

    private LevelWorld world;

    private WorldTools load(String level) {
        LevelConfig.Source source = null;
        try {
            source = LevelConfig.fromEnvironment().resolve(level);
        } catch (ToolException e) {
            assumeTrue(false, "SKIPPED, no Dungeon Keeper II data: " + e.getMessage());
        }
        world = new LevelWorld(source.dk2(), source.mapFile(), source.name(), source.textsFolder(), source.textsName(), 1, 1);
        return WorldTools.forGame(McpWorldServer.jsonMapper(), () -> world);
    }

    @AfterEach
    void tearDown() {
        if (world != null) {
            world.close();
        }
    }

    private static Map<String, Object> ok(WorldTools tools, String name, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        McpSchema.CallToolResult result = tools.call(name, arguments);
        String text = ((McpSchema.TextContent) result.content().get(0)).text();
        assertFalse(result.isError(), text);
        try {
            return McpWorldServer.jsonMapper().readValue(text, new TypeRef<Map<String, Object>>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> hits(Map<String, Object> answer) {
        return (List<Map<String, Object>>) answer.get("hits");
    }

    @Test
    void theHitsOfLevelThreeAreWhatLevelTileSaysTileByTile() {
        WorldTools tools = load("3");
        Set<Point> gold = new HashSet<>();
        Set<Point> rooms = new HashSet<>();
        int amount = 0;
        for (int y = 0; y < world.height(); y++) {
            for (int x = 0; x < world.width(); x++) {
                Map<String, Object> tile = ok(tools, "level_tile", "x", x, "y", y);
                int here = (Integer) tile.get("gold");
                if (here > 0 && tile.get("terrain").equals("Gold")) {
                    gold.add(new Point(x, y));
                    amount += here;
                }
                if (tile.get("room") != null) {
                    rooms.add(new Point(x, y));
                }
            }
        }
        assertFalse(gold.isEmpty());

        Map<String, Object> answer = ok(tools, "level_map", "has", "gold", "limit", 1000);
        Set<Point> found = new HashSet<>();
        hits(answer).forEach(g -> found.addAll(LevelMapContract.tilesOf(g)));
        assertEquals(gold, found);
        assertEquals(amount, answer.get("gold"));

        Set<Point> inRooms = new HashSet<>();
        hits(ok(tools, "level_map", "has", "room", "limit", 1000)).forEach(g -> inRooms.addAll(LevelMapContract.tilesOf(g)));
        assertEquals(rooms, inRooms);
    }

    private Set<Point> tilesOfHits(WorldTools tools, Object... keysAndValues) {
        Object[] all = Arrays.copyOf(keysAndValues, keysAndValues.length + 2);
        all[keysAndValues.length] = "limit";
        all[keysAndValues.length + 1] = 1000;
        Set<Point> result = new HashSet<>();
        hits(ok(tools, "level_map", all)).forEach(g -> result.addAll(LevelMapContract.tilesOf(g)));
        return result;
    }

    private Set<Point> tilesWithA(Class<? extends EntityComponent> component) {
        Set<Point> result = new HashSet<>();
        for (EntityId id : world.entityData().findEntities(null, component, Position.class)) {
            result.add(world.tileOf(id));
        }
        return result;
    }

    @Test
    void trapsDoorsTaggedAndDamagedTilesAreFound() {
        WorldTools tools = load("3");
        world.step(1);
        Set<Point> traps = tilesWithA(TrapComponent.class);
        assertFalse(traps.isEmpty());
        assertEquals(traps, tilesOfHits(tools, "has", "trap"));
        Set<Point> doors = tilesWithA(DoorComponent.class);
        assertFalse(doors.isEmpty());
        assertEquals(doors, tilesOfHits(tools, "has", "door"));

        assertEquals(Set.of(), tilesOfHits(tools, "tagged", true));
        Point gold = tilesOfHits(tools, "has", "gold").iterator().next();
        ok(tools, "level_tag_tiles", "x1", gold.x, "y1", gold.y, "x2", gold.x, "y2", gold.y);
        world.step(1);
        assertEquals(Set.of(gold), tilesOfHits(tools, "tagged", true));

        Set<Point> before = tilesOfHits(tools, "damaged", true);
        Point own = tilesOfHits(tools, "owner", "me").stream().filter(p -> !before.contains(p)).findFirst().orElseThrow();
        IMapTileController tile = world.map().getMapData().getTile(own);
        tile.setHealth(tile.getMaxHealth() - 1);
        assertTrue(tilesOfHits(tools, "damaged", true).contains(own));
    }

    @Test
    void aRoomOfAnotherKeeperThatIsSeenInPartSaysPartlyHidden() {
        load("5");
        System.setProperty(LevelMapTools.FOG_PROPERTY, "true");
        WorldTools foggy;
        try {
            foggy = WorldTools.forGame(McpWorldServer.jsonMapper(), () -> world);
        } finally {
            System.clearProperty(LevelMapTools.FOG_PROPERTY);
        }
        Vigil vigil = world.vigil();
        Creature imp = world.level().getCreatureList().stream().filter(c -> c.getName().equals("Imp")).findFirst().orElseThrow();

        // The largest room of another keeper that is dark, approached from further away until a part of it shows
        List<IRoomController> dark = world.map().getRoomControllers().stream()
                .filter(r -> world.map().getMapData().getTile(r.getRoomInstance().getCoordinates().get(0)).getOwnerId() != 3)
                .filter(r -> r.getRoomInstance().getCoordinates().stream().noneMatch(vigil::sees))
                .sorted(Comparator.comparingInt((IRoomController r) -> r.getRoomInstance().getCoordinates().size()).reversed())
                .toList();
        for (IRoomController room : dark) {
            List<Point> tiles = room.getRoomInstance().getCoordinates();
            for (Point from : floorAround(tiles)) {
                world.game().getGameWorldController().getCreaturesController().spawnCreature(imp.getCreatureId(), (short) 3, 1,
                        new Vector2f(from.x, from.y), ICreaturesController.SpawnType.PLACE);
                vigil.observe();
                long seen = tiles.stream().filter(vigil::sees).count();
                if (seen == tiles.size()) {
                    break;
                }
                if (seen > 0) {
                    Map<String, Object> hit = hits(ok(foggy, "level_map", "has", "room", "limit", 1000)).stream()
                            .filter(h -> h.get("id").equals((int) WorldTools.roomId(world.map(), room))).findFirst().orElseThrow();
                    assertEquals(true, hit.get("partlyHidden"), hit::toString);
                    assertEquals((int) seen, hit.get("tiles"));
                    assertTrue(LevelMapContract.tilesOf(hit).stream().allMatch(vigil::sees));
                    return;
                }
            }
        }
        fail("no room of level 5 could be seen in part");
    }

    /** Open floor within 9 tiles of the tiles, the furthest first */
    private List<Point> floorAround(List<Point> tiles) {
        List<Point> result = new ArrayList<>();
        for (int y = 0; y < world.height(); y++) {
            for (int x = 0; x < world.width(); x++) {
                Point p = new Point(x, y);
                if (!world.map().isSolid(p) && !world.map().isWater(p) && !world.map().isLava(p) && distance(p, tiles) <= 9
                        && distance(p, tiles) > 0) {
                    result.add(p);
                }
            }
        }
        result.sort(Comparator.comparingInt((Point p) -> distance(p, tiles)).reversed());
        return result;
    }

    private static int distance(Point p, List<Point> tiles) {
        return tiles.stream().mapToInt(t -> Vigil.distance(p, t)).min().orElseThrow();
    }
}
