/*
 * Copyright (C) 2026 OpenKeeper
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
package toniarts.openkeeper.game.state;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.Random;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.SummonedReaper;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ReaperVictorySoundsTest {

    private static final short WINNER = 4;
    private static final short HORNY = 27;

    @Test
    void twoOfTwentyRollsRequestCalls() {
        for (int roll = 0; roll < 20; roll++) {
            int expected = roll == 0 ? 204 : roll == 10 ? 214 : 0;
            assertEquals(expected, ReaperVictorySounds.selectEvent(1, new Rolls(roll)));
        }
    }

    @Test
    void aSlowFrameStopsRollingAfterOneCall() {
        Rolls rolls = new Rolls(3, 10, 0);
        assertEquals(214, ReaperVictorySounds.selectEvent(3, rolls));
        assertEquals(2, rolls.count);
    }

    @Test
    void onlyLivingReapersOfTheWinnerRollAtTheLevelTickRate() {
        DefaultEntityData data = new DefaultEntityData();
        EntitySet reapers = data.getEntities(SummonedReaper.class);
        try (var sounds = new ReaperVictorySounds(data, level(), WINNER)) {
            creature(data, (short) 5, HORNY);
            creature(data, WINNER, (short) 1);
            EntityId id = creature(data, WINNER, HORNY);
            Rolls rolls = new Rolls(1, 2, 3);
            sounds.update(0.125f, reapers, rolls);
            assertEquals(0, rolls.count);
            sounds.update(0.125f, reapers, rolls);
            assertEquals(1, rolls.count);
            sounds.update(0.5f, reapers, rolls);
            assertEquals(3, rolls.count);
            data.setComponent(id, new Health(0, 100));
            sounds.update(0.25f, reapers, rolls);
            assertEquals(3, rolls.count);
        } finally {
            reapers.release();
            data.close();
        }
    }

    @Test
    void gemWalkIsSilentAndHoldingTheGemAllowsCallsUntilCompletion() {
        DefaultEntityData data = new DefaultEntityData();
        EntitySet reapers = data.getEntities(SummonedReaper.class);
        try (var sounds = new ReaperVictorySounds(data, level(), WINNER)) {
            EntityId id = creature(data, WINNER, HORNY);
            Rolls rolls = new Rolls(1);
            SummonedReaper walking = new SummonedReaper(0, 0, 0);
            walking.gem = data.createEntity();
            data.setComponent(id, walking);
            reapers.applyChanges();
            sounds.update(0.25f, reapers, rolls);
            assertEquals(0, rolls.count);

            SummonedReaper holding = new SummonedReaper(0, 0, 0);
            holding.gem = walking.gem;
            holding.gemTime = 2;
            data.setComponent(id, holding);
            reapers.applyChanges();
            sounds.update(0.25f, reapers, rolls);
            assertEquals(1, rolls.count);

            SummonedReaper done = new SummonedReaper(0, 0, 0);
            done.gem = walking.gem;
            done.gemTime = 2;
            done.complete = true;
            data.setComponent(id, done);
            reapers.applyChanges();
            sounds.update(0.25f, reapers, rolls);
            assertEquals(1, rolls.count);
        } finally {
            reapers.release();
            data.close();
        }
    }

    private static EntityId creature(DefaultEntityData data, short owner, short type) {
        EntityId id = data.createEntity();
        CreatureComponent creature = new CreatureComponent();
        creature.creatureId = type;
        data.setComponents(id, creature, new Owner(owner, owner), new Health(100, 100), new Position(0, new Vector3f()));
        return id;
    }

    private static IKwdFile level() {
        var level = ShotFixtures.gameLevel(4);
        var reaper = ShotFixtures.creature(HORNY, EnumSet.of(Creature.CreatureFlag.IS_HORNY), EnumSet.noneOf(Creature.CreatureFlag3.class));
        var imp = ShotFixtures.creature((short) 1, EnumSet.of(Creature.CreatureFlag.IS_WORKER), EnumSet.noneOf(Creature.CreatureFlag3.class));
        return (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getGameLevel" -> level;
                    case "getCreature" -> (short) args[0] == HORNY ? reaper : imp;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static final class Rolls extends Random {
        private final int[] rolls;
        private int count;

        Rolls(int... rolls) {
            this.rolls = rolls;
        }

        @Override
        public int nextInt(int bound) {
            assertEquals(20, bound);
            return rolls[count++];
        }
    }
}
