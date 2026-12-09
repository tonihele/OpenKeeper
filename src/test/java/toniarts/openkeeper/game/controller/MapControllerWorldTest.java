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
package toniarts.openkeeper.game.controller;

import com.jme3.math.Vector2f;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.listener.MapListener;
import toniarts.openkeeper.game.listener.RoomListener;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.RIVAL;
import static toniarts.openkeeper.game.controller.WorldHarness.TREASURY_TERRAIN;

/**
 * The map controller of the synthetic level: what is tagged, flashed, revealed and captured is told to the listeners
 */
class MapControllerWorldTest {

    private final List<String> mapEvents = new ArrayList<>();
    private final List<String> roomEvents = new ArrayList<>();
    private WorldHarness w;
    private MapController map;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.fill(1, 1, 2, 1, TREASURY_TERRAIN, KEEPER);
        w.keepers.get(KEEPER).setDungeonHeartLocation(new Point(1, 1));
        w.playersById.put(KEEPER, WorldFixtures.player(KEEPER, 0));
        map = (MapController) w.start().getMapController();
        map.addListener(mapListener(mapEvents));
    }

    private static MapListener mapListener(List<String> log) {
        return WorldHarness.proxy(MapListener.class, (method, args) -> {
            log.add(method.getName() + java.util.Arrays.deepToString(args));
            return null;
        });
    }

    private static RoomListener roomListener(List<String> log) {
        return WorldHarness.proxy(RoomListener.class, (method, args) -> {
            log.add(method.getName());
            return null;
        });
    }

    @Test
    void onlyTaggableTilesCanBeSelectedAndTheyCanBeUnselected() {
        map.selectTiles(new Vector2f(0, 0), new Vector2f(2, 2), true, KEEPER);

        assertTrue(map.isSelected(new Point(0, 0), KEEPER));
        assertTrue(map.isSelected(new Point(1, 0), KEEPER));
        assertFalse(map.isSelected(new Point(1, 1), KEEPER), "Our own floor is not taggable");
        assertFalse(map.isSelected(new Point(0, 0), RIVAL), "Selections are per player");
        assertTrue(w.events.stream().anyMatch(e -> e.length > 1 && e[1] == GameEventType.TILES_TAGGED));
        assertTrue(mapEvents.stream().anyMatch(e -> e.startsWith("onTilesChange")));

        map.selectTiles(new Vector2f(0, 0), new Vector2f(2, 2), false, KEEPER);
        assertFalse(map.isSelected(new Point(0, 0), KEEPER));
    }

    @Test
    void selectingNothingTellsNobody() {
        mapEvents.clear();
        w.events.clear();

        map.selectTiles(new Vector2f(4, 4), new Vector2f(5, 5), true, KEEPER);

        assertTrue(w.events.isEmpty());
    }

    @Test
    void flashedTilesAreAnnouncedOnceAndTimedFlashesWearOff() {
        List<Point> points = List.of(new Point(3, 3), new Point(4, 3));

        map.flashTiles(points, KEEPER, 1);
        map.flashTiles(points, KEEPER, 0);

        assertEquals(1, mapEvents.stream().filter(e -> e.startsWith("onTileFlash")).count(), "Already flashing tiles are not announced again");
        assertTrue(w.tile(3, 3).isFlashed(KEEPER));
        assertFalse(w.tile(3, 3).isFlashed(RIVAL));

        for (int i = 0; i < 4; i++) {
            map.processTick(0.5f);
        }

        assertFalse(w.tile(3, 3).isFlashed(KEEPER));
        assertEquals(2, mapEvents.stream().filter(e -> e.startsWith("onTileFlash")).count());
        assertTrue(mapEvents.get(mapEvents.size() - 1).contains("false"));
    }

    @Test
    void unflashingOnlyAnnouncesTilesThatWereFlashing() {
        map.flashTiles(List.of(new Point(3, 3)), KEEPER, 0);
        mapEvents.clear();

        map.unFlashTiles(List.of(new Point(3, 3), new Point(5, 5)), KEEPER);
        map.unFlashTiles(List.of(new Point(3, 3)), KEEPER);

        assertEquals(1, mapEvents.size());
        assertTrue(mapEvents.get(0).startsWith("onTileFlash"));
    }

    @Test
    void revealsAndFogChangesGoToTheListeners() {
        List<Point> points = List.of(new Point(3, 3));

        map.revealTiles(points, KEEPER);
        map.concealTiles(points, KEEPER);
        map.revealSightOfEvil(new Point(2, 2), 3, 40, KEEPER);
        map.disableFogOfWar(KEEPER);
        map.resetFogOfWar(KEEPER);

        assertEquals(List.of("onTilesReveal[[(3,3)], true, 3]", "onTilesReveal[[(3,3)], false, 3]",
                "onSightOfEvil[(2,2), 3, 40, 3]", "onFogOfWarDisabled[3]", "onFogOfWarReset[3]"), mapEvents);
    }

    @Test
    void capturedRoomChangesHandsAndBothOwnersAreTold() {
        List<String> keeperEvents = new ArrayList<>();
        List<String> rivalEvents = new ArrayList<>();
        RoomListener keeperListener = roomListener(keeperEvents);
        map.addListener(KEEPER, keeperListener);
        map.addListener(RIVAL, roomListener(rivalEvents));
        IRoomController room = w.roomAt(1, 1);

        map.transferRoom(room, RIVAL);

        assertEquals(RIVAL, w.tile(1, 1).getOwnerId());
        assertEquals(RIVAL, w.tile(2, 1).getOwnerId());
        assertEquals(RIVAL, room.getOwnerId());
        assertEquals(List.of("onCapturedByEnemy"), keeperEvents);
        assertEquals(List.of("onCaptured"), rivalEvents);

        map.removeListener(KEEPER, keeperListener);
        map.removeListener((short) 70, keeperListener);
        map.transferRoom(room, KEEPER);
        assertEquals(List.of("onCapturedByEnemy"), keeperEvents, "Removed listeners hear nothing");
    }

    @Test
    void removedMapListenersAreNotTold() {
        List<String> log = new ArrayList<>();
        MapListener listener = mapListener(log);
        map.addListener(listener);
        map.removeListener(listener);

        map.disableFogOfWar(KEEPER);

        assertTrue(log.isEmpty());
    }

    @Test
    void terrainBatchesAreTheConnectedTilesOfTheSameKind() {
        Set<Point> batch = map.getTerrainBatches(List.of(new Point(1, 1)), 0, 9, 0, 9);
        assertEquals(Set.of(new Point(1, 1), new Point(2, 1)), batch);

        // The constraints cut the batch
        Set<Point> cut = map.getTerrainBatches(List.of(new Point(1, 1)), 0, 2, 0, 9);
        assertEquals(Set.of(new Point(1, 1)), cut);

        // Floor around the treasury is one big batch, and starting outside the box finds nothing
        assertTrue(map.getTerrainBatches(List.of(new Point(4, 4)), 0, 9, 0, 9).size() > 30);
        assertTrue(map.getTerrainBatches(List.of(new Point(20, 20)), 0, 9, 0, 9).isEmpty());
    }

    @Test
    void terrainCanBeAlteredWithAnOwnerAndAMissingTileIsIgnored() {
        mapEvents.clear();

        map.alterTerrain(new Point(5, 5), WorldHarness.WALL, RIVAL);
        map.alterTerrain(new Point(6, 6), WorldHarness.WALL, (short) 0);
        map.alterTerrain(new Point(-4, 90), WorldHarness.WALL, KEEPER);

        assertEquals(WorldHarness.WALL, w.tile(5, 5).getTerrainId());
        assertEquals(RIVAL, w.tile(5, 5).getOwnerId());
        assertEquals(KEEPER, w.tile(6, 6).getOwnerId(), "Owner 0 leaves the owner as it was");
        assertEquals(2, mapEvents.size());
    }

    @Test
    void mapQueriesAnswerFromTheTiles() {
        assertTrue(map.isTaggable(new Point(0, 0)));
        assertFalse(map.isTaggable(new Point(4, 4)));
        assertTrue(map.isSolid(new Point(0, 0)));
        assertFalse(map.isSolid(new Point(4, 4)));
        assertFalse(map.isWater(new Point(4, 4)));
        assertFalse(map.isLava(new Point(4, 4)));
        assertEquals(0, map.getPlayerSkeletonCapacity(KEEPER));
        assertNull(map.getRoomControllerByCoordinates(new Point(4, 4)));
        assertEquals(1, map.getRoomsByFunction(toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType.GOLD, KEEPER).size());
    }
}
