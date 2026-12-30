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

import com.simsilica.es.EntityId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Mana;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Spellbook;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.data.ResearchableEntity;
import toniarts.openkeeper.game.data.ResearchableType;
import toniarts.openkeeper.game.logic.ManaCalculatorLogic;
import toniarts.openkeeper.game.controller.player.PlayerCreatureControl;
import toniarts.openkeeper.game.event.PlayerCreature;
import toniarts.openkeeper.game.event.ServerEvents;
import toniarts.openkeeper.game.logic.PlayerSpellbookSystem;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.RIVAL;

/**
 * The game logic systems that keep the player controls up to date from the entities
 */
class PlayerSystemsWorldTest {

    private static final short KNIGHT = 22;

    private WorldHarness w;
    private KeeperSpell spell;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.settings.put(MiscType.MAXIMUM_MANA_THRESHOLD, VariableFixtures.miscVariable(MiscType.MAXIMUM_MANA_THRESHOLD, 10000));
        w.addCreature(KNIGHT);
        spell = WorldFixtures.spell((short) 3, 100, 5f, (short) 7, KeeperSpell.CastRule.ANY_LAND, KeeperSpell.TargetRule.LAND);
        w.keeperSpells.add(spell);
        w.start();
    }

    @Test
    void manaIsCalculatedFromTheSourcesAndTheLossesOncePerSecond() {
        EntityId source = w.entityData.createEntity();
        w.entityData.setComponent(source, new Mana(30));
        w.entityData.setComponent(source, new Owner(KEEPER, KEEPER));
        EntityId drain = w.entityData.createEntity();
        w.entityData.setComponent(drain, new Mana(-10));
        w.entityData.setComponent(drain, new Owner(KEEPER, KEEPER));
        EntityId neutral = w.entityData.createEntity();
        w.entityData.setComponent(neutral, new Mana(999));
        w.entityData.setComponent(neutral, new Owner(toniarts.openkeeper.tools.convert.map.Player.NEUTRAL_PLAYER_ID,
                toniarts.openkeeper.tools.convert.map.Player.NEUTRAL_PLAYER_ID));
        ManaCalculatorLogic logic = new ManaCalculatorLogic(w.playerControllers.values(), w.entityData);

        logic.processTick(0.5f);
        assertEquals(0, w.keepers.get(KEEPER).getMana(), "Not a second yet");

        logic.processTick(0.5f);
        assertEquals(30, w.keepers.get(KEEPER).getManaGain());
        assertEquals(10, w.keepers.get(KEEPER).getManaLoose());
        assertEquals(20, w.keepers.get(KEEPER).getMana());

        // A source changes hands and a drain goes away
        w.entityData.setComponent(source, new Owner(RIVAL, RIVAL));
        w.entityData.removeEntity(drain);
        logic.processTick(1f);
        assertEquals(0, w.keepers.get(KEEPER).getManaGain());
        assertEquals(0, w.keepers.get(KEEPER).getManaLoose());
        assertEquals(30, w.keepers.get(RIVAL).getManaGain());

        // Changing the amount of a source
        w.entityData.setComponent(source, new Mana(50));
        logic.processTick(1f);
        assertEquals(50, w.keepers.get(RIVAL).getManaGain());

        logic.start();
        logic.stop();
    }

    @Test
    void creaturesAreCountedForTheirOwners() {
        PlayerCreatureControl keeperControl = w.playerControllers.get(KEEPER).getCreatureControl();
        PlayerCreatureControl rivalControl = w.playerControllers.get(RIVAL).getCreatureControl();
        Creature knight = w.creatures.get(KNIGHT);
        EntityId creature = w.entityData.createEntity();
        w.entityData.setComponent(creature, creatureComponent());
        w.entityData.setComponent(creature, new Health(10, 10));
        w.entityData.setComponent(creature, new Owner(KEEPER, KEEPER));

        // Read from the entities once at the start, the events keep it after that
        keeperControl.start(w.entityData);
        rivalControl.start(w.entityData);
        try {
            assertTrue(keeperControl.getCreatures().get(knight).contains(creature));

            // Changes hands
            PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_REMOVED, w.entityData, creature);
            w.entityData.setComponent(creature, new Owner(RIVAL, RIVAL));
            PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_ADDED, w.entityData, creature);
            assertTrue(rivalControl.getCreatures().get(knight).contains(creature));
            assertFalse(keeperControl.getCreatures().containsKey(knight)
                    && keeperControl.getCreatures().get(knight).contains(creature));

            // Dies
            PlayerCreature.publish(ServerEvents.PLAYER_CREATURE_REMOVED, w.entityData, creature);
            assertFalse(rivalControl.getCreatures().containsKey(knight)
                    && rivalControl.getCreatures().get(knight).contains(creature));
        } finally {
            keeperControl.stop();
            rivalControl.stop();
        }
    }

    private CreatureComponent creatureComponent() {
        CreatureComponent component = new CreatureComponent();
        component.creatureId = KNIGHT;
        return component;
    }

    @Test
    void spellbookChangingOwnerMovesTheResearch() {
        w.playerControllers.get(KEEPER).getSpellControl().setTypeAvailable(spell, true, false);
        w.playerControllers.get(RIVAL).getSpellControl().setTypeAvailable(spell, true, false);
        PlayerSpellbookSystem system = new PlayerSpellbookSystem(w.entityData, w.kwd, w.playerControllers.values(),
                w.world.getObjectsController());
        EntityId book = book(KEEPER);
        system.processTick(0.1f);
        ResearchableEntity keepers = w.playerControllers.get(KEEPER).getSpellControl().getTypes().get(spell);
        ResearchableEntity rivals = w.playerControllers.get(RIVAL).getSpellControl().getTypes().get(spell);
        assertTrue(keepers.isDiscovered());

        w.entityData.setComponent(book, new Owner(RIVAL, RIVAL));
        system.processTick(0.1f);

        assertTrue(rivals.isDiscovered());
        assertFalse(keepers.isDiscovered());
    }

    private EntityId book(short owner) {
        EntityId book = w.entityData.createEntity();
        w.entityData.setComponent(book, new Spellbook(ResearchableType.SPELL, (short) 3));
        w.entityData.setComponent(book, new Stored(w.entityData.createEntity(), ObjectType.SPELL_BOOK));
        w.entityData.setComponent(book, new Owner(owner, owner));
        return book;
    }
}
