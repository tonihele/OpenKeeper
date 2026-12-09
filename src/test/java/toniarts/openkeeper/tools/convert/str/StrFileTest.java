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
package toniarts.openkeeper.tools.convert.str;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class StrFileTest {

    /** Code page: 5 single byte codes (threshold 5), the rest are two byte codes */
    private static Path codePage(Path dir) throws IOException {
        ByteBuffer bb = ByteBuffer.allocate(8 + 600).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("BFMU".getBytes(StandardCharsets.ISO_8859_1)).put((byte) 250).put((byte) 0).put((byte) 1).put((byte) 3);
        char[] chars = new char[300];
        chars[0] = 'H';
        chars[1] = 'i';
        chars[2] = '!';
        chars[3] = '\n';
        chars[4] = '%';
        chars[260] = 'Z';
        for (char c : chars) {
            bb.putChar(c);
        }
        Path file = dir.resolve("MBToUni.dat");
        Files.write(file, bb.array());
        return file;
    }

    private static int chunk(int type, int length) {
        return (length << 8) | type;
    }

    /** An entry: list of ints and byte runs, padded to words */
    private static byte[] entry(Object... parts) {
        ByteBuffer bb = ByteBuffer.allocate(256).order(ByteOrder.LITTLE_ENDIAN);
        for (Object part : parts) {
            if (part instanceof Integer i) {
                bb.putInt(i);
            } else {
                byte[] b = (byte[]) part;
                bb.put(b);
                while (bb.position() % 4 != 0) {
                    bb.put((byte) 0);
                }
            }
        }
        return java.util.Arrays.copyOf(bb.array(), bb.position());
    }

    private static byte[] b(int... v) {
        byte[] r = new byte[v.length];
        for (int i = 0; i < v.length; i++) {
            r[i] = (byte) v[i];
        }
        return r;
    }

    private static Path strFile(Path dir, int fileId, int[] order, byte[]... entries) throws IOException {
        // The offsets are given in the file order, entry i is stored at position order[i]
        int dataStart = 12 + 4 * entries.length;
        int[] offsets = new int[entries.length];
        int pos = 0;
        for (int slot : order) {
            offsets[slot] = pos + 4 * entries.length;
            pos += entries[slot].length;
        }
        ByteBuffer bb = ByteBuffer.allocate(dataStart + pos).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("BFST".getBytes(StandardCharsets.ISO_8859_1)).putInt(fileId).putInt(entries.length);
        for (int o : offsets) {
            bb.putInt(o);
        }
        for (int slot : order) {
            bb.put(entries[slot]);
        }
        Path file = dir.resolve("text.str");
        Files.write(file, bb.array());
        return file;
    }

    @Test
    void decodesStringsParametersAndEscapes(@TempDir Path dir) throws IOException {
        codePage(dir);
        byte[] plain = entry(chunk(1, 3), b(1, 2, 3), chunk(2, 0), chunk(0, 0));
        byte[] escapes = entry(chunk(1, 4), b(4, 5, 1, 1), chunk(2, 11), chunk(0, 0));
        // Two byte code: 7 -> index 6, second byte 1 -> 6 * 255 - 5 * 254 + 0 = 260
        byte[] twoByte = entry(chunk(1, 2), b(7, 1), chunk(0, 0));
        StrFile str = new StrFile(strFile(dir, 77, new int[]{0, 1, 2}, plain, escapes, twoByte));

        assertEquals(77, str.getFileId());
        assertEquals(3, str.getEntries().size());
        assertEquals("Hi!%1", str.getEntries().get(0));
        assertEquals("\\n%%H" + "H%12", str.getEntries().get(1));
        assertEquals("Z", str.getEntries().get(2));
        assertEquals(3, str.getEntriesAsSet().size());
        assertEquals(5, str.getCodePage().getThreshold());
        assertEquals('Z', str.getCodePage().getCharacter(260));
        assertEquals(0, str.getCodePage().getCharacter(1_000_000));
    }

    @Test
    void entriesMayBeStoredOutOfOrder(@TempDir Path dir) throws IOException {
        codePage(dir);
        byte[] first = entry(chunk(1, 1), b(1), chunk(0, 0));
        byte[] second = entry(chunk(1, 2), b(2, 3), chunk(0, 0));
        StrFile str = new StrFile(strFile(dir, 1, new int[]{1, 0}, first, second));
        assertEquals("H", str.getEntries().get(0));
        assertEquals("i!", str.getEntries().get(1));
    }

    @Test
    void invalidChunksFailTheFile(@TempDir Path dir) throws IOException {
        codePage(dir);
        Path p1 = strFile(dir, 1, new int[]{0}, entry(chunk(9, 0), chunk(0, 0)));
        assertThrows(RuntimeException.class, () -> new StrFile(p1));
        Path p2 = strFile(dir, 1, new int[]{0}, entry(chunk(0, 5), b(0, 0, 0, 0)));
        assertThrows(RuntimeException.class, () -> new StrFile(p2));
        Path p3 = strFile(dir, 1, new int[]{0}, entry(chunk(1, 200), chunk(0, 0)));
        assertThrows(RuntimeException.class, () -> new StrFile(p3));
    }

    @Test
    void badHeaders(@TempDir Path dir) throws IOException {
        Path codePage = codePage(dir);
        Path str = dir.resolve("bad.str");
        Files.write(str, "NOPE00000000".getBytes(StandardCharsets.ISO_8859_1));
        assertThrows(RuntimeException.class, () -> new StrFile(str));
        Files.write(codePage, "NOPE0000".getBytes(StandardCharsets.ISO_8859_1));
        assertThrows(RuntimeException.class, () -> new MbToUniFile(codePage));
        assertThrows(RuntimeException.class, () -> new MbToUniFile(dir.resolve("missing.dat")));
    }
}
