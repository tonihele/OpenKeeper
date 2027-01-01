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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OptionLevelTest {

    @Test
    void readsTheSettingsFile() {
        assertEquals(OptionLevel.LOW, OptionLevel.fromSetting("LOW"));
        assertEquals(OptionLevel.HIGH, OptionLevel.fromSetting("high"));
        assertEquals(OptionLevel.NORMAL, OptionLevel.fromSetting(Settings.Setting.GOLD_DENSITY.getDefaultValue()));

        // Anything else, like the numbers the settings had at first
        assertEquals(OptionLevel.NORMAL, OptionLevel.fromSetting(2));
        assertEquals(OptionLevel.NORMAL, OptionLevel.fromSetting(null));
    }

}
