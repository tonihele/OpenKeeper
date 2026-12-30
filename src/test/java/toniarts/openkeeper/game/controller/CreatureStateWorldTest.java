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
import com.simsilica.es.EntityId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureHunger;
import toniarts.openkeeper.game.component.FollowTarget;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;

/**
 * How long creatures stay in a state, and the small things they do around others
 */
class CreatureStateWorldTest {

    private static final short KNIGHT = 22;

    private WorldHarness w;
    private GameWorldController world;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.addCreature(KNIGHT);
        w.settings.put(toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType.IMP_IDLE_DELAY_BEFORE_REEVALUATION_SECONDS,
                toniarts.openkeeper.tools.convert.map.VariableFixtures.miscVariable(
                        toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType.IMP_IDLE_DELAY_BEFORE_REEVALUATION_SECONDS, 5));
        w.navigation = WorldHarness.proxy(INavigationService.class, (method, args) -> switch (method.getName()) {
            case "findRandomAccessibleTile" -> new Point(3, 3);
            case "isReachable", "isAccessible" -> true;
            case "findPath" -> new com.badlogic.gdx.ai.pfa.DefaultGraphPath<toniarts.openkeeper.game.map.IMapTileInformation>();
            default -> WorldHarness.NOTHING;
        });
        world = w.start();
    }

    private ICreatureController knight(Vector2f at) {
        EntityId id = world.getCreaturesController().spawnCreature(KNIGHT, KEEPER, 1, at, ICreaturesController.SpawnType.ENTRANCE);
        w.positioned.add(id);
        return world.getCreaturesController().createController(id);
    }

    @Test
    void timedStatesEndAfterTheirDuration() {
        ICreatureController creature = knight(new Vector2f(6, 6));

        for (CreatureState state : new CreatureState[]{CreatureState.STUNNED, CreatureState.FALLEN, CreatureState.CELEBRATING, CreatureState.FLEE}) {
            w.time[0] = 100;
            creature.getStateMachine().changeState(state);
            assertEquals(state, creature.getStateMachine().getCurrentState());
            w.entityData.setComponent(creature.getEntityId(), new CreatureAi(100, state, KNIGHT));
            w.entityData.getComponent(creature.getEntityId(), CreatureComponent.class).stunDuration = 5;
            assertFalse(creature.isStateTimeExceeded(), state + " just started");

            w.time[0] = 100000;
            assertTrue(creature.isStateTimeExceeded(), state + " is long over");
        }
    }

    @Test
    void stateWithoutADurationNeverEnds() {
        ICreatureController creature = knight(new Vector2f(6, 6));
        w.time[0] = 100;
        creature.getStateMachine().changeState(CreatureState.IDLE);

        w.time[0] = 1e9;

        assertFalse(creature.isStateTimeExceeded());
    }

    @Test
    void animatedStatesWithoutTheAnimationEndAtOnce() {
        ICreatureController creature = knight(new Vector2f(6, 6));
        for (CreatureState state : new CreatureState[]{CreatureState.GETTING_UP, CreatureState.ENTERING_DUNGEON,
            CreatureState.TELLING_OFF, CreatureState.CAST_SPELL, CreatureState.EATING}) {
            w.time[0] += 100;
            creature.getStateMachine().changeState(state);
            w.time[0] += 1;
            assertTrue(creature.isStateTimeExceeded(), state.name());
        }
    }

    @Test
    void hungerIsFilledAgain() {
        ICreatureController creature = knight(new Vector2f(6, 6));
        w.entityData.getComponent(creature.getEntityId(), CreatureComponent.class).hungerFill = 77;
        w.entityData.setComponent(creature.getEntityId(), new CreatureHunger(5, 1));

        creature.makeHungry();

        CreatureHunger hunger = w.entityData.getComponent(creature.getEntityId(), CreatureHunger.class);
        assertEquals(5, hunger.lastEatTime);
        assertEquals(77, hunger.amountNeeded);
    }

    @Test
    void followTargetIsRememberedAndForgotten() {
        ICreatureController leader = knight(new Vector2f(6, 6));
        ICreatureController follower = knight(new Vector2f(3, 6));
        assertNull(follower.getFollowTarget());

        follower.setFollowTarget(leader.getEntityId());

        assertEquals(leader.getEntityId(), follower.getFollowTarget().getEntityId());
        assertTrue(follower.shouldNavigateToFollowTarget());

        follower.resetFollowTarget();
        assertNull(w.entityData.getComponent(follower.getEntityId(), FollowTarget.class));
        assertNull(follower.getFollowTarget());
    }

    @Test
    void creatureWalksToARandomTileAroundItsTarget() {
        ICreatureController target = knight(new Vector2f(6, 6));
        ICreatureController creature = knight(new Vector2f(2, 2));

        creature.navigateToRandomPointAroundTarget(target.getEntityId(), 3);

        Navigation navigation = w.entityData.getComponent(creature.getEntityId(), Navigation.class);
        assertNotNull(navigation);
        assertEquals(new Point(3, 3), navigation.target);

        // A target that walks somewhere is followed to where it is going
        w.entityData.setComponent(target.getEntityId(), new Navigation(new Point(7, 7), null, null));
        creature.navigateToRandomPointAroundTarget(target.getEntityId(), 3);
    }

    @Test
    void nobodyDancesWithoutTheDanceAnimationOrACasinoDisco() {
        ICreatureController creature = knight(new Vector2f(6, 6));

        assertFalse(creature.goToDisco());
        assertFalse(creature.isAtDisco());
    }

    @Test
    void manufacturingRateIsTheCreaturesOwn() {
        ICreatureController creature = knight(new Vector2f(6, 6));
        w.entityData.getComponent(creature.getEntityId(), CreatureComponent.class).manufacturePerTick = 9;

        assertEquals(9, creature.getManufacturePerTick());
    }

    @Test
    void animationIsShownFromTheCurrentTime() {
        ICreatureController creature = knight(new Vector2f(6, 6));
        w.time[0] = 42;

        creature.playAnimation(toniarts.openkeeper.tools.convert.map.Creature.AnimationType.DANCE);

        toniarts.openkeeper.game.component.CreatureViewState view = w.entityData.getComponent(creature.getEntityId(),
                toniarts.openkeeper.game.component.CreatureViewState.class);
        assertEquals(toniarts.openkeeper.tools.convert.map.Creature.AnimationType.DANCE, view.state);
        assertEquals(42, view.stateStartTime);
    }

    @Test
    void fighterNeverCarriesGoldToTheTreasury() {
        ICreatureController creature = knight(new Vector2f(6, 6));
        creature.addGold(50);

        assertFalse(creature.dropGoldToTreasury());
    }
}
