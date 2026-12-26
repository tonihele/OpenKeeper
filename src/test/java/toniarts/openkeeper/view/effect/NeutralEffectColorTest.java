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
package toniarts.openkeeper.view.effect;

import java.util.HashSet;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.map.Player;
import static org.junit.jupiter.api.Assertions.*;

class NeutralEffectColorTest {
    @Test
    void neutralTintSamplesSevenColoursInSharedHundredMillisecondSteps() {
        var colours = new HashSet<Short>();
        for (long time = 0; time < 700; time += 100) {
            short colour = VisualEffect.colorOwnerId(Player.NEUTRAL_PLAYER_ID, time);
            colours.add(colour);
            assertEquals(colour, VisualEffect.colorOwnerId(Player.NEUTRAL_PLAYER_ID, time + 99));
            assertEquals(colour, VisualEffect.colorOwnerId(Player.NEUTRAL_PLAYER_ID, time + 700));
        }
        assertEquals(7, colours.size());
    }

    @Test
    void halfSecondFlameEmissionsVisitEveryColourBeforeRepeating() {
        var colours = new HashSet<Short>();
        for (long time = 0; time < 3500; time += 500) {
            colours.add(VisualEffect.colorOwnerId(Player.NEUTRAL_PLAYER_ID, time));
        }
        assertEquals(7, colours.size());
        assertEquals(VisualEffect.colorOwnerId(Player.NEUTRAL_PLAYER_ID, 0),
                VisualEffect.colorOwnerId(Player.NEUTRAL_PLAYER_ID, 3500));
    }

    @Test
    void neutralCycleIncludesWhiteRatherThanTheNeutralMapTint() {
        assertEquals(java.awt.Color.WHITE,
                VisualEffect.getPlayerColor(Player.NEUTRAL_PLAYER_ID, 100));
    }

    @Test
    void capturedEffectsAlwaysUseTheirKeeperColour() {
        for (short keeper = Player.KEEPER1_ID; keeper <= Player.KEEPER5_ID; keeper++) {
            for (long time = 0; time < 700; time += 100) {
                assertEquals(keeper, VisualEffect.colorOwnerId(keeper, time));
            }
        }
    }
}
