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
package toniarts.openkeeper.video.tgq;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;
import static toniarts.openkeeper.video.tgq.TgqFixture.*;

class EAAudioTest {

    private static final class Collector extends TgqFile {

        final List<EAAudioHeader> headers = new ArrayList<>();
        final List<EAAudioFrame> audio = new ArrayList<>();
        final List<TgqFrame> video = new ArrayList<>();

        Collector(Path p) throws java.io.IOException {
            super(p);
        }

        @Override
        protected void onAudioHeader(EAAudioHeader audioHeader) {
            headers.add(audioHeader);
        }

        @Override
        protected void addVideoFrame(TgqFrame frame) {
            video.add(frame);
        }

        @Override
        protected void addAudioFrame(EAAudioFrame frame) {
            audio.add(frame);
        }
    }

    private static EAAudioHeader header(EAAudioHeader.Compression c, int channels) {
        EAAudioHeader h = new EAAudioHeader();
        h.setCompression(c);
        h.setNumberOfChannels(channels);
        h.setSampleRate(22050);
        h.setBitsPerSample(16);
        return h;
    }

    @Test
    void decodesSilence() {
        EAAudioFrame f = new EAAudioFrame(header(EAAudioHeader.Compression.EA_XA_ADPCM, 2),
                ByteBuffer.wrap(adpcmBody(0, 0x88, 0)).order(ByteOrder.LITTLE_ENDIAN), 0);

        ByteBuffer pcm = f.getPcm();
        assertEquals(28 * 4, pcm.remaining());
        while (pcm.hasRemaining()) {
            assertEquals(0, pcm.getShort());
        }
    }

    @Test
    void decodesPredictedSamples() {
        // left and right use predictor 1 (coefficient 240), shift 12, nibble 1
        EAAudioFrame f = new EAAudioFrame(header(EAAudioHeader.Compression.EA_XA_ADPCM, 2),
                ByteBuffer.wrap(adpcmBody(0x11, 0x88, 0x11)).order(ByteOrder.LITTLE_ENDIAN), 4);

        ByteBuffer pcm = f.getPcm();
        assertEquals(16, pcm.getShort());
        assertEquals(16, pcm.getShort());
        assertEquals(31, pcm.getShort());
        assertEquals(31, pcm.getShort());
        assertEquals(45, pcm.getShort());
        assertEquals("Audio frame: 4, Channels: 2, 16 bits 22050Hz. Compression: EA XA ADPCM", f.toString());
        assertSame(f.getHeader(), f.getHeader());
    }

    @Test
    void audioFramesOrderByIndex() {
        EAAudioHeader h = header(EAAudioHeader.Compression.EA_XA_ADPCM, 2);
        EAAudioFrame a = new EAAudioFrame(h, ByteBuffer.wrap(adpcmBody(0, 0x88, 0)).order(ByteOrder.LITTLE_ENDIAN), 1);
        EAAudioFrame b = new EAAudioFrame(h, ByteBuffer.wrap(adpcmBody(0, 0x88, 0)).order(ByteOrder.LITTLE_ENDIAN), 2);

        assertTrue(a.compareTo(b) < 0);
        assertTrue(b.compareTo(a) > 0);
    }

    @Test
    void rejectsUnsupportedCompressionAndChannels() {
        ByteBuffer data = ByteBuffer.wrap(adpcmBody(0, 0x88, 0)).order(ByteOrder.LITTLE_ENDIAN);

        assertThrows(RuntimeException.class, () -> new EAAudioFrame(header(EAAudioHeader.Compression.MP2, 2), data, 0));
        assertThrows(RuntimeException.class, () -> new EAAudioFrame(header(EAAudioHeader.Compression.EA_XA_ADPCM, 1), data, 0));
    }

    @Test
    void signExtension() {
        assertEquals(-1, EAAudioFrame.signExtend(0xF, 4));
        assertEquals(7, EAAudioFrame.signExtend(0x7, 4));
        assertEquals(-8, EAAudioFrame.signExtend(0x8, 4));
    }

    @Test
    void headerDescribesItself() {
        EAAudioHeader h = header(EAAudioHeader.Compression.PCM_16_I_LE, 2);
        h.setPlatform(EAAudioHeader.Platform.XBOX);
        h.setNumberOfSamplesInStream(500);

        assertEquals(EAAudioHeader.Platform.XBOX, h.getPlatform());
        assertEquals(500, h.getNumberOfSamplesInStream());
        assertEquals(16, h.getBitsPerSample());
        assertEquals(22050, h.getSampleRate());
        assertEquals(2, h.getNumberOfChannels());
        assertEquals("Channels: 2, 16 bits 22050Hz. Compression: PCM Signed 16-bit Interleaved (LE)", h.toString());
        assertEquals("EALayer3", EAAudioHeader.Compression.EA_LAYER_3.toString());
    }

    @Test
    void readsAContainerFile(@TempDir Path dir) throws Exception {
        byte[] file = cat(
                chunk("SCHl", audioHeaderBody(0x05, 2, 7, 0x1000)),
                chunk("SCCl", bytes(3, 0, 0, 0)),
                chunk("SCDl", adpcmBody(0x11, 0x88, 0x11)),
                chunk("pIQT", videoFrame(16, 16, 10, macroblock(100, "")).array()),
                chunk("SCEl", new byte[0]),
                chunk("SCDl", adpcmBody(0, 0x88, 0)));
        Path path = dir.resolve("movie.tgq");
        Files.write(path, file);

        try (Collector c = new Collector(path)) {
            int frames = 0;
            while (c.readFrame()) {
                frames++;
            }

            assertEquals(6, frames);
            assertEquals(1, c.headers.size());
            EAAudioHeader h = c.headers.get(0);
            assertEquals(EAAudioHeader.Platform.PLAYSTATION_2, h.getPlatform());
            assertEquals(2, h.getNumberOfChannels());
            assertEquals(EAAudioHeader.Compression.EA_XA_ADPCM, h.getCompression());
            assertEquals(0x1000, h.getNumberOfSamplesInStream());
            assertEquals(22050, h.getSampleRate());
            assertEquals(2, c.audio.size());
            assertEquals(1, c.video.size());
            assertEquals(16, c.video.get(0).getWidth());
        }
    }

    @Test
    void readsTheEncryptedStyleTagsAndPlatforms(@TempDir Path dir) throws Exception {
        int[][] platforms = {{0x00}, {0x03}, {0x06}, {0x07}, {0x09}, {0x0A}, {0x7F}};
        EAAudioHeader.Platform[] expected = {EAAudioHeader.Platform.PC, EAAudioHeader.Platform.MACINTOSH, EAAudioHeader.Platform.GAME_CUBE,
            EAAudioHeader.Platform.XBOX, EAAudioHeader.Platform.XENON_XBOX_360, EAAudioHeader.Platform.PSP, EAAudioHeader.Platform.UNKNOWN};
        for (int i = 0; i < platforms.length; i++) {
            Path path = dir.resolve("p" + i + ".tgq");
            Files.write(path, cat(chunk("SHEN", audioHeaderBody(platforms[i][0], 1, 0, 10)), chunk("SEEN", new byte[0]), chunk("SCEN", bytes(1, 0, 0, 0)), chunk("SDEN", adpcmBody(0, 0x88, 0))));
            try (Collector c = new Collector(path)) {
                assertTrue(c.readFrame());
                assertEquals(expected[i], c.headers.get(0).getPlatform());
                assertEquals(EAAudioHeader.Compression.PCM_16_I_LE, c.headers.get(0).getCompression());
                assertEquals(1, c.headers.get(0).getNumberOfChannels());
            }
        }
    }

    @Test
    void unknownCompressionAndTagsAreTolerated(@TempDir Path dir) throws Exception {
        Path path = dir.resolve("u.tgq");
        Files.write(path, cat(chunk("SCHl", audioHeaderBody(0, 2, 9, 10)), chunk("XXXX", new byte[4])));

        try (Collector c = new Collector(path)) {
            assertTrue(c.readFrame());
            assertEquals(EAAudioHeader.Compression.UNKNOWN, c.headers.get(0).getCompression());
            assertFalse(c.readFrame(), "an unknown chunk is not a frame");
        }
    }

    @Test
    void emptyFileIsEndOfStream(@TempDir Path dir) throws Exception {
        Path path = dir.resolve("empty.tgq");
        Files.write(path, new byte[0]);

        try (Collector c = new Collector(path)) {
            assertFalse(c.readFrame());
        }
    }

    @Test
    void audioHeaderMustStartWithPt(@TempDir Path dir) throws Exception {
        Path path = dir.resolve("bad.tgq");
        Files.write(path, chunk("SCHl", bytes('X', 'X', 0, 0, 0xFF)));

        try (Collector c = new Collector(path)) {
            assertThrows(RuntimeException.class, c::readFrame);
        }
    }

    @Test
    void mainValidatesItsArguments(@TempDir Path dir) {
        assertThrows(RuntimeException.class, () -> TgqFile.main(new String[0]));
        assertThrows(RuntimeException.class, () -> TgqFile.main(new String[]{dir.resolve("missing").toString(), dir.resolve("out").toString()}));
    }
}
