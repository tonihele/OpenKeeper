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
package toniarts.openkeeper.view.control;

import com.jme3.anim.AnimComposer;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import org.junit.jupiter.api.Test;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.sound.FootstepSounds;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureFixtures;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.view.text.CreatureTextParser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class CreatureViewControlTest {

    /**
     * The Mistress walk, Mis_Walk: 48 frames at 20 a second, start distance 573
     */
    private static final float MISTRESS_START_DISTANCE = 573 / 4096f;

    @Test
    void creatureOfAnotherKeeperHasNoTooltip() {
        DefaultEntityData entityData = new DefaultEntityData();
        EntityId creature = entityData.createEntity();
        entityData.setComponent(creature, new Owner((short) 4, (short) 4));

        CreatureViewControl control = new CreatureViewControl(creature, entityData, new Creature(), null, null, null, new CreatureTextParser(null));

        assertEquals("", control.getTooltip((short) 3));
    }

    @Test
    void creatureBeingRemovedIsControlledByNoPlayer() {
        DefaultEntityData entityData = new DefaultEntityData();
        EntityId creature = entityData.createEntity();
        entityData.setComponent(creature, new Owner((short) 3, (short) 3));
        CreatureViewControl control = new CreatureViewControl(creature, entityData, new Creature(), null, null, null, new CreatureTextParser(null));

        // The game logic removes the creature while it is still under the cursor
        entityData.removeEntity(creature);
        control.update(0);

        assertEquals(-1, control.getControlId());
    }

    @Test
    void walkPlaysAtItsFrameRateAtTheStartDistanceSpeed() {
        CreatureViewControl control = mistress(Creature.AnimationType.WALK, 573);

        // A tenth of a second at 573/4096 tiles a second, the 20 frames a second of the walk on clips timed at 30
        assertEquals(20 / 30f, control.getWalkSpeed(MISTRESS_START_DISTANCE / 10, 0, 0.1f), 1e-4f);

        // Twice as fast plays twice as fast
        assertEquals(40 / 30f, control.getWalkSpeed(0, -MISTRESS_START_DISTANCE / 5, 0.1f), 1e-4f);
    }

    @Test
    void walkCyclePerStrideOfTheMistress() {
        CreatureViewControl control = mistress(Creature.AnimationType.WALK, 573);

        // One cycle of 48 frames every 48 / 20 * 573 / 4096 = 0.34 tiles, here walked in 30 frames of 1/60 s
        float stride = 48 / 20f * MISTRESS_START_DISTANCE;
        float tpf = 1 / 60f;
        float framesPerStep = control.getWalkSpeed(stride / 30, 0, tpf) * tpf * 30;
        assertEquals(0.336f, stride, 1e-3f);
        float frames = framesPerStep * 30;
        assertEquals(48, frames, 1e-2f);
    }

    @Test
    void diagonalStepIsTheLongerSidePlusHalfTheShorter() {
        CreatureViewControl control = mistress(Creature.AnimationType.WALK, 573);

        float side = MISTRESS_START_DISTANCE / 10;
        assertEquals(1.5f * 20 / 30f, control.getWalkSpeed(side, side, 0.1f), 1e-4f);
        assertEquals(1.25f * 20 / 30f, control.getWalkSpeed(side / 2, -side, 0.1f), 1e-4f);
    }

    @Test
    void walkPlaysLessThanACycleATick() {
        CreatureViewControl control = mistress(Creature.AnimationType.WALK, 573);
        control.setTicksPerSecond(4);

        // Dropped five tiles away in one frame
        float framesPerSecond = control.getWalkSpeed(5, 0, 1 / 60f) * 30;
        assertEquals(48 * 4 * 4095 / 4096f, framesPerSecond, 1e-2f);
    }

    @Test
    void walkWithoutStartDistanceDoesNotPlay() {
        CreatureViewControl control = mistress(Creature.AnimationType.WALK, 0);

        assertEquals(0, control.getWalkSpeed(MISTRESS_START_DISTANCE / 10, 0, 0.1f));
    }

    @Test
    void runIsPlayedByTheDistanceButOtherAnimationsAreNot() {
        assertEquals(20 / 30f, mistress(Creature.AnimationType.RUN, 573).getWalkSpeed(MISTRESS_START_DISTANCE / 10, 0, 0.1f), 1e-4f);
        assertEquals(0, mistress(Creature.AnimationType.RUN, 573).getWalkSpeed(0, 0, 0.1f));

        // A drunk walk, stealth walk or idle plays at the speed of its clip
        assertEquals(1, mistress(Creature.AnimationType.DRUNKED_WALK, 573).getWalkSpeed(MISTRESS_START_DISTANCE / 10, 0, 0.1f));
        assertEquals(1, mistress(Creature.AnimationType.STEALTH_WALK, 573).getWalkSpeed(MISTRESS_START_DISTANCE / 10, 0, 0.1f));
        assertEquals(1, mistress(Creature.AnimationType.IDLE_1, 573).getWalkSpeed(MISTRESS_START_DISTANCE / 10, 0, 0.1f));
    }

    @Test
    void aChickenStandingStillHoldsItsWalk() {
        DefaultEntityData entityData = new DefaultEntityData();
        EntityId creature = entityData.createEntity();
        entityData.setComponent(creature, new CreatureAi(0, CreatureState.CHICKEN, (short) 1));
        Creature data = CreatureFixtures.creatureWithAnimation(Creature.AnimationType.STAND_STILL, 48, 20, 573);
        CreatureViewControl control = new CreatureViewControl(creature, entityData, data, Creature.AnimationType.STAND_STILL,
                GameObjectFixtures.gameObject((short) 9, new ArtResource("Chicken-Walk", ArtResource.ArtResourceType.ANIMATING_MESH)),
                null, null);

        assertEquals(0, control.getWalkSpeed(0, 0, 0.1f));
    }

    @Test
    void footstepWarningsIgnoreTransitionAnimations() {
        DefaultEntityData entityData = new DefaultEntityData();
        EntityId creature = entityData.createEntity();
        Creature data = CreatureFixtures.walkingCreatureWithFootsteps();

        CreatureViewControl control = new CreatureViewControl(
                creature, entityData, data, null, null, null, null);

        Node root = new Node("Creature");
        root.addControl(control);

        Node main = new Node("Test-Walk");
        main.setCullHint(Spatial.CullHint.Always);
        root.attachChild(main);

        Node start = new Node("Start");
        start.addControl(new AnimComposer());
        root.attachChild(start);

        control.currentState = Creature.AnimationType.WALK;

        assertNotNull(FootstepSounds.getMarks(data, Creature.AnimationType.WALK));

        Logger logger = Logger.getLogger(CreatureViewControl.class.getName());
        FootstepWarningHandler handler = new FootstepWarningHandler();
        logger.addHandler(handler);

        try {
            // The start animation has no footstep marks.
            control.update(1f / 60f);
            assertEquals(0, handler.warnings);


            start.setCullHint(Spatial.CullHint.Always);
            Node end = new Node("End");
            end.addControl(new AnimComposer());
            root.attachChild(end);

            control.update(1f / 60f);
            assertEquals(0, handler.warnings);

            end.setCullHint(Spatial.CullHint.Always);

            // No animation is visible anymore.
            control.update(1f / 60f);
            assertEquals(1, handler.warnings);

            // A missing animation only warns once per creature.
            control.update(1f / 60f);
            assertEquals(1, handler.warnings);
        } finally {
            logger.removeHandler(handler);
        }
    }

    private static CreatureViewControl mistress(Creature.AnimationType animation, int startDistance) {
        DefaultEntityData entityData = new DefaultEntityData();
        EntityId creature = entityData.createEntity();
        Creature data = CreatureFixtures.creatureWithAnimation(animation, 48, 20, startDistance);
        return new CreatureViewControl(creature, entityData, data, animation, null, null, null);
    }

    private static final class FootstepWarningHandler extends Handler {

        private int warnings;

        @Override
        public void publish(LogRecord record) {
            if (record.getLevel() == Level.WARNING
                    && record.getMessage().contains("No animation to follow for the footsteps")) {
                warnings++;
            }
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    }
}
