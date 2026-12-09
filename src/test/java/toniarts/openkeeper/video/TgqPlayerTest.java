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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.video.tgq.TgqFrame;

import static org.junit.jupiter.api.Assertions.*;
import static toniarts.openkeeper.video.tgq.TgqFixture.*;

class TgqPlayerTest {

    private static final class Player extends TgqPlayer {

        final CountDownLatch ended = new CountDownLatch(1);
        final AtomicInteger endCount = new AtomicInteger();

        Player(Path file) {
            super(file);
        }

        @Override
        protected void onPlayingEnd() {
            endCount.incrementAndGet();
            ended.countDown();
        }

        @Override
        protected void onNewVideoFrame(TgqFrame frame) {
        }
    }

    @Test
    void reportsTheEndWhenTheMovieCannotBeRead(@TempDir Path dir) throws Exception {
        Player player = new Player(dir.resolve("missing.tgq"));

        player.play();

        assertTrue(player.ended.await(20, TimeUnit.SECONDS), "playback must end");
    }

    @Test
    void reportsTheEndWithoutAnAudioDevice(@TempDir Path dir) throws Exception {
        Path movie = dir.resolve("movie.tgq");
        Files.write(movie, cat(
                chunk("SCHl", audioHeaderBody(0, 2, 7, 28)),
                chunk("SCCl", bytes(1, 0, 0, 0)),
                chunk("SCDl", adpcmBody(0, 0x88, 0)),
                chunk("pIQT", videoFrame(16, 16, 10, macroblock(10, "")).array()),
                chunk("SCEl", new byte[0])));
        Player player = new Player(movie);
        player.setVolume(0.5f);

        player.play();
        player.stop();

        assertTrue(player.ended.await(20, TimeUnit.SECONDS));
        assertTrue(player.endCount.get() >= 1);
    }
}
