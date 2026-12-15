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
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.tools.convert.textures.enginetextures.EngineTextureArchiveBuilder;
import toniarts.openkeeper.tools.convert.wad.WadBuilder;
import toniarts.openkeeper.utils.PathUtils;

import static org.junit.jupiter.api.Assertions.*;

class ConvertTexturesTest {

    /** An 8x8 loading screen with the flat block of 100, 50 and 200 */
    private static byte[] loadingScreen() {
        String bits = "01100100" + "10" + "00110010" + "10" + "11001000" + "10";
        ByteBuffer bb = ByteBuffer.allocate(8 + 16).order(ByteOrder.LITTLE_ENDIAN);
        bb.putShort((short) 8).putShort((short) 8).putInt(0);
        bb.putInt((int) Long.parseLong(bits + "0".repeat(32 - bits.length()), 2));
        return bb.array();
    }

    private static String prepare(Path root, boolean withEngineTextures) throws IOException {
        String dk = root.toString() + File.separator;
        Path data = root.resolve(PathUtils.DKII_DATA_FOLDER);
        WadBuilder.write(data.resolve("FrontEnd.WAD"), new String[]{"menu/Title.444", "menu/readme.txt"},
                new byte[][]{loadingScreen(), "front".getBytes(StandardCharsets.ISO_8859_1)});
        WadBuilder.write(data.resolve("EngineTextures.WAD"), new String[]{"wall.txt"},
                new byte[][]{"wad".getBytes(StandardCharsets.ISO_8859_1)});
        if (withEngineTextures) {
            EngineTextureArchiveBuilder.write(root.resolve("DK2TextureCache").resolve("EngineTextures.dat"),
                    "StoneMM0", "StoneMM1", "Plain");
        }
        return dk;
    }

    @Test
    void convertsTexturesFromAllContainers(@TempDir Path root) throws Exception {
        String dk = prepare(root, true);
        Path out = root.resolve("textures");
        ConvertTextures task = new ConvertTextures(dk, out.toString(), true);
        task.executeTask();

        assertEquals(0xff6432c8, ImageIO.read(out.resolve("menu").resolve("Title.png").toFile()).getRGB(2, 2));
        assertEquals("front", Files.readString(out.resolve("menu").resolve("readme.txt")));
        assertEquals("wad", Files.readString(out.resolve("wall.txt")));
        // The top mip map is renamed, the lower ones are dropped
        assertTrue(Files.exists(out.resolve("Stone.png")));
        assertFalse(Files.exists(out.resolve("StoneMM0.png")));
        assertFalse(Files.exists(out.resolve("StoneMM1.png")));
        assertTrue(Files.exists(out.resolve("Plain.png")));
    }

    @Test
    void convertsWithoutTheOverwriteFlag(@TempDir Path root) throws Exception {
        String dk = prepare(root, true);
        Path out = root.resolve("textures");
        new ConvertTextures(dk, out.toString(), false).executeTask();
        assertTrue(Files.exists(out.resolve("Stone.png")));
    }

    @Test
    void missingEngineTexturesFail(@TempDir Path root) throws IOException {
        String dk = prepare(root, false);
        ConvertTextures task = new ConvertTextures(dk, root.resolve("o").toString(), true);
        assertThrows(RuntimeException.class, task::executeTask);
    }

    @Test
    void engineTexturesAreFoundFromTheCacheFolder(@TempDir Path root) throws IOException {
        String dk = prepare(root, true);
        assertEquals(3, ConvertTextures.getEngineTexturesFile(dk).getFileCount());
    }
}
