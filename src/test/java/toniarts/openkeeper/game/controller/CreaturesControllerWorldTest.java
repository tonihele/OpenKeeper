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
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Trigger;
import toniarts.openkeeper.game.component.Unconscious;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.RIVAL;

/**
 * Changes the game rules and specials make to the creatures of a player
 */
class CreaturesControllerWorldTest {

    private static final short KNIGHT = 22;
    private static final short WIZARD = 23;

    private WorldHarness w;
    private CreaturesController creatures;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.addCreature(KNIGHT);
        w.addCreature(WIZARD);
        creatures = (CreaturesController) w.start().getCreaturesController();
    }

    private EntityId spawn(short type, short owner, int level) {
        return creatures.spawnCreature(type, owner, level, new Vector2f(4, 4), ICreaturesController.SpawnType.ENTRANCE);
    }

    private int level(EntityId creature) {
        return w.entityData.getComponent(creature, CreatureExperience.class).level;
    }

    @Test
    void levelsGoUpByTheGivenAmountForTheOwnerOnlyAndStopAtTheMaximum() {
        EntityId mine = spawn(KNIGHT, KEEPER, 3);
        EntityId top = spawn(WIZARD, KEEPER, 9);
        EntityId theirs = spawn(KNIGHT, RIVAL, 3);

        creatures.increaseLevelOfCreatures(KEEPER, 2);

        assertEquals(5, level(mine));
        assertEquals(toniarts.openkeeper.utils.Utils.MAX_CREATURE_LEVEL, level(top));
        assertEquals(3, level(theirs));
    }

    @Test
    void levellingUpRescalesTheCreatureByTheLevelStats() {
        EntityId creature = spawn(KNIGHT, KEEPER, 1);
        w.entityData.setComponent(creature, new Health(50, 100));

        creatures.levelUpCreature(creature, 4, 0);

        assertEquals(4, level(creature));
        Health health = w.entityData.getComponent(creature, Health.class);
        assertEquals(100, health.maxHealth);
        assertEquals(50, health.health, "The share of the health stays the same");
    }

    @Test
    void healingFillsTheHealthOfTheOwnerAndWakesTheUnconsciousUp() {
        EntityId hurt = spawn(KNIGHT, KEEPER, 1);
        EntityId other = spawn(KNIGHT, RIVAL, 1);
        w.entityData.setComponent(hurt, new Health(10, 100));
        w.entityData.setComponent(other, new Health(10, 100));

        creatures.healCreatures(KEEPER);

        assertEquals(100, w.entityData.getComponent(hurt, Health.class).health);
        assertEquals(10, w.entityData.getComponent(other, Health.class).health);

        w.entityData.setComponent(hurt, new Health(0, 100));
        w.entityData.setComponent(hurt, new Unconscious(0));
        creatures.healCreatures(KEEPER);
        assertNull(w.entityData.getComponent(hurt, Unconscious.class));
    }

    @Test
    void makingHappyResetsTheMoodAndAngeringHitsTheEnemiesOnly() {
        EntityId mine = spawn(KNIGHT, KEEPER, 1);
        EntityId theirs = spawn(KNIGHT, RIVAL, 1);
        w.entityData.setComponent(mine, new CreatureMood(CreatureMood.MAX_ANGER, 0, 0, 0, 0, 0));

        creatures.makeCreaturesHappy(KEEPER);
        assertEquals(0, w.entityData.getComponent(mine, CreatureMood.class).get(CreatureMood.REASON_GENERAL), "Calmed down");

        creatures.angerEnemyCreatures(KEEPER);
        assertEquals(CreatureMood.MAX_ANGER, w.entityData.getComponent(theirs, CreatureMood.class).get(CreatureMood.REASON_GENERAL));
        assertEquals(0, w.entityData.getComponent(mine, CreatureMood.class).get(CreatureMood.REASON_GENERAL));
    }

    @Test
    void creatureCanBeTurnedIntoAnotherKeepingItsPlaceAndTrigger() {
        EntityId creature = spawn(KNIGHT, KEEPER, 1);
        w.entityData.setComponent(creature, new Trigger(17));
        Position position = w.entityData.getComponent(creature, Position.class);

        creatures.turnCreatureIntoAnother(creature, RIVAL, WIZARD);

        assertNull(w.entityData.getComponent(creature, CreatureComponent.class), "The old entity is gone");
        EntityId turned = w.entityData.findEntities(null, CreatureComponent.class).iterator().next();
        assertEquals(WIZARD, w.entityData.getComponent(turned, CreatureComponent.class).creatureId);
        assertEquals(RIVAL, w.entityData.getComponent(turned, Owner.class).ownerId);
        assertEquals(17, w.entityData.getComponent(turned, Trigger.class).triggerId);
        assertEquals(position.position.x, w.entityData.getComponent(turned, Position.class).position.x, 0.01f);
    }

    @Test
    void controllersAreOnlyForCreatures() {
        EntityId creature = spawn(KNIGHT, KEEPER, 1);
        EntityId notACreature = w.entityData.createEntity();

        assertNotNull(creatures.createController(creature));
        assertEquals(creatures.createController(creature), creatures.createController(creature), "The controller is reused");
        assertTrue(creatures.isValidEntity(creature));
        assertFalse(creatures.isValidEntity(notACreature));
        assertThrows(RuntimeException.class, () -> creatures.createController(notACreature));
        assertTrue(creatures.getParties().isEmpty());
        assertNull(creatures.getParty((short) 4));
        assertNull(creatures.getPartyById(4));
    }

    @Test
    void creaturesWithoutADungeonHeartCanNotBeSpawnedAtOne() {
        creatures.spawnCreatures(KNIGHT, KEEPER, 3, 2);

        assertTrue(w.entityData.findEntities(null, CreatureComponent.class).isEmpty());
    }

    @Test
    void stunnedImpsOfAPlayerAreKnockedOutAndOtherCreaturesAreNot() {
        EntityId imp = spawn((short) 1, RIVAL, 1);
        EntityId otherImp = spawn((short) 1, KEEPER, 1);
        EntityId knight = spawn(KNIGHT, RIVAL, 1);

        creatures.stunImps(RIVAL);

        assertEquals(CreatureState.STUNNED, creatures.createController(imp).getStateMachine().getCurrentState());
        assertNotEquals(CreatureState.STUNNED, creatures.createController(otherImp).getStateMachine().getCurrentState());
        assertNotEquals(CreatureState.STUNNED, creatures.createController(knight).getStateMachine().getCurrentState());
    }

    @Test
    void creaturesCanBeCountedAsAngryByTheirMood() {
        // The players' creature records are kept by the events, so they have to be listening
        var keeperRecord = w.playerControllers.get(KEEPER).getCreatureControl();
        var rivalRecord = w.playerControllers.get(RIVAL).getCreatureControl();
        keeperRecord.start(w.entityData);
        rivalRecord.start(w.entityData);
        try {
            EntityId knight = spawn(KNIGHT, KEEPER, 1);
            assertEquals(0, creatures.getAngryCreatureCount(KEEPER, (short) 0));

            w.entityData.setComponent(knight, new CreatureMood(CreatureMood.MAX_ANGER, 0, 0, 0, 0, 0));

            assertEquals(1, creatures.getAngryCreatureCount(KEEPER, (short) 0));
            assertEquals(1, creatures.getAngryCreatureCount(KEEPER, KNIGHT));
            assertEquals(0, creatures.getAngryCreatureCount(KEEPER, WIZARD));
            assertEquals(0, creatures.getAngryCreatureCount(RIVAL, (short) 0));
            assertNull(creatures.getPossessedCreature(KEEPER));
        } finally {
            keeperRecord.stop();
            rivalRecord.stop();
        }
    }
}
