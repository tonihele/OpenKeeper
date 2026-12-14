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
package toniarts.openkeeper.game.data;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.data.CampaignLevel.LevelType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Completing one branch of a forking campaign level closes the others
 */
class CampaignBranchesTest {

    private static CampaignLevel lvl(int number, String variation) {
        return new CampaignLevel(LevelType.Level, number, variation);
    }

    private static Predicate<CampaignLevel> done(CampaignLevel... levels) {
        Set<String> keys = new HashSet<>();
        for (CampaignLevel l : levels) {
            keys.add(l.getLevel() + l.getVariation());
        }
        return l -> keys.contains(l.getLevel() + l.getVariation());
    }

    @Test
    void winningOneBranchClosesTheSiblings() {
        assertTrue(CampaignBranches.isClosed(lvl(6, "b"), done(lvl(6, "a"))));
        assertFalse(CampaignBranches.isClosed(lvl(6, "a"), done(lvl(6, "a"))));
        assertFalse(CampaignBranches.isClosed(lvl(7, null), done(lvl(6, "a"))));
        Predicate<CampaignLevel> b11 = done(lvl(11, "b"));
        assertTrue(CampaignBranches.isClosed(lvl(11, "a"), b11));
        assertTrue(CampaignBranches.isClosed(lvl(11, "c"), b11));
        assertFalse(CampaignBranches.isClosed(lvl(11, "b"), b11));
        assertTrue(CampaignBranches.isClosed(lvl(15, "a"), done(lvl(15, "b"))));
    }

    @Test
    void nothingIsClosedBeforeABranchIsWonOrWhenBothAre() {
        assertFalse(CampaignBranches.isClosed(lvl(6, "a"), done()));
        assertFalse(CampaignBranches.isClosed(lvl(6, "b"), done(lvl(5, null))));
        Predicate<CampaignLevel> both = done(lvl(6, "a"), lvl(6, "b"));
        assertFalse(CampaignBranches.isClosed(lvl(6, "a"), both));
        assertFalse(CampaignBranches.isClosed(lvl(6, "b"), both));
    }

    @Test
    void otherLevelTypesAreNeverClosed() {
        assertFalse(CampaignBranches.isClosed(new CampaignLevel(LevelType.MPD, 6, "b"), done(lvl(6, "a"))));
        assertFalse(CampaignBranches.isClosed(new CampaignLevel(LevelType.Secret, 6), done(lvl(6, "a"))));
        assertEquals(3, CampaignBranches.getVariations(11).size());
        assertTrue(CampaignBranches.getVariations(7).isEmpty());
    }
}
