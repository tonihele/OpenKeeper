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

import java.util.List;
import java.util.function.Predicate;
import toniarts.openkeeper.game.data.CampaignLevel.LevelType;

/**
 * The campaign levels that fork: Level 6 (a, b), 11 (a, b, c) and 15 (a, b).
 * In DKII.EXE (CPlayer_4BE630) winning one branch closes the others and opens
 * the next level.
 *
 * @author OpenKeeper
 */
public final class CampaignBranches {

    private CampaignBranches() {
    }

    /**
     * Get the variations of a forking level
     *
     * @param levelNumber the campaign level number
     * @return the variations, empty if the level does not fork
     */
    public static List<String> getVariations(int levelNumber) {
        return switch (levelNumber) {
            case 6, 15 -> List.of("a", "b");
            case 11 -> List.of("a", "b", "c");
            default -> List.of();
        };
    }

    /**
     * Is the level a branch that was closed by winning a sibling branch
     *
     * @param level the level to check
     * @param completed tells whether a level is completed
     * @return true if the level is not completed but a sibling is
     */
    public static boolean isClosed(CampaignLevel level, Predicate<CampaignLevel> completed) {
        if (level.getType() != LevelType.Level || level.getVariation().isEmpty() || completed.test(level)) {
            return false;
        }
        return getVariations(level.getLevel()).stream()
                .anyMatch(v -> completed.test(new CampaignLevel(LevelType.Level, level.getLevel(), v)));
    }
}
