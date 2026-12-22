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

import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.data.ResearchableEntity;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Variable.Availability.AvailabilityType;
import toniarts.openkeeper.tools.convert.map.Variable.Availability.AvailabilityValue;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.RIVAL;
import static toniarts.openkeeper.game.controller.WorldHarness.TREASURY_ROOM;

/**
 * What the level says about the players when the game starts: availabilities, alliances and researchable spells
 */
class GameControllerSetupWorldTest {

    private GameController game(WorldHarness w) {
        w.settings.put(MiscType.MAX_NUMBER_OF_THINGS_IN_HAND, VariableFixtures.miscVariable(MiscType.MAX_NUMBER_OF_THINGS_IN_HAND, 8));
        w.settings.put(MiscType.MAXIMUM_MANA_THRESHOLD, VariableFixtures.miscVariable(MiscType.MAXIMUM_MANA_THRESHOLD, 1000));
        PlayerService playerService = WorldHarness.proxy(PlayerService.class, (method, args) -> Boolean.FALSE);
        return new GameController(w.kwd, null, false, w.entityData, w.settings, playerService);
    }

    @Test
    void availabilitiesOfTheLevelMakeRoomsSpellsDoorsAndTrapsAvailableToTheRightPlayers() {
        WorldHarness w = new WorldHarness();
        KeeperSpell researchable = WorldFixtures.spell((short) 3, 100, 5f, (short) 7, KeeperSpell.CastRule.ANY_LAND, KeeperSpell.TargetRule.LAND);
        KeeperSpell given = WorldFixtures.spell((short) 4, 100, 5f, (short) 7, KeeperSpell.CastRule.ANY_LAND, KeeperSpell.TargetRule.LAND);
        w.keeperSpells.add(researchable);
        w.keeperSpells.add(given);
        w.doors.put(2, WorldFixtures.door((short) 2, 100, 400));
        w.traps.put(5, WorldFixtures.trap((short) 5, 200));
        w.addCreature((short) 22);
        // Player 0 means everybody
        w.availabilities.add(WorldFixtures.availability(0, AvailabilityType.ROOM, TREASURY_ROOM, AvailabilityValue.AVAILABLE));
        w.availabilities.add(WorldFixtures.availability(KEEPER, AvailabilityType.SPELL, 3, AvailabilityValue.RESEARCHABLE));
        w.availabilities.add(WorldFixtures.availability(KEEPER, AvailabilityType.SPELL, 4, AvailabilityValue.AVAILABLE));
        w.availabilities.add(WorldFixtures.availability(RIVAL, AvailabilityType.DOOR, 2, AvailabilityValue.AVAILABLE));
        w.availabilities.add(WorldFixtures.availability(KEEPER, AvailabilityType.TRAP, 5, AvailabilityValue.RESEARCHABLE));
        w.availabilities.add(WorldFixtures.availability(KEEPER, AvailabilityType.CREATURE, 22, AvailabilityValue.AVAILABLE));
        w.availabilities.add(WorldFixtures.availability(RIVAL, AvailabilityType.ROOM, TREASURY_ROOM, AvailabilityValue.UNAVAILABLE_ROOM));
        w.availabilities.add(WorldFixtures.availability(77, AvailabilityType.ROOM, TREASURY_ROOM, AvailabilityValue.AVAILABLE));

        GameController game = game(w);

        ResearchableEntity treasury = game.getPlayerController(KEEPER).getRoomControl().getTypes().get(w.rooms.get(TREASURY_ROOM));
        assertTrue(treasury.isDiscovered());
        assertNull(game.getPlayerController(RIVAL).getRoomControl().getTypes().get(w.rooms.get(TREASURY_ROOM)),
                "Only while it is owned");
        ResearchableEntity spellToResearch = game.getPlayerController(KEEPER).getSpellControl().getTypes().get(researchable);
        assertNotNull(spellToResearch);
        assertFalse(spellToResearch.isDiscovered());
        assertTrue(game.getPlayerController(KEEPER).getSpellControl().getTypes().get(given).isDiscovered());
        assertTrue(game.getPlayerController(RIVAL).getDoorControl().getTypes().get(w.doors.get(2)).isDiscovered());
        assertFalse(game.getPlayerController(KEEPER).getTrapControl().getTypes().get(w.traps.get(5)).isDiscovered());
        assertNull(game.getPlayerController(KEEPER).getDoorControl().getTypes().get(w.doors.get(2)));
        assertNotNull(game.getPlayerController(KEEPER).getCreatureControl().getCreatures());
    }

    @Test
    void alliancesOfTheLevelAreSetUp() {
        WorldHarness w = new WorldHarness();
        w.alliances.add(WorldFixtures.alliance(KEEPER, RIVAL));

        GameController game = game(w);

        assertTrue(game.getLevelInfo().getPlayer(KEEPER).isAlly(RIVAL));
        assertTrue(game.getLevelInfo().getPlayer(RIVAL).isAlly(KEEPER));
    }

    @Test
    void spellsWithAResearchTimeStartAsResearchable() {
        WorldHarness w = new WorldHarness();
        w.keeperSpells.add(WorldFixtures.spell((short) 3, 100, 5f, (short) 7, KeeperSpell.CastRule.ANY_LAND, KeeperSpell.TargetRule.LAND));
        w.keeperSpells.add(WorldFixtures.researchableSpell((short) 4, 50));

        GameController game = game(w);

        assertNull(game.getPlayerController(KEEPER).getSpellControl().getTypes().get(w.keeperSpells.get(0)));
        ResearchableEntity researchable = game.getPlayerController(KEEPER).getSpellControl().getTypes().get(w.keeperSpells.get(1));
        assertNotNull(researchable);
        assertFalse(researchable.isDiscovered());
        assertEquals(KEEPER, game.getPlayerController(KEEPER).getKeeper().getId());
    }

    @Test
    void effectGeneratorsOfTheLevelCanBeSwitchedWhenThereAreSome() {
        WorldHarness w = new WorldHarness();
        GameController game = game(w);

        game.setEffectGeneratorEnabled((short) 1, false);
        game.setEffectGeneratorEnabled((short) 1, true);
    }
}
