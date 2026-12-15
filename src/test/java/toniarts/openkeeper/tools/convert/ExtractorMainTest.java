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
package toniarts.openkeeper.tools.convert;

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
import toniarts.openkeeper.utils.PathUtils;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The command line extractors run against a small fake Dungeon Keeper II folder
 */
class ExtractorMainTest {

    private static byte[] sdt() {
        byte[] pcm = {1, 2, 3, 4};
        ByteBuffer bb = ByteBuffer.allocate(128).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(1).putInt(8);
        bb.putInt(40).putInt(pcm.length).put(Arrays.copyOf("voice".getBytes(StandardCharsets.ISO_8859_1), 16));
        bb.putShort((short) 22050).put((byte) 16).put((byte) 2).putInt(0).putInt(2).putInt(0).put(pcm);
        return Arrays.copyOf(bb.array(), bb.position());
    }

    private static byte[] bankMap() {
        ByteBuffer bb = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(0xE9612C01).putInt(0x11D231D0).putInt(0xA00009B4).putInt(0x03F293C9).putInt(1).putInt(0).putInt(0);
        return Arrays.copyOf(bb.array(), bb.position());
    }

    private static byte[] sfxMap() {
        ByteBuffer bb = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(0xE9612C00).putInt(0x11D231D0).putInt(0xB00009B4).putInt(0x03F293C9).putInt(0).putInt(0).putInt(0);
        return Arrays.copyOf(bb.array(), bb.position());
    }

    private static byte[] soundFont() {
        ByteBuffer bb = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("RIFF".getBytes(StandardCharsets.ISO_8859_1)).putInt(4).put("sfbk".getBytes(StandardCharsets.ISO_8859_1));
        return bb.array();
    }

    @Test
    void soundExtractorWritesTheSoundsNextToTheirBanks(@TempDir Path root) throws IOException {
        Path sfx = root.resolve("dk").resolve(PathUtils.DKII_SFX_FOLDER);
        Files.createDirectories(sfx.resolve("Global"));
        Files.write(sfx.resolve("Global").resolve("Speech.sdt"), sdt());
        Files.write(sfx.resolve("Global").resolve("Bank.map"), bankMap());
        Files.write(sfx.resolve("Global").resolve("Sfx.map"), sfxMap());
        Files.write(sfx.resolve("Global").resolve("Fonts.sf2"), soundFont());
        Path out = root.resolve("out");

        SoundExtractor.main(new String[]{out.toString(), root.resolve("dk").toString()});

        assertEquals(44 + 4, Files.size(out.resolve("Global").resolve("voice.wav")));
    }

    @Test
    void soundExtractorNeedsATargetFolder() {
        assertThrows(RuntimeException.class, () -> SoundExtractor.main(new String[0]));
    }

    @Test
    void fontExtractorWritesGlyphPngs(@TempDir Path root) throws IOException {
        Path fonts = root.resolve("dk").resolve(PathUtils.DKII_TEXT_DEFAULT_FOLDER);
        Files.createDirectories(fonts);
        // One glyph of 2x2 pixels
        ByteBuffer font = ByteBuffer.allocate(8 + 4 + 24 + 2).order(ByteOrder.LITTLE_ENDIAN);
        font.put("F4FB".getBytes(StandardCharsets.ISO_8859_1)).put((byte) 1).put((byte) 1).putShort((short) 1).putInt(12);
        font.putChar('A').putShort((short) 0).putInt(2).putInt(26).put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 0)
                .putShort((short) 2).putShort((short) 2).put((byte) 0).put((byte) 0).putShort((short) 3).put((byte) 0x12).put((byte) 0x34);
        Files.write(fonts.resolve("Font.bf4"), font.array());
        Path out = root.resolve("fonts") ;

        Bf4Extractor.main(new String[]{out.toString() + File.separator, root.resolve("dk").toString()});

        long pngs;
        try (var walk = Files.walk(out)) {
            pngs = walk.filter(p -> p.toString().endsWith("_65.png")).count();
        }
        assertEquals(1, pngs);
    }

    @Test
    void fontExtractorNeedsATargetFolder() {
        assertThrows(RuntimeException.class, () -> Bf4Extractor.main(new String[0]));
    }
}
