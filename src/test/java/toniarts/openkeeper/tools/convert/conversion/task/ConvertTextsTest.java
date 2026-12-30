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
package toniarts.openkeeper.tools.convert.conversion.task;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.utils.PathUtils;

import static org.junit.jupiter.api.Assertions.*;

class ConvertTextsTest {

    private static void codePage(Path dir) throws IOException {
        ByteBuffer bb = ByteBuffer.allocate(8 + 600).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("BFMU".getBytes(StandardCharsets.ISO_8859_1)).put((byte) 250).put((byte) 0).put((byte) 1).put((byte) 3);
        bb.putChar('H').putChar('i').putChar('!');
        Files.write(dir.resolve("MBToUni.dat"), bb.array());
    }

    private static void strFile(Path file, int... codes) throws IOException {
        ByteBuffer entry = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN);
        entry.putInt((codes.length << 8) | 1);
        for (int c : codes) {
            entry.put((byte) c);
        }
        while (entry.position() % 4 != 0) {
            entry.put((byte) 0);
        }
        entry.putInt(0);
        byte[] data = java.util.Arrays.copyOf(entry.array(), entry.position());
        ByteBuffer bb = ByteBuffer.allocate(12 + 4 + data.length).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("BFST".getBytes(StandardCharsets.ISO_8859_1)).putInt(1).putInt(1).putInt(4).put(data);
        Files.write(file, bb.array());
    }

    @Test
    void convertsStringTablesToProperties(@TempDir Path dk) throws Exception {
        Path texts = dk.resolve(PathUtils.DKII_TEXT_DEFAULT_FOLDER);
        Files.createDirectories(texts);
        codePage(texts);
        strFile(texts.resolve("Dialog.str"), 1, 2, 3);
        strFile(texts.resolve("Menu.STR"), 3, 3);
        Files.writeString(texts.resolve("notes.txt"), "ignored");
        Path destination = dk.resolve("out");
        Files.createDirectories(destination);
        Files.writeString(destination.resolve("stale.properties"), "old");

        List<String> events = new java.util.ArrayList<>();
        ConvertTexts task = new ConvertTexts(dk.toString(), destination.toString(), true);
        task.addListener(new IConversionTaskUpdate() {
            @Override
            public void onUpdateStatus(Integer current, Integer total, toniarts.openkeeper.tools.convert.AssetsConverter.ConvertProcess process) {
                events.add(current + "/" + total);
            }

            @Override
            public void onComplete(toniarts.openkeeper.tools.convert.AssetsConverter.ConvertProcess process) {
                events.add("done " + process);
            }

            @Override
            public void onError(Exception ex, toniarts.openkeeper.tools.convert.AssetsConverter.ConvertProcess process) {
                events.add("error");
            }
        });
        task.executeTask();

        assertEquals("0=Hi!", Files.readAllLines(destination.resolve("Dialog.properties")).get(0));
        assertEquals("0=!!", Files.readAllLines(destination.resolve("Menu.properties")).get(0));
        assertFalse(Files.exists(destination.resolve("stale.properties")), "the destination is cleaned first");
        assertFalse(Files.exists(destination.resolve("notes.properties")));
        assertTrue(events.contains("null/null"));
        assertTrue(events.contains("1/2"));
        assertEquals("done " + task.getConvertProcess(), events.get(events.size() - 1));
        assertEquals(toniarts.openkeeper.tools.convert.AssetsConverter.ConvertProcess.INTERFACE_TEXTS, task.getConvertProcess());
    }

    @Test
    void missingTextFolderFails(@TempDir Path dk) {
        ConvertTexts task = new ConvertTexts(dk.toString(), dk.resolve("out").toString(), true);
        assertThrows(RuntimeException.class, task::executeTask);
    }
}
