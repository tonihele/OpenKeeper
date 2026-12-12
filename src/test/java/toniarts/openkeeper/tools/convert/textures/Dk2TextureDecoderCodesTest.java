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
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import toniarts.openkeeper.tools.convert.textures.loadingscreens.LoadingScreenTextureDecoder;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The coefficient codes of the block format, one code per table entry. Each stream is a red channel
 * with one coefficient (code, sign or escape data) followed by the end of block code, then flat green
 * and blue channels, so that every stream ends. A stream that does not end would loop forever, so the
 * decoding runs under a time limit.
 */
@Timeout(20)
class Dk2TextureDecoderCodesTest {

    private static final String[] CODES = {
        "01000", "01010", "0110",
        "110", "00000100001100000101", "0000010000111000000000000011",
        "0000010000110000000000000011", "00000100001111111111", "00001000",
        "00001010", "00001100", "00001110",
        "0001000", "0001010", "0001100",
        "0001110", "001000000", "001000010",
        "001000100", "001000110", "001001000",
        "001001010", "001001100", "001001110",
        "001010", "001100", "001110",
        "00000010000", "00000010010", "00000010100",
        "00000010110", "00000011000", "00000011010",
        "00000011100", "00000011110", "0000000100000",
        "0000000100010", "0000000100100", "0000000100110",
        "0000000101000", "0000000101010", "0000000101100",
        "0000000101110", "0000000110000", "0000000110010",
        "0000000110100", "0000000110110", "0000000111000",
        "0000000111010", "0000000111100", "0000000111110",
        "00000000100000", "00000000100010", "00000000100100",
        "00000000100110", "00000000101000", "00000000101010",
        "00000000101100", "00000000101110", "00000000110000",
        "00000000110010", "00000000110100", "00000000110110",
        "00000000111000", "00000000111010", "00000000111100",
        "00000000111110", "000000000100000", "000000000100010",
        "000000000100100", "000000000100110", "000000000101000",
        "000000000101010", "000000000101100", "000000000101110",
        "000000000110000", "000000000110010", "000000000110100",
        "000000000110110", "000000000111000", "000000000111010",
        "000000000111100", "000000000111110", "0000000000100000",
        "0000000000100010", "0000000000100100", "0000000000100110",
        "0000000000101000", "0000000000101010", "0000000000101100",
        "0000000000101110", "0000000000110000", "0000000000110010",
        "0000000000110100", "0000000000110110", "0000000000111000",
        "0000000000111010", "0000000000111100", "0000000000111110",
        "00000000000100000", "00000000000100010", "00000000000100100",
        "00000000000100110", "00000000000101000", "00000000000101010",
        "00000000000101100", "00000000000101110", "00000000000110000",
        "00000000000110010", "00000000000110100", "00000000000110110",
        "00000000000111000", "00000000000111010", "00000000000111100",
        "00000000000111110"
    };

    private static final String FLAT_GREEN_BLUE = "10" + "00110010" + "10" + "11001000" + "10";

    private static byte[] decode(String stream) {
        long[] words = Dk2TextureDecoderTest.bits(stream);
        long[] padded = java.util.Arrays.copyOf(words, words.length + 2);
        return assertTimeoutPreemptively(Duration.ofSeconds(5),
                () -> new LoadingScreenTextureDecoder().dd_texture(padded, 32, 8, 8, false));
    }

    @Test
    void everyCoefficientCodeDecodesToAnOpaqueBlock() {
        Set<String> distinct = new HashSet<>();
        for (String code : CODES) {
            byte[] block = decode("01100100" + code + FLAT_GREEN_BLUE);
            assertEquals(8 * 8 * 4, block.length, code);
            for (int i = 3; i < block.length; i += 4) {
                assertEquals((byte) 0xff, block[i], code);
            }
            distinct.add(java.util.Arrays.toString(block));
        }
        assertTrue(distinct.size() > 10, "the codes give different pictures: " + distinct.size());
    }

    @Test
    void aCoefficientChangesTheBlockAgainstTheFlatOne() {
        byte[] flat = decode("01100100" + FLAT_GREEN_BLUE);
        // Code 11 and a positive sign: the first horizontal coefficient
        byte[] ac = decode("01100100" + "110" + FLAT_GREEN_BLUE);
        assertFalse(java.util.Arrays.equals(flat, ac));
        // Negative sign mirrors the gradient
        byte[] negative = decode("01100100" + "111" + FLAT_GREEN_BLUE);
        int first = ByteBuffer.wrap(ac).order(ByteOrder.LITTLE_ENDIAN).getInt(0);
        int firstNegative = ByteBuffer.wrap(negative).order(ByteOrder.LITTLE_ENDIAN).getInt(0);
        assertNotEquals(first, firstNegative);
    }
}
