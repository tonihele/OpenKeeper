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
package toniarts.openkeeper.gui.nifty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

class CreditsScrollTest {

    @Test
    void advancesOnePixelPerFastFrameAndWrapsAtMinus294() {
        CreditsScroll s = new CreditsScroll(2, 0);
        assertEquals(1, s.advance(16, 10, 5).offset());
        assertEquals(4, s.advance(100, 10, 5).offset());
        // The remainder of a 24 ms frame is not carried
        assertEquals(2, s.advance(24, 10, 5).advance(24, 10, 5).offset());
        assertEquals(new CreditsScroll(3, 0), new CreditsScroll(2, 9).advance(16, 10, 5));
        assertEquals(new CreditsScroll(0, -294), new CreditsScroll(4, 9).advance(16, 10, 5));
    }
}
