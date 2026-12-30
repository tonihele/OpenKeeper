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
package toniarts.openkeeper.tools.convert.sound;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class BankMapFileTest {

    private static Path bank(Path dir, int firstId) throws IOException {
        ByteBuffer bb = ByteBuffer.allocate(256).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(firstId).putInt(0x11D231D0).putInt(0xA00009B4).putInt(0x03F293C9);
        bb.putInt(1).putInt(0xFFFFFFFF).putInt(2);
        bb.putInt(-1).put((byte) 0).putInt(0).put((byte) (0x01 | 0x20)).put((byte) 0);
        bb.putInt(-1).put((byte) 0).putInt(0).put((byte) (0x02 | 0x04)).put((byte) 0);
        for (String name : new String[]{"Bank1 ", "Bank22"}) {
            bb.putInt(name.length()).put(name.getBytes(StandardCharsets.ISO_8859_1));
        }
        Path file = dir.resolve("bank.map");
        Files.write(file, java.util.Arrays.copyOf(bb.array(), bb.position()));
        return file;
    }

    @Test
    void readsBankEntries(@TempDir Path dir) throws IOException {
        BankMapFile map = new BankMapFile(bank(dir, 0xE9612C01));
        assertEquals(2, map.getEntries().length);
        BankMapFileEntry first = map.getEntries()[0];
        assertEquals("Bank1", first.getName());
        assertTrue(first.isResident());
        assertTrue(first.isMpegCompressed());
        assertFalse(first.isStreamed());
        assertFalse(first.isSoundFont());
        BankMapFileEntry second = map.getEntries()[1];
        assertEquals("Bank22", second.getName());
        assertTrue(second.isStreamed());
        assertTrue(second.isSoundFont());
        assertFalse(second.isResident());
        assertTrue(map.toString().endsWith("bank.map"));
    }

    @Test
    void rejectsWrongHeader(@TempDir Path dir) throws IOException {
        Path file = bank(dir, 0x12345678);
        assertThrows(RuntimeException.class, () -> new BankMapFile(file));
        assertThrows(RuntimeException.class, () -> new BankMapFile(dir.resolve("none")));
    }
}
