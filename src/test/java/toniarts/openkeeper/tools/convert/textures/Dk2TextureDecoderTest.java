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
package toniarts.openkeeper.tools.convert.textures;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.textures.enginetextures.EngineTextureDecoder;
import toniarts.openkeeper.tools.convert.textures.loadingscreens.LoadingScreenTextureDecoder;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The decoders are fed hand made bit streams: a DC value followed by the end of block code
 * (10), optionally with one +-1 coefficient (11 and a sign bit) in between.
 */
class Dk2TextureDecoderTest {

    static long[] bits(String s) {
        s = s.replace(" ", "");
        long[] words = new long[(s.length() + 31) / 32 + 4];
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '1') {
                words[i / 32] |= 1L << (31 - i % 32);
            }
        }
        return words;
    }

    private static int pixel(byte[] data, int width, int x, int y) {
        return ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).getInt((y * width + x) * 4);
    }

    @Test
    void loadingScreenFlatBlockUsesTheChannelValues() {
        byte[] out = new LoadingScreenTextureDecoder().dd_texture(bits("01100100 10 00110010 10 11001000 10"), 32, 8, 8, false);
        assertEquals(8 * 8 * 4, out.length);
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                // Opaque, the channel values 100, 50 and 200 end up in the packed pixel
                assertEquals(0xffc83264, pixel(out, 8, x, y));
            }
        }
    }

    @Test
    void loadingScreenCoefficientCreatesAGradient() {
        byte[] out = new LoadingScreenTextureDecoder().dd_texture(bits("01100100 111 10 00110010 10 11001000 10"), 32, 8, 8, false);
        int previous = Integer.MIN_VALUE;
        for (int x = 0; x < 8; x++) {
            int value = pixel(out, 8, x, 3);
            assertTrue(value >= previous, "monotonic in x");
            previous = value;
        }
        assertEquals(0xffc83262, pixel(out, 8, 0, 0));
        assertEquals(0xffc83265, pixel(out, 8, 7, 7));
        assertNotEquals(pixel(out, 8, 0, 0), pixel(out, 8, 7, 0));
    }

    @Test
    void loadingScreenBlocksAreLaidOutSideBySide() {
        // Two blocks next to each other, the second block repeats the first with other values
        byte[] out = new LoadingScreenTextureDecoder().dd_texture(
                bits("01100100 10 00110010 10 11001000 10   00000000 10 00000000 10 00000000 10"), 64, 16, 8, false);
        assertEquals(16 * 8 * 4, out.length);
        assertEquals(0xffc83264, pixel(out, 16, 0, 0));
        assertEquals(0xffc83264, pixel(out, 16, 7, 7));
        assertEquals(0xff000000, pixel(out, 16, 8, 0));
        assertEquals(0xff000000, pixel(out, 16, 15, 7));
    }

    @Test
    void engineFlatBlocksAreDeltaCoded() {
        byte[] zero = new EngineTextureDecoder().dd_texture(bits("00 10 00 10 00 10"), 32, 8, 8, false);
        assertEquals(0xff008700, pixel(zero, 8, 0, 0));
        assertEquals(0xff008700, pixel(zero, 8, 7, 7));

        // +1 for red and green, -1 for blue
        byte[] delta = new EngineTextureDecoder().dd_texture(bits("01 1 10 01 1 10 01 0 10"), 32, 8, 8, false);
        assertEquals(0xff008900, pixel(delta, 8, 3, 3));
        assertNotEquals(pixel(zero, 8, 0, 0), pixel(delta, 8, 0, 0));
    }

    @Test
    void engineAlphaChannelIsReadWhenRequested() {
        byte[] out = new EngineTextureDecoder().dd_texture(bits("01 1 10 01 1 10 01 0 10 00 10"), 32, 8, 8, true);
        assertEquals(0x00008900, pixel(out, 8, 0, 0));
        // The alpha value is part of the stream, the stream without it is opaque
        assertEquals(0xff, new EngineTextureDecoder().dd_texture(bits("00 10 00 10 00 10"), 32, 8, 8, false)[3] & 0xff);
    }

    @Test
    void engineCoefficientCreatesAGradient() {
        byte[] out = new EngineTextureDecoder().dd_texture(bits("01 1 11 0 10 01 1 10 01 0 10"), 32, 8, 8, false);
        assertEquals(0xff008b00, pixel(out, 8, 0, 0));
        assertEquals(0xff008700, pixel(out, 8, 7, 0));
    }

    @Test
    void helpers() {
        Dk2TextureDecoder decoder = new Dk2TextureDecoder() {
            @Override
            protected void decompress_block(ByteBuffer out, int stride, boolean alphaFlag) {
            }
        };
        assertEquals(5, decoder.clamp(5, 0, 10));
        assertEquals(0, decoder.clamp(-5, 0, 10));
        assertEquals(10, decoder.clamp(50, 0, 10));
        decoder.initialize_dd(new long[]{0xF0000000L, 0x0000000FL, 0});
        assertEquals(0xF, decoder.bs_read(0, 4));
        assertEquals(0, decoder.bs_read(28, 8));
        assertEquals(0xF, decoder.bs_read(60, 4));
        assertEquals(0x0F, decoder.bs_read(56, 8));
        assertEquals(0xF0000000L >>> 24, decoder.bs_read(0, 8));
    }
}
