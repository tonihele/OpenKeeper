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
package toniarts.openkeeper.audio.plugins.decoder;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.audio.plugins.decoder.MpegFixture.Spec;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Xing / Info / VBRI headers and the playback control surface of the decoder.
 */
class MpxXingAndControlTest {

    private static final int FRAME = 417;

    /** First frame carrying a Xing (or Info) header, followed by plain frames. */
    private static byte[] xingStream(String id, int flags, int frames, int bytes, boolean lame, int totalFrames) {
        return xingStream(id, flags, frames, bytes, lame, totalFrames, 576, 1152);
    }

    private static byte[] xingStream(String id, int flags, int frames, int bytes, boolean lame, int totalFrames, int delay, int padding) {
        Spec s = MpegFixture.stereo44();
        byte[] first = MpegFixture.frame(s);
        ByteBuffer b = ByteBuffer.wrap(first);
        b.position(4);
        b.put(id.getBytes(StandardCharsets.US_ASCII));
        b.putInt(flags);
        if ((flags & 1) != 0) {
            b.putInt(frames);
        }
        if ((flags & 2) != 0) {
            b.putInt(bytes);
        }
        if ((flags & 4) != 0) {
            for (int i = 0; i < 100; i++) {
                b.put((byte) (i * 255 / 99));
            }
        }
        if ((flags & 8) != 0) {
            b.putInt(77);
        }
        if (lame) {
            b.put("LAME".getBytes(StandardCharsets.US_ASCII));
            b.put(new byte[17]);
            // encoder delay 576, padding 1152 (12 bit each)
            int packed = delay << 12 | padding;
            b.put((byte) (packed >>> 16)).put((byte) (packed >>> 8)).put((byte) packed);
        }
        return MpegFixture.concat(first, MpegFixture.stream(s, totalFrames - 1));
    }

    private static final class Opened {

        MpxReader reader = new MpxReader();
        MediaInformation info;
        Decoder decoder;
    }

    private static Opened open(byte[] data) throws Exception {
        InputStream in = new BufferedInputStream(new ByteArrayInputStream(data));
        Opened o = new Opened();
        o.info = o.reader.readInformation(in, true);
        o.decoder = o.reader.getDecoder(in, true);
        return o;
    }

    private static int drain(Decoder d) throws Exception {
        byte[] buf = new byte[8192];
        int total = 0;
        int n;
        while ((n = d.read(buf)) > -1) {
            total += n;
        }
        return total;
    }

    @Test
    void xingHeaderMakesTheStreamVbr() throws Exception {
        Opened o = open(xingStream("Xing", 0x7, 5, 5 * FRAME, false, 5));

        assertEquals(true, o.info.get(AudioInformation.B_VBR_AUDIO));
        assertEquals(5, o.info.get(AudioInformation.I_FRAME_NUMBER));
        assertEquals(Math.round(1152 / 44100.0 * 5 * 1000000), (long) o.info.get(MediaInformation.L_MICROSECONDS));
        assertEquals(5L * FRAME, o.info.get(MediaInformation.L_BYTE_LENGTH));
        assertTrue(drain(o.decoder) > 0);
    }

    @Test
    void infoHeaderMeansConstantBitrate() throws Exception {
        Opened o = open(xingStream("Info", 0x7, 5, 5 * FRAME, false, 5));

        assertEquals(false, o.info.get(AudioInformation.B_VBR_AUDIO));
        assertEquals(128000, o.info.get(MediaInformation.I_BITRATE));
        assertEquals(5, o.info.get(AudioInformation.I_FRAME_NUMBER));
    }

    @Test
    void xingWithoutByteLengthOrFrameCountIsTolerated() throws Exception {
        Opened noBytes = open(xingStream("Xing", 0x1, 4, 0, false, 4));
        assertEquals(4, noBytes.info.get(AudioInformation.I_FRAME_NUMBER));

        Opened noFrames = open(xingStream("Xing", 0x2, 0, 4 * FRAME, false, 4));
        assertEquals(-1, noFrames.info.get(AudioInformation.I_FRAME_NUMBER));
    }

    @Test
    void vbriHeaderIsRead() throws Exception {
        Spec s = MpegFixture.stereo44();
        byte[] first = MpegFixture.frame(s);
        ByteBuffer b = ByteBuffer.wrap(first);
        b.position(4);
        b.put("VBRI".getBytes(StandardCharsets.US_ASCII));
        b.put(new byte[6]); // version, delay, quality
        b.putInt(4 * FRAME); // bytes
        b.putInt(4); // frames
        b.putInt(10); // table entries etc: microseconds are read from the next bytes
        b.position(4 + 4 + 6 + 4 + 4);
        b.putInt(1300000 / 100); // duration in 100 us units
        b.putShort((short) 4); // table entries
        b.putShort((short) 1); // scale
        b.putShort((short) 1); // entry size
        b.putShort((short) 1); // frames per entry
        b.put(new byte[]{1, 2, 3, 4});

        Opened o = open(MpegFixture.concat(first, MpegFixture.stream(s, 3)));

        assertEquals(true, o.info.get(AudioInformation.B_VBR_AUDIO));
        assertEquals(4, o.info.get(AudioInformation.I_FRAME_NUMBER));
    }

    @Test
    void seekingRestartsTheOutput() throws Exception {
        Opened o = open(MpegFixture.stream(MpegFixture.stereo44(), 6));
        byte[] buf = new byte[4096];
        assertEquals(4096, o.decoder.read(buf));

        long pos = o.decoder.seek(0);
        assertEquals(0, pos);
        assertEquals(4096, o.decoder.read(buf));
        assertEquals(4096, o.decoder.read(buf, 0, 4096));
        o.decoder.close();
    }

    @Test
    void seekOnPlainStreamKeepsThePosition() throws Exception {
        Opened o = open(MpegFixture.stream(MpegFixture.stereo44(), 6));
        o.decoder.read(new byte[100]);

        assertEquals(1000, o.decoder.seek(1000));
        assertEquals(1000, o.decoder.correctedBytePosition(1000, true) - o.decoder.correctedBytePosition(0, true));
        assertEquals(0, o.decoder.correctedBytePosition(0, false));
    }

    @Test
    void seekingAVbrStream() throws Exception {
        Opened o = open(xingStream("Xing", 0x7, 8, 8 * FRAME, false, 8));
        byte[] buf = new byte[2048];
        o.decoder.read(buf);

        long r = o.decoder.seek(0);
        assertEquals(0, r);
        o.decoder.setCurrentPlaytime(500000);
        assertTrue(o.decoder.read(buf) > 0);
        o.decoder.setPlaytimeLength(2000000);
        assertNotNull(o.decoder.fetchPlaytime());
        assertEquals(Decoder.NO_VALUE, o.decoder.fetchPlaytime()[0]);
        o.decoder.correctedBytePosition(100, true);
        o.decoder.correctedBytePosition(100, false);
        o.decoder.fetchBytePosition(100000);
    }

    @Test
    void playtimeSettersOnPlainStream() throws Exception {
        Opened o = open(MpegFixture.stream(MpegFixture.stereo44(), 4));
        o.decoder.read(new byte[100]);

        o.decoder.setPlaytimeLength(0);
        o.decoder.setPlaytimeLength(1000000);
        o.decoder.setCurrentPlaytime(1000);
        assertEquals(Decoder.NO_VALUE, o.decoder.fetchBytePosition(1000));
        assertEquals(Decoder.NO_VALUE, o.decoder.fetchPlaytime()[0]);
    }

    @Test
    void equalizerScalesTheOutput() throws Exception {
        Spec s = MpegFixture.stereo44();
        s.alloc[0][0] = 4;
        s.alloc[1][0] = 4;
        s.scaleFactor = 15;
        s.sample = i -> i % 2 == 0 ? 10 : 6;
        byte[] data = MpegFixture.stream(s, 4);

        int plain = peak(open(data).decoder);

        Opened o = open(data);
        o.decoder.put(AudioHashkeys.FA_EQUALIZE, new float[]{0.5f, 0.5f, 0.5f, 0.5f});
        int halved = peak(o.decoder);

        Opened muted = open(data);
        muted.decoder.put(AudioHashkeys.FA_EQUALIZE, new float[]{0f, 0f, 0f, 0f});
        int silent = peak(muted.decoder);

        assertTrue(plain > 0);
        assertEquals(plain / 2.0, halved, plain * 0.1);
        assertEquals(0, silent);
    }

    private static int peak(Decoder d) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = d.read(buf)) > -1) {
            out.write(buf, 0, n);
        }
        byte[] pcm = out.toByteArray();
        int max = 0;
        for (int i = 0; i + 1 < pcm.length; i += 2) {
            max = Math.max(max, Math.abs((short) (pcm[i] & 0xFF | (pcm[i + 1] & 0xFF) << 8)));
        }
        return max;
    }

    @Test
    void analyzerViewReportsFrequencyOrTime() throws Exception {
        Spec s = MpegFixture.stereo44();
        s.alloc[0][0] = 4;
        s.alloc[1][0] = 4;
        s.scaleFactor = 15;
        s.sample = i -> i % 2 == 0 ? 10 : 6;
        Opened o = open(MpegFixture.stream(s, 3));
        byte[] buf = new byte[4096];
        o.decoder.read(buf);

        Object first = o.decoder.updateAnalyzerView();
        if (first instanceof String) {
            first = o.decoder.updateAnalyzerView();
        }
        float[] frequency = (float[]) first;
        assertEquals(64, frequency.length);

        o.decoder.put(AudioHashkeys.S_AUDIO_DATA_ANALYZE_MODE, AudioHashkeys.TIME);
        assertEquals(AudioHashkeys.TIME, o.decoder.updateAnalyzerView());
        o.decoder.read(buf);
        Object t = o.decoder.updateAnalyzerView();
        if (t instanceof String) {
            t = o.decoder.updateAnalyzerView();
        }
        float[] time = (float[]) t;
        assertEquals(144 * 2, time.length);

        o.decoder.put(AudioHashkeys.S_AUDIO_DATA_ANALYZE_MODE, AudioHashkeys.FREQUENCY);
        assertEquals(AudioHashkeys.FREQUENCY, o.decoder.updateAnalyzerView());
    }

    @Test
    void channelMappingAndFastSeeking() throws Exception {
        Spec s = MpegFixture.stereo44();
        s.mode = MpegFixture.DUAL_CHANNEL;
        Opened o = open(MpegFixture.stream(s, 4));
        byte[] buf = new byte[4096];

        o.decoder.put(AudioHashkeys.FA_CHANNEL_MAPPING, new float[]{1, 0});
        o.decoder.put(AudioHashkeys.FA_CHANNEL_MAPPING, new float[]{0, 1});
        o.decoder.put(AudioHashkeys.FA_CHANNEL_MAPPING, new float[]{1, 1});
        o.decoder.put(Hashkeys.B_FAST_SEEKING, true);
        o.decoder.put(Hashkeys.B_FAST_SEEKING, false);
        assertTrue(o.decoder.read(buf) > 0);
    }

    @Test
    void closingTheReaderAndDecoder() throws Exception {
        Opened o = open(MpegFixture.stream(MpegFixture.stereo44(), 3));
        drain(o.decoder);

        o.decoder.close();
        o.reader.close();
    }

    @Test
    void id3v2TagBeforeTheAudioIsSkipped() throws Exception {
        byte[] tag = TagBytes.id3v23Title("Dungeon");
        Opened o = open(MpegFixture.concat(tag, MpegFixture.stream(MpegFixture.stereo44(), 4)));

        assertEquals(44100, o.info.get(AudioInformation.I_SAMPLE_RATE));
        assertNotNull(o.info.get(MediaInformation.TAG));
        assertEquals(4 * 1152 * 2 * 2, drain(o.decoder));
    }

    @Test
    void id3v1TagAtTheEndIsRead() throws Exception {
        byte[] tag = new byte[128];
        byte[] text = "TAGMy Title".getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(text, 0, tag, 0, text.length);
        Opened o = open(MpegFixture.concat(MpegFixture.stream(MpegFixture.stereo44(), 4), tag));

        assertTrue(drain(o.decoder) >= 4 * 1152 * 2 * 2);
    }
}
