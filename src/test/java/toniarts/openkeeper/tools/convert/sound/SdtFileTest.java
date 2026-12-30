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
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class SdtFileTest {

    private static final byte[] PCM = {1, 2, 3, 4, 5, 6, 7, 8};

    private static void entry(ByteBuffer bb, String name, int sampleRate, int bits, int type, byte[] data) {
        bb.putInt(40).putInt(data.length);
        bb.put(Arrays.copyOf(name.getBytes(StandardCharsets.ISO_8859_1), 16));
        bb.putShort((short) sampleRate).put((byte) bits).put((byte) type).putInt(0).putInt(data.length / 2).putInt(0);
        bb.put(data);
    }

    private static Path sdt(Path dir) throws IOException {
        ByteBuffer bb = ByteBuffer.allocate(1024).order(ByteOrder.LITTLE_ENDIAN);
        int base = 4 + 4 * 4;
        int second = base + 40 + PCM.length;
        int third = second + 40 + 3;
        int fourth = third + 40 + 2;
        bb.putInt(4).putInt(base).putInt(second).putInt(third).putInt(fourth);
        entry(bb, "voice", 22050, 16, 2, PCM);
        entry(bb, "stereo.wav", 44100, 16, 3, new byte[]{9, 9, 9});
        entry(bb, "music.raw", 44100, 16, 36, new byte[]{7, 7});
        entry(bb, "empty", 0, 0, 0, new byte[0]);
        Path file = dir.resolve("sounds.sdt");
        Files.write(file, Arrays.copyOf(bb.array(), bb.position()));
        return file;
    }

    @Test
    void parsesEntryHeaders(@TempDir Path dir) throws IOException {
        SdtFile sdt = new SdtFile(sdt(dir));
        SdtFileEntry[] entries = sdt.getEntries();
        assertEquals(4, entries.length);
        assertEquals("voice", entries[0].getName());
        assertEquals(22050, entries[0].getSampleRate());
        assertEquals(16, entries[0].getBitsPerSample());
        assertEquals(SdtFileEntry.SoundType.WAV_MONO, entries[0].getType());
        assertEquals(PCM.length, entries[0].getDataSize());
        assertEquals(4, entries[0].getnSamples());
        assertEquals(40, entries[0].getHeaderSize());
        assertEquals(20 + 40, entries[0].getDataOffset());
        assertEquals(SdtFileEntry.SoundType.MP2_MONO, entries[2].getType());
        assertNull(entries[3], "empty entries are skipped");
        assertTrue(entries[0].toString().contains("voice"));
        assertEquals(sdt.getFile().toString(), sdt.toString());
    }

    @Test
    void fileExtensionFollowsTheType(@TempDir Path dir) throws IOException {
        SdtFileEntry[] entries = new SdtFile(sdt(dir)).getEntries();
        assertEquals("voice.wav", SdtFile.fixFileExtension(entries[0]));
        assertEquals("stereo.wav", SdtFile.fixFileExtension(entries[1]));
        assertEquals("music.mp2", SdtFile.fixFileExtension(entries[2]));
    }

    @Test
    void extractsWavWithHeaderAndMp2Raw(@TempDir Path dir) throws IOException {
        SdtFile sdt = new SdtFile(sdt(dir));
        Path out = dir.resolve("out");
        sdt.extractFileData(out.toString());

        byte[] wav = Files.readAllBytes(out.resolve("voice.wav"));
        assertEquals(44 + PCM.length, wav.length);
        ByteBuffer bb = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals("RIFF", new String(wav, 0, 4, StandardCharsets.US_ASCII));
        assertEquals(36 + PCM.length, bb.getInt(4));
        assertEquals("WAVE", new String(wav, 8, 4, StandardCharsets.US_ASCII));
        assertEquals(1, bb.getShort(20));
        assertEquals(1, bb.getShort(22), "mono");
        assertEquals(22050, bb.getInt(24));
        assertEquals(22050 * 2, bb.getInt(28));
        assertEquals(2, bb.getShort(32));
        assertEquals(16, bb.getShort(34));
        assertEquals(PCM.length, bb.getInt(40));
        assertArrayEquals(PCM, Arrays.copyOfRange(wav, 44, wav.length));

        assertEquals(2, ByteBuffer.wrap(Files.readAllBytes(out.resolve("stereo.wav"))).order(ByteOrder.LITTLE_ENDIAN).getShort(22));
        assertArrayEquals(new byte[]{7, 7}, Files.readAllBytes(out.resolve("music.mp2")));
    }

    @Test
    void missingFileFails(@TempDir Path dir) {
        assertThrows(RuntimeException.class, () -> new SdtFile(dir.resolve("none.sdt")));
    }
}
