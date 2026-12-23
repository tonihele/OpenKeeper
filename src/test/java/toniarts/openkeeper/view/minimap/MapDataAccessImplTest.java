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
package toniarts.openkeeper.view.minimap;

import com.jme3.math.Vector2f;
import com.jme3.renderer.Camera;
import com.simsilica.es.EntityId;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.map.IRoomInformation;
import toniarts.openkeeper.game.map.IRoomsInformation;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.PlayerCamera;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;

import static org.junit.jupiter.api.Assertions.*;

class MapDataAccessImplTest {

    private static final EntityId ROOM = new EntityId(7);
    private static final EntityId REMOVED_ROOM = new EntityId(8);

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, java.util.function.BiFunction<String, Object[], Object> handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, method, args) -> {
            if (method.getName().equals("hashCode")) {
                return System.identityHashCode(p);
            } else if (method.getName().equals("equals")) {
                return p == args[0];
            }
            return handler.apply(method.getName(), args);
        });
    }

    private static PlayerCamera playerCamera(Camera camera) throws ReflectiveOperationException {
        Thing.Camera presets = new Thing.Camera();
        for (Object[] field : new Object[][]{{"zoomValue", 12f}, {"lensValue", 1f}, {"anglePitch", 300},
        {"flags", EnumSet.noneOf(Thing.Camera.CameraFlag.class)}}) {
            Field f = Thing.Camera.class.getDeclaredField((String) field[0]);
            f.setAccessible(true);
            f.set(presets, field[1]);
        }
        return new PlayerCamera(camera, presets);
    }

    private final IMapTileInformation tile = proxy(IMapTileInformation.class, (name, args) -> switch (name) {
        case "getTerrainId" -> (short) 5;
        case "getOwnerId" -> (short) 2;
        case "getRoomId" -> ROOM;
        default -> null;
    });
    private final IMapDataInformation<IMapTileInformation> data = new IMapDataInformation<>() {
        @Override
        public int getHeight() {
            return 6;
        }

        @Override
        public int getWidth() {
            return 9;
        }

        @Override
        public IMapTileInformation getTile(int x, int y) {
            return x == 3 && y == 4 ? tile : null;
        }

        @Override
        public void setTiles(java.util.List<IMapTileInformation> mapTiles) {
        }
    };
    private final Terrain claimable = TerrainFixtures.terrain((short) 5, EnumSet.noneOf(Terrain.TerrainFlag.class), 0, 10, 100, (short) 6);
    @SuppressWarnings("unchecked")
    private final IMapInformation<IMapTileInformation> map = proxy(IMapInformation.class, (name, args) -> switch (name) {
        case "getMapData" -> data;
        case "isSolid" -> ((Point) args[0]).x == 0;
        case "getTerrain" -> claimable;
        default -> null;
    });
    private final IFogOfWarInformation fog = new IFogOfWarInformation() {
        @Override
        public boolean isVisible(Point p) {
            return p.x == 1;
        }

        @Override
        public boolean isExplored(Point p) {
            return p.x == 2;
        }

        @Override
        public boolean isPerceived(Point p) {
            return p.x == 3;
        }

        @Override
        public boolean isHighlightable(Point p) {
            return false;
        }

        @Override
        public boolean isPendingTagged(Point p) {
            return false;
        }
    };
    @SuppressWarnings("unchecked")
    private final IRoomsInformation<IRoomInformation> rooms = proxy(IRoomsInformation.class, (name, args) -> {
        if (!name.equals("getRoomInformation")) {
            return null;
        }
        boolean removed = args[0].equals(REMOVED_ROOM);
        if (args[0].equals(new EntityId(9))) {
            return null;
        }
        return proxy(IRoomInformation.class, (n, a) -> switch (n) {
            case "getRoomId" -> (short) 3;
            case "getOwnerId" -> (short) 4;
            case "isRemoved" -> removed;
            default -> null;
        });
    });

    private MapDataAccessImpl access(PlayerCamera camera) {
        return new MapDataAccessImpl(map, fog, rooms, camera, (short) 1, 12f, 7f);
    }

    @Test
    void theMapIsReadThroughTheSessionInterfaces() throws ReflectiveOperationException {
        MapDataAccessImpl access = access(playerCamera(new Camera(800, 600)));

        assertEquals(9, access.width());
        assertEquals(6, access.height());
        assertEquals((short) 5, access.terrainId(3, 4));
        assertEquals((short) 0, access.terrainId(0, 0));
        assertEquals((short) 2, access.ownerId(3, 4));
        assertEquals((short) 0, access.ownerId(0, 0));
        assertEquals(ROOM, access.roomInstanceId(3, 4));
        assertNull(access.roomInstanceId(0, 0));
        assertTrue(access.isValidTargetTile(3, 4));
        assertFalse(access.isValidTargetTile(0, 0));
        assertFalse(access.isValidTargetTile(-1, 0));
        assertFalse(access.isValidTargetTile(9, 0));
        assertFalse(access.isValidTargetTile(0, 6));
    }

    @Test
    void theFogIsAskedPerTile() throws ReflectiveOperationException {
        MapDataAccessImpl access = access(playerCamera(new Camera(800, 600)));

        assertTrue(access.isVisible(1, 0));
        assertFalse(access.isVisible(2, 0));
        assertTrue(access.isExplored(2, 0));
        assertFalse(access.isExplored(1, 0));
        assertTrue(access.isPerceived(3, 0));
        assertFalse(access.isPerceived(1, 0));
    }

    @Test
    void solidityAndClaimabilityComeFromTheMapInformation() throws ReflectiveOperationException {
        MapDataAccessImpl access = access(playerCamera(new Camera(800, 600)));

        assertTrue(access.isSolidForPathing(0, 3));
        assertFalse(access.isSolidForPathing(1, 3));
        // The tile exists and its terrain is claimable floor, no tile is not
        assertTrue(access.isClaimableFloor(3, 4));
        assertFalse(access.isClaimableFloor(1, 1));
    }

    @Test
    void roomsAreResolvedUnlessRemoved() throws ReflectiveOperationException {
        MapDataAccessImpl access = access(playerCamera(new Camera(800, 600)));

        assertEquals((short) 3, access.roomType(ROOM));
        assertEquals((short) 4, access.roomOwner(ROOM));
        assertEquals((short) 0, access.roomType(REMOVED_ROOM));
        assertEquals((short) 0, access.roomOwner(REMOVED_ROOM));
        assertEquals((short) 0, access.roomType(new EntityId(9)));
        assertEquals((short) 0, access.roomType(null));
        assertEquals((short) 0, access.roomOwner(null));
    }

    @Test
    void theViewerAndThePlayersAreNumbered() throws ReflectiveOperationException {
        MapDataAccessImpl access = access(playerCamera(new Camera(800, 600)));

        assertEquals(Player.NEUTRAL_PLAYER_ID, access.neutralPlayerId());
        assertEquals((short) 1, access.viewerId());
        assertEquals((short) 3, access.playerNumber((short) 3));
        assertEquals(12f, access.dungeonHeartReportingDistanceTiles());
        assertEquals(7f, access.guardRoomReportingDistanceTiles());
        access.setMapScrollX(3);
        access.setMapScrollY(4);
    }

    @Test
    void theCameraIsReadAsTileAndYaw() throws ReflectiveOperationException {
        Camera camera = new Camera(800, 600);
        PlayerCamera playerCamera = playerCamera(camera);
        playerCamera.setLookAt(5f, 6f);
        MapDataAccessImpl access = access(playerCamera);

        Vector2f tile = access.cameraLookAtTile();

        assertEquals(5f, tile.x, 1e-3f);
        assertEquals(6f, tile.y, 1e-3f);
        assertEquals(MinimapCoordinates.cameraYawRadians(camera), access.cameraYawRadians(), 1e-6f);
    }
}
