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

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Line;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.spi.MixerProvider;

/**
 * A mixer without a sound card for the tests: its source lines keep what is
 * written to them and report a playback position that moves by a fixed step
 * each time it is asked, so the video follows the audio clock quickly. It is
 * registered as a service for the tests only.
 */
public final class FakeMixerProvider extends MixerProvider {

    /** Microseconds the clock of a line moves forward with every position query. */
    static final long CLOCK_STEP = 20_000;

    static final Mixer.Info INFO = new Mixer.Info("FakeMixer", "test", "silent mixer for tests", "1") {
    };
    static final List<FakeLine> LINES = new CopyOnWriteArrayList<>();
    /** When set, the mixer reports that it cannot play anything. */
    static final AtomicBoolean UNAVAILABLE = new AtomicBoolean();
    /** Milliseconds getting a line takes, a real sound card is not instant. */
    static volatile long openDelay;

    /** Recorded state of one opened line. */
    static final class FakeLine {

        final ByteArrayOutputStream written = new ByteArrayOutputStream();
        volatile AudioFormat format;
        volatile boolean open;
        volatile boolean started;
        volatile boolean closed;
        volatile boolean drained;
        private long position;

        synchronized long nextPosition() {
            position += CLOCK_STEP;
            return position;
        }
    }

    private final Mixer mixer = (Mixer) Proxy.newProxyInstance(Mixer.class.getClassLoader(), new Class<?>[]{Mixer.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "getMixerInfo" ->
                    INFO;
                case "isLineSupported" ->
                    !UNAVAILABLE.get() && args[0] instanceof DataLine.Info info && SourceDataLine.class.equals(info.getLineClass());
                case "getLine" -> {
                    Thread.sleep(openDelay);
                    yield newLine();
                }
                case "getMaxLines" ->
                    -1;
                case "getSourceLineInfo", "getTargetLineInfo" ->
                    method.getReturnType().isArray() ? new Line.Info[0] : null;
                case "getSourceLines", "getTargetLines" ->
                    new Line[0];
                case "isSynchronizationSupported" ->
                    false;
                case "toString" ->
                    "FakeMixer";
                case "hashCode" ->
                    System.identityHashCode(proxy);
                case "equals" ->
                    proxy == args[0];
                default ->
                    null;
            });

    private static SourceDataLine newLine() {
        FakeLine state = new FakeLine();
        LINES.add(state);
        return (SourceDataLine) Proxy.newProxyInstance(SourceDataLine.class.getClassLoader(), new Class<?>[]{SourceDataLine.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "open" -> {
                        state.format = (AudioFormat) args[0];
                        state.open = true;
                        yield null;
                    }
                    case "start" -> {
                        state.started = true;
                        yield null;
                    }
                    case "write" -> {
                        Thread.sleep(10); // a real line takes time to play what was written
                        state.written.write((byte[]) args[0], (Integer) args[1], (Integer) args[2]);
                        yield args[2];
                    }
                    case "available" ->
                        1 << 20;
                    case "getMicrosecondPosition" ->
                        state.nextPosition();
                    case "drain" -> {
                        state.drained = true;
                        yield null;
                    }
                    case "close" -> {
                        state.open = false;
                        state.closed = true;
                        yield null;
                    }
                    case "isOpen" ->
                        state.open;
                    case "isRunning", "isActive" ->
                        state.started && !state.closed;
                    case "getFormat" ->
                        state.format;
                    case "getFramePosition", "getLongFramePosition", "getBufferSize" ->
                        0;
                    case "getLevel" ->
                        0f;
                    case "toString" ->
                        "FakeSourceDataLine";
                    case "hashCode" ->
                        System.identityHashCode(proxy);
                    case "equals" ->
                        proxy == args[0];
                    default ->
                        null;
                });
    }

    @Override
    public Mixer.Info[] getMixerInfo() {
        return new Mixer.Info[]{INFO};
    }

    @Override
    public Mixer getMixer(Mixer.Info info) {
        if (INFO.equals(info)) {
            return mixer;
        }
        throw new IllegalArgumentException("Unknown mixer " + info);
    }
}
