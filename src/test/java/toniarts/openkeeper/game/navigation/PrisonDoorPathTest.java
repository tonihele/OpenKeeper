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
package toniarts.openkeeper.game.navigation;

import com.simsilica.es.EntityData;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.room.PrisonController;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.pathfinding.INavigable;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Who goes through the door of a Prison's cage: the creatures of its owner and
 * a prisoner in a jail break. A prisoner that was set free stays in there, and
 * no enemy gets in (DKII.EXE 0x4EFDE0, 0x4C8BD0)
 */
class PrisonDoorPathTest {

    private static final short KEEPER = 3;
    private static final short ENEMY = 4;

    /**
     * A 5 x 5 Prison from 1, 1 with a 3 x 3 cage from 2, 2 and ground around it
     */
    private static final int MAP_SIZE = 7;
    private static final Point CAGE = new Point(3, 3);
    private static final Point CAGE_CORNER = new Point(4, 4);
    private static final Point OUTSIDE = new Point(0, 0);
    private static final Point OTHER_SIDE = new Point(6, 6);

    private final Terrain ground = TerrainFixtures.terrain((short) 1, TerrainFixtures.flags(), 0, 0, 0, (short) 0);
    private final Terrain roomFloor = TerrainFixtures.terrain((short) 2, TerrainFixtures.flags(Terrain.TerrainFlag.ROOM), 0, 0, 0, (short) 0);
    private final Map<Point, IMapTileInformation> tiles = new HashMap<>();
    private final PrisonController prison = createPrison();
    private final NavigationService navigationService = createNavigationService();

    private final INavigable own = new Mover(KEEPER, false);
    private final INavigable freed = new Mover(ENEMY, false);
    private final INavigable escapee = new Mover(ENEMY, true);

    @Test
    void freedPrisonerDoesNotGetOut() {
        assertTrue(prison.isCageTile(CAGE));

        assertNoWay(CAGE, OUTSIDE, freed);
        assertNoWay(CAGE, prison.getDoor(), freed);
    }

    @Test
    void freedPrisonerWalksAroundInTheCage() {
        assertWay(CAGE, CAGE_CORNER, freed);
    }

    @Test
    void prisonerInAJailBreakGetsOut() {
        assertWay(CAGE, OUTSIDE, escapee);
    }

    @Test
    void creaturesOfTheOwnerGoInAndOut() {
        assertWay(OUTSIDE, CAGE, own);
        assertWay(CAGE, OUTSIDE, own);
    }

    @Test
    void enemyGoesAroundTheCage() {
        assertNoWay(OUTSIDE, CAGE, freed);
        assertWay(OUTSIDE, OTHER_SIDE, freed);
        assertWay(prison.getDoor(), OUTSIDE, freed);
    }

    @Test
    void jailBreakDoesNotOpenTheDoorForTheOthers() {
        assertWay(CAGE, OUTSIDE, escapee);
        assertNoWay(CAGE, OUTSIDE, freed);
    }

    private void assertWay(Point start, Point end, INavigable navigable) {
        assertNotNull(navigationService.findPath(start, end, navigable));
        assertTrue(navigationService.isReachable(start, end, navigable));
    }

    private void assertNoWay(Point start, Point end, INavigable navigable) {
        assertNull(navigationService.findPath(start, end, navigable));
        assertFalse(navigationService.isReachable(start, end, navigable));
    }

    private static PrisonController createPrison() {
        EntityData entityData = new DefaultEntityData();
        IObjectsController objectsController = stub(IObjectsController.class,
                (name, args) -> name.equals("loadObject") ? entityData.createEntity() : null);
        RoomInstance roomInstance = new RoomInstance(RoomFixtures.room((short) 11,
                List.of((short) 49, (short) 50, (short) 51, (short) 0, (short) 0, (short) 0)));
        for (int x = 1; x < 6; x++) {
            for (int y = 1; y < 6; y++) {
                roomInstance.addCoordinate(new Point(x, y));
            }
        }
        roomInstance.setOwnerId(KEEPER);
        PrisonController room = new PrisonController(entityData.createEntity(), entityData, null, roomInstance,
                objectsController, () -> 0);
        room.construct();
        return room;
    }

    private NavigationService createNavigationService() {
        IMapDataInformation<?> mapData = stub(IMapDataInformation.class, (name, args) -> switch (name) {
            case "getWidth", "getHeight" -> MAP_SIZE;
            case "getTile" -> args.length == 1 ? getTile((Point) args[0]) : getTile(new Point((int) args[0], (int) args[1]));
            default -> null;
        });
        IMapController mapController = stub(IMapController.class, (name, args) -> switch (name) {
            case "getMapData" -> mapData;
            case "getTerrain" -> isRoom(((IMapTileInformation) args[0]).getLocation()) ? roomFloor : ground;
            case "getRoomControllerByCoordinates" -> isRoom((Point) args[0]) ? prison : null;
            default -> null;
        });
        return new NavigationService(mapController, stub(IEntityPositionLookup.class, (name, args) -> null));
    }

    private static boolean isRoom(Point p) {
        return p.x > 0 && p.y > 0 && p.x < 6 && p.y < 6;
    }

    private IMapTileInformation getTile(Point p) {
        if (p.x < 0 || p.y < 0 || p.x >= MAP_SIZE || p.y >= MAP_SIZE) {
            return null;
        }
        return tiles.computeIfAbsent(p, location -> stub(IMapTileInformation.class, (name, args) -> switch (name) {
            case "getLocation" -> location;
            case "getX" -> location.x;
            case "getY" -> location.y;
            case "getIndex" -> location.y * MAP_SIZE + location.x;
            default -> null;
        }));
    }

    private record Mover(short getOwnerId, boolean isEscapingPrison) implements INavigable {

        @Override
        public boolean canFly() {
            return false;
        }

        @Override
        public boolean canWalkOnWater() {
            return false;
        }

        @Override
        public boolean canWalkOnLava() {
            return false;
        }

        @Override
        public boolean canMoveDiagonally() {
            return true;
        }
    }

    @FunctionalInterface
    private interface Answer {

        Object answer(String name, Object[] args);
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, Answer answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> switch (method.getName()) {
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> proxy == args[0];
            default -> answer.answer(method.getName(), args);
        });
    }

}
