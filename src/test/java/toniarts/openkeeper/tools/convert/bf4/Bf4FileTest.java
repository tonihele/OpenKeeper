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
package toniarts.openkeeper.tools.convert.bf4;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class Bf4FileTest {

    private static byte[] glyph(char c, int flag, int width, int height, int... data) {
        ByteBuffer bb = ByteBuffer.allocate(24 + data.length).order(ByteOrder.LITTLE_ENDIAN);
        bb.putChar(c).putShort((short) 1).putInt(data.length).putInt(24 + data.length).put((byte) flag).put((byte) 2).put((byte) 3)
                .put((byte) 4).putShort((short) width).putShort((short) height).put((byte) -1).put((byte) 2).putShort((short) (width + 1));
        for (int d : data) {
            bb.put((byte) d);
        }
        return bb.array();
    }

    private static Path font(Path dir, byte[]... glyphs) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteBuffer head = ByteBuffer.allocate(8 + 4 * glyphs.length).order(ByteOrder.LITTLE_ENDIAN);
        head.put("F4FB".getBytes(StandardCharsets.ISO_8859_1)).put((byte) 99).put((byte) 1).putShort((short) glyphs.length);
        int offset = head.capacity();
        for (byte[] g : glyphs) {
            head.putInt(offset);
            offset += g.length;
        }
        out.writeBytes(head.array());
        for (byte[] g : glyphs) {
            out.writeBytes(g);
        }
        Path file = dir.resolve("font.bf4");
        Files.write(file, out.toByteArray());
        return file;
    }

    private static Bf4Entry entry(Bf4File font, char c) {
        for (Bf4Entry e : font) {
            if (e.getCharacter() == c) {
                return e;
            }
        }
        throw new AssertionError("no glyph " + c);
    }

    private static List<Integer> pixels(Bf4Entry e) {
        List<Integer> p = new ArrayList<>();
        for (int y = 0; y < e.getHeight(); y++) {
            for (int x = 0; x < e.getWidth(); x++) {
                p.add(e.getImage().getRaster().getSample(x, y, 0));
            }
        }
        return p;
    }

    @Test
    void decodesAllGlyphKindsAndSortsThem(@TempDir Path dir) throws IOException {
        Bf4File font = new Bf4File(font(dir,
                glyph('D', 2, 4, 1, 0xA0),
                glyph('B', 0, 3, 1, 0x12, 0x30),
                glyph('E', 0, 0, 0),
                glyph('C', 1, 4, 1, 0x03, 0x75, 0x00),
                glyph('A', 0, 2, 2, 0x12, 0x34)));

        assertEquals(5, font.getCount());
        assertEquals(4, font.getGlyphCount());
        List<Character> order = new ArrayList<>();
        font.forEach(e -> order.add(e.getCharacter()));
        assertEquals(List.of('A', 'B', 'C', 'D', 'E'), order);

        assertEquals(List.of(1, 2, 3, 4), pixels(entry(font, 'A')));
        assertEquals(List.of(1, 2, 3), pixels(entry(font, 'B')), "odd widths are unpadded");
        assertEquals(List.of(7, 7, 7, 5), pixels(entry(font, 'C')));
        assertEquals(List.of(15, 0, 15, 0), pixels(entry(font, 'D')));
        assertNull(entry(font, 'E').getImage());
        assertEquals(Bf4Entry.FontEntryFlag.RLE4_DATA, entry(font, 'C').getFlag());
        assertEquals(-1, entry(font, 'A').getOffsetX());
        assertEquals(2, entry(font, 'A').getOffsetY());
        assertEquals(3, entry(font, 'A').getOuterWidth());
        assertEquals(1, entry(font, 'A').getUnknown1());
        assertEquals(2, entry(font, 'A').getUnknown2());
        assertEquals(3, entry(font, 'A').getUnknown3());
        assertEquals(4, entry(font, 'A').getUnknown4());
        assertEquals(26, entry(font, 'A').getTotalSize());
        assertEquals("A", entry(font, 'A').toString());

        assertEquals(99, font.getMaxWidth(), "the header value is kept when it is bigger");
        assertEquals(2, font.getMaxHeight());
        assertEquals('D', font.getMaxCodePoint());
        assertEquals(13, font.getTotalWidth());
        assertEquals(4, font.getAvgWidth());
        assertEquals(16, Bf4File.getCm().getMapSize());
    }

    @Test
    void rejectsWrongHeader(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("bad.bf4");
        Files.write(file, "XXXX\0\0\0\0".getBytes(StandardCharsets.ISO_8859_1));
        assertThrows(RuntimeException.class, () -> new Bf4File(file));
    }
}
