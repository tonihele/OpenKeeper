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
package toniarts.openkeeper.tools.convert.hiscores;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class HiScoresFileTest {

    private static void entry(ByteBuffer bb, int score, String name, String level) {
        bb.putInt(score);
        bb.put(Arrays.copyOf(name.getBytes(StandardCharsets.UTF_16LE), 64));
        bb.put(Arrays.copyOf(level.getBytes(StandardCharsets.UTF_16LE), 64));
    }

    @Test
    void readsEntriesUntilTheEnd(@TempDir Path dir) throws IOException {
        ByteBuffer bb = ByteBuffer.allocate(132 * 2).order(ByteOrder.LITTLE_ENDIAN);
        entry(bb, 1500, "Keeper", "Eternia");
        entry(bb, 20, "Dwarf Mine", "Lava");
        Path file = dir.resolve("scores.dat");
        Files.write(file, bb.array());

        HiScoresFile scores = new HiScoresFile(file);
        assertEquals(2, scores.getHiScoresEntries().size());
        HiScoresEntry first = scores.getHiScoresEntries().get(0);
        assertEquals(1500, first.getScore());
        assertEquals("Keeper", first.getName());
        assertEquals("Eternia", first.getLevel());
        assertEquals("Dwarf Mine", scores.getHiScoresEntries().get(1).getName());
    }

    @Test
    void emptyFileHasNoEntries(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("scores.dat");
        Files.write(file, new byte[0]);
        assertTrue(new HiScoresFile(file).getHiScoresEntries().isEmpty());
        assertThrows(RuntimeException.class, () -> new HiScoresFile(dir.resolve("none")));
    }
}
