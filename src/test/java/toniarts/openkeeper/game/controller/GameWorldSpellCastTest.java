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
import java.util.EnumSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.KeeperSpellCast;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Shot;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;

/**
 * Casting the keeper spells costs mana, recharges and needs the spell to be researched
 */
class GameWorldSpellCastTest {

    private static final short SPELL_ID = 3;
    private static final short SHOT_ID = 7;
    private static final Point TILE = new Point(4, 4);

    private WorldHarness w;
    private GameWorldController world;
    private KeeperSpell spell;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        spell = WorldFixtures.spell(SPELL_ID, 100, 5f, SHOT_ID, KeeperSpell.CastRule.ANY_LAND, KeeperSpell.TargetRule.LAND);
        w.keeperSpells.add(spell);
        w.shots.put(SHOT_ID, ShotFixtures.shot(SHOT_ID, Shot.ProcessType.NONE, 0, EnumSet.noneOf(Shot.ShotProcessFlag.class)));
        w.keepers.get(KEEPER).setMana(500);
        w.settings.put(MiscType.MAXIMUM_MANA_THRESHOLD, VariableFixtures.miscVariable(MiscType.MAXIMUM_MANA_THRESHOLD, 5000));
        world = w.start();
        w.playerControllers.get(KEEPER).getSpellControl().setTypeAvailable(spell, true, true);
    }

    private void cast(short keeper) {
        world.castKeeperSpell(SPELL_ID, null, TILE, new Vector2f(4.5f, 4.5f), keeper);
    }

    private EntityId lastCast() {
        return KeeperSpellCastValidator.findLastCast(w.entityData, KEEPER, SPELL_ID);
    }

    @Test
    void castingCostsManaAndStartsTheRecharge() {
        cast(KEEPER);

        assertEquals(400, w.keepers.get(KEEPER).getMana());
        assertNotNull(lastCast());
        assertEquals(0.0, w.entityData.getComponent(lastCast(), KeeperSpellCast.class).castTime);
        assertTrue(w.events.stream().anyMatch(e -> e.length > 1 && e[1] == GameEventType.SHOT_LAUNCH));
    }

    @Test
    void spellIsNotCastAgainBeforeItHasRecharged() {
        cast(KEEPER);
        w.time[0] = 4.9;
        cast(KEEPER);
        assertEquals(400, w.keepers.get(KEEPER).getMana());

        w.time[0] = 5.0;
        cast(KEEPER);
        assertEquals(300, w.keepers.get(KEEPER).getMana());
        assertEquals(5.0, w.entityData.getComponent(lastCast(), KeeperSpellCast.class).castTime);
    }

    @Test
    void notEnoughManaMeansNoCast() {
        w.keepers.get(KEEPER).setMana(99);

        cast(KEEPER);

        assertEquals(99, w.keepers.get(KEEPER).getMana());
        assertNull(lastCast());
    }

    @Test
    void unresearchedUnknownOrMisplacedSpellsAreNotCast() {
        w.playerControllers.get(KEEPER).getSpellControl().setTypeAvailable(spell, true, false);
        cast(KEEPER);
        assertNull(lastCast(), "Not discovered");
        w.playerControllers.get(KEEPER).getSpellControl().setTypeAvailable(spell, true, true);

        world.castKeeperSpell((short) 99, null, TILE, new Vector2f(4, 4), KEEPER);
        world.castKeeperSpell(SPELL_ID, null, new Point(50, 50), new Vector2f(4, 4), KEEPER);
        cast((short) 55);
        cast(WorldHarness.RIVAL);

        assertNull(lastCast());
        assertEquals(500, w.keepers.get(KEEPER).getMana());
    }

    @Test
    void upgradedSpellCanBeCastToo() {
        w.playerControllers.get(KEEPER).getSpellControl().getTypes().get(spell).setUpgraded(true);

        cast(KEEPER);

        assertEquals(400, w.keepers.get(KEEPER).getMana());
        assertNotNull(lastCast());
    }
}
