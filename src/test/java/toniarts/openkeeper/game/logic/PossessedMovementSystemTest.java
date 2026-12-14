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

import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Frozen;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.PossessedMovement;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.game.map.FakeMapInformation;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.HeroGateFixtures;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How fast a possessed creature moves, and that a frozen one doesn't
 */
class PossessedMovementSystemTest {

    private static final short GROUND_ID = 1;
    private static final short WATER_ID = 2;
    private static final short LAVA_ID = 3;
    private static final float SPEED = 1f;
    private static final float TPF = 0.1f;
    private static final float DELTA = 0.0001f;

    private final EntityData entityData = new DefaultEntityData();
    private final FakeMapInformation mapInformation = new FakeMapInformation(new FakeMapData(8, 8), Map.of(
            GROUND_ID, TerrainFixtures.terrain(GROUND_ID, TerrainFixtures.flags(), 0, 0, 0, (short) 0),
            WATER_ID, TerrainFixtures.terrain(WATER_ID, TerrainFixtures.flags(Terrain.TerrainFlag.WATER), 0, 0, 0, (short) 0),
            LAVA_ID, TerrainFixtures.terrain(LAVA_ID, TerrainFixtures.flags(Terrain.TerrainFlag.LAVA), 0, 0, 0, (short) 0)));
    private final PossessedMovementSystem system;

    PossessedMovementSystemTest() {
        for (int x = 0; x < 8; x++) {
            for (int y = 0; y < 8; y++) {
                mapInformation.getMapData().getTile(x, y).terrainId = GROUND_ID;
            }
        }
        IMapController mapController = (IMapController) Proxy.newProxyInstance(IMapController.class.getClassLoader(),
                new Class<?>[]{IMapController.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getMapData" -> mapInformation.getMapData();
                    case "getTerrain" -> mapInformation.getTerrain((toniarts.openkeeper.game.map.IMapTileInformation) args[0]);
                    default -> null;
                });
        ICreatureController creatureController = (ICreatureController) Proxy.newProxyInstance(ICreatureController.class.getClassLoader(),
                new Class<?>[]{ICreatureController.class}, (proxy, method, args) -> "getCost".equals(method.getName()) ? 1f : null);
        ICreaturesController creaturesController = (ICreaturesController) Proxy.newProxyInstance(ICreaturesController.class.getClassLoader(),
                new Class<?>[]{ICreaturesController.class}, (proxy, method, args) -> creatureController);
        system = new PossessedMovementSystem(entityData, mapController, null, creaturesController);
    }

    @Test
    void healthyCreatureMovesAtItsSpeed() {
        EntityId creature = createPossessed(false, 100, false);

        system.processTick(TPF);

        assertEquals(SPEED * TPF, getDistanceMoved(creature), DELTA);
    }

    @Test
    void creatureBelowAFifthOfItsHealthMovesAtAFifthOfItsSpeed() {
        EntityId creature = createPossessed(false, 19, false);

        system.processTick(TPF);

        assertEquals(SPEED * TPF / 5, getDistanceMoved(creature), DELTA);
    }

    @Test
    void creatureAtAFifthOfItsHealthIsNotSlowed() {
        EntityId creature = createPossessed(false, 20, false);

        system.processTick(TPF);

        assertEquals(SPEED * TPF, getDistanceMoved(creature), DELTA);
    }

    @Test
    void hurtWorkerIsNotSlowed() {
        EntityId creature = createPossessed(true, 1, false);

        system.processTick(TPF);

        assertEquals(SPEED * TPF, getDistanceMoved(creature), DELTA);
    }

    @Test
    void waterHalvesTheSpeedAndLavaRaisesItByHalf() {
        mapInformation.getMapData().getTile(2, 2).terrainId = WATER_ID;
        EntityId wading = createPossessed(false, 100, false);

        system.processTick(TPF);

        assertEquals(SPEED * TPF / 2, getDistanceMoved(wading), DELTA);

        mapInformation.getMapData().getTile(2, 2).terrainId = LAVA_ID;
        entityData.setComponent(wading, new Position(0, new Vector3f(2, 0, 2)));

        system.processTick(TPF);

        assertEquals(SPEED * TPF * 1.5f, getDistanceMoved(wading), DELTA);
    }

    @Test
    void flyingCreatureIsNotSlowedByWater() {
        mapInformation.getMapData().getTile(2, 2).terrainId = WATER_ID;
        EntityId creature = createPossessed(false, 100, true);

        system.processTick(TPF);

        assertEquals(SPEED * TPF, getDistanceMoved(creature), DELTA);
    }

    @Test
    void frozenCreatureNeitherMovesNorTurns() {
        EntityId creature = createPossessed(false, 100, false);
        entityData.setComponent(creature, new Frozen(0, 10));

        system.processTick(TPF);

        Position position = entityData.getComponent(creature, Position.class);
        assertEquals(0, getDistanceMoved(creature), DELTA);
        assertEquals(0, position.rotation, DELTA);
    }

    private EntityId createPossessed(boolean worker, int health, boolean canFly) {
        EntityId creature = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.worker = worker;
        entityData.setComponents(creature, creatureComponent, new Health(health, 100), new Mobile(canFly, false, false, SPEED),
                new Possessed(0, 0), new Position(0, new Vector3f(2, 0, 2)),
                new PossessedMovement(new Vector2f(1, 0), 1f, 0, SPEED));
        return creature;
    }

    private float getDistanceMoved(EntityId creature) {
        return entityData.getComponent(creature, Position.class).position.x - 2;
    }

    /**
     * DKII.EXE 0x40F6B0 refuses a possessed creature the tiles of a Hero Gate
     */
    private static final Point ROOM_TILE = new Point(11, 10);

    private static <T> T stub(Class<T> type, BiFunction<String, Object[], Object> answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), List.of(type).toArray(new Class<?>[0]),
                (proxy, method, args) -> answer.apply(method.getName(), args)));
    }

    /**
     * Walks a creature from the middle of tile 10,10 for a second, with the
     * given room on tile 11,10, and returns where it ends up
     */
    private static Vector3f walk(Room room, Vector2f direction) {
        EntityData entityData = new DefaultEntityData();
        RoomInstance instance = new RoomInstance(room);
        IRoomController roomController = stub(IRoomController.class, (name, args) -> "getRoomInstance".equals(name) ? instance : null);
        IMapTileInformation tile = stub(IMapTileInformation.class, (name, args) -> null);
        IMapDataInformation<?> mapData = stub(IMapDataInformation.class, (name, args) -> tile);
        IMapController map = stub(IMapController.class, (name, args) -> "getMapData".equals(name) ? mapData
                : "getRoomControllerByCoordinates".equals(name) && ROOM_TILE.equals(args[0]) ? roomController : null);
        ICreatureController navigable = stub(ICreatureController.class, (name, args) -> "getCost".equals(name) ? (Object) 1f : null);
        ICreaturesController creatures = stub(ICreaturesController.class, (name, args) -> navigable);

        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature, new CreatureComponent(), new Health(100, 100), new Mobile(false, false, false, SPEED),
                new Possessed(0, 0, false, 0), new PossessedMovement(direction, 0, 0, SPEED));
        entityData.setComponent(creature, new Position(0, new Vector3f(10, 0, 10)));
        PossessedMovementSystem heroGateSystem = new PossessedMovementSystem(entityData, map, null, creatures);
        for (int i = 0; i < 60; i++) {
            heroGateSystem.processTick(1 / 60f);
        }
        return entityData.getComponent(creature, Position.class).position;
    }

    /**
     * Each of the Hero Gate variants stops a possessed creature at the edge,
     * while a Treasury next to it does not. The slide along the gate is kept.
     */
    @Test
    void heroGateTilesAreRefusedButOtherRoomsAreNot() {
        for (Room.TileConstruction type : List.of(Room.TileConstruction.HERO_GATE,
                Room.TileConstruction.HERO_GATE_2_BY_2, Room.TileConstruction.HERO_GATE_3_BY_1)) {
            Room gate = HeroGateFixtures.heroGateRoom((short) 18, "Hero Gate", type);
            assertTrue(walk(gate, new Vector2f(1, 0)).x < 10.5f, "walked into " + type);
            Vector3f slide = walk(gate, new Vector2f(1, 0.4f));
            assertTrue(slide.x < 10.5f && slide.z > 10.39f, "slide along " + type + " " + slide);
        }
        assertEquals(11f, walk(RoomFixtures.room("Treasury", Room.TileConstruction.NORMAL), new Vector2f(1, 0)).x, 0.01f);
    }
}
