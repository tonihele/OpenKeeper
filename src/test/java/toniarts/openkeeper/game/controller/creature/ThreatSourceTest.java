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

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.util.Random;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Threat;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThreatSourceTest {

    private final EntityData entityData = new DefaultEntityData();
    private EntityId imp;
    private EntityId hero;

    @BeforeEach
    void setUp() {
        imp = entityData.createEntity();
        hero = entityData.createEntity();
        entityData.setComponent(imp, new CreatureComponent());
        entityData.setComponent(hero, new CreatureComponent());
    }

    @Test
    void anEnemyThatHasNotChosenUsDoesNotScareUs() {
        assertFalse(ThreatSource.isThreateningUs(entityData, hero, imp));
    }

    @Test
    void anEnemyFightingSomeoneElseDoesNotScareUs() {
        entityData.setComponent(hero, new AttackTarget(entityData.createEntity()));

        assertFalse(ThreatSource.isThreateningUs(entityData, hero, imp));
    }

    @Test
    void anEnemyThatFightsUsScaresUs() {
        entityData.setComponent(hero, new AttackTarget(imp));

        assertTrue(ThreatSource.isThreateningUs(entityData, hero, imp));
    }

    @Test
    void aTrapWithAThreatScaresWithoutFighting() {
        EntityId trap = entityData.createEntity();
        entityData.setComponent(trap, new Threat(74));

        assertTrue(ThreatSource.isThreateningUs(entityData, trap, imp));
    }

    @Test
    void aBoulderOnlyScaresWithinTheRangeOfItsThreat() {
        EntityId boulder = entityData.createEntity();
        entityData.setComponents(boulder, new Threat(701, 3), new Position(0, new Vector3f(5, 1, 5)));

        entityData.setComponent(imp, new Position(0, new Vector3f(5, 1, 7.5f)));
        assertTrue(ThreatSource.isThreateningUs(entityData, boulder, imp));

        entityData.setComponent(imp, new Position(0, new Vector3f(5, 1, 8)));
        assertFalse(ThreatSource.isThreateningUs(entityData, boulder, imp));
    }

    @Test
    void aTrapUnderFiveTilesAwayMakesUsSidestep() {
        EntityId trap = entityData.createEntity();
        entityData.setComponent(trap, new Threat(74));

        assertTrue(ThreatSource.isSidestepThreat(entityData, trap, 4.9));
        assertFalse(ThreatSource.isSidestepThreat(entityData, trap, 5));
    }

    @Test
    void aCreatureNeverMakesUsSidestep() {
        assertFalse(ThreatSource.isSidestepThreat(entityData, hero, 1));
    }

    @Test
    void theSidestepIsAtMostFourTimesTheDistanceAwayFromTheThreat() {
        Point creature = new Point(12, 10);
        Point threat = new Point(10, 10);
        for (long seed = 0; seed < 50; seed++) {
            Point step = new FleeDestinationFinder(40, 40, (x, y) -> true, (x, y) -> false, new Random(seed))
                    .findRunningFrom(creature, threat, 5).orElseThrow();
            assertTrue(step.x >= 12 && step.x <= 12 + 7, "x " + step);
        }
    }

    @Test
    void withNowhereToGoTheSidestepTriesFiveTimesAndGivesUp() {
        int[] draws = new int[1];
        RandomGenerator random = new Random() {
            @Override
            public int nextInt(int bound) {
                draws[0]++;
                return 0;
            }
        };

        assertTrue(new FleeDestinationFinder(40, 40, (x, y) -> false, (x, y) -> false, random)
                .findRunningFrom(new Point(12, 10), new Point(10, 10), 5).isEmpty());
        assertEquals(10, draws[0]);
    }

}
