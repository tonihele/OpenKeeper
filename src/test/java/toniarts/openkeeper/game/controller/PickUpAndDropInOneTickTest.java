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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.player.PlayerHandControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.CreatureAiSystem;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.task.ITaskManager;
import toniarts.openkeeper.game.task.Task;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureGoldFixtures;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Tile;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags;

/**
 * The computer player picks a creature up and drops it in the same tick, before
 * the AI system can see that it was gone. The creature must not go on with what
 * it did before
 */
class PickUpAndDropInOneTickTest {

    private static final short KEEPER_ID = 3;
    private static final short ENEMY_ID = 4;
    private static final short PATH_ID = 0;
    private static final short CREATURE_ID = 1;

    private final Terrain path = TerrainFixtures.terrain(PATH_ID, flags(Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
    private final Creature creatureRecord = CreatureGoldFixtures.goldCreature(CREATURE_ID, 0, (short) 0);
    private final Keeper keeper = new Keeper(false, KEEPER_ID);
    private final EntityData entityData = new DefaultEntityData();
    private final PlayerHandControl hand = new PlayerHandControl(keeper, 8, entityData);
    private final List<Object> unassigned = new ArrayList<>();
    private final Task task = proxy(Task.class, (name, args) -> name.equals("unassign") ? unassigned.add(args[0]) : null);
    private final ITaskManager taskManager = proxy(ITaskManager.class, (name, args) -> name.equals("getTaskById") ? task : null);
    private GameWorldController world;

    @Test
    void creatureStartsAfreshWhereItIsDropped() {
        world = world();
        ICreaturesController creatures = world.getCreaturesController();
        EntityId prisoner = prisoner();
        CreatureAiSystem aiSystem = new CreatureAiSystem(entityData, creatures, taskManager);
        aiSystem.processTick(0.25f);
        assertEquals(CreatureState.WANDER, creatures.createController(prisoner).getStateMachine().getCurrentState());

        // Up and down on a torture device before the AI system runs again
        world.pickUp(prisoner, KEEPER_ID);
        assertEquals(prisoner, hand.pop());
        entityData.setComponents(prisoner, new Position(0, new Vector3f(2, 0, 2)),
                new CreatureAi(0, CreatureState.TORTURED, CREATURE_ID));
        aiSystem.processTick(0.25f);

        assertEquals(CreatureState.TORTURED, creatures.createController(prisoner).getStateMachine().getCurrentState());
        assertEquals(CreatureState.TORTURED, entityData.getComponent(prisoner, CreatureAi.class).getCreatureState());

        // Nor is its old task kept for it
        assertEquals(1, unassigned.size());
        assertNull(entityData.getComponent(prisoner, TaskComponent.class));
    }

    private EntityId prisoner() {
        EntityId entity = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = CREATURE_ID;
        entityData.setComponents(entity, creatureComponent, new Owner(ENEMY_ID, KEEPER_ID), new Health(100, 100),
                new Interaction(true, true, true, false, false), new Position(0, new Vector3f(1, 0, 1)),
                new CreatureAi(0, CreatureState.WANDER, CREATURE_ID),
                new TaskComponent(1, null, new Point(1, 1), TaskType.KILL_PLAYER, 0, false));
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
            case "getCreature" ->
                creatureRecord;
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
            case "getTaskManager" ->
                taskManager;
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
