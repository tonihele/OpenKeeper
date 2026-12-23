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
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.game.map.FakeMapInformation;
import toniarts.openkeeper.game.map.FakeMapTile;
import toniarts.openkeeper.tools.convert.map.BridgeRoomFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static toniarts.openkeeper.tools.convert.map.Terrain.TerrainFlag.OWNABLE;
import static toniarts.openkeeper.tools.convert.map.Terrain.TerrainFlag.ROOM;
import static toniarts.openkeeper.tools.convert.map.Terrain.TerrainFlag.SOLID;
import static toniarts.openkeeper.tools.convert.map.Terrain.TerrainFlag.WATER;

/**
 * A bridge drag is built on the water tiles joined to the keeper's land,
 * wherever the drag starts (DKII.EXE 0x4C57F0)
 */
class BridgePlacementTest {

    private static final short PLAYER = Player.KEEPER1_ID;

    private static final short ROCK = 1;
    private static final short WATER_ID = 4;
    private static final short CLAIMED_PATH = 8;

    private static final Room WOODEN_BRIDGE = BridgeRoomFixtures.woodenBridge();
    private static final Map<Short, Terrain> TERRAINS = Map.of(
            ROCK, terrain(ROCK, SOLID),
            WATER_ID, terrain(WATER_ID, WATER),
            CLAIMED_PATH, terrain(CLAIMED_PATH, OWNABLE),
            BridgeRoomFixtures.WOODEN_BRIDGE_TERRAIN_ID, terrain(BridgeRoomFixtures.WOODEN_BRIDGE_TERRAIN_ID, OWNABLE, ROOM));

    private FakeMapData mapData;
    private FakeMapInformation mapInformation;

    @BeforeEach
    void setUp() {

        // The keeper's shore on the west, water east of it
        mapData = new FakeMapData(7, 5);
        mapInformation = new FakeMapInformation(mapData, TERRAINS);
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 5; y++) {
                setTile(new Point(x, y), x == 0 ? CLAIMED_PATH : WATER_ID, x == 0 ? PLAYER : Player.NEUTRAL_PLAYER_ID);
            }
        }
    }

    @Test
    void dragStartedOutOnTheWaterReachingTheShoreIsBuilt() {
        RoomPlacementValidator.Result result = validate(new Point(4, 2), new Point(1, 2), 1000);

        assertEquals(RoomPlacementValidator.Failure.NONE, result.failure());
        assertEquals(4, result.plots().size());
    }

    @Test
    void dragStartedAwayFromABridgeReachingItIsBuilt() {
        buildBridge(new Point(1, 2), new Point(2, 2));

        RoomPlacementValidator.Result result = validate(new Point(5, 2), new Point(3, 2), 1000);

        assertEquals(RoomPlacementValidator.Failure.NONE, result.failure());
        assertEquals(List.of(new Point(3, 2), new Point(4, 2), new Point(5, 2)), result.plots());
    }

    @Test
    void dragOverABridgeBuildsOnlyTheWaterAndChargesOnlyForIt() {
        buildBridge(new Point(1, 2), new Point(2, 2));

        RoomPlacementValidator.Result result = validate(new Point(1, 2), new Point(5, 2), 600);

        assertEquals(RoomPlacementValidator.Failure.NONE, result.failure());
        assertEquals(List.of(new Point(3, 2), new Point(4, 2), new Point(5, 2)), result.plots());
        assertEquals(RoomPlacementValidator.Failure.NOT_ENOUGH_GOLD, validate(new Point(1, 2), new Point(5, 2), 599).failure());
    }

    @Test
    void waterNotJoinedToTheShoreIsSkipped() {
        setTile(new Point(2, 0), ROCK, Player.NEUTRAL_PLAYER_ID);

        RoomPlacementValidator.Result result = validate(new Point(1, 0), new Point(3, 0), 1000);

        assertEquals(RoomPlacementValidator.Failure.NONE, result.failure());
        assertEquals(List.of(new Point(1, 0)), result.plots());
    }

    @Test
    void dragNowhereNearTheKeepersLandIsNotAnchored() {
        assertEquals(RoomPlacementValidator.Failure.BRIDGE_NOT_ANCHORED,
                validate(new Point(3, 0), new Point(5, 0), 1000).failure());
    }

    @Test
    void dragWithoutWaterIsInvalid() {
        assertEquals(RoomPlacementValidator.Failure.INVALID_TERRAIN,
                validate(new Point(0, 0), new Point(0, 4), 1000).failure());
    }

    private RoomPlacementValidator.Result validate(Point start, Point end, int gold) {
        return RoomPlacementValidator.validate(createKwdFile(), mapInformation, point -> false,
                new Vector2f(start.x, start.y), new Vector2f(end.x, end.y), PLAYER, WOODEN_BRIDGE.getRoomId(), gold);
    }

    private void buildBridge(Point... points) {
        for (Point point : points) {
            setTile(point, BridgeRoomFixtures.WOODEN_BRIDGE_TERRAIN_ID, PLAYER);
        }
    }

    private void setTile(Point point, short terrainId, short ownerId) {
        FakeMapTile tile = mapData.getTile(point.x, point.y);
        tile.terrainId = terrainId;
        tile.ownerId = ownerId;
    }

    private static IKwdFile createKwdFile() {
        return (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getRoomById" ->
                        ((Number) args[0]).shortValue() == WOODEN_BRIDGE.getRoomId() ? WOODEN_BRIDGE : null;
                    case "getTerrain" ->
                        TERRAINS.get((Short) args[0]);
                    default ->
                        throw new UnsupportedOperationException(method.getName());
                });
    }

    private static Terrain terrain(short terrainId, Terrain.TerrainFlag... flags) {
        return TerrainFixtures.terrain(terrainId, TerrainFixtures.flags(flags), 0, 1, 1, terrainId);
    }

}
