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

import com.jme3.math.FastMath;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.DoorViewState;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.listener.MapListener;
import toniarts.openkeeper.game.logic.HealthSystem;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.game.map.FakeMapInformation;
import toniarts.openkeeper.game.map.FakeMapTile;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.DoorFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.tools.convert.map.Terrain.TerrainFlag.OWNABLE;
import static toniarts.openkeeper.tools.convert.map.Terrain.TerrainFlag.SOLID;

class DoorsControllerTest {

    private static final short PLAYER = Player.KEEPER1_ID;
    private static final short ENEMY = Player.KEEPER2_ID;
    private static final short CLAIMED_PATH = 8;
    private static final short REINFORCED_WALL = 9;
    private static final Point TILE = new Point(2, 2);

    private final EntityData entityData = new DefaultEntityData();
    private final Door woodenDoor = DoorFixtures.door((short) 1, 250, 800, 5);
    private final Door barricade = DoorFixtures.door((short) 6, 400, Door.DoorFlag.IS_BARRICADE);
    private FakeMapData mapData;
    private MapListener mapListener;
    private DoorsController doorsController;
    private final List<Thing.Door> placements = new ArrayList<>();
    private IMapController mapController;
    private IKwdFile kwdFile;
    private IGameController gameController;
    private Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings;
    private ILevelInfo levelInfo;
    private double gameTime;

    @BeforeEach
    void setUp() {
        mapData = new FakeMapData(5, 5);
        for (int x = 0; x < 5; x++) {
            for (int y = 0; y < 5; y++) {
                setTile(new Point(x, y), CLAIMED_PATH, PLAYER);
            }
        }
        FakeMapInformation mapInformation = new FakeMapInformation(mapData, Map.of(
                CLAIMED_PATH, terrain(CLAIMED_PATH, OWNABLE),
                REINFORCED_WALL, terrain(REINFORCED_WALL, SOLID, OWNABLE)));
        mapController = (IMapController) Proxy.newProxyInstance(IMapController.class.getClassLoader(),
                new Class<?>[]{IMapController.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getMapData" -> mapData;
            case "getTerrain" -> mapInformation.getTerrain((IMapTileInformation) args[0]);
            case "addListener" -> {
                mapListener = (MapListener) args[0];
                yield null;
            }
            default -> throw new UnsupportedOperationException(method.getName());
        });
        kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getThings" -> placements;
            case "getDoorById" -> ((Number) args[0]).shortValue() == barricade.getDoorId() ? barricade : woodenDoor;
            default -> throw new UnsupportedOperationException(method.getName());
        });
        gameSettings = Map.of(
                Variable.MiscVariable.MiscType.ROOM_SELL_VALUE_PERCENTAGE_OF_COST,
                DoorFixtures.miscVariable(Variable.MiscVariable.MiscType.ROOM_SELL_VALUE_PERCENTAGE_OF_COST, 50),
                Variable.MiscVariable.MiscType.DOOR_SELL_VALUE_PERCENTAGE_OF_COST,
                DoorFixtures.miscVariable(Variable.MiscVariable.MiscType.DOOR_SELL_VALUE_PERCENTAGE_OF_COST, 75));
        IEntityPositionLookup entityPositionLookup = (IEntityPositionLookup) Proxy.newProxyInstance(IEntityPositionLookup.class.getClassLoader(),
                new Class<?>[]{IEntityPositionLookup.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getEntitiesInLocation" -> entitiesOn((Point) args[0]);
            default -> throw new UnsupportedOperationException(method.getName());
        });
        gameController = (IGameController) Proxy.newProxyInstance(IGameController.class.getClassLoader(),
                new Class<?>[]{IGameController.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getEntityLookupService" -> entityPositionLookup;
            default -> throw new UnsupportedOperationException(method.getName());
        });
        levelInfo = (ILevelInfo) Proxy.newProxyInstance(ILevelInfo.class.getClassLoader(),
                new Class<?>[]{ILevelInfo.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getPlayer" -> new Keeper(false, ((Number) args[0]).shortValue());
            default -> throw new UnsupportedOperationException(method.getName());
        });
        doorsController = new DoorsController(kwdFile, entityData, gameSettings, mapController, gameController, levelInfo);
    }

    @ParameterizedTest
    @EnumSource(Thing.Door.DoorFlag.class)
    void placedSecretDoorsStartHiddenOnlyWhenBuilt(Thing.Door.DoorFlag flag) {
        woodenDoor.getFlags().add(Door.DoorFlag.IS_SECRET);
        setTile(new Point(1, 2), REINFORCED_WALL, PLAYER);
        setTile(new Point(3, 2), REINFORCED_WALL, PLAYER);
        placements.add(DoorFixtures.placedDoor(woodenDoor.getDoorId(), TILE.x, TILE.y, PLAYER, flag));
        doorsController = new DoorsController(kwdFile, entityData, gameSettings, mapController, gameController, levelInfo);
        EntityId door = entitiesOn(TILE).getFirst();
        boolean built = flag != Thing.Door.DoorFlag.BLUEPRINT;
        assertEquals(built, entityData.getComponent(door, DoorComponent.class).hidden);
        assertEquals(built, entityData.getComponent(door, DoorViewState.class).hidden);
        assertEquals(flag == Thing.Door.DoorFlag.LOCKED, entityData.getComponent(door, DoorComponent.class).locked);
    }

    @Test
    void blueprintWaitsForItsDoor() {
        setTile(new Point(1, 2), REINFORCED_WALL, PLAYER);
        setTile(new Point(3, 2), REINFORCED_WALL, PLAYER);

        EntityId door = doorsController.addDoorBlueprint(woodenDoor.getDoorId(), TILE, PLAYER);

        assertTrue(entityData.getComponent(door, DoorComponent.class).blueprint);
        assertTrue(entityData.getComponent(door, DoorViewState.class).blueprint);
        assertEquals(PLAYER, entityData.getComponent(door, Owner.class).ownerId);
        assertEquals(TILE, WorldUtils.vectorToPoint(entityData.getComponent(door, Position.class).position));
        assertNull(entityData.getComponent(door, Health.class));
    }

    @Test
    void doorBetweenWallsEastAndWestIsNotTurned() {
        setTile(new Point(1, 2), REINFORCED_WALL, PLAYER);
        setTile(new Point(3, 2), REINFORCED_WALL, PLAYER);

        EntityId door = doorsController.addDoorBlueprint(woodenDoor.getDoorId(), TILE, PLAYER);

        assertEquals(0, entityData.getComponent(door, Position.class).rotation);
    }

    @Test
    void doorBetweenWallsNorthAndSouthIsTurned() {

        // The walls of another keeper hold the door as well
        setTile(new Point(2, 1), REINFORCED_WALL, ENEMY);
        setTile(new Point(2, 3), REINFORCED_WALL, ENEMY);

        EntityId door = doorsController.addDoorBlueprint(woodenDoor.getDoorId(), TILE, PLAYER);

        assertEquals(-FastMath.HALF_PI, entityData.getComponent(door, Position.class).rotation);
    }

    @Test
    void scriptDoorIsBuiltForPlayerOnTile() {
        Point tile = new Point(3, 4);

        EntityId door = doorsController.addDoor(barricade.getDoorId(), tile, PLAYER);

        assertFalse(entityData.getComponent(door, DoorComponent.class).blueprint);
        assertFalse(entityData.getComponent(door, DoorComponent.class).locked);
        assertEquals(PLAYER, entityData.getComponent(door, Owner.class).ownerId);
        assertEquals(tile, WorldUtils.vectorToPoint(entityData.getComponent(door, Position.class).position));
        assertEquals(barricade.getHealth(), entityData.getComponent(door, Health.class).health);
    }

    @Test
    void deliveredDoorIsBuilt() {
        setTile(new Point(1, 2), REINFORCED_WALL, PLAYER);
        setTile(new Point(3, 2), REINFORCED_WALL, PLAYER);
        EntityId door = doorsController.addDoorBlueprint(woodenDoor.getDoorId(), TILE, PLAYER);

        doorsController.buildDoor(door);

        assertFalse(entityData.getComponent(door, DoorComponent.class).blueprint);
        assertFalse(entityData.getComponent(door, DoorViewState.class).blueprint);
        assertEquals(800, entityData.getComponent(door, Health.class).health);
    }

    @Test
    void secretDoorBecomesHiddenWhenBuiltAndRepeatedBuildDoesNotHideItAgain() {
        woodenDoor.getFlags().add(Door.DoorFlag.IS_SECRET);
        setTile(new Point(1, 2), REINFORCED_WALL, PLAYER);
        setTile(new Point(3, 2), REINFORCED_WALL, PLAYER);
        EntityId door = doorsController.addDoorBlueprint(woodenDoor.getDoorId(), TILE, PLAYER);
        assertFalse(entityData.getComponent(door, DoorComponent.class).hidden);
        assertFalse(entityData.getComponent(door, DoorViewState.class).hidden);
        doorsController.buildDoor(door);
        assertTrue(entityData.getComponent(door, DoorComponent.class).hidden);
        assertTrue(entityData.getComponent(door, DoorViewState.class).hidden);
        entityData.setComponents(door, new DoorComponent(woodenDoor.getDoorId(), false, false, false),
                new DoorViewState(woodenDoor.getDoorId(), false, false, false, false));
        doorsController.buildDoor(door);
        assertFalse(entityData.getComponent(door, DoorComponent.class).hidden);
        assertFalse(entityData.getComponent(door, DoorViewState.class).hidden);
    }

    @Test
    void doorBuiltLaterGainsHealthEveryTickUntilItsTimerCatchesUp() {
        setTile(new Point(1, 2), REINFORCED_WALL, PLAYER);
        setTile(new Point(3, 2), REINFORCED_WALL, PLAYER);
        EntityId door = doorsController.addDoorBlueprint(woodenDoor.getDoorId(), TILE, PLAYER);
        gameTime = 30;
        doorsController.buildDoor(door);
        entityData.setComponent(door, new Health(500, 800));
        HealthSystem healthSystem = new HealthSystem(entityData, null, Map.of(
                MiscType.CREATURE_DYING_STATE_DURATION_SECONDS, DoorFixtures.miscVariable(MiscType.CREATURE_DYING_STATE_DURATION_SECONDS, 10),
                MiscType.PRISON_MODIFY_CREATURE_HEALTH_PER_SECOND, DoorFixtures.miscVariable(MiscType.PRISON_MODIFY_CREATURE_HEALTH_PER_SECOND, 0),
                MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND, DoorFixtures.miscVariable(MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND, 0)),
                null, null, List.of(), null, () -> gameTime, (GameEventService) Proxy.newProxyInstance(GameEventService.class.getClassLoader(),
                        new Class<?>[]{GameEventService.class}, (proxy, method, args) -> null));

        // The timer started at zero, so for the first ten seconds the door gains its health gain on every tick
        runTicks(healthSystem, 40);
        assertEquals(500 + 40 * 5, entityData.getComponent(door, Health.class).health);

        // Caught up, it gains it once a second
        runTicks(healthSystem, 8);
        assertEquals(500 + 43 * 5, entityData.getComponent(door, Health.class).health);
        healthSystem.stop();
    }

    @Test
    void builtDoorSellsForAShareOfItsCost() {
        setTile(new Point(1, 2), REINFORCED_WALL, PLAYER);
        setTile(new Point(3, 2), REINFORCED_WALL, PLAYER);
        EntityId door = doorsController.addDoorBlueprint(woodenDoor.getDoorId(), TILE, PLAYER);
        doorsController.buildDoor(door);

        // The share is the one of the rooms, the door's own variable is not used
        assertEquals(OptionalInt.of(125), doorsController.sellDoor(entitiesOn(TILE), PLAYER));
        assertNull(entityData.getComponent(door, DoorComponent.class));
    }

    @Test
    void blueprintSellsForTheSameShare() {
        setTile(new Point(1, 2), REINFORCED_WALL, PLAYER);
        setTile(new Point(3, 2), REINFORCED_WALL, PLAYER);
        EntityId door = doorsController.addDoorBlueprint(woodenDoor.getDoorId(), TILE, PLAYER);

        assertEquals(OptionalInt.of(125), doorsController.sellDoor(entitiesOn(TILE), PLAYER));
        assertNull(entityData.getComponent(door, DoorComponent.class));
    }

    @Test
    void doorOfAnotherKeeperIsNotSold() {
        setTile(new Point(1, 2), REINFORCED_WALL, PLAYER);
        setTile(new Point(3, 2), REINFORCED_WALL, PLAYER);
        EntityId door = doorsController.addDoorBlueprint(woodenDoor.getDoorId(), TILE, PLAYER);

        assertEquals(OptionalInt.empty(), doorsController.sellDoor(entitiesOn(TILE), ENEMY));
        assertTrue(entityData.getComponent(door, DoorComponent.class) != null);
    }

    @Test
    void nothingIsSoldWithoutADoor() {
        setTile(new Point(1, 2), REINFORCED_WALL, PLAYER);
        setTile(new Point(3, 2), REINFORCED_WALL, PLAYER);
        EntityId door = doorsController.addDoorBlueprint(woodenDoor.getDoorId(), TILE, PLAYER);

        assertEquals(OptionalInt.empty(), doorsController.sellDoor(entitiesOn(new Point(2, 1)), PLAYER));
        assertTrue(entityData.getComponent(door, DoorComponent.class) != null);
    }

    @Test
    void builtDoorIsNotBuiltAgain() {
        setTile(new Point(1, 2), REINFORCED_WALL, PLAYER);
        setTile(new Point(3, 2), REINFORCED_WALL, PLAYER);
        EntityId door = doorsController.addDoorBlueprint(woodenDoor.getDoorId(), TILE, PLAYER);
        doorsController.buildDoor(door);
        entityData.setComponent(door, new Health(1, 800));

        doorsController.buildDoor(door);

        assertEquals(1, entityData.getComponent(door, Health.class).health);
    }

    @Test
    void doorFallsWhenOneOfItsWallsIsDugOut() {
        setTile(new Point(1, 2), REINFORCED_WALL, PLAYER);
        setTile(new Point(3, 2), REINFORCED_WALL, PLAYER);
        EntityId door = doorsController.addDoorBlueprint(woodenDoor.getDoorId(), TILE, PLAYER);
        doorsController.buildDoor(door);

        changeTile(new Point(3, 2), CLAIMED_PATH, PLAYER);

        assertNull(entityData.getComponent(door, DoorComponent.class));
    }

    @Test
    void blueprintFallsWhenItsTileIsClaimedByAnother() {
        setTile(new Point(1, 2), REINFORCED_WALL, PLAYER);
        setTile(new Point(3, 2), REINFORCED_WALL, PLAYER);
        EntityId door = doorsController.addDoorBlueprint(woodenDoor.getDoorId(), TILE, PLAYER);

        changeTile(TILE, CLAIMED_PATH, ENEMY);

        assertNull(entityData.getComponent(door, DoorComponent.class));
    }

    @Test
    void doorStandsWhenItsWallIsClaimedByAnother() {
        setTile(new Point(1, 2), REINFORCED_WALL, PLAYER);
        setTile(new Point(3, 2), REINFORCED_WALL, PLAYER);
        EntityId door = doorsController.addDoorBlueprint(woodenDoor.getDoorId(), TILE, PLAYER);

        changeTile(new Point(1, 2), REINFORCED_WALL, ENEMY);

        assertNotNull(entityData.getComponent(door, DoorComponent.class));
    }

    @Test
    void onlyTheWallsTheDoorStandsBetweenHoldIt() {
        setTile(new Point(2, 1), REINFORCED_WALL, PLAYER);
        setTile(new Point(2, 3), REINFORCED_WALL, PLAYER);
        EntityId door = doorsController.addDoorBlueprint(woodenDoor.getDoorId(), TILE, PLAYER);
        setTile(new Point(1, 2), REINFORCED_WALL, PLAYER);
        setTile(new Point(3, 2), REINFORCED_WALL, PLAYER);

        // Turned to stand between north and south, the walls east and west don't hold it
        changeTile(new Point(2, 1), CLAIMED_PATH, PLAYER);

        assertNull(entityData.getComponent(door, DoorComponent.class));
    }

    @Test
    void barricadeNeedsNoWalls() {
        EntityId door = doorsController.addDoorBlueprint(barricade.getDoorId(), TILE, PLAYER);

        changeTile(new Point(3, 2), CLAIMED_PATH, PLAYER);

        assertNotNull(entityData.getComponent(door, DoorComponent.class));
    }

    @Test
    void barricadeFallsWhenItsTileIsClaimedByAnother() {
        EntityId door = doorsController.addDoorBlueprint(barricade.getDoorId(), TILE, PLAYER);

        changeTile(TILE, CLAIMED_PATH, ENEMY);

        assertNull(entityData.getComponent(door, DoorComponent.class));
    }

    private void runTicks(HealthSystem healthSystem, int ticks) {
        for (int i = 0; i < ticks; i++) {
            gameTime += 0.25;
            healthSystem.processTick(0.25f);
        }
    }

    private void changeTile(Point point, short terrainId, short ownerId) {
        setTile(point, terrainId, ownerId);
        mapListener.onTilesChange(List.of(point));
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

    private void setTile(Point point, short terrainId, short ownerId) {
        FakeMapTile tile = mapData.getTile(point.x, point.y);
        tile.terrainId = terrainId;
        tile.ownerId = ownerId;
    }

    private static Terrain terrain(short terrainId, Terrain.TerrainFlag... flags) {
        return TerrainFixtures.terrain(terrainId, TerrainFixtures.flags(flags), 0, 1, 1, terrainId);
    }

}
