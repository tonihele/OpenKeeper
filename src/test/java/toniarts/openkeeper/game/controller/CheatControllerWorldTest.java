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
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.logic.PayDaySystem;
import toniarts.openkeeper.game.state.CheatState.CheatType;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.KeeperSpellFixtures;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Trap;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.TREASURY_TERRAIN;

/**
 * The cheats of a single player game change the real game state
 */
class CheatControllerWorldTest {

    private static final short KNIGHT = 22;

    private WorldHarness w;
    private GameWorldController world;
    private CheatController cheats;
    private Door door;
    private Trap trap;
    private KeeperSpell spell;
    private Room treasury;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.fill(1, 1, 3, 1, TREASURY_TERRAIN, KEEPER);
        w.keepers.get(KEEPER).setDungeonHeartLocation(new Point(1, 1));
        w.playersById.put(KEEPER, WorldFixtures.player(KEEPER, 0));
        w.addCreature(KNIGHT);
        door = WorldFixtures.door((short) 2, 100, 400);
        trap = WorldFixtures.trap((short) 5, 200);
        spell = KeeperSpellFixtures.keeperSpell((short) 3, 100, 0, (short) 0, 0);
        w.doors.put(2, door);
        w.traps.put(5, trap);
        w.keeperSpells.add(spell);
        w.settings.put(MiscType.MAXIMUM_MANA_THRESHOLD, VariableFixtures.miscVariable(MiscType.MAXIMUM_MANA_THRESHOLD, 5000));
        world = w.start();
        treasury = w.rooms.get(WorldHarness.TREASURY_ROOM);
        PayDaySystem payDay = new PayDaySystem(w.entityData, w.kwd, () -> w.time[0], w.playerControllers.values(), w.settings,
                w.eventService);
        cheats = new CheatController(w.kwd, w.gameController, w.entityData, payDay);
    }

    @Test
    void moneyFillsTheTreasuries() {
        cheats.onCheat(CheatType.MONEY, KEEPER);

        assertEquals(3 * WorldHarness.MAX_GOLD_PER_TILE, w.keepers.get(KEEPER).getGold(), "Limited by the treasury space");
    }

    @Test
    void addGoldAndManaGiveTheAmounts() {
        cheats.addGold(700, KEEPER);
        cheats.addMana(300, KEEPER);

        assertEquals(700, w.keepers.get(KEEPER).getGold());
        assertEquals(300, w.keepers.get(KEEPER).getMana());
    }

    @Test
    void manaCheatFillsTheManaToTheLimit() {
        cheats.onCheat(CheatType.MANA, KEEPER);

        assertEquals(5000, w.keepers.get(KEEPER).getMana());
    }

    @Test
    void unlockCheatsMakeEverythingAvailable() {
        assertNull(w.playerControllers.get(KEEPER).getDoorControl().getTypes().get(door));

        cheats.onCheat(CheatType.UNLOCK_ROOMS, KEEPER);
        cheats.onCheat(CheatType.UNLOCK_DOORS_TRAPS, KEEPER);
        cheats.onCheat(CheatType.UNLOCK_SPELLS, KEEPER);

        assertTrue(w.playerControllers.get(KEEPER).getRoomControl().getTypes().get(treasury).isDiscovered());
        assertTrue(w.playerControllers.get(KEEPER).getDoorControl().getTypes().get(door).isDiscovered());
        assertTrue(w.playerControllers.get(KEEPER).getTrapControl().getTypes().get(trap).isDiscovered());
        assertTrue(w.playerControllers.get(KEEPER).getSpellControl().isAvailable(spell));
    }

    @Test
    void winEndsTheGameForThePlayer() {
        cheats.onCheat(CheatType.WIN_LEVEL, KEEPER);

        assertEquals(1, w.endedGames.size());
        assertEquals(KEEPER, w.endedGames.get(0)[0]);
        assertEquals(true, w.endedGames.get(0)[1]);
    }

    @Test
    void levelMaxRaisesTheCreaturesToTheMaximumLevel() {
        EntityId creature = world.getCreaturesController().spawnCreature(KNIGHT, KEEPER, 1, new Vector2f(4, 4),
                ICreaturesController.SpawnType.ENTRANCE);

        cheats.onCheat(CheatType.LEVEL_MAX, KEEPER);

        assertEquals(toniarts.openkeeper.utils.Utils.MAX_CREATURE_LEVEL, w.entityData.getComponent(creature, CreatureExperience.class).level);
    }

    @Test
    void spawnCheatNeedsADungeonHeartToSpawnAt() {
        cheats.spawnCreature(KNIGHT, 4, 3, KEEPER);

        assertEquals(0, w.entityData.findEntities(null, CreatureComponent.class).size());
    }

    @Test
    void fogOfWarCheatsAndUnimplementedCheatsRunQuietly() {
        cheats.onCheat(CheatType.REMOVE_FOW, KEEPER);
        cheats.onCheat(CheatType.RESET_FOW, KEEPER);
        cheats.onCheat(CheatType.PAY_DAY, KEEPER);
        cheats.onCheat(CheatType.JACKPOT, KEEPER);
        for (CheatType type : CheatType.values()) {
            cheats.onCheat(type, KEEPER);
        }
    }
}
