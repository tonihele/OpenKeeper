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
package toniarts.openkeeper.audio.plugins;

import com.jme3.asset.AssetInfo;
import com.jme3.asset.AssetLoadException;
import com.jme3.asset.AssetManager;
import com.jme3.asset.DesktopAssetManager;
import com.jme3.audio.AudioBuffer;
import com.jme3.audio.AudioKey;
import com.jme3.audio.AudioStream;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.audio.plugins.converter.MpegToWav;
import toniarts.openkeeper.audio.plugins.decoder.MpegFixtureAccess;

import static org.junit.jupiter.api.Assertions.*;

class MP2LoaderTest {

    private static AssetInfo info(byte[] data, boolean stream) {
        AssetManager manager = new DesktopAssetManager(true);
        return new AssetInfo(manager, new AudioKey("test.mp2", stream)) {
            @Override
            public InputStream openStream() {
                return new ByteArrayInputStream(data);
            }
        };
    }

    @Test
    void loadsABufferedSound() throws Exception {
        Object result = new MP2Loader().load(info(MpegFixtureAccess.stereoStream(4), false));

        AudioBuffer buffer = assertInstanceOf(AudioBuffer.class, result);
        assertEquals(2, buffer.getChannels());
        assertEquals(44100, buffer.getSampleRate());
        assertEquals(16, buffer.getBitsPerSample());
        assertEquals(4 * 1152 * 2 * 2, buffer.getData().limit());
    }

    @Test
    void loadsAStreamedSound() throws Exception {
        Object result = new MP2Loader().load(info(MpegFixtureAccess.stereoStream(4), true));

        AudioStream stream = assertInstanceOf(AudioStream.class, result);
        assertEquals(2, stream.getChannels());
        assertEquals(44100, stream.getSampleRate());
        byte[] buf = new byte[4096];
        int total = 0;
        int n;
        while ((n = stream.readSamples(buf)) > -1) {
            total += n;
        }
        assertEquals(4 * 1152 * 2 * 2, total);
        stream.close();
    }

    @Test
    void truncatedFileFailsTheLoad() {
        AudioKey key = new AudioKey("blank.mp2", false);
        AssetInfo info = new AssetInfo(null, key) {
            @Override
            public InputStream openStream() {
                return new ByteArrayInputStream(new byte[141]);
            }
        };

        assertThrows(AssetLoadException.class, () -> new MP2Loader().load(info));
    }

    @Test
    void unreadableDataFailsTheLoad() {
        assertThrows(AssetLoadException.class, () -> new MP2Loader().load(info(new byte[500], false)));
    }

    @Test
    void converterWritesAWavFile(@TempDir Path dir) throws Exception {
        Path in = dir.resolve("in.mp2");
        Path out = dir.resolve("out.wav");
        Files.write(in, MpegFixtureAccess.stereoStream(3));

        MpegToWav.main(new String[]{in.toString(), out.toString()});

        byte[] wav = Files.readAllBytes(out);
        assertEquals("RIFF", new String(wav, 0, 4));
        assertEquals("WAVE", new String(wav, 8, 4));
        assertEquals(44 + 3 * 1152 * 2 * 2, wav.length);
        assertEquals(44100, java.nio.ByteBuffer.wrap(wav).order(java.nio.ByteOrder.LITTLE_ENDIAN).getInt(24));
        assertEquals(2, java.nio.ByteBuffer.wrap(wav).order(java.nio.ByteOrder.LITTLE_ENDIAN).getShort(22));
    }

    @Test
    void converterReportsBadArguments(@TempDir Path dir) throws Exception {
        MpegToWav.main(new String[0]);
        MpegToWav.main(new String[]{dir.resolve("missing.mp2").toString(), dir.resolve("o.wav").toString()});
        Path bad = dir.resolve("bad.mp2");
        Files.write(bad, new byte[100]);
        MpegToWav.main(new String[]{bad.toString(), dir.resolve("o2.wav").toString()});
        assertFalse(Files.exists(dir.resolve("o.wav")));
    }
}
