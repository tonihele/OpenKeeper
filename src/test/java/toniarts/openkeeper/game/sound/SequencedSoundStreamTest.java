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
package toniarts.openkeeper.game.sound;

import com.jme3.asset.AssetInfo;
import com.jme3.asset.AssetKey;
import com.jme3.asset.AssetManager;
import com.jme3.asset.AssetNotFoundException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.audio.plugins.decoder.MpegFixtureAccess;
import toniarts.openkeeper.tools.convert.AssetsConverter;
import toniarts.openkeeper.tools.convert.sound.BankMapFileEntry.BankFlag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The endless music and ambience stream: the sequencer picks the next segment, its MP2 clip is decoded and
 * mixed to the output channels, with silence when there is nothing to play.
 */
class SequencedSoundStreamTest {

    /** 4 MPEG frames of 1152 stereo samples */
    private static final int FRAMES = 4 * 1152;
    private static final byte[] CLIP = MpegFixtureAccess.stereoStream(4);

    private final List<String> opened = new ArrayList<>();

    private AssetManager assets(boolean broken) {
        return (AssetManager) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{AssetManager.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("locateAsset")) {
                        AssetKey<?> key = (AssetKey<?>) args[0];
                        opened.add(key.getName());
                        if (broken) {
                            throw new AssetNotFoundException(key.getName());
                        }
                        return new AssetInfo((AssetManager) proxy, key) {
                            @Override
                            public InputStream openStream() {
                                return new ByteArrayInputStream(CLIP);
                            }
                        };
                    }
                    return null;
                });
    }

    private static SoundSequencer sequencer(int volume, int pcmBytes) {
        SoundArchive archive = new SoundArchive("Music", EnumSet.of(BankFlag.RESIDENT), null, List.of("seg.mp2"),
                pcmBytes > 0 ? List.of(pcmBytes) : List.of());
        return looping(volume, new SoundSample(1, 100, 1000, 1, archive));
    }

    /** The start group links to the segment, which links to itself, so the segment is played again and again */
    private static SoundSequencer looping(int volume, SoundSample sample) {
        SoundLink toSegment = new SoundLink(2, 0, 100);
        SoundLink again = new SoundLink(2, 0, 100);
        SoundEventGroup start = new SoundEventGroup(100, 100, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0f, List.of(), List.of(toSegment));
        SoundEventGroup segment = new SoundEventGroup(volume, volume, 0, 0, 0, 0, 0, 0, 0, 0, 100, 0f, List.of(sample), List.of(again));
        toSegment.setTarget(segment);
        again.setTarget(segment);
        return new SoundSequencer(List.of(start, segment));
    }

    private static SoundSequencer silentSequencer() {
        return looping(100, new SoundSample(1, 100, 1000, 1, null));
    }

    private static int readFully(InputStream in, byte[] b) throws IOException {
        int total = 0;
        while (total < b.length) {
            int n = in.read(b, total, b.length - total);
            if (n <= 0) {
                break;
            }
            total += n;
        }
        return total;
    }

    private static boolean anyNonZero(byte[] b, int from, int to) {
        for (int i = from; i < to; i++) {
            if (b[i] != 0) {
                return true;
            }
        }
        return false;
    }

    @Test
    void segmentsAreDecodedOneAfterTheOther() throws IOException {
        SequencedSoundStream stream = new SequencedSoundStream(assets(false), sequencer(100, 0), () -> 0, 2);

        // Two clips worth of stereo frames
        byte[] out = new byte[FRAMES * 4 * 2];
        assertEquals(out.length, readFully(stream, out));

        assertTrue(anyNonZero(out, 0, FRAMES * 4));
        assertTrue(anyNonZero(out, FRAMES * 4, out.length));
        assertEquals(2, opened.size(), "the second segment opened after the first ended");
        assertEquals(AssetsConverter.SOUNDS_FOLDER + "/Music/seg.mp2", opened.get(0));

        stream.close();
        assertEquals(-1, stream.read(out, 0, out.length));
        assertEquals(-1, stream.read());
    }

    @Test
    void monoOutputMixesTheChannels() throws IOException {
        SequencedSoundStream stream = new SequencedSoundStream(assets(false), sequencer(50, 0), () -> 0, 1);

        byte[] out = new byte[1024];
        assertEquals(out.length, readFully(stream, out));
        assertTrue(anyNonZero(out, 0, out.length));
        assertTrue(stream.read() >= 0);
        stream.close();
    }

    @Test
    void theArchiveLengthKeepsTheTiming() throws IOException {
        // The archive says the clip is twice as long as its data: the rest is silence before the next segment
        SequencedSoundStream longer = new SequencedSoundStream(assets(false), sequencer(100, FRAMES * 4 * 2), () -> 0, 2);
        byte[] out = new byte[FRAMES * 4 * 2];
        assertEquals(out.length, readFully(longer, out));
        assertTrue(anyNonZero(out, 0, FRAMES * 4));
        assertTrue(!anyNonZero(out, FRAMES * 4 + 64, out.length), "padded with silence");
        assertEquals(1, opened.size());

        // ...or that it is shorter, then only that much is played
        opened.clear();
        SequencedSoundStream shorter = new SequencedSoundStream(assets(false), sequencer(100, 1152 * 4), () -> 0, 2);
        byte[] part = new byte[1152 * 4 * 3];
        assertEquals(part.length, readFully(shorter, part));
        assertEquals(3, opened.size(), "each segment ends after one frame");
    }

    @Test
    void nothingToPlayIsSilence() throws IOException {
        SequencedSoundStream stream = new SequencedSoundStream(assets(false), silentSequencer(), () -> 0, 2);

        byte[] out = new byte[4000];
        assertEquals(0, stream.read(out, 0, 3), "less than a frame");
        assertEquals(out.length, readFully(stream, out));
        assertTrue(!anyNonZero(out, 0, out.length));
        assertEquals(List.of(), opened);
    }

    @Test
    void aBrokenClipIsSkippedWithSilence() throws IOException {
        SequencedSoundStream stream = new SequencedSoundStream(assets(true), sequencer(100, 0), () -> 0, 2);

        // A second of silence follows the failed clip
        byte[] out = new byte[SequencedSoundStream.SAMPLE_RATE * 4];
        assertEquals(out.length, readFully(stream, out));
        assertTrue(!anyNonZero(out, 0, out.length));
        assertEquals(1, opened.size());
    }
}
