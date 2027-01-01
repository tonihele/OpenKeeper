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

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.Turncoat;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.tools.convert.map.CreatureHungerFixtures;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.view.control.CreatureFlowerControl.Status;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The colour a creature's flower is drawn in, and the complaint it shows
 */
class CreatureFlowerControlTest {

    private static final short OWNER = Player.KEEPER1_ID;
    private static final short CASTER = Player.KEEPER2_ID;

    @Test
    void creatureWithoutTurncoatShowsItsOwner() {
        assertEquals(OWNER, CreatureFlowerControl.getFlowerColorPlayerId(OWNER, null, 0));
        assertEquals(OWNER, CreatureFlowerControl.getFlowerColorPlayerId(OWNER, null, 333));
    }

    @Test
    void turncoatAlternatesBetweenOwnerAndCasterEvery333Milliseconds() {
        Turncoat turncoat = new Turncoat(CASTER, 100);

        assertEquals(OWNER, CreatureFlowerControl.getFlowerColorPlayerId(OWNER, turncoat, 0));
        assertEquals(OWNER, CreatureFlowerControl.getFlowerColorPlayerId(OWNER, turncoat, 332));
        assertEquals(CASTER, CreatureFlowerControl.getFlowerColorPlayerId(OWNER, turncoat, 333));
        assertEquals(CASTER, CreatureFlowerControl.getFlowerColorPlayerId(OWNER, turncoat, 665));
        assertEquals(OWNER, CreatureFlowerControl.getFlowerColorPlayerId(OWNER, turncoat, 666));
        assertEquals(CASTER, CreatureFlowerControl.getFlowerColorPlayerId(OWNER, turncoat, 1000));
    }

    @Test
    void neutralCreatureKeepsTheNeutralColors() {
        Turncoat turncoat = new Turncoat(CASTER, 100);

        assertEquals(Player.NEUTRAL_PLAYER_ID,
                CreatureFlowerControl.getFlowerColorPlayerId(Player.NEUTRAL_PLAYER_ID, turncoat, 333));
    }

    @Test
    void unhappyHungryCreatureShowsTheChickenAfterItsMood() {
        EntityData entityData = new DefaultEntityData();
        EntityId entityId = entityData.createEntity();

        // Unhappy at 50 %: the no food anger is the biggest of the six
        entityData.setComponent(entityId, new CreatureMood(0, 20000, 10000, 0, 0, 0));
        CreatureFlowerControl flower = new CreatureFlowerControl(entityId, entityData,
                CreatureHungerFixtures.creature((short) 0), null);

        flower.onUpdate(0.5f);
        assertEquals("Textures/GUI/moods/SM-Sad.png", flower.getCenterIcon());
        flower.onUpdate(0.5f);
        assertEquals("Textures/GUI/moods/SJ-Hungry.png", flower.getCenterIcon());
    }

    /**
     * DKII.EXE 0x596410
     */
    @Test
    void happyCreatureShowsItsLevelAndWhatItIsDoing() {
        assertEquals(Status.ACTIVITY, CreatureFlowerControl.getNextStatus(Status.LEVEL, false, false));
        assertEquals(Status.LEVEL, CreatureFlowerControl.getNextStatus(Status.ACTIVITY, false, false));
    }

    @Test
    void unhappyCreatureShowsItsLevelMoodAndReasonButNotWhatItIsDoing() {
        assertEquals(Status.MOOD, CreatureFlowerControl.getNextStatus(Status.LEVEL, false, true));
        assertEquals(Status.REASON, CreatureFlowerControl.getNextStatus(Status.MOOD, false, true));
        assertEquals(Status.LEVEL, CreatureFlowerControl.getNextStatus(Status.REASON, false, true));

        // Happy again while the mood was up: on to the activity
        assertEquals(Status.ACTIVITY, CreatureFlowerControl.getNextStatus(Status.MOOD, false, false));
    }

    @Test
    void priorityStatusAlternatesWithTheLevel() {
        assertEquals(Status.PRIORITY, CreatureFlowerControl.getNextStatus(Status.LEVEL, true, true));
        assertEquals(Status.LEVEL, CreatureFlowerControl.getNextStatus(Status.PRIORITY, true, true));
    }

    @Test
    void stunnedCreatureShowsOnlyThatAndItsLevelEvery333Milliseconds() {
        EntityData entityData = new DefaultEntityData();
        EntityId entityId = entityData.createEntity();
        entityData.setComponent(entityId, new CreatureMood(0, 20000, 10000, 0, 0, 0));
        entityData.setComponent(entityId, new CreatureAi(0, CreatureState.STUNNED, (short) 0));
        entityData.setComponent(entityId, new CreatureExperience(3, 0, 100, 0, 0));
        CreatureFlowerControl flower = new CreatureFlowerControl(entityId, entityData,
                CreatureHungerFixtures.creature((short) 0), null);

        assertFalse(flower.onUpdate(0.05f));
        assertTrue(flower.onUpdate(0.3f));
        assertEquals("Textures/GUI/moods/SJ-Stunned.png", flower.getCenterIcon());
        flower.onUpdate(0.34f);
        assertEquals("Textures/GUI/moods/SL-03.png", flower.getCenterIcon());
        flower.onUpdate(0.34f);
        assertEquals("Textures/GUI/moods/SJ-Stunned.png", flower.getCenterIcon());
    }

}
