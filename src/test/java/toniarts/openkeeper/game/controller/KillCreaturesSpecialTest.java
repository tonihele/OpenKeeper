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
import toniarts.openkeeper.game.component.Damage;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags;

/**
 * The Kill Creatures special takes all the health of a creature it is used on
 * that is not the user's, and is used up either way (DKII.EXE 0x4A4D80,
 * 0x513760)
 */
class KillCreaturesSpecialTest {

    private static final short KEEPER_ID = 3;
    private static final short ENEMY_ID = 4;
    private static final short PATH_ID = 0;
    private static final int HEALTH = 500;
    private static final Point TILE = new Point(1, 1);

    private final Terrain path = TerrainFixtures.terrain(PATH_ID, flags(Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
    private final GameObject special = GameObjectFixtures.gameObject("Special [ Kill Creatures ]",
            ObjectsController.OBJECT_SPECIAL_KILL_CREATURES_ID, 0, GameObject.ObjectFlag.OBJECT_TYPE_SPECIAL);
    private final Keeper keeper = new Keeper(false, KEEPER_ID);
    private final EntityData entityData = new DefaultEntityData();
    private final PlayerHandControl hand = new PlayerHandControl(keeper, 8, entityData);
    private GameWorldController world;

    @Test
    void enemyCreatureLosesAllItsHealth() {
        world = world();
        EntityId enemy = creature(ENEMY_ID);
        EntityId kill = specialInHand();

        world.drop(kill, TILE, new Vector2f(1.5f, 1.5f), enemy, KEEPER_ID);

        assertEquals(HEALTH, entityData.getComponent(enemy, Damage.class).damage);
        assertNull(entityData.getComponent(kill, ObjectComponent.class));
    }

    @Test
    void ownCreatureIsLeftAloneButTheSpecialIsUsedUp() {
        world = world();
        EntityId own = creature(KEEPER_ID);
        EntityId kill = specialInHand();

        world.drop(kill, TILE, new Vector2f(1.5f, 1.5f), own, KEEPER_ID);

        assertNull(entityData.getComponent(own, Damage.class));
        assertNull(entityData.getComponent(kill, ObjectComponent.class));
    }

    private EntityId creature(short ownerId) {
        EntityId creature = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = 1;
        entityData.setComponents(creature, creatureComponent, new Owner(ownerId, ownerId), new Health(HEALTH, HEALTH),
                new Position(0, new Vector3f(1.5f, 0, 1.5f)));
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
    private GameWorldController world() {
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
        PlayerRoomControl roomControl = new PlayerRoomControl(keeper, List.of());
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
                })), null, proxy(GameEventService.class, (name, args) -> null));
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
