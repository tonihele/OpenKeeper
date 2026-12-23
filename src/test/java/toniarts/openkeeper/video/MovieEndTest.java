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

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import javax.sound.sampled.SourceDataLine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.video.tgq.TgqFrame;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A movie shows all of its picture, and it ends also when the file is damaged
 */
class MovieEndTest {

    private static final int FRAME_MICROSECONDS = 40_000;

    private final CountDownLatch ended = new CountDownLatch(1);
    private final List<Integer> shown = new ArrayList<>();

    /**
     * The decoder is seconds ahead of the picture, so it is done long before
     * the last frames are due
     */
    @Test
    void lateFrameDoesNotEndThePictureOnceTheDecoderIsDone() throws Exception {
        TgqPlayer player = player(Path.of("movie.tgq"));
        Queue<TgqFrame> frames = get(player, "videoFrames");
        for (int i = 0; i < 6; i++) {
            frames.add(new TgqFrame(ByteBuffer.allocate(8), i));
        }

        // The sound is at frame 2 when the picture starts, and one frame further each time it is asked
        AtomicLong sound = new AtomicLong(2);
        set(player, "line", Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{SourceDataLine.class},
                (proxy, method, args) -> sound.getAndIncrement() * FRAME_MICROSECONDS));
        set(player, "decoderThread", new Thread());
        set(player, "bufferingComplete", true);

        videoPlayer(player).run();

        assertEquals(List.of(2, 3, 4, 5), shown);
    }

    @Test
    void movieWithoutAudioHeaderEnds(@TempDir Path folder) throws Exception {
        TgqPlayer player = player(Files.createFile(folder.resolve("empty.tgq")));

        player.play();

        assertTrue(ended.await(10, TimeUnit.SECONDS), "the movie ends");
    }

    private TgqPlayer player(Path file) {
        return new TgqPlayer(file) {
            @Override
            protected void onPlayingEnd() {
                ended.countDown();
            }

            @Override
            protected void onNewVideoFrame(TgqFrame frame) {
                shown.add(frame.getFrameIndex());
            }
        };
    }

    private static Runnable videoPlayer(TgqPlayer player) throws Exception {
        Constructor<?> constructor = Class.forName(TgqPlayer.class.getName() + "$VideoPlayer")
                .getDeclaredConstructor(TgqPlayer.class);
        constructor.setAccessible(true);
        return (Runnable) constructor.newInstance(player);
    }

    @SuppressWarnings("unchecked")
    private static <T> T get(TgqPlayer player, String name) throws Exception {
        return (T) field(name).get(player);
    }

    private static void set(TgqPlayer player, String name, Object value) throws Exception {
        field(name).set(player, value);
    }

    private static Field field(String name) throws Exception {
        Field field = TgqPlayer.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
