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
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TransferredCreature;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.player.PlayerHandControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.tools.convert.map.CreatureGoldFixtures;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Tile;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags;

/**
 * The Transfer Creature special, used on one of the user's own creatures in a
 * single player game, takes the creature off the map and keeps its kind and
 * level for the next level (DKII.EXE 0x4A3FC0, 0x560820, 0x5608B0)
 */
class TransferCreatureSpecialTest {

    private static final short KEEPER_ID = 3;
    private static final short ENEMY_ID = 4;
    private static final short PATH_ID = 0;
    private static final short CREATURE_ID = 5;
    private static final int LEVEL = 7;
    private static final Point TILE = new Point(1, 1);

    private final Terrain path = TerrainFixtures.terrain(PATH_ID, flags(Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
    private final GameObject special = GameObjectFixtures.gameObject("Special [ Transfer Creature ]",
            ObjectsController.OBJECT_SPECIAL_TRANSFER_CREATURE_ID, 0, GameObject.ObjectFlag.OBJECT_TYPE_SPECIAL);
    private final Keeper keeper = new Keeper(false, KEEPER_ID);
    private final EntityData entityData = new DefaultEntityData();
    private final PlayerHandControl hand = new PlayerHandControl(keeper, 8, entityData);
    private GameWorldController world;

    @Test
    void ownCreatureIsTakenAlongWithItsKindAndLevel() {
        world = world(Map.of(KEEPER_ID, keeper));
        EntityId own = creature(KEEPER_ID);
        EntityId transfer = specialInHand();

        world.drop(transfer, TILE, new Vector2f(1.5f, 1.5f), own, KEEPER_ID);

        assertNull(entityData.getComponent(own, CreatureComponent.class));
        assertNull(entityData.getComponent(transfer, ObjectComponent.class));
        var transferred = entityData.findEntities(null, TransferredCreature.class);
        assertEquals(1, transferred.size());
        TransferredCreature component = entityData.getComponent(transferred.iterator().next(), TransferredCreature.class);
        assertEquals(CREATURE_ID, component.creatureId);
        assertEquals(LEVEL, component.level);
        assertEquals(KEEPER_ID, component.ownerId);
    }

    @Test
    void enemyCreatureIsLeftAloneButTheSpecialIsUsedUp() {
        world = world(Map.of(KEEPER_ID, keeper));
        EntityId enemy = creature(ENEMY_ID);
        EntityId transfer = specialInHand();

        world.drop(transfer, TILE, new Vector2f(1.5f, 1.5f), enemy, KEEPER_ID);

        assertNotNull(entityData.getComponent(enemy, CreatureComponent.class));
        assertEquals(0, entityData.findEntities(null, TransferredCreature.class).size());
        assertNull(entityData.getComponent(transfer, ObjectComponent.class));
    }

    @Test
    void nothingIsTransferredWithAnotherHumanKeeperInTheGame() {
        world = world(Map.of(KEEPER_ID, keeper, ENEMY_ID, new Keeper(false, ENEMY_ID)));
        EntityId own = creature(KEEPER_ID);
        EntityId transfer = specialInHand();

        world.drop(transfer, TILE, new Vector2f(1.5f, 1.5f), own, KEEPER_ID);

        assertNotNull(entityData.getComponent(own, CreatureComponent.class));
        assertEquals(0, entityData.findEntities(null, TransferredCreature.class).size());
    }

    private EntityId creature(short ownerId) {
        EntityId creature = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = CREATURE_ID;
        entityData.setComponents(creature, creatureComponent, new Owner(ownerId, ownerId), new Health(500, 500),
                new CreatureExperience(LEVEL, 0, 0, 0, 0), new Position(0, new Vector3f(1.5f, 0, 1.5f)));
        return creature;
    }

    private EntityId specialInHand() {
        EntityId entity = entityData.createEntity();
        entityData.setComponents(entity, new ObjectComponent(special.getObjectId(), ObjectType.SPECIAL),
                new Owner(KEEPER_ID, KEEPER_ID), new Interaction(true, false, true, false, false));
        hand.push(entity, 0);
        return entity;
    }

    /**
     * A 3x3 map of path owned by the keeper
     */
    private GameWorldController world(Map<Short, Keeper> players) {
        GameMap map = new GameMap(3, 3);
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                map.getTiles()[x][y] = new Tile() {

                    @Override
                    public short getTerrainId() {
                        return PATH_ID;
                    }

                    @Override
                    public short getPlayerId() {
                        return KEEPER_ID;
                    }
                };
            }
        }
        IKwdFile kwdFile = proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getTerrain" ->
                path;
            case "getObject" ->
                special;
            case "getCreature" ->
                CreatureGoldFixtures.goldCreature((short) 1, 0, (short) 0);
            case "getPlayer" ->
                new toniarts.openkeeper.tools.convert.map.Player();
            case "getThings", "getPlayers" ->
                List.of();
            default ->
                null;
        });
        ILevelInfo levelInfo = proxy(ILevelInfo.class, (name, args) -> switch (name) {
            case "getLevelData" ->
                kwdFile;
            case "getPlayers" ->
                players;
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
        PlayerRoomControl roomControl = new PlayerRoomControl(keeper, List.of());
        IPlayerController playerController = proxy(IPlayerController.class, (name, args) -> switch (name) {
            case "getRoomControl" ->
                roomControl;
            case "getGoldControl" ->
                goldControl;
            case "getHandControl" ->
                hand;
            default ->
                null;
        });
        GameWorldController gameWorld = new GameWorldController(gameController, levelInfo, entityData, Map.of(),
                Map.of(KEEPER_ID, playerController, ENEMY_ID, playerController), null,
                proxy(GameEventService.class, (name, args) -> null));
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
