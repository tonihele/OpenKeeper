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
package toniarts.openkeeper.tools.convert.wad;

import java.io.ByteArrayOutputStream;
import java.io.File;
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

class WadFileTest {

    private record Entry(String name, byte[] stored, int type, int size) {
    }

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static byte[] bytes(int... v) {
        byte[] b = new byte[v.length];
        for (int i = 0; i < v.length; i++) {
            b[i] = (byte) v[i];
        }
        return b;
    }

    /** Builds a WAD: header, entry table at 0x58, the names, then the data */
    private static Path wad(Path dir, Entry... entries) throws IOException {
        ByteArrayOutputStream names = new ByteArrayOutputStream();
        int[] nameOffsets = new int[entries.length];
        int tableEnd = 0x58 + 40 * entries.length;
        for (int i = 0; i < entries.length; i++) {
            nameOffsets[i] = tableEnd + names.size();
            names.writeBytes(ascii(entries[i].name));
        }
        int dataStart = tableEnd + names.size();
        ByteBuffer bb = ByteBuffer.allocate(dataStart + 4096).order(ByteOrder.LITTLE_ENDIAN);
        bb.put(ascii("DWFB")).putInt(2);
        bb.position(0x48);
        bb.putInt(entries.length).putInt(tableEnd).putInt(names.size()).putInt(0);
        int offset = dataStart;
        int[] offsets = new int[entries.length];
        for (int i = 0; i < entries.length; i++) {
            offsets[i] = offset;
            offset += entries[i].stored.length;
        }
        for (int i = 0; i < entries.length; i++) {
            Entry e = entries[i];
            bb.putInt(0).putInt(nameOffsets[i]).putInt(e.name.length()).putInt(offsets[i]).putInt(e.stored.length)
                    .putInt(e.type).putInt(e.size).putInt(0).putInt(0).putInt(0);
        }
        bb.put(names.toByteArray());
        for (Entry e : entries) {
            bb.put(e.stored);
        }
        Path file = dir.resolve("test.wad");
        Files.write(file, java.util.Arrays.copyOf(bb.array(), offset));
        return file;
    }

    private static byte[] compressed(int size, int... body) {
        byte[] head = bytes(0, 0, size >> 16, size >> 8, size);
        byte[] b = bytes(body);
        byte[] out = java.util.Arrays.copyOf(head, head.length + b.length);
        System.arraycopy(b, 0, out, head.length, b.length);
        return out;
    }

    private static byte[] decompress(Path dir, byte[] stored, int size) throws IOException {
        return new WadFile(wad(dir, new Entry("x.bin", stored, 4, size))).getFileData("x.bin");
    }

    private static final int[] ABCD = {0xE0, 'A', 'B', 'C', 'D'};

    private static int[] join(int[] a, int... b) {
        int[] r = java.util.Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }

    @Test
    void listsEntriesAndCarriesThePathForward(@TempDir Path dir) throws IOException {
        WadFile wad = new WadFile(wad(dir,
                new Entry("data\\a.txt", ascii("hello"), 0, 5),
                new Entry("b.txt", ascii("world!"), 0, 6),
                new Entry("other/c.txt", ascii("x"), 0, 1)));
        assertEquals(3, wad.getWadFileEntryCount());
        String sep = File.separator;
        assertEquals(List.of("data" + sep + "a.txt", "data" + sep + "b.txt", "other" + sep + "c.txt"), wad.getWadFileEntries());
        assertArrayEquals(ascii("world!"), wad.getFileData("data" + sep + "b.txt"));
    }

    @Test
    void extractsFiles(@TempDir Path dir) throws IOException {
        WadFile wad = new WadFile(wad(dir, new Entry("sub/a.txt", ascii("hello"), 0, 5), new Entry("b.txt", ascii("yo"), 0, 2)));
        Path out = dir.resolve("out");
        Path single = wad.extractFileData("sub" + File.separator + "a.txt", out.toString());
        assertEquals("hello", Files.readString(single));
        wad.extractFileData(out.toString());
        assertEquals("yo", Files.readString(out.resolve("sub").resolve("b.txt")));
    }

    @Test
    void unknownFileFails(@TempDir Path dir) throws IOException {
        WadFile wad = new WadFile(wad(dir, new Entry("a.txt", ascii("hello"), 0, 5)));
        assertThrows(RuntimeException.class, () -> wad.getFileData("missing"));
        assertThrows(RuntimeException.class, () -> wad.extractFileData("missing", dir.toString()));
    }

    @Test
    void rejectsBadHeaderAndVersion(@TempDir Path dir) throws IOException {
        Path bad = dir.resolve("bad.wad");
        Files.write(bad, ascii("XXXX\2\0\0\0"));
        assertThrows(RuntimeException.class, () -> new WadFile(bad));
        Files.write(bad, bytes('D', 'W', 'F', 'B', 3, 0, 0, 0));
        assertThrows(RuntimeException.class, () -> new WadFile(bad));
        assertThrows(RuntimeException.class, () -> new WadFile(dir.resolve("none.wad")));
    }

    @Test
    void decompressesLiteralRuns(@TempDir Path dir) throws IOException {
        // A 4 byte literal run followed by the terminator with 2 literal bytes
        assertArrayEquals(ascii("ABCDEF"), decompress(dir, compressed(6, join(ABCD, 0xFE, 'E', 'F')), 6));
    }

    @Test
    void decompressesShortBackReference(@TempDir Path dir) throws IOException {
        assertArrayEquals(ascii("ABCDABCD"), decompress(dir, compressed(8, join(ABCD, 0x04, 3, 0xFC)), 8));
    }

    @Test
    void decompressesMediumBackReference(@TempDir Path dir) throws IOException {
        assertArrayEquals(ascii("ABCDABCD"), decompress(dir, compressed(8, join(ABCD, 0x80, 0, 3, 0xFC)), 8));
        // Literal bytes before the copy (2 bits of the first parameter)
        assertArrayEquals(ascii("ABCDZABCD"), decompress(dir, compressed(9, join(ABCD, 0x80, 0x40, 4, 'Z', 0xFC)), 9));
    }

    @Test
    void decompressesLongBackReference(@TempDir Path dir) throws IOException {
        assertArrayEquals(ascii("ABCDABCDA"), decompress(dir, compressed(9, join(ABCD, 0xC0, 0, 3, 0, 0xFC)), 9));
    }

    @Test
    void decompressionSkipsOptionalHeaderBytes(@TempDir Path dir) throws IOException {
        byte[] stored = bytes(1, 9, 9, 9, 0, 0, 0, 4, 0xE0, 'A', 'B', 'C', 'D');
        assertArrayEquals(ascii("ABCD"), decompress(dir, stored, 4));
    }

    @Test
    void truncatedStreamReturnsWhatWasDecoded(@TempDir Path dir) throws IOException {
        assertArrayEquals(ascii("ABCD"), decompress(dir, compressed(4, ABCD), 4));
    }

    @Test
    void entryEquality() {
        WadFileEntry a = new WadFileEntry();
        WadFileEntry b = new WadFileEntry();
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertFalse(a.equals(null));
        assertNotEquals(a, "x");
    }
}
