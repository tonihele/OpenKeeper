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
package toniarts.openkeeper.game.controller.creature;

import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Fearless;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.RoomDestroyer;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.ITaskManager;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * DKII.EXE checks on every creature update (0x488930) whether a hero with the
 * DESTROY_ROOMS flag has just stepped onto a new tile while it is free to take
 * on work (0x45A6D0), and only then looks at the room under it
 */
class RoomDestroyerTest {

    private static final Point START = new Point(2, 2);
    private static final Point NEXT = new Point(3, 2);
    private static final Map<MiscType, MiscVariable> SETTINGS = Map.of(
            MiscType.WORKER_FULL_GOLD_MARGIN, VariableFixtures.miscVariable(MiscType.WORKER_FULL_GOLD_MARGIN, 0),
            MiscType.GAMBLING_MODIFY_CREATURE_MONEY_MONEY_PER_SECOND,
            VariableFixtures.miscVariable(MiscType.GAMBLING_MODIFY_CREATURE_MONEY_MONEY_PER_SECOND, 0));

    private final EntityData entityData = new DefaultEntityData();
    private final EntityId hero = entityData.createEntity();
    private final List<Point> tilesLookedAt = new ArrayList<>();
    private CreatureController controller;

    @BeforeEach
    void createHero() {
        entityData.setComponents(hero, new Owner(Player.GOOD_PLAYER_ID, Player.GOOD_PLAYER_ID), new CreatureAi(0, CreatureState.IDLE, (short) 1),
                new CreatureComponent(), new Fearless(), new Gold(0, 0), new RoomDestroyer());
        controller = createController();
    }

    @Test
    void looksAtEachNewTileTheHeroStepsOn() {
        walk(START, CreatureState.WORK);
        assertEquals(List.of(), tilesLookedAt);

        walk(NEXT, CreatureState.WORK);
        walk(NEXT, CreatureState.WORK);
        walk(START, CreatureState.WORK);
        assertEquals(List.of(NEXT, START), tilesLookedAt);
    }

    @Test
    void looksWhileIdleOrFollowing() {
        walk(START, CreatureState.IDLE);
        walk(NEXT, CreatureState.IDLE);
        walk(START, CreatureState.FOLLOW);
        assertEquals(List.of(NEXT, START), tilesLookedAt);
    }

    @Test
    void doesNotLookWhileBusyWithSomethingElse() {
        walk(START, CreatureState.SLAPPED);
        walk(NEXT, CreatureState.SLAPPED);

        // The tile is noted all the same, the hero has to step on a new one
        walk(NEXT, CreatureState.WORK);
        assertEquals(List.of(), tilesLookedAt);
    }

    @Test
    void doesNotLookWhilePossessed() {
        entityData.setComponent(hero, new Possessed());
        walk(START, CreatureState.WORK);
        walk(NEXT, CreatureState.WORK);
        assertEquals(List.of(), tilesLookedAt);
    }

    @Test
    void onlyHeroesWithTheFlagLook() {
        entityData.removeComponent(hero, RoomDestroyer.class);
        walk(START, CreatureState.WORK);
        walk(NEXT, CreatureState.WORK);

        // A hero that has joined a keeper keeps the flag, but not the habit
        entityData.setComponent(hero, new RoomDestroyer());
        entityData.setComponent(hero, new Owner(Player.KEEPER1_ID, Player.KEEPER1_ID));
        walk(START, CreatureState.WORK);
        walk(NEXT, CreatureState.WORK);
        assertEquals(List.of(), tilesLookedAt);
    }

    @Test
    void beingPutDownIsNotSteppingOnATile() {
        walk(START, CreatureState.WORK);

        // A creature in the keeper's hand has no position
        entityData.removeComponent(hero, Position.class);
        tick(CreatureState.SLAPPED);

        walk(NEXT, CreatureState.WORK);
        assertEquals(List.of(), tilesLookedAt);
        walk(START, CreatureState.WORK);
        assertEquals(List.of(START), tilesLookedAt);
    }

    @Test
    void theLastTileIsKeptOnTheHero() {
        walk(START, CreatureState.WORK);

        // Another controller for the same hero carries on from there
        controller = createController();
        walk(NEXT, CreatureState.WORK);
        assertEquals(List.of(NEXT), tilesLookedAt);
    }

    private void walk(Point tile, CreatureState state) {
        entityData.setComponent(hero, new Position(0, new Vector3f(tile.x, 0, tile.y)));
        tick(state);
    }

    private void tick(CreatureState state) {
        controller.getStateMachine().setInitialState(state);
        controller.processTick(0.25f);
    }

    private CreatureController createController() {
        Creature creature = ShotFixtures.creature((short) 1, EnumSet.noneOf(Creature.CreatureFlag.class),
                EnumSet.noneOf(Creature.CreatureFlag3.class));
        Keeper good = new Keeper(false, Player.GOOD_PLAYER_ID);
        IKwdFile level = stub(IKwdFile.class, (name, args) -> "getGameLevel".equals(name) ? ShotFixtures.gameLevel(4) : null);
        return new CreatureController(hero, entityData, creature,
                stub(INavigationService.class, (name, args) -> "findPath".equals(name) ? new DefaultGraphPath<>() : null),
                stub(ITaskManager.class, (name, args) -> {
                    if ("assignDestroyRoomTask".equals(name)) {
                        tilesLookedAt.add((Point) args[1]);
                    }
                    return null;
                }), () -> 0, SETTINGS, stub(ICreaturesController.class, (name, args) -> null),
                stub(IEntityPositionLookup.class, (name, args) -> "getSensedEntities".equals(name) ? Set.of() : null),
                stub(IMapController.class, (name, args) -> null),
                stub(ILevelInfo.class, (name, args) -> switch (name) {
                    case "getPlayer" ->
                        good;
                    case "getLevelData" ->
                        level;
                    default ->
                        null;
                }), null, null, null);
    }

    @FunctionalInterface
    private interface Answer {

        Object answer(String name, Object[] args);
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, Answer answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            Object result = answer.answer(method.getName(), args);
            if (result == null && method.getReturnType() == boolean.class) {
                return false;
            }
            return result;
        });
    }

}
