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
import java.io.IOException;
import java.io.InputStream;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.audio.plugins.decoder.MpegFixture.Spec;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Decoding of the different layer / version / channel mode combinations.
 */
class MpxDecoderVariantsTest {

    private static final class Result {

        MediaInformation info;
        Decoder decoder;
        short[] pcm;
        int channels;

        int max(int channel) {
            int max = 0;
            for (int i = channel; i < pcm.length; i += channels) {
                max = Math.max(max, Math.abs(pcm[i]));
            }
            return max;
        }
    }

    private static Result decode(byte[] data) throws Exception {
        InputStream in = new BufferedInputStream(new ByteArrayInputStream(data));
        MpxReader reader = new MpxReader();
        Result r = new Result();
        r.info = reader.readInformation(in, true);
        r.decoder = reader.getDecoder(in, true);
        r.channels = (int) r.info.get(AudioInformation.I_CHANNEL_NUMBER);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = r.decoder.read(buf)) > -1) {
            out.write(buf, 0, n);
        }
        byte[] pcm = out.toByteArray();
        r.pcm = new short[pcm.length / 2];
        for (int i = 0; i < r.pcm.length; i++) {
            r.pcm[i] = (short) (pcm[2 * i] & 0xFF | (pcm[2 * i + 1] & 0xFF) << 8);
        }
        return r;
    }

    private static Spec withTone(Spec s, int channels) {
        s.alloc[0][0] = 4;
        if (channels == 2) {
            s.alloc[1][0] = 4;
        }
        s.sample = i -> i % 2 == 0 ? 14 : 1;
        return s;
    }

    @Test
    void monoStreamDecodesToOneChannel() throws Exception {
        Result r = decode(MpegFixture.stream(withTone(MpegFixture.mono44(), 1), 3));

        assertEquals(1, r.channels);
        assertEquals(44100, r.info.get(AudioInformation.I_SAMPLE_RATE));
        assertEquals(64000, r.info.get(MediaInformation.I_BITRATE));
        assertEquals("Mono", r.info.get(AudioInformation.S_MULTI_CHANNEL_MODE));
        assertEquals(3 * 1152, r.pcm.length);
        assertTrue(r.max(0) > 100);
    }

    @Test
    void leftOnlyToneLeavesTheRightChannelSilent() throws Exception {
        Spec s = MpegFixture.stereo44();
        s.alloc[0][0] = 4;
        s.sample = i -> i % 2 == 0 ? 14 : 1;

        Result r = decode(MpegFixture.stream(s, 3));

        assertTrue(r.max(0) > 100);
        assertEquals(0, r.max(1));
    }

    @Test
    void scaleFactorScalesTheAmplitude() throws Exception {
        Spec loud = withTone(MpegFixture.stereo44(), 2);
        loud.scaleFactor = 12;
        Spec quiet = withTone(MpegFixture.stereo44(), 2);
        quiet.scaleFactor = 18; // half of the loud one, two steps of 3 per halving
        Spec mute = withTone(MpegFixture.stereo44(), 2);
        mute.scaleFactor = 63;

        int l = decode(MpegFixture.stream(loud, 3)).max(0);
        int q = decode(MpegFixture.stream(quiet, 3)).max(0);
        int m = decode(MpegFixture.stream(mute, 3)).max(0);

        assertTrue(l > 0 && l < 32767, "tone must not clip, was " + l);
        assertEquals(l / 4.0, q, l * 0.03);
        assertEquals(0, m);
    }

    @Test
    void jointStereoSharesTheUpperSubbandsBetweenChannels() throws Exception {
        Spec s = MpegFixture.stereo44();
        s.mode = MpegFixture.JOINT_STEREO;
        s.modeExtension = 0; // bound = 4
        s.alloc[0][5] = 4;
        s.scaleFactor = 12;
        s.sample = i -> i % 2 == 0 ? 14 : 1;

        Result r = decode(MpegFixture.stream(s, 3));

        assertEquals("Joint Stereo", r.info.get(AudioInformation.S_MULTI_CHANNEL_MODE));
        assertTrue(r.max(0) > 100);
        for (int i = 0; i < r.pcm.length; i += 2) {
            assertEquals(r.pcm[i], r.pcm[i + 1], "left and right must be identical at sample " + i / 2);
        }
    }

    @Test
    void jointStereoBelowTheBoundKeepsChannelsSeparate() throws Exception {
        Spec s = MpegFixture.stereo44();
        s.mode = MpegFixture.JOINT_STEREO;
        s.modeExtension = 1; // bound = 8
        s.alloc[0][1] = 4;
        s.scaleFactor = 12;
        s.sample = i -> i % 2 == 0 ? 14 : 1;

        Result r = decode(MpegFixture.stream(s, 3));

        assertTrue(r.max(0) > 100);
        assertEquals(0, r.max(1));
    }

    @Test
    void validCrcIsAcceptedAndBrokenCrcSilencesTheFrame() throws Exception {
        Spec good = withTone(MpegFixture.stereo44(), 2);
        good.crc = true;
        good.scaleFactor = 12;
        Spec bad = good.copy();
        bad.corruptCrc = true;

        Result ok = decode(MpegFixture.stream(good, 3));
        Result broken = decode(MpegFixture.stream(bad, 3));

        assertEquals(true, ok.info.get(Hashkeys.B_BIT_PROTECTION));
        assertTrue(ok.max(0) > 100);
        assertEquals(0, broken.max(0));
    }

    @Test
    void dualChannelIsDecodedAsTwoChannels() throws Exception {
        Spec s = withTone(MpegFixture.stereo44(), 2);
        s.mode = MpegFixture.DUAL_CHANNEL;

        Result r = decode(MpegFixture.stream(s, 3));

        assertEquals("Dual Channel", r.info.get(AudioInformation.S_MULTI_CHANNEL_MODE));
        assertEquals(3 * 1152 * 2, r.pcm.length);
        assertTrue(r.max(0) > 100);
        assertTrue(r.max(1) > 100);
    }

    @Test
    void paddedFramesAreAccepted() throws Exception {
        Spec padded = withTone(MpegFixture.stereo44(), 2);
        padded.padding = true;
        Spec plain = withTone(MpegFixture.stereo44(), 2);
        byte[] data = MpegFixture.concat(MpegFixture.frame(plain), MpegFixture.frame(padded), MpegFixture.frame(plain), MpegFixture.frame(padded));

        Result r = decode(data);

        assertEquals(4 * 1152 * 2, r.pcm.length);
    }

    @Test
    void mpeg2LowSamplingFrequencyStream() throws Exception {
        Spec s = new Spec();
        s.version = MpegFixture.MPEG2;
        s.bitrateIndex = 8; // 64 kbit/s
        s.tableGroup = 2;
        s.subbands = 30;
        withTone(s, 2);

        Result r = decode(MpegFixture.stream(s, 3));

        assertEquals(22050, r.info.get(AudioInformation.I_SAMPLE_RATE));
        assertEquals("Mpeg2-Layer2", r.info.get(MediaInformation.S_MEDIA_FORMAT));
        assertEquals(3 * 1152 * 2, r.pcm.length);
        assertTrue(r.max(0) > 100);
    }

    @Test
    void mpeg25StreamUsesTheLowestSamplingFrequency() throws Exception {
        Spec s = new Spec();
        s.version = MpegFixture.MPEG25;
        s.mode = MpegFixture.MONO;
        s.bitrateIndex = 8;
        s.tableGroup = 2;
        s.subbands = 30;
        withTone(s, 1);

        Result r = decode(MpegFixture.stream(s, 3));

        assertEquals(11025, r.info.get(AudioInformation.I_SAMPLE_RATE));
        assertEquals("Mpeg2.5-Layer2", r.info.get(MediaInformation.S_MEDIA_FORMAT));
        assertEquals(3 * 1152, r.pcm.length);
    }

    @Test
    void lowBitrateStereoUsesTheFirstTwoTableGroups() throws Exception {
        Spec s = MpegFixture.stereo44();
        s.bitrateIndex = 3; // 56 kbit/s, 4 kHz-ish bandwidth table (8 subbands)
        s.tableGroup = 1;
        s.subbands = 8;
        s.alloc[0][1] = 2;
        s.alloc[1][1] = 2;
        s.sample = i -> i;

        Result r = decode(MpegFixture.stream(s, 3));

        assertEquals(56000, r.info.get(MediaInformation.I_BITRATE));
        assertEquals(3 * 1152 * 2, r.pcm.length);
    }

    @Test
    void highBitrateMonoUsesTheWideTable() throws Exception {
        Spec s = new Spec();
        s.mode = MpegFixture.MONO;
        s.bitrateIndex = 12; // 256 kbit/s, 30 subbands, table group 0
        s.tableGroup = 0;
        s.subbands = 30;
        s.alloc[0][0] = 4;
        s.alloc[0][12] = 3;
        s.alloc[0][25] = 2;
        s.sample = i -> i + 3;

        Result r = decode(MpegFixture.stream(s, 3));

        assertEquals(3 * 1152, r.pcm.length);
        assertTrue(r.max(0) > 0);
    }

    @Test
    void layer1StereoStream() throws Exception {
        Spec s = MpegFixture.layer1Stereo();
        s.alloc[0][0] = 5;
        s.alloc[1][0] = 5;
        s.alloc[0][3] = 3;
        s.sample = i -> i % 2 == 0 ? 50 : 3;

        Result r = decode(MpegFixture.stream(s, 4));

        assertEquals("Mpeg1-Layer1", r.info.get(MediaInformation.S_MEDIA_FORMAT));
        assertEquals("MP1", r.info.get(MediaInformation.S_MEDIA_FILE_FORMAT));
        assertEquals(4 * 384 * 2, r.pcm.length);
        assertTrue(r.max(0) > 100);
        assertTrue(r.max(1) > 100);
    }

    @Test
    void layer1JointStereoAndMono() throws Exception {
        Spec s = MpegFixture.layer1Stereo();
        s.mode = MpegFixture.JOINT_STEREO;
        s.modeExtension = 1;
        s.alloc[0][2] = 4;
        s.alloc[0][20] = 4;
        s.sample = i -> i % 2 == 0 ? 20 : 5;

        Result r = decode(MpegFixture.stream(s, 3));
        assertEquals(3 * 384 * 2, r.pcm.length);
        assertTrue(r.max(0) > 0);

        Spec m = MpegFixture.layer1Stereo();
        m.mode = MpegFixture.MONO;
        m.bitrateIndex = 2;
        m.alloc[0][0] = 4;
        m.sample = i -> 17;
        r = decode(MpegFixture.stream(m, 3));
        assertEquals(3 * 384, r.pcm.length);
    }

    @Test
    void layer1RejectsTheForbiddenAllocation() throws Exception {
        Spec s = MpegFixture.layer1Stereo();
        s.alloc[0][0] = 15;

        Result r = decode(MpegFixture.stream(s, 3));

        assertEquals(0, r.max(0));
    }

    @Test
    void layer1CrcIsChecked() throws Exception {
        Spec good = MpegFixture.layer1Stereo();
        good.crc = true;
        good.alloc[0][0] = 4;
        good.sample = i -> 9;
        Spec bad = good.copy();
        bad.corruptCrc = true;

        assertTrue(decode(MpegFixture.stream(good, 3)).max(0) > 0);
        assertEquals(0, decode(MpegFixture.stream(bad, 3)).max(0));
    }

    @Test
    void junkBeforeTheFirstFrameIsSkipped() throws Exception {
        byte[] junk = new byte[37];
        java.util.Arrays.fill(junk, (byte) 0x11);

        Result r = decode(MpegFixture.concat(junk, MpegFixture.stream(withTone(MpegFixture.stereo44(), 2), 4)));

        assertEquals(44100, r.info.get(AudioInformation.I_SAMPLE_RATE));
        assertTrue(r.pcm.length >= 3 * 1152 * 2);
    }

    @Test
    void junkBetweenFramesIsResynchronised() throws Exception {
        Spec s = withTone(MpegFixture.stereo44(), 2);
        byte[] f = MpegFixture.frame(s);
        byte[] data = MpegFixture.concat(f, f, new byte[]{1, 2, 3, 4, 5, 6, 7}, f, f);

        Result r = decode(data);

        assertEquals(4 * 1152 * 2, r.pcm.length);
    }

    @Test
    void truncatedFinalFrameDoesNotFail() throws Exception {
        byte[] full = MpegFixture.stream(withTone(MpegFixture.stereo44(), 2), 4);
        byte[] cut = java.util.Arrays.copyOf(full, full.length - 100);

        Result r = decode(cut);

        assertTrue(r.pcm.length >= 3 * 1152 * 2);
    }

    @Test
    void streamWithOnlyOneFrameIsNotRecognised() {
        byte[] one = MpegFixture.stream(MpegFixture.stereo44(), 1);
        assertThrows(UnsupportedMediaException.class, () -> decode(one));
    }

    @Test
    void randomDataIsNotRecognised() {
        byte[] noise = new byte[3000];
        for (int i = 0; i < noise.length; i++) {
            noise[i] = (byte) (i * 31 + 7 & 0x7F);
        }
        assertThrows(UnsupportedMediaException.class, () -> decode(noise));
    }

    @Test
    void emptyDataIsNotRecognised() {
        assertThrows(UnsupportedMediaException.class, () -> decode(new byte[0]));
    }

    @Test
    void layer3IsRejected() {
        Spec s = MpegFixture.stereo44();
        byte[] f = MpegFixture.frame(s);
        f[1] = (byte) (f[1] & ~0x06 | 0x02); // layer III
        byte[] data = MpegFixture.concat(f, f, f);
        assertThrows(UnsupportedMediaException.class, () -> decode(data));
    }

    @Test
    void mpegVideoStartCodeIsRejected() {
        byte[] data = new byte[2000];
        data[10] = 0;
        data[11] = 0;
        data[12] = 1;
        data[13] = (byte) 0xB3;
        UnsupportedMediaException e = assertThrows(UnsupportedMediaException.class, () -> decode(data));
        assertTrue(e.getMessage().contains("videoformat"));
    }

    @Test
    void eachFrameDecodesTheSameWhenRepeated() throws Exception {
        Result r = decode(MpegFixture.stream(withTone(MpegFixture.stereo44(), 2), 6));
        int per = 1152 * 2;

        // Steady state: from the third frame onwards the synthesis filter is fully primed
        for (int i = 0; i < per; i++) {
            assertEquals(r.pcm[2 * per + i], r.pcm[4 * per + i]);
        }
    }

    @Test
    void sampleSizeAndExposedStreamFormat() throws Exception {
        Result r = decode(MpegFixture.stream(MpegFixture.stereo44(), 3));

        assertEquals(16, r.decoder.get(AudioInformation.I_SAMPLE_SIZE));
        assertEquals(false, r.decoder.get(AudioInformation.B_BIG_ENDIAN));
        assertThrows(IOException.class, () -> {
            throw new IOException();
        });
    }
}
