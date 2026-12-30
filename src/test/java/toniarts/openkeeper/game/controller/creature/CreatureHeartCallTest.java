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
import com.badlogic.gdx.math.Vector2;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CallToArms;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.GuardCall;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Peaceful;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A creature called by its Dungeon Heart runs to the enemy when it is idle,
 * working or eating, will fight, has more than a quarter of its health and can
 * get there. The Horned Reaper never goes (DKII.EXE 0x4D9690)
 */
class CreatureHeartCallTest {

    private static final Point ENEMY_TILE = new Point(8, 5);
    private static final Vector2f ENEMY = new Vector2f(8.3f, 4.8f);
    private static final float WALK_SPEED = 0.7f;
    private static final float RUN_SPEED = 1.26f;

    private final EntityData entityData = new DefaultEntityData();
    private final EntityId entity = entityData.createEntity();
    private boolean reachable = true;

    @Test
    void idleCreatureSetsOffForTheEnemy() {
        CreatureController controller = controller(CreatureState.IDLE, new Health(26, 100));

        assertTrue(controller.answerHeartCall(ENEMY));

        assertEquals(CreatureState.HEART_CALL, controller.getStateMachine().getCurrentState());
        assertEquals(ENEMY_TILE, entityData.getComponent(entity, Navigation.class).target);
        assertEquals(ENEMY_TILE, entityData.getComponent(entity, GuardCall.class).threat);
    }

    @Test
    void creatureGoesToTheSpotTheEnemyStandsOn() {
        controller(CreatureState.IDLE, new Health(100, 100)).answerHeartCall(ENEMY);

        assertEquals(new Vector2(ENEMY.x, ENEMY.y), entityData.getComponent(entity, Navigation.class).navigationPath.getLast());
    }

    @Test
    void creatureRunsThereAndWalksAgainAfterwards() {
        CreatureController controller = controller(CreatureState.IDLE, new Health(100, 100));

        controller.answerHeartCall(ENEMY);
        assertEquals(RUN_SPEED, entityData.getComponent(entity, Mobile.class).maxSpeed);
        assertTrue(entityData.getComponent(entity, Mobile.class).running);

        controller.getStateMachine().changeState(CreatureState.SLAPPED);
        assertEquals(WALK_SPEED, entityData.getComponent(entity, Mobile.class).maxSpeed);
        assertFalse(entityData.getComponent(entity, Mobile.class).running);
    }

    @Test
    void workingOrEatingCreatureGoesToo() {
        assertTrue(controller(CreatureState.WORK, new Health(100, 100)).answerHeartCall(ENEMY));
        assertTrue(controller(CreatureState.EATING, new Health(100, 100)).answerHeartCall(ENEMY));
    }

    @Test
    void creatureThatCanNotGetThereStaysAtItsWork() {
        reachable = false;
        CreatureController controller = controller(CreatureState.WORK, new Health(100, 100));

        assertFalse(controller.answerHeartCall(ENEMY));

        assertEquals(CreatureState.WORK, controller.getStateMachine().getCurrentState());
        assertNull(entityData.getComponent(entity, Navigation.class));
    }

    @Test
    void creatureWithAQuarterOfItsHealthOrLessStays() {
        assertFalse(controller(CreatureState.IDLE, new Health(25, 100)).answerHeartCall(ENEMY));
    }

    @Test
    void creatureThatIsFightingFleeingOrAsleepStays() {
        assertFalse(controller(CreatureState.FIGHT, new Health(100, 100)).answerHeartCall(ENEMY));
        assertFalse(controller(CreatureState.FLEE, new Health(100, 100)).answerHeartCall(ENEMY));
        assertFalse(controller(CreatureState.SLEEPING, new Health(100, 100)).answerHeartCall(ENEMY));
        assertFalse(controller(CreatureState.HEART_CALL, new Health(100, 100)).answerHeartCall(ENEMY));
    }

    @Test
    void nobodyGoesWhileTheKeeperHasACallToArmsBannerUp() {
        CreatureController controller = controller(CreatureState.IDLE, new Health(100, 100));
        EntityId banner = entityData.createEntity();
        entityData.setComponents(banner, new CallToArms(0, 0, 0, 0, CallToArms.UP), new Owner((short) 3, (short) 3));

        assertFalse(controller.answerHeartCall(ENEMY));

        // Neither one that sinks back into the ground nor another keeper's counts
        entityData.setComponent(banner, new CallToArms(0, 0, 0, 0, 10));
        entityData.setComponents(entityData.createEntity(), new CallToArms(0, 0, 0, 0, CallToArms.UP), new Owner((short) 4, (short) 4));
        assertTrue(controller.answerHeartCall(ENEMY));
    }

    @Test
    void creatureThatWillNotFightStays() {
        CreatureController controller = controller(CreatureState.IDLE, new Health(100, 100));
        entityData.setComponent(entity, new Peaceful());

        assertFalse(controller.answerHeartCall(ENEMY));
    }

    @Test
    void hornedReaperNeverAnswers() {
        CreatureController reaper = controller(CreatureState.IDLE, new Health(100, 100), Creature.CreatureFlag.IS_HORNY);

        assertFalse(reaper.answerHeartCall(ENEMY));
    }

    private CreatureController controller(CreatureState state, Health health, Creature.CreatureFlag... flags) {
        EnumSet<Creature.CreatureFlag> flagSet = EnumSet.noneOf(Creature.CreatureFlag.class);
        flagSet.addAll(List.of(flags));
        Creature creature = ShotFixtures.creature((short) 1, flagSet, EnumSet.noneOf(Creature.CreatureFlag3.class));
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.speed = WALK_SPEED;
        creatureComponent.runSpeed = RUN_SPEED;
        entityData.setComponents(entity, new Owner((short) 3, (short) 3), health, new Position(0, new Vector3f(5, 1, 5)),
                new CreatureAi(0, state, (short) 1), creatureComponent, new Mobile(false, false, false, WALK_SPEED));
        ILevelInfo levelInfo = (ILevelInfo) Proxy.newProxyInstance(ILevelInfo.class.getClassLoader(),
                new Class<?>[]{ILevelInfo.class}, (proxy, method, args) -> null);
        INavigationService navigationService = (INavigationService) Proxy.newProxyInstance(INavigationService.class.getClassLoader(),
                new Class<?>[]{INavigationService.class}, (proxy, method, args) -> reachable ? new DefaultGraphPath<>() : null);
        CreatureController controller = new CreatureController(entity, entityData, creature, navigationService, null, () -> 0,
                Map.of(), null, null, null, levelInfo, null, null, null);
        controller.getStateMachine().setInitialState(state);
        return controller;
    }

}
