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
package toniarts.openkeeper.tools.convert.map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Guards the test fixtures against drifting from the real record sizes
 */
class KwdItemsLayoutTest {

    @Test
    void creatureRecordHasTheKnownSize() {
        assertEquals(KwdItems.CREATURE_FIELDS_SIZE,
                KwdItems.creatureFields("A", 1, 0, 0, 0, new KwdBytes().noArt()).length);
        assertEquals(KwdItems.CREATURE_BASE_SIZE,
                KwdItems.creature("A", 1, 0, 0, 0, new KwdBytes().noArt()).length);
    }
}
