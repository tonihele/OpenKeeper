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
package toniarts.openkeeper.video.tgq;

import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.BitReader;

import static org.junit.jupiter.api.Assertions.*;
import static toniarts.openkeeper.video.tgq.TgqFixture.*;

class TgqFrameTest {

    private static int luma(TgqFrame f, int x, int y) {
        return f.getBufferForPlane(TgqFrame.YCBCR_PLANE_LUMA).get(y * f.getLineSize(0) + x) & 0xFF;
    }

    @Test
    void decodesFlatLuminance() {
        TgqFrame f = new TgqFrame(videoFrame(16, 16, 10, macroblock(100, "")), 3);

        assertEquals(16, f.getWidth());
        assertEquals(16, f.getHeight());
        assertEquals(3, f.getFrameIndex());
        assertEquals("Video frame: 3, 16x16", f.toString());
        // DC 100 * 16 / 16 gives a level of 100 in every pixel of the four luma blocks
        for (int y = 0; y < 16; y += 5) {
            for (int x = 0; x < 16; x += 3) {
                assertEquals(100, luma(f, x, y), "pixel " + x + "," + y);
            }
        }
        assertEquals(0, f.getBufferForPlane(TgqFrame.YCBCR_PLANE_CB).get(0));
        assertEquals(0, f.getBufferForPlane(TgqFrame.YCBCR_PLANE_CR).get(3));
    }

    @Test
    void negativeDcGivesDarkPixels() {
        // lower than zero clips to zero
        TgqFrame f = new TgqFrame(videoFrame(16, 16, 10, macroblock(-30, "")), 0);

        assertEquals(0, luma(f, 4, 4));
    }

    @Test
    void largeDcClipsToWhite() {
        TgqFrame f = new TgqFrame(videoFrame(16, 16, 10, macroblock(255, "")), 0);

        assertEquals(255, luma(f, 8, 8));
    }

    @Test
    void acCoefficientAddsDetail() {
        // run 0 level 1 (11, the last path bit is only peeked) then sign bit 0
        TgqFrame f = new TgqFrame(videoFrame(16, 16, 10, macroblock(100, "110")), 0);

        boolean differs = false;
        for (int x = 1; x < 8; x++) {
            differs |= luma(f, x, 0) != luma(f, 0, 0);
        }
        assertTrue(differs, "an AC coefficient must make the block non-flat");
    }

    @Test
    void escapeCodedCoefficient() {
        // escape (0000010), run-1 = 0 (6 bits), level +20 (8 bits two's complement)
        String escape = "000001" + bits(0, 6) + bits(20, 8);
        TgqFrame f = new TgqFrame(videoFrame(16, 16, 10, macroblock(100, escape)), 0);

        boolean differs = false;
        for (int x = 1; x < 8; x++) {
            differs |= luma(f, x, 0) != luma(f, 0, 0);
        }
        assertTrue(differs);
    }

    @Test
    void escapeWithNegativeAndExtendedLevels() {
        String neg = "000001" + bits(0, 6) + bits(-5 & 0xFF, 8);
        String minus128 = "000001" + bits(0, 6) + bits(0x80, 8) + bits(0x10, 8); // -128 -> read 8 more bits
        String zero = "000001" + bits(0, 6) + bits(0, 8) + bits(7, 8); // 0 -> read 8 more bits

        for (String ac : new String[]{neg, minus128, zero}) {
            TgqFrame f = new TgqFrame(videoFrame(16, 16, 10, macroblock(100, ac)), 0);
            assertEquals(16, f.getWidth());
        }
    }

    @Test
    void multipleMacroblocksAndPartialSizes() {
        // 20x18 needs 2x2 macroblocks
        String mb = macroblock(60, "") + macroblock(0, "") + macroblock(0, "") + macroblock(0, "");
        TgqFrame f = new TgqFrame(videoFrame(20, 18, 20, mb), 1);

        assertEquals(32, f.getLineSize(TgqFrame.YCBCR_PLANE_LUMA));
        assertEquals(16, f.getLineSize(TgqFrame.YCBCR_PLANE_CB));
        assertEquals(16, f.getLineSize(TgqFrame.YCBCR_PLANE_CR));
        assertEquals(60, luma(f, 3, 3));
        // DC is predicted from the previous block, so the following macroblocks stay at 60
        assertEquals(60, luma(f, 20, 3));
        assertEquals(60, luma(f, 3, 17));
    }

    @Test
    void producesRgbImage() {
        TgqFrame f = new TgqFrame(videoFrame(16, 16, 10, macroblock(100, "")), 0);

        BufferedImage image = f.getImage();

        assertEquals(16, image.getWidth());
        assertEquals(16, image.getHeight());
        // y=100, u=v=0
        int rgb = image.getRGB(2, 2);
        int r = rgb >> 16 & 0xFF;
        int b = rgb & 0xFF;
        assertNotEquals(r, b);
    }

    @Test
    void planeAccessorsValidateTheirArguments() {
        TgqFrame f = new TgqFrame(videoFrame(16, 16, 10, macroblock(1, "")), 0);

        assertThrows(IndexOutOfBoundsException.class, () -> f.getLineSize(3));
        assertThrows(IndexOutOfBoundsException.class, () -> f.getLineSize(-1));
        assertThrows(IndexOutOfBoundsException.class, () -> f.getBufferForPlane(3));
        assertNotNull(f.getBufferForPlane(TgqFrame.YCBCR_PLANE_CB));
        assertNotNull(f.getBufferForPlane(TgqFrame.YCBCR_PLANE_CR));
    }

    @Test
    void framesCompareByIndex() {
        TgqFrame a = new TgqFrame(videoFrame(16, 16, 10, macroblock(1, "")), 1);
        TgqFrame b = new TgqFrame(videoFrame(16, 16, 10, macroblock(1, "")), 2);

        assertTrue(a.compareTo(b) < 0);
        assertTrue(b.compareTo(a) > 0);
        assertEquals(0, a.compareTo(a));
    }

    @Test
    void signHelpers() {
        assertEquals(5, TgqFrame.toSigned(5, 0));
        assertEquals(-5, TgqFrame.toSigned(5, 1));
        assertEquals(-3, TgqFrame.twosSigned(new BitReader(ByteBuffer.wrap(packBits("11111101")).order(java.nio.ByteOrder.LITTLE_ENDIAN)), 8));
    }

    @Test
    void invalidDcCodeIsRejected() {
        // Luminance DC code of all ones never terminates in a valid symbol
        ByteBuffer buf = videoFrame(16, 16, 10, "1".repeat(200));
        assertThrows(RuntimeException.class, () -> new TgqFrame(buf, 0));
    }
}
