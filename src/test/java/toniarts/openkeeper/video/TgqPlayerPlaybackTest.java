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
package toniarts.openkeeper.video;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.video.FakeMixerProvider.FakeLine;
import toniarts.openkeeper.video.tgq.TgqFrame;

import static org.junit.jupiter.api.Assertions.*;
import static toniarts.openkeeper.video.tgq.TgqFixture.*;

/**
 * Plays synthetic movies through the real player threads with a fake sound line.
 */
class TgqPlayerPlaybackTest {

    private static final int AUDIO_FRAMES = 70;
    private static final int VIDEO_FRAMES = 3;

    private static final class Player extends TgqPlayer {

        final CountDownLatch ended = new CountDownLatch(1);
        final List<Integer> frames = new CopyOnWriteArrayList<>();

        Player(Path file) {
            super(file);
        }

        @Override
        protected void onPlayingEnd() {
            ended.countDown();
        }

        @Override
        protected void onNewVideoFrame(TgqFrame frame) {
            frames.add(frame.getFrameIndex());
        }
    }

    @BeforeEach
    void useTheFakeMixer() {
        FakeMixerProvider.LINES.clear();
        FakeMixerProvider.UNAVAILABLE.set(false);
        System.setProperty("javax.sound.sampled.SourceDataLine", FakeMixerProvider.class.getName() + "#FakeMixer");
    }

    @AfterEach
    void restore() {
        System.clearProperty("javax.sound.sampled.SourceDataLine");
        FakeMixerProvider.UNAVAILABLE.set(false);
        FakeMixerProvider.openDelay = 0;
    }

    private static Path movie(Path dir, int audioSampleByte) throws Exception {
        byte[][] parts = new byte[2 + AUDIO_FRAMES + VIDEO_FRAMES][];
        int n = 0;
        parts[n++] = chunk("SCHl", audioHeaderBody(0, 2, 7, 28 * AUDIO_FRAMES));
        parts[n++] = chunk("SCCl", bytes(AUDIO_FRAMES, 0, 0, 0));
        for (int i = 0; i < AUDIO_FRAMES; i++) {
            parts[n++] = chunk("SCDl", adpcmBody(0x11, 0x88, audioSampleByte));
        }
        for (int i = 0; i < VIDEO_FRAMES; i++) {
            parts[n++] = chunk("pIQT", videoFrame(16, 16, 10, macroblock(10 * (i + 1), "")).array());
        }
        Path movie = dir.resolve("movie.tgq");
        Files.write(movie, cat(parts));
        return movie;
    }

    private static short firstSample(FakeLine line) {
        return ByteBuffer.wrap(line.written.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).getShort();
    }

    @Test
    @Timeout(30)
    void volumeScalesTheAudio(@TempDir Path dir) throws Exception {
        Player player = new Player(movie(dir, 0x11));
        player.setVolume(0.5f);

        player.play();

        assertTrue(player.ended.await(20, TimeUnit.SECONDS));
        assertEquals(8, firstSample(FakeMixerProvider.LINES.get(0)));
    }

    @Test
    @Timeout(30)
    void stoppingWhilePlayingEndsThePlayback(@TempDir Path dir) throws Exception {
        Player player = new Player(movie(dir, 0x11));

        player.play();
        player.stop();

        assertTrue(player.ended.await(20, TimeUnit.SECONDS));
    }

    @Test
    @Timeout(30)
    void missingAudioLineEndsThePlayback(@TempDir Path dir) throws Exception {
        FakeMixerProvider.UNAVAILABLE.set(true);
        Player player = new Player(movie(dir, 0x11));

        player.play();

        assertTrue(player.ended.await(20, TimeUnit.SECONDS));
        assertTrue(FakeMixerProvider.LINES.isEmpty());
        assertTrue(player.frames.isEmpty());
    }
}
