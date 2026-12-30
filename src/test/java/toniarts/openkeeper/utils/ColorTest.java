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
package toniarts.openkeeper.utils;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Packed colour decoding
 */
class ColorTest {

    @Test
    void rgbaWithAlphaIsUnpacked() {
        Color color = new Color(0x80FF4020, true);
        assertEquals(0xFF, color.getRed());
        assertEquals(0x40, color.getGreen());
        assertEquals(0x20, color.getBlue());
        assertEquals(0x80, color.getAlpha());
    }

    @Test
    void alphaIsOpaqueWhenNotPresent() {
        Color color = new Color(0x00102030, false);
        assertEquals(0x10, color.getRed());
        assertEquals(0x20, color.getGreen());
        assertEquals(0x30, color.getBlue());
        assertEquals(0xFF, color.getAlpha());
    }
}
