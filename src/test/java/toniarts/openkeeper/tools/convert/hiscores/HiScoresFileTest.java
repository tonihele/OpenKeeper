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
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests reading the two known formats of the hiscore file
 */
class HiScoresFileTest {

    @TempDir
    private Path folder;

    @ParameterizedTest
    @CsvSource({"32, 32, 1320", "31, 5, 760"})
    void readsTheFilesOfBothVersions(int nameLength, int levelLength, int fileSize) throws IOException {
        ByteBuffer data = ByteBuffer.allocate(fileSize).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 10; i > 0; i--) {
            data.putInt(i * 1000);
            putText(data, "Keeper " + i, nameLength);
            putText(data, i + "a", levelLength);
        }
        assertEquals(0, data.remaining());
        Path file = Files.write(folder.resolve("HiScores.dat"), data.array());

        List<HiScoresEntry> entries = new HiScoresFile(file).getHiScoresEntries();

        assertEquals(10, entries.size());
        for (int i = 0; i < 10; i++) {
            assertEquals((10 - i) * 1000, entries.get(i).getScore());
            assertEquals("Keeper " + (10 - i), entries.get(i).getName());
            assertEquals((10 - i) + "a", entries.get(i).getLevel());
        }
    }

    @Test
    void emptyFileHasNoEntries() throws IOException {
        Path file = Files.write(folder.resolve("HiScores.dat"), new byte[0]);

        assertTrue(new HiScoresFile(file).getHiScoresEntries().isEmpty());
    }

    @Test
    void missingFileFails() {
        Path file = folder.resolve("none");

        assertThrows(RuntimeException.class, () -> new HiScoresFile(file));
    }

    private static void putText(ByteBuffer data, String text, int length) {
        data.put(text.getBytes(StandardCharsets.UTF_16LE));
        data.position(data.position() + (length - text.length()) * 2);
    }
}
