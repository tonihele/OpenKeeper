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
 * End to end tests for the MPEG layer I/II reader and decoder using
 * synthetic streams.
 */
class MpxDecodeTest {

    private static InputStream in(byte[] data) {
        return new BufferedInputStream(new ByteArrayInputStream(data));
    }

    private static byte[] decodeAll(Decoder decoder) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = decoder.read(buf)) > -1) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static short[] shorts(byte[] pcm) {
        short[] s = new short[pcm.length / 2];
        for (int i = 0; i < s.length; i++) {
            s[i] = (short) (pcm[2 * i] & 0xFF | (pcm[2 * i + 1] & 0xFF) << 8);
        }
        return s;
    }

    private static Spec tone(Spec s) {
        s.alloc[0][0] = 4;
        s.alloc[1][0] = 4;
        s.sample = i -> i % 2 == 0 ? 14 : 1;
        return s;
    }

    @Test
    void readsStereoLayer2Information() throws Exception {
        InputStream in = in(MpegFixture.stream(MpegFixture.stereo44(), 4));

        MpxReader reader = new MpxReader();
        MediaInformation info = reader.readInformation(in, true);

        assertEquals(44100, info.get(AudioInformation.I_SAMPLE_RATE));
        assertEquals(2, info.get(AudioInformation.I_CHANNEL_NUMBER));
        assertEquals(128000, info.get(MediaInformation.I_BITRATE));
        assertEquals("Mpeg1-Layer2", info.get(MediaInformation.S_MEDIA_FORMAT));
        assertEquals("MP2", info.get(MediaInformation.S_MEDIA_FILE_FORMAT));
        assertEquals("Stereo", info.get(AudioInformation.S_MULTI_CHANNEL_MODE));
        assertEquals(true, info.get(MediaInformation.B_AUDIO));
        assertEquals(2, reader.getLayer());
        assertEquals(1, reader.getVersion());
    }

    @Test
    void silentFramesDecodeToSilence() throws Exception {
        InputStream in = in(MpegFixture.stream(MpegFixture.stereo44(), 4));
        MpxReader reader = new MpxReader();
        reader.readInformation(in, true);
        Decoder decoder = reader.getDecoder(in, true);

        byte[] pcm = decodeAll(decoder);

        assertEquals(4 * 1152 * 2 * 2, pcm.length);
        for (byte b : pcm) {
            assertEquals(0, b);
        }
    }

    @Test
    void toneFramesDecodeToNonSilence() throws Exception {
        InputStream in = in(MpegFixture.stream(tone(MpegFixture.stereo44()), 4));
        MpxReader reader = new MpxReader();
        reader.readInformation(in, true);
        Decoder decoder = reader.getDecoder(in, true);

        short[] pcm = shorts(decodeAll(decoder));

        assertEquals(4 * 1152 * 2, pcm.length);
        int max = 0;
        for (short s : pcm) {
            max = Math.max(max, Math.abs(s));
        }
        assertTrue(max > 100, "expected audible samples, max was " + max);
    }
}
