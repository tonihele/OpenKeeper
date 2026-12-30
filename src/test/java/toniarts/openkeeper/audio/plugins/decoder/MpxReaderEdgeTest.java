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
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.audio.plugins.decoder.MpegFixture.Spec;

import static org.junit.jupiter.api.Assertions.*;

class MpxReaderEdgeTest {

    private static int decodedBytes(byte[] data, Object equalizer) throws Exception {
        InputStream in = new BufferedInputStream(new ByteArrayInputStream(data));
        MpxReader reader = new MpxReader();
        reader.readInformation(in, true);
        Decoder decoder = reader.getDecoder(in, true);
        if (equalizer != null) {
            decoder.put(AudioHashkeys.FA_EQUALIZE, equalizer);
        }
        byte[] buf = new byte[8192];
        int total = 0;
        int n;
        while ((n = decoder.read(buf)) > -1) {
            total += n;
        }
        return total;
    }

    private static byte[] be32(int v) {
        return new byte[]{(byte) (v >>> 24), (byte) (v >>> 16), (byte) (v >>> 8), (byte) v};
    }

    private static byte[] syncsafe(int v) {
        return new byte[]{(byte) (v >>> 21 & 0x7F), (byte) (v >>> 14 & 0x7F), (byte) (v >>> 7 & 0x7F), (byte) (v & 0x7F)};
    }

    @Test
    void equalizerBandsAreMappedForEverySubbandCount() throws Exception {
        float[] eq = {1f, 0.9f, 0.8f, 0.7f, 0.6f};

        Spec eight = MpegFixture.stereo44();
        eight.bitrateIndex = 3;
        eight.tableGroup = 1;
        eight.subbands = 8;

        Spec twelve = new Spec();
        twelve.frequencyIndex = 2; // 32 kHz
        twelve.bitrateIndex = 3;
        twelve.tableGroup = 1;
        twelve.subbands = 12;

        Spec twentySeven = MpegFixture.stereo44();

        Spec thirty = new Spec();
        thirty.mode = MpegFixture.MONO;
        thirty.bitrateIndex = 12;
        thirty.subbands = 30;
        thirty.tableGroup = 0;

        Spec thirtyTwo = MpegFixture.layer1Stereo();

        for (Spec s : new Spec[]{eight, twelve, twentySeven, thirty, thirtyTwo}) {
            int plain = decodedBytes(MpegFixture.stream(s, 3), null);
            assertEquals(plain, decodedBytes(MpegFixture.stream(s, 3), eq), "subbands " + s.subbands);
        }
    }

    @Test
    void badEqualizerSettingsFallBackToFlat() throws Exception {
        byte[] data = MpegFixture.stream(MpegFixture.stereo44(), 3);

        assertEquals(decodedBytes(data, null), decodedBytes(data, "not an array"));
        assertEquals(decodedBytes(data, null), decodedBytes(data, new float[]{1f, 1f}));
    }

    @Test
    void damagedTagBeforeTheAudioIsSkippedByItsLength() throws Exception {
        byte[] garbage = new byte[40];
        byte[] payload = new byte[20];
        byte[] frame = new byte[10 + payload.length];
        System.arraycopy("TIT2".getBytes(StandardCharsets.US_ASCII), 0, frame, 0, 4);
        System.arraycopy(be32(payload.length), 0, frame, 4, 4);
        frame[8] = (byte) 0x00;
        frame[9] = (byte) 0x80; // compressed
        System.arraycopy(be32(10), 0, payload, 0, 4);
        java.util.Arrays.fill(payload, 4, 20, (byte) 0x55);
        System.arraycopy(payload, 0, frame, 10, payload.length);
        byte[] body = MpegFixture.concat(frame, garbage);
        byte[] tag = MpegFixture.concat("ID3".getBytes(StandardCharsets.US_ASCII), new byte[]{3, 0, 0}, syncsafe(body.length), body);

        int bytes = decodedBytes(MpegFixture.concat(tag, MpegFixture.stream(MpegFixture.stereo44(), 4)), null);

        assertEquals(4 * 1152 * 2 * 2, bytes);
    }

    @Test
    void unsupportedTagVersionFallsBackToTheAudio() throws Exception {
        byte[] tag = MpegFixture.concat("ID3".getBytes(StandardCharsets.US_ASCII), new byte[]{9, 0, 0}, syncsafe(0));

        int bytes = decodedBytes(MpegFixture.concat(tag, MpegFixture.stream(MpegFixture.stereo44(), 4)), null);

        assertTrue(bytes >= 3 * 1152 * 2 * 2);
    }

    @Test
    void freeFormatStreamIsDetected() throws Exception {
        Spec s = MpegFixture.stereo44();
        s.bitrateIndex = 0;
        s.forcedSize = 417;
        s.alloc[0][0] = 4;
        s.sample = i -> 9;

        int bytes = decodedBytes(MpegFixture.stream(s, 6), null);

        assertTrue(bytes > 0);
    }

    @Test
    void sampleRatesAndBitratesOfAllVersions() throws Exception {
        for (int freq = 0; freq < 3; freq++) {
            for (int version : new int[]{MpegFixture.MPEG1, MpegFixture.MPEG2, MpegFixture.MPEG25}) {
                Spec s = new Spec();
                s.version = version;
                s.frequencyIndex = freq;
                s.bitrateIndex = version == MpegFixture.MPEG1 ? 8 : 6;
                s.mode = MpegFixture.MONO;
                s.tableGroup = version == MpegFixture.MPEG1 ? (freq == 1 ? 0 : 0) : 2;
                s.subbands = version == MpegFixture.MPEG1 ? 27 : 30;
                int j = s.bitrateIndex;
                if (version == MpegFixture.MPEG1 && !(freq == 1 && j >= 3 || j >= 3 && j <= 5)) {
                    s.tableGroup = j >= 6 && freq != 1 ? 0 : 1;
                    s.subbands = j >= 6 && freq != 1 ? 30 : (freq != 2 && j <= 2 ? 8 : 12);
                }
                MediaInformation info;
                InputStream in = new BufferedInputStream(new ByteArrayInputStream(MpegFixture.stream(s, 3)));
                info = new MpxReader().readInformation(in, true);

                assertEquals(MpegFixture.frequency(s), info.get(AudioInformation.I_SAMPLE_RATE));
                assertEquals(MpegFixture.bitrate(s), info.get(MediaInformation.I_BITRATE));
            }
        }
    }
}
