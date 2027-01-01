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

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureMeleeAttack;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.FoodHunt;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.PortalGem;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.room.AbstractRoomController;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.CasinoVariableFixtures;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.tools.convert.map.IKwdFile;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CreatureViewSystemTest {

    private static final short TORTURE_WHEEL = 8;
    private static final short ELECTRIC_CHAIR = 61;

    private final EntityData entityData = new DefaultEntityData();

    private EntityId victim(short deviceObjectId) {
        EntityId device = entityData.createEntity();
        entityData.setComponents(device, new ObjectComponent(deviceObjectId, AbstractRoomController.ObjectType.TORTUREE));
        EntityId victim = entityData.createEntity();
        entityData.setComponents(victim, new CreatureViewState((short) 1, 0, Creature.AnimationType.IDLE_1),
                new Position(0, new Vector3f()),
                new CreatureAi(0, CreatureState.TORTURED, (short) 1),
                new CreatureTortured(0, 0, 0, device));
        return victim;
    }

    private Creature.AnimationType tortureAnimation(short deviceObjectId) {
        EntityId victim = victim(deviceObjectId);
        CreatureViewSystem system = new CreatureViewSystem(entityData, null);
        system.processTick(1);
        return entityData.getComponent(victim, CreatureViewState.class).state;
    }

    @Test
    void victimOnTheElectricChairIsElectrocutedFirst() {
        assertEquals(Creature.AnimationType.TORTURED_CHAIR_SKELETON, tortureAnimation(ELECTRIC_CHAIR));
    }

    @Test
    void victimOnTheElectricChairIsElectrocutedForThreeSecondsThenSitsForThreeSeconds() {
        EntityId victim = victim(ELECTRIC_CHAIR);
        CreatureViewSystem system = new CreatureViewSystem(entityData, null);

        // Four ticks a second, like in DK II
        Creature.AnimationType[] seconds = new Creature.AnimationType[12];
        for (int tick = 0; tick < seconds.length * 4; tick++) {
            system.processTick(0.25f);
            if (tick % 4 == 0) {
                seconds[tick / 4] = entityData.getComponent(victim, CreatureViewState.class).state;
            }
        }

        Creature.AnimationType skeleton = Creature.AnimationType.TORTURED_CHAIR_SKELETON;
        Creature.AnimationType chair = Creature.AnimationType.TORTURED_CHAIR;
        assertArrayEquals(new Creature.AnimationType[]{skeleton, skeleton, skeleton, chair, chair, chair,
            skeleton, skeleton, skeleton, chair, chair, chair}, seconds);
    }

    @Test
    void prisonerIsAngryOnlyForAsLongAsItsStateSays() {
        EntityId prisoner = entityData.createEntity();
        entityData.setComponents(prisoner, new CreatureViewState((short) 4, 0, Creature.AnimationType.IDLE_1),
                new Position(0, new Vector3f()), new CreatureAi(1, CreatureState.IMPRISONED, (short) 4, null, 2));
        CreatureViewSystem system = new CreatureViewSystem(entityData, null);

        // Angry from 1 to 3 seconds
        Creature.AnimationType[] seconds = new Creature.AnimationType[4];
        for (int second = 0; second < seconds.length; second++) {
            system.processTick(1);
            seconds[second] = entityData.getComponent(prisoner, CreatureViewState.class).state;
        }

        assertArrayEquals(new Creature.AnimationType[]{Creature.AnimationType.ANGRY, Creature.AnimationType.ANGRY,
            Creature.AnimationType.STAND_STILL, Creature.AnimationType.STAND_STILL}, seconds);
    }

    @Test
    void prisonerEatsTheChickenItHasCaught() {
        EntityId prisoner = entityData.createEntity();
        entityData.setComponents(prisoner, new CreatureViewState((short) 4, 0, Creature.AnimationType.IDLE_1),
                new Position(0, new Vector3f()), new CreatureAi(0, CreatureState.IMPRISONED, (short) 4), new FoodHunt(2));
        CreatureViewSystem system = new CreatureViewSystem(entityData, null);

        // Eating until 2 seconds
        Creature.AnimationType[] seconds = new Creature.AnimationType[3];
        for (int second = 0; second < seconds.length; second++) {
            system.processTick(1);
            seconds[second] = entityData.getComponent(prisoner, CreatureViewState.class).state;
        }

        assertArrayEquals(new Creature.AnimationType[]{Creature.AnimationType.EATING, Creature.AnimationType.STAND_STILL,
            Creature.AnimationType.STAND_STILL}, seconds);
    }

    @Test
    void victimOnATortureWheelIsOnTheWheel() {
        assertEquals(Creature.AnimationType.TORTURED_WHEEL, tortureAnimation(TORTURE_WHEEL));
    }

    @Test
    void mistressWhipsTheVictimSheTortures() {
        EntityId victim = entityData.createEntity();
        entityData.setComponent(victim, new CreatureComponent());
        assertEquals(Creature.AnimationType.SPECIAL_1, torturerAnimation(victim));
    }

    @Test
    void mistressOnATortureDeviceIsTorturedLikeAVictim() {
        EntityId wheel = entityData.createEntity();
        entityData.setComponent(wheel, new ObjectComponent(TORTURE_WHEEL, AbstractRoomController.ObjectType.TORTUREE));
        EntityId chair = entityData.createEntity();
        entityData.setComponent(chair, new ObjectComponent(ELECTRIC_CHAIR, AbstractRoomController.ObjectType.TORTUREE));

        assertEquals(Creature.AnimationType.TORTURED_WHEEL, torturerAnimation(wheel));
        assertEquals(Creature.AnimationType.TORTURED_CHAIR_SKELETON, torturerAnimation(chair));
    }

    @Test
    void digOfAPossessedWorkerShowsForHalfOfTheRecharge() {
        EntityId worker = entityData.createEntity();
        entityData.setComponents(worker, new CreatureViewState((short) 1, 0, Creature.AnimationType.DIG),
                new Position(0, new Vector3f()), new Possessed(), new CreatureMeleeAttack(0, 1, 4, 1));
        CreatureViewSystem system = new CreatureViewSystem(entityData, null);

        system.processTick(1);
        assertEquals(Creature.AnimationType.DIG, entityData.getComponent(worker, CreatureViewState.class).state);

        system.processTick(1);
        assertEquals(Creature.AnimationType.STAND_STILL, entityData.getComponent(worker, CreatureViewState.class).state);
    }

    private Creature.AnimationType torturerAnimation(EntityId target) {
        EntityId mistress = entityData.createEntity();
        entityData.setComponents(mistress, new CreatureViewState((short) 4, 0, Creature.AnimationType.IDLE_1),
                new Position(0, new Vector3f()),
                new CreatureAi(0, CreatureState.WORK, (short) 4),
                new TaskComponent(1, target, null, TaskType.TORTURE, 0, true));
        CreatureViewSystem system = new CreatureViewSystem(entityData, null);
        system.processTick(1);
        return entityData.getComponent(mistress, CreatureViewState.class).state;
    }

    @Test
    void sulkerIsAngryOnceWhenItSulksOutLoudAndOtherwiseStands() {
        Creature creature = CasinoVariableFixtures.creatureWithAnimations((short) 4, Creature.AnimationType.ANGRY,
                Creature.AnimationType.STAND_STILL);
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> "getCreature".equals(method.getName()) ? creature : null);
        EntityId sulker = entityData.createEntity();
        entityData.setComponents(sulker, new CreatureViewState((short) 4, 0, Creature.AnimationType.STAND_STILL),
                new Position(0, new Vector3f()),
                new CreatureAi(0, CreatureState.WORK, (short) 4),
                new TaskComponent(1, null, null, TaskType.SULK, 0, true));
        CreatureViewSystem system = new CreatureViewSystem(entityData, kwdFile);

        system.processTick(0.25f);
        assertEquals(Creature.AnimationType.STAND_STILL, entityData.getComponent(sulker, CreatureViewState.class).state);

        // The creature sulks out loud, the angry animation plays once, a second here
        entityData.setComponent(sulker, new CreatureViewState((short) 4, 0.25, Creature.AnimationType.ANGRY));
        for (int tick = 0; tick < 3; tick++) {
            system.processTick(0.25f);
            assertEquals(Creature.AnimationType.ANGRY, entityData.getComponent(sulker, CreatureViewState.class).state);
        }
        system.processTick(0.25f);
        assertEquals(Creature.AnimationType.STAND_STILL, entityData.getComponent(sulker, CreatureViewState.class).state);
    }

    @Test
    void heroWreckingARoomTileSwingsItsMeleeAttack() {
        EntityId hero = entityData.createEntity();
        entityData.setComponents(hero, new CreatureViewState((short) 1, 0, Creature.AnimationType.WALK),
                new Position(0, new Vector3f()),
                new CreatureAi(0, CreatureState.WORK, (short) 1),
                new TaskComponent(1, null, null, TaskType.DESTROY_ROOM_TILE, 0, true));
        CreatureViewSystem system = new CreatureViewSystem(entityData, null);

        // It stands in the turn its walk ends
        system.processTick(0.25f);
        system.processTick(0.25f);

        assertEquals(Creature.AnimationType.MELEE_ATTACK, entityData.getComponent(hero, CreatureViewState.class).state);
    }

    @Test
    void bileDemonUsesItsOwnWorkshopAnimation() {
        Creature bileDemon = CreatureFixtures.creatureWithAnimation(Creature.AnimationType.MANUFACTURING,
                ArtResource.ArtResourceType.ANIMATING_MESH);

        assertEquals(Creature.AnimationType.MANUFACTURING, CreatureViewSystem.getManufactureAnimation(bileDemon));
    }

    @Test
    void trollSwingsItsHammer() {

        // The Troll's workshop slot is empty in the data
        Creature troll = CreatureFixtures.creatureWithAnimation(Creature.AnimationType.MANUFACTURING,
                ArtResource.ArtResourceType.NONE);

        assertEquals(Creature.AnimationType.MELEE_ATTACK, CreatureViewSystem.getManufactureAnimation(troll));
    }

    @Test
    void missingSlotFallsBackToTheHammer() {
        Creature creature = CreatureFixtures.creatureWithAnimation(Creature.AnimationType.IDLE_1,
                ArtResource.ArtResourceType.ANIMATING_MESH);

        assertEquals(Creature.AnimationType.MELEE_ATTACK, CreatureViewSystem.getManufactureAnimation(creature));
    }

    /**
     * The movement ends a walk before the animation is chosen. The work the
     * creature came for starts in its next turn.
     */
    @Test
    void aCreatureStandsInTheTurnItsWalkEnds() {
        EntityId imp = entityData.createEntity();
        entityData.setComponents(imp, new CreatureViewState((short) 1, 0, Creature.AnimationType.WALK),
                new Position(0, new Vector3f(5, 0, 5)),
                new Navigation(new Point(5, 5), null, null),
                new CreatureAi(0, CreatureState.WORK, (short) 1),
                new TaskComponent(1, null, null, TaskType.DIG_TILE, 0, true));
        CreatureViewSystem system = new CreatureViewSystem(entityData, null);
        system.processTick(0.25f);
        assertEquals(Creature.AnimationType.WALK, entityData.getComponent(imp, CreatureViewState.class).state);

        entityData.removeComponent(imp, Navigation.class);
        system.processTick(0.25f);
        assertEquals(Creature.AnimationType.STAND_STILL, entityData.getComponent(imp, CreatureViewState.class).state);

        system.processTick(0.25f);
        assertEquals(Creature.AnimationType.DIG, entityData.getComponent(imp, CreatureViewState.class).state);
    }

    @Test
    void aCreatureThatStopsForAFightStrikesAtOnce() {
        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature, new CreatureViewState((short) 1, 0, Creature.AnimationType.WALK),
                new Position(0, new Vector3f(5, 0, 5)),
                new CreatureAi(0.25, CreatureState.MELEE_ATTACK, (short) 1));

        new CreatureViewSystem(entityData, null).processTick(0.25f);

        assertEquals(Creature.AnimationType.MELEE_ATTACK, entityData.getComponent(creature, CreatureViewState.class).state);
    }

    @Test
    void hornedReaperPicksUpThePortalGem() {
        EntityId reaper = entityData.createEntity();
        entityData.setComponents(reaper, new CreatureViewState((short) 27, 0, Creature.AnimationType.IDLE_1),
                new Position(0, new Vector3f(5, 0, 5)),
                new Navigation(new Point(5, 5), null, null));
        CreatureViewSystem system = new CreatureViewSystem(entityData, null);
        system.processTick(0.25f);
        assertEquals(Creature.AnimationType.WALK, entityData.getComponent(reaper, CreatureViewState.class).state);

        // He reaches the gem and takes it, his pick-up animation is in his praying slot
        entityData.removeComponent(reaper, Navigation.class);
        entityData.setComponent(reaper, new PortalGem());
        system.processTick(0.25f);

        assertEquals(Creature.AnimationType.PRAYING, entityData.getComponent(reaper, CreatureViewState.class).state);
    }
}
