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
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureFall;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.player.PlayerHandControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureGoldFixtures;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Tile;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags;

/**
 * A keeper locks up its own creature by dropping it into the cage of its own
 * Prison, as recorded in DK II (DKII.EXE 0x46EAB0, 0x4E8DA0, 0x473130)
 */
class OwnPrisonerTest {

    private static final short KEEPER_ID = 3;
    private static final short PATH_ID = 0;
    private static final short PRISON_TERRAIN_ID = 21;
    private static final short IMP_ID = 1;
    private static final short GOBLIN_ID = 2;
    private static final Point CAGE = new Point(3, 3);
    private static final Point AROUND_THE_CAGE = new Point(1, 3);
    private static final Point OUTSIDE = new Point(0, 0);

    private final Terrain path = TerrainFixtures.terrain(PATH_ID, flags(Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
    private final Terrain prisonTerrain = TerrainFixtures.terrain(PRISON_TERRAIN_ID,
            flags(Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
    private final Room prison = RoomFixtures.room("Prison", (short) 11, PRISON_TERRAIN_ID, Room.TileConstruction.DOUBLE_QUAD,
            Room.RoomFlag.PLACEABLE_ON_LAND, Room.RoomFlag.BUILDABLE);
    private final Creature imp = CreatureGoldFixtures.goldCreature(IMP_ID, 0, (short) 0);
    private final Creature goblin = CreatureGoldFixtures.goldCreature(GOBLIN_ID, 0, (short) 0);
    private final Keeper keeper = new Keeper(false, KEEPER_ID);
    private final EntityData entityData = new DefaultEntityData();
    private final PlayerHandControl hand = new PlayerHandControl(keeper, 8, entityData);
    private GameWorldController world = world();

    @Test
    void ownCreatureDroppedIntoTheCageIsAPrisoner() {
        EntityId creature = creature(GOBLIN_ID);

        move(creature, CAGE);

        assertPrisoner(creature);
        assertEquals(40, entityData.getComponent(creature, Health.class).health);
    }

    @Test
    void ownPrisonerIsFreeAgainWhereverElseItIsDropped() {
        EntityId creature = creature(GOBLIN_ID);
        move(creature, CAGE);

        move(creature, OUTSIDE);
        assertFree(creature);

        move(creature, CAGE);
        assertPrisoner(creature);

        move(creature, AROUND_THE_CAGE);
        assertFree(creature);
    }

    @Test
    void ownImpStaysFree() {
        EntityId creature = creature(IMP_ID);

        move(creature, CAGE);

        assertFree(creature);
    }

    private void move(EntityId creature, Point tile) {
        world.pickUp(creature, KEEPER_ID);
        assertEquals(creature, hand.peek());
        world.drop(creature, tile, new Vector2f(tile.x, tile.y), null, KEEPER_ID);
        assertEquals(0, hand.getCount());

        // It has landed
        entityData.removeComponent(creature, CreatureFall.class);
    }

    private void assertPrisoner(EntityId creature) {
        assertNotNull(entityData.getComponent(creature, CreatureImprisoned.class));
        assertEquals(getPrison().getEntityId(), entityData.getComponent(creature, Stored.class).room);
        assertEquals(CreatureState.IMPRISONED, entityData.getComponent(creature, CreatureAi.class).getCreatureState());
        assertEquals(1, getPrison().getUsedCapacity(ObjectType.PRISONER));
        assertOwn(creature);
    }

    private void assertFree(EntityId creature) {
        assertNull(entityData.getComponent(creature, CreatureImprisoned.class));
        assertNull(entityData.getComponent(creature, Stored.class));
        assertEquals(0, getPrison().getUsedCapacity(ObjectType.PRISONER));
        assertOwn(creature);
    }

    private void assertOwn(EntityId creature) {
        assertEquals(KEEPER_ID, entityData.getComponent(creature, Owner.class).ownerId);
        assertEquals(KEEPER_ID, entityData.getComponent(creature, Owner.class).controlId);
    }

    private IRoomController getPrison() {
        return world.getMapController().getRoomControllerByCoordinates(CAGE);
    }

    private EntityId creature(short creatureId) {
        EntityId creature = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = creatureId;
        entityData.setComponents(creature, creatureComponent, new Owner(KEEPER_ID, KEEPER_ID), new Health(40, 100),
                new Interaction(true, true, true, false, false), new Position(0, new Vector3f(0, 0, 0)),
                new CreatureAi(0, CreatureState.IDLE, creatureId),
                new CreatureViewState(creatureId, 0, Creature.AnimationType.IDLE_1));
        return creature;
    }

    /**
     * A map of the keeper's path with a 5 x 5 Prison from 1, 1, its cage is
     * from 2, 2 to 4, 4
     */
    private GameWorldController world() {
        GameMap map = new GameMap(7, 7);
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 7; y++) {
                short terrainId = x > 0 && x < 6 && y > 0 && y < 6 ? PRISON_TERRAIN_ID : PATH_ID;
                map.getTiles()[x][y] = new Tile() {

                    @Override
                    public short getTerrainId() {
                        return terrainId;
                    }

                    @Override
                    public short getPlayerId() {
                        return KEEPER_ID;
                    }
                };
            }
        }
        GameObject furniture = GameObjectFixtures.gameObject("Furniture");
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getGameLevel" ->
                CreatureSleepFixtures.level(4);
            case "getTerrain" ->
                (short) args[0] == PATH_ID ? path : prisonTerrain;
            case "getRoomByTerrain", "getRoomById" ->
                prison;
            case "getObject" ->
                furniture;
            case "getImp" ->
                imp;
            case "getCreature" ->
                (short) args[0] == IMP_ID ? imp : goblin;
            case "getPlayer" ->
                new Player();
            case "getThings", "getPlayers" ->
                List.of();
            default ->
                null;
        });
        ILevelInfo levelInfo = proxy(ILevelInfo.class, (name, args) -> switch (name) {
            case "getLevelData" ->
                kwdFile;
            case "getPlayers" ->
                Map.of(KEEPER_ID, keeper);
            default ->
                keeper;
        });
        IEntityPositionLookup lookup = proxy(IEntityPositionLookup.class, (name, args) -> List.of());
        IGameController gameController = proxy(IGameController.class, (name, args) -> switch (name) {
            case "getEntityLookupService" ->
                lookup;
            case "getGameWorldController" ->
                world;
            default ->
                null;
        });
        PlayerGoldControl goldControl = new PlayerGoldControl(keeper, entityData);
        PlayerRoomControl roomControl = new PlayerRoomControl(keeper, List.of(prison));
        GameWorldController gameWorld = new GameWorldController(gameController, levelInfo, entityData, Map.of(),
                Map.of(KEEPER_ID, proxy(IPlayerController.class, (name, args) -> switch (name) {
                    case "getRoomControl" ->
                        roomControl;
                    case "getGoldControl" ->
                        goldControl;
                    case "getHandControl" ->
                        hand;
                    default ->
                        null;
                })), () -> 0.0, proxy(GameEventService.class, (name, args) -> null));
        gameWorld.setEntityPositionLookup(lookup);
        return gameWorld;
    }

    @FunctionalInterface
    private interface Handler {

        Object handle(String name, Object[] args);
    }

    private static <T> T proxy(Class<T> type, Handler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> handler.handle(method.getName(), args)));
    }
}
