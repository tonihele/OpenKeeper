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

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.player.PlayerHandControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Tile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags;

/**
 * The spell tab's button of a special in a Library sends the same request as a
 * click on the box. The server uses the special when it lies on the player's
 * own land and leaves it alone in another keeper's Library (DKII.EXE 0x411140,
 * 0x40A280, 0x513760)
 */
class StoredSpecialUseTest {

    private static final short KEEPER_ID = 3;
    private static final short ENEMY_ID = 4;
    private static final short PATH_ID = 0;

    private final Terrain path = TerrainFixtures.terrain(PATH_ID, flags(Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
    private final Keeper keeper = new Keeper(false, KEEPER_ID);
    private final EntityData entityData = new DefaultEntityData();
    private final PlayerHandControl hand = new PlayerHandControl(keeper, 8, entityData);
    private GameObject special = GameObjectFixtures.gameObject("Special [ Locate Hidden Land ]",
            ObjectsController.OBJECT_SPECIAL_LOCATE_HIDDEN_LAND_ID, 0, GameObject.ObjectFlag.OBJECT_TYPE_SPECIAL);
    private short usedObjectId;
    private GameWorldController world;

    @Test
    void specialInOwnLibraryIsUsedAndGone() {
        world = world();
        EntityId box = storedSpecial(KEEPER_ID, 0);

        world.pickUp(box, KEEPER_ID);

        assertEquals(ObjectsController.OBJECT_SPECIAL_LOCATE_HIDDEN_LAND_ID, usedObjectId);
        assertNull(entityData.getComponent(box, ObjectComponent.class));
        assertEquals(0, hand.getCount());
    }

    @Test
    void specialInAnotherKeepersLibraryIsLeftAlone() {
        world = world();
        EntityId box = storedSpecial(ENEMY_ID, 2);

        world.pickUp(box, KEEPER_ID);

        assertEquals(0, usedObjectId);
        assertNotNull(entityData.getComponent(box, Stored.class));
        assertEquals(0, hand.getCount());
    }

    @Test
    void killCreaturesGoesToTheHandToBeUsedOnACreature() {
        special = GameObjectFixtures.gameObject("Special [ Kill Creatures ]",
                ObjectsController.OBJECT_SPECIAL_KILL_CREATURES_ID, 0, GameObject.ObjectFlag.OBJECT_TYPE_SPECIAL);
        world = world();
        EntityId box = storedSpecial(KEEPER_ID, 0);

        world.pickUp(box, KEEPER_ID);

        assertEquals(box, hand.peek());
        assertNotNull(entityData.getComponent(box, ObjectComponent.class));
    }

    /**
     * A special as a Library holds it, the room's owner owns it
     */
    private EntityId storedSpecial(short ownerId, int x) {
        EntityId entity = entityData.createEntity();
        entityData.setComponents(entity, new ObjectComponent(special.getObjectId(), ObjectType.SPECIAL),
                new Owner(ownerId, ownerId), new Position(0, new Vector3f(x, 0, 1)),
                new Stored(entityData.createEntity(), ObjectType.SPECIAL), new Health(128, 128),
                new Interaction(true, false, true, false, false));
        return entity;
    }

    /**
     * A 3x3 map of path, the keeper owns it all but the last column, which is
     * the enemy's
     */
    private GameWorldController world() {
        GameMap map = new GameMap(3, 3);
        for (int x = 0; x < 3; x++) {
            short owner = x == 2 ? ENEMY_ID : KEEPER_ID;
            for (int y = 0; y < 3; y++) {
                map.getTiles()[x][y] = new Tile() {

                    @Override
                    public short getTerrainId() {
                        return PATH_ID;
                    }

                    @Override
                    public short getPlayerId() {
                        return owner;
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
            case "getGameLevel" ->
                CreatureSleepFixtures.level(4);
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
        PlayerGoldControl goldControl = new PlayerGoldControl(keeper);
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
                })), proxy(IGameTimer.class, (name, args) -> 0d), proxy(GameEventService.class, (name, args) -> null));
        gameWorld.setEntityPositionLookup(lookup);
        gameWorld.addSpecialListener((playerId, objectId) -> usedObjectId = objectId);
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
