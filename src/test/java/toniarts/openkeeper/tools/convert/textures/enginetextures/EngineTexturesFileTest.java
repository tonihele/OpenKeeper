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
package toniarts.openkeeper.tools.convert.textures.enginetextures;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class EngineTexturesFileTest {

    private static Path archive(Path dir, String... names) throws IOException {
        return EngineTextureArchiveBuilder.write(dir.resolve("textures.dat"), names);
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] r = java.util.Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }

    @Test
    void readsTheIndex(@TempDir Path dir) throws IOException {
        EngineTexturesFile file = new EngineTexturesFile(archive(dir, "one", "sub/two"));
        assertEquals(2, file.getFileCount());
        List<String> names = new ArrayList<>();
        file.forEach(names::add);
        assertTrue(names.contains("one"));
        assertTrue(names.contains("sub" + File.separator + "two"));
        EngineTextureEntry entry = file.getEntry("one");
        assertEquals(8, entry.getResX());
        assertEquals(8, entry.getResY());
        assertEquals(20, entry.getSize());
        assertFalse(entry.isAlphaFlag());
        assertEquals(20, entry.getDataStartLocation());
        assertNull(file.getEntry("missing"));
    }

    @Test
    void extractsDecodedPng(@TempDir Path dir) throws IOException {
        EngineTexturesFile file = new EngineTexturesFile(archive(dir, "one", "sub/two"));
        Path out = dir.resolve("out");
        Path png = file.extractFileData("one", out.toString(), true);
        BufferedImage image = ImageIO.read(png.toFile());
        assertEquals(8, image.getWidth());
        assertEquals(0xff008700, image.getRGB(4, 4));

        file.extractFileData(out.toString());
        assertTrue(Files.exists(out.resolve("sub").resolve("two.png")));

        Files.write(png, new byte[]{1, 2, 3});
        file.extractFileData("one", out.toString(), false);
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(png), "not overwritten");
        file.extractFileData("one", out.toString(), true);
        assertTrue(Files.size(png) > 3);
    }

    @Test
    void errors(@TempDir Path dir) throws IOException {
        EngineTexturesFile file = new EngineTexturesFile(archive(dir, "one"));
        assertThrows(RuntimeException.class, () -> file.extractFileData("nope", dir.toString(), true));
        Files.write(dir.resolve("textures.dir"), "XXXX\0\0\0\0\0\0\0\0\0\0\0\0".getBytes(StandardCharsets.ISO_8859_1));
        assertThrows(RuntimeException.class, () -> new EngineTexturesFile(dir.resolve("textures.dat")));
        assertThrows(RuntimeException.class, () -> new EngineTexturesFile(dir.resolve("other.dat")));
    }
}
