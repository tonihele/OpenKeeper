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
package toniarts.openkeeper.tools.convert.spr;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class SprFileTest {

    /** Two frames, 3x2 and 1x1, with the run length encoded pixel data */
    static byte[] sprite() {
        byte[] frame1 = {(byte) 0xFF, 2, (byte) 255, 1, 0, 1, (byte) 255, 0};
        byte[] frame2 = {1, 17, 0};
        ByteBuffer bb = ByteBuffer.allocate(8 + 16 + frame1.length + frame2.length).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("PSFB".getBytes(StandardCharsets.ISO_8859_1)).putInt(2);
        bb.putShort((short) 3).putShort((short) 2).putInt(24);
        bb.putShort((short) 1).putShort((short) 1).putInt(24 + frame1.length);
        bb.put(frame1).put(frame2);
        return bb.array();
    }

    @Test
    void decodesRunLengthPixels(@TempDir Path dir) throws IOException {
        Path out = dir.resolve("out");
        Files.createDirectories(out);
        new SprFile(sprite()).extract(out.toString(), "frame");

        BufferedImage first = ImageIO.read(out.resolve("frame#0.png").toFile());
        assertEquals(3, first.getWidth());
        assertEquals(2, first.getHeight());
        assertEquals(0, first.getRGB(0, 0) >>> 24, "skipped pixels stay transparent");
        assertEquals(SprFile.PALETTE[255], first.getRGB(1, 0));
        assertEquals(SprFile.PALETTE[1], first.getRGB(2, 0));
        assertEquals(SprFile.PALETTE[255], first.getRGB(0, 1));
        assertEquals(0, first.getRGB(1, 1) >>> 24);

        BufferedImage second = ImageIO.read(out.resolve("frame#1.png").toFile());
        assertEquals(SprFile.PALETTE[17], second.getRGB(0, 0));
    }

    @Test
    void readsFromAFileToo(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("a.spr");
        Files.write(file, sprite());
        Path out = Files.createDirectories(dir.resolve("o"));
        new SprFile(file).extract(out.toString(), "x");
        assertTrue(Files.exists(out.resolve("x#1.png")));
        assertEquals(256, SprFile.PALETTE.length);
    }

    @Test
    void rejectsOtherFiles(@TempDir Path dir) throws IOException {
        byte[] bad = "NOPE\0\0\0\0".getBytes(StandardCharsets.ISO_8859_1);
        assertThrows(RuntimeException.class, () -> new SprFile(bad));
        Path file = dir.resolve("bad.spr");
        Files.write(file, bad);
        assertThrows(RuntimeException.class, () -> new SprFile(file));
    }
}
