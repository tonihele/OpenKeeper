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
package toniarts.openkeeper.game.logic;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.DoorViewState;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.game.map.FakeMapInformation;
import toniarts.openkeeper.game.map.FakeMapTile;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.DoorFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static toniarts.openkeeper.tools.convert.map.Terrain.TerrainFlag.OWNABLE;
import static toniarts.openkeeper.tools.convert.map.Terrain.TerrainFlag.SOLID;

/**
 * A shut door pushes the creatures out of its doorway, a locked door at once,
 * and a Barricade always (DKII.EXE door tick 0x4A55F0)
 */
class DoorPushSystemTest {

    private static final short CLAIMED_PATH = 8;
    private static final short WALL = 9;
    private static final Point TILE = new Point(2, 2);
    private static final float SHUT_DOOR_PUSH = 100f / 4096f;
    private static final float DELTA = 0.0001f;

    private final DefaultEntityData entityData = new DefaultEntityData();
    private final Door woodenDoor = DoorFixtures.door((short) 1, 0);
    private final Door barricade = DoorFixtures.door((short) 6, 0, Door.DoorFlag.IS_BARRICADE);
    private FakeMapData mapData;
    private DoorPushSystem doorPushSystem;

    @BeforeEach
    void setUp() {
        mapData = new FakeMapData(5, 5);
        for (int x = 0; x < 5; x++) {
            for (int y = 0; y < 5; y++) {
                mapData.getTile(x, y).terrainId = CLAIMED_PATH;
            }
        }
        FakeMapInformation mapInformation = new FakeMapInformation(mapData, Map.of(
                CLAIMED_PATH, TerrainFixtures.terrain(CLAIMED_PATH, TerrainFixtures.flags(OWNABLE), 0, 1, 1, CLAIMED_PATH),
                WALL, TerrainFixtures.terrain(WALL, TerrainFixtures.flags(SOLID), 0, 1, 1, WALL)));
        IMapController mapController = (IMapController) Proxy.newProxyInstance(IMapController.class.getClassLoader(),
                new Class<?>[]{IMapController.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getMapData" -> mapData;
            case "getTerrain" -> mapInformation.getTerrain((IMapTileInformation) args[0]);
            default -> throw new UnsupportedOperationException(method.getName());
        });
        IEntityPositionLookup entityPositionLookup = (IEntityPositionLookup) Proxy.newProxyInstance(IEntityPositionLookup.class.getClassLoader(),
                new Class<?>[]{IEntityPositionLookup.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getEntitiesInLocation" -> args.length == 1
                    ? entitiesOn((Point) args[0])
                    : entitiesOn(new Point((int) args[0], (int) args[1]));
            default -> throw new UnsupportedOperationException(method.getName());
        });
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getDoorById" -> ((Number) args[0]).shortValue() == barricade.getDoorId() ? barricade : woodenDoor;
            default -> throw new UnsupportedOperationException(method.getName());
        });
        doorPushSystem = new DoorPushSystem(entityData, entityPositionLookup, mapController, kwdFile);
    }

    @AfterEach
    void tearDown() {
        doorPushSystem.stop();
        entityData.close();
    }

    @Test
    void lockedDoorMovesACreatureOutToTheNearerSide() {

        // Between walls east and west, the passage goes north and south
        setWall(new Point(1, 2));
        setWall(new Point(3, 2));
        door(woodenDoor, 0, true, false);
        EntityId creature = creature(2.1f, 2.1f);
        entityData.setComponent(creature, new Navigation());

        doorPushSystem.processTick(0.25f);

        assertNull(entityData.getComponent(creature, Navigation.class));
        assertPosition(2.1f, 2.225f, creature);

        doorPushSystem.processTick(0.25f);
        doorPushSystem.processTick(0.25f);
        doorPushSystem.processTick(0.25f);
        assertPosition(2.1f, 2.6f, creature);

        // Out of the doorway, it is left alone
        doorPushSystem.processTick(0.25f);
        assertPosition(2.1f, 2.6f, creature);
    }

    @Test
    void lockedDoorBetweenWallsNorthAndSouthMovesAlongEastAndWest() {
        setWall(new Point(2, 1));
        setWall(new Point(2, 3));
        door(woodenDoor, -FastMath.HALF_PI, true, false);
        EntityId creature = creature(2.0f, 2.2f);

        doorPushSystem.processTick(0.25f);

        // Right in the middle it goes west
        assertPosition(1.875f, 2.2f, creature);
    }

    @Test
    void shutDoorPushesAStandingCreatureSlowlyAlongThePassage() {
        setWall(new Point(1, 2));
        setWall(new Point(3, 2));
        door(woodenDoor, 0, false, false);
        EntityId creature = creature(2.2f, 1.8f);

        doorPushSystem.processTick(0.25f);

        assertPosition(2.2f, 1.8f - SHUT_DOOR_PUSH, creature);
    }

    @Test
    void shutDoorPushesTowardTheOnlyWayOut() {

        // A dead end to the south
        setWall(new Point(1, 2));
        setWall(new Point(3, 2));
        setWall(new Point(2, 3));
        door(woodenDoor, 0, false, false);
        EntityId creature = creature(2.0f, 2.3f);

        doorPushSystem.processTick(0.25f);

        assertPosition(2.0f, 2.3f - SHUT_DOOR_PUSH, creature);
    }

    @Test
    void shutDoorLeavesAWalkingCreatureToItsWalk() {
        setWall(new Point(1, 2));
        setWall(new Point(3, 2));
        door(woodenDoor, 0, false, false);
        EntityId creature = creature(2.0f, 1.8f);
        entityData.setComponent(creature, new Navigation());

        doorPushSystem.processTick(0.25f);

        assertPosition(2.0f, 1.8f, creature);
    }

    @Test
    void openDoorDoesNotPush() {
        setWall(new Point(1, 2));
        setWall(new Point(3, 2));
        door(woodenDoor, 0, false, true);
        EntityId creature = creature(2.0f, 1.8f);

        doorPushSystem.processTick(0.25f);

        assertPosition(2.0f, 1.8f, creature);
    }

    @Test
    void blueprintDoesNotPush() {
        setWall(new Point(1, 2));
        setWall(new Point(3, 2));
        EntityId door = door(woodenDoor, 0, true, false);
        entityData.setComponent(door, new DoorComponent(woodenDoor.getDoorId(), true, true));
        EntityId creature = creature(2.0f, 1.8f);

        doorPushSystem.processTick(0.25f);

        assertPosition(2.0f, 1.8f, creature);
    }

    @Test
    void barricadePushesEvenWhenOpenForItsKeeper() {

        // No walls, the push goes straight away from the middle
        door(barricade, 0, false, true);
        EntityId creature = creature(2.3f, 2.4f);

        doorPushSystem.processTick(0.25f);

        assertPosition(2.3f + 0.6f * SHUT_DOOR_PUSH, 2.4f + 0.8f * SHUT_DOOR_PUSH, creature);
    }

    @Test
    void lockedDoorPushesAKnockedOutCreatureLikeAShutOne() {
        setWall(new Point(1, 2));
        setWall(new Point(3, 2));
        door(woodenDoor, 0, true, false);
        EntityId creature = creature(2.0f, 2.2f);
        entityData.setComponent(creature, new Unconscious(0));

        doorPushSystem.processTick(0.25f);

        assertPosition(2.0f, 2.2f + SHUT_DOOR_PUSH, creature);
    }

    private EntityId door(Door door, float rotation, boolean locked, boolean open) {
        EntityId entity = entityData.createEntity();
        entityData.setComponents(entity, new DoorComponent(door.getDoorId(), locked, false),
                new DoorViewState(door.getDoorId(), locked, false, open),
                new Position(rotation, WorldUtils.pointToVector3f(TILE)));
        return entity;
    }

    private EntityId creature(float x, float z) {
        EntityId entity = entityData.createEntity();
        entityData.setComponents(entity, new CreatureComponent(), new Position(0, new Vector3f(x, 0, z)));
        return entity;
    }

    private void setWall(Point point) {
        FakeMapTile tile = mapData.getTile(point.x, point.y);
        tile.terrainId = WALL;
    }

    private void assertPosition(float x, float z, EntityId entity) {
        Position position = entityData.getComponent(entity, Position.class);
        assertEquals(x, position.position.x, DELTA);
        assertEquals(z, position.position.z, DELTA);
    }

    private List<EntityId> entitiesOn(Point tile) {
        List<EntityId> result = new ArrayList<>();
        for (EntityId entity : entityData.findEntities(null, Position.class)) {
            if (WorldUtils.vectorToPoint(entityData.getComponent(entity, Position.class).position).equals(tile)) {
                result.add(entity);
            }
        }
        return result;
    }

}
