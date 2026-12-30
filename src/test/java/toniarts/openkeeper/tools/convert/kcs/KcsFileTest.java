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
package toniarts.openkeeper.tools.convert.kcs;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class KcsFileTest {

    private static byte[] camera(int entries) {
        ByteBuffer bb = ByteBuffer.allocate(16 + 56 * entries).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(entries);
        bb.position(16);
        for (int e = 0; e < entries; e++) {
            for (int i = 0; i < 14; i++) {
                bb.putFloat(e * 100 + i);
            }
        }
        return bb.array();
    }

    @Test
    void parsesCameraKeyframes() {
        KcsFile kcs = new KcsFile(camera(2));
        assertEquals(2, kcs.getKcsEntries().size());
        KcsEntry second = kcs.getKcsEntries().get(1);
        assertEquals(100f, second.getPosition().x);
        assertEquals(102f, second.getPosition().z);
        assertEquals(103f, second.getDirection().x);
        assertEquals(106f, second.getLeft().x);
        assertEquals(111f, second.getUp().z);
        assertEquals(112f, second.getLens());
        assertEquals(113f, second.getNear());
    }

    @Test
    void readsFromFile(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("cam.kcs");
        Files.write(file, camera(1));
        assertEquals(1, new KcsFile(file).getKcsEntries().size());
        assertThrows(RuntimeException.class, () -> new KcsFile(dir.resolve("none.kcs")));
    }

    @Test
    void truncatedDataFails() {
        byte[] data = camera(2);
        byte[] cut = java.util.Arrays.copyOf(data, data.length - 10);
        assertThrows(RuntimeException.class, () -> new KcsFile(cut));
    }
}
