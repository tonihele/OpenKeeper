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

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Mana;
import toniarts.openkeeper.game.listener.PlayerActionListener;
import toniarts.openkeeper.game.map.MapTileController;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.BRIDGE_ROOM;
import static toniarts.openkeeper.game.controller.WorldHarness.BRIDGE_TERRAIN;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.TREASURY_TERRAIN;
import static toniarts.openkeeper.game.controller.WorldHarness.WATER;

/**
 * A bridge over the water gives mana and is given back to the water when it is sold or destroyed
 */
class GameWorldBridgeTest {

    private WorldHarness w;
    private GameWorldController world;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.addRoom(WorldFixtures.room(BRIDGE_ROOM, "Bridge", BRIDGE_TERRAIN, 50, 50, Room.TileConstruction.QUAD,
                Room.RoomFlag.BUILDABLE, Room.RoomFlag.PLACEABLE_ON_WATER));
        w.fill(1, 1, 2, 1, TREASURY_TERRAIN, KEEPER);
        w.keepers.get(KEEPER).setDungeonHeartLocation(new Point(1, 1));
        w.playersById.put(KEEPER, WorldFixtures.player(KEEPER, 1000));
        w.fill(3, 4, 5, 4, WATER, WorldHarness.NEUTRAL);
        world = w.start();
    }

    @Test
    void bridgeIsBuiltOverTheWaterNextToOurFloor() {
        List<String> told = new ArrayList<>();
        world.addListener(new PlayerActionListener() {
            @Override
            public void onBuild(short keeperId, List<Point> tiles) {
                told.add("build " + tiles.size());
            }

            @Override
            public void onSold(short keeperId, List<Point> tiles) {
            }

            @Override
            public void onRoomSelectionComplete(short keeperId, List<Point> tiles) {
                told.add("complete " + tiles.size());
            }
        });

        w.build(3, 4, 5, 4, KEEPER, BRIDGE_ROOM);

        for (int x = 3; x <= 5; x++) {
            assertEquals(BRIDGE_TERRAIN, w.tile(x, 4).getTerrainId());
            assertEquals(KEEPER, w.tile(x, 4).getOwnerId());
            assertEquals(MapTileController.BRIDGE_MANA_GAIN,
                    w.entityData.getComponent(w.tile(x, 4).getEntityId(), Mana.class).manaGeneration,
                    "A bridge tile gives mana to its owner");
        }
        assertEquals(850, w.keepers.get(KEEPER).getGold());
        assertEquals(List.of("build 1", "build 1", "build 1", "complete 3"), told);
    }

    @Test
    void soldBridgeGoesBackToWaterAndGivesNoMoreMana() {
        w.build(3, 4, 5, 4, KEEPER, BRIDGE_ROOM);

        w.sell(3, 4, 5, 4, KEEPER);

        for (int x = 3; x <= 5; x++) {
            assertEquals(WATER, w.tile(x, 4).getTerrainId());
            assertEquals(0, w.entityData.getComponent(w.tile(x, 4).getEntityId(), Mana.class).manaGeneration);
            assertNull(w.roomAt(x, 4));
        }
    }

    @Test
    void destroyedBridgeTilesBecomeWaterAgain() {
        w.build(3, 4, 5, 4, KEEPER, BRIDGE_ROOM);

        world.destroyRoomTiles(List.of(new Point(4, 4)));

        assertEquals(WATER, w.tile(4, 4).getTerrainId());
        assertEquals(BRIDGE_TERRAIN, w.tile(3, 4).getTerrainId());
        assertNotNull(w.roomAt(3, 4));
        assertTrue(w.roomAt(3, 4).getRoomInstance().getCoordinates().contains(new Point(3, 4)));
    }
}
