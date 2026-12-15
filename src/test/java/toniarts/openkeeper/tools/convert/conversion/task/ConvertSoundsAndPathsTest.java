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

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.tools.convert.wad.WadBuilder;
import toniarts.openkeeper.utils.PathUtils;

import static org.junit.jupiter.api.Assertions.*;

class ConvertSoundsAndPathsTest {

    private static byte[] sdt() {
        byte[] pcm = {1, 2, 3, 4};
        ByteBuffer bb = ByteBuffer.allocate(128).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(1).putInt(8);
        bb.putInt(40).putInt(pcm.length).put(Arrays.copyOf("voice".getBytes(StandardCharsets.ISO_8859_1), 16));
        bb.putShort((short) 22050).put((byte) 16).put((byte) 2).putInt(0).putInt(2).putInt(0).put(pcm);
        return Arrays.copyOf(bb.array(), bb.position());
    }

    private static byte[] camera() {
        ByteBuffer bb = ByteBuffer.allocate(16 + 56).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(1);
        bb.position(16);
        float[] values = {1, 2, 3, 0, 1, 0, 1, 0, 0, 0, 0, 1, 0.5f, 0.1f};
        for (float v : values) {
            bb.putFloat(v);
        }
        return bb.array();
    }

    @Test
    void extractsSoundBanksFromTheSfxFolder(@TempDir Path root) throws Exception {
        String dk = root.toString() + File.separator;
        Path folder = root.resolve(PathUtils.DKII_SFX_FOLDER).resolve("Global");
        Files.createDirectories(folder);
        Files.write(folder.resolve("Speech.sdt"), sdt());
        Files.write(folder.resolve("other.txt"), new byte[1]);
        Path out = root.resolve("sounds");

        ConvertSounds task = new ConvertSounds(dk, out.toString() + File.separator, true);
        task.executeTask();

        byte[] wav = Files.readAllBytes(out.resolve("Global").resolve("Speech").resolve("voice.wav"));
        assertEquals(44 + 4, wav.length);
        assertEquals(toniarts.openkeeper.tools.convert.AssetsConverter.ConvertProcess.MUSIC_AND_SOUNDS, task.getConvertProcess());
    }

    @Test
    void soundFolderMustExist(@TempDir Path root) {
        ConvertSounds task = new ConvertSounds(root.toString() + File.separator, root.resolve("o").toString() + File.separator, true);
        assertThrows(RuntimeException.class, task::executeTask);
    }

    @Test
    void convertsCameraPathsAndCopiesTextFiles(@TempDir Path root) throws Exception {
        String dk = root.toString() + File.separator;
        Path data = root.resolve(PathUtils.DKII_DATA_FOLDER);
        WadBuilder.write(data.resolve("Paths.WAD"),
                new String[]{"Intro.kcs", "notes.txt", "skip.bin"},
                new byte[][]{camera(), "text".getBytes(StandardCharsets.ISO_8859_1), new byte[]{1}});
        Path out = root.resolve("paths");

        ConvertPaths task = new ConvertPaths(dk, out.toString(), true);
        task.executeTask();

        assertTrue(Files.size(out.resolve("Intro." + toniarts.openkeeper.cinematics.CameraSweepDataLoader.FILE_EXTENSION)) > 0);
        assertEquals("text", Files.readString(out.resolve("notes.txt")));
        assertFalse(Files.exists(out.resolve("skip.bin")));
        assertEquals(toniarts.openkeeper.tools.convert.AssetsConverter.ConvertProcess.PATHS, task.getConvertProcess());
    }

    @Test
    void invalidCameraFileFailsTheTask(@TempDir Path root) throws IOException {
        String dk = root.toString() + File.separator;
        WadBuilder.write(root.resolve(PathUtils.DKII_DATA_FOLDER).resolve("Paths.WAD"),
                new String[]{"Bad.kcs"}, new byte[][]{new byte[]{1, 0, 0, 0}});
        ConvertPaths task = new ConvertPaths(dk, root.resolve("paths").toString(), true);
        assertThrows(RuntimeException.class, task::executeTask);
        assertThrows(RuntimeException.class, new ConvertPaths(root.resolve("nowhere").toString() + File.separator,
                root.resolve("p2").toString(), true)::executeTask);
    }
}
