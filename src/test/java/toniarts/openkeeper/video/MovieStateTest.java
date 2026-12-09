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

import com.jme3.app.state.AppStateManager;
import com.jme3.asset.DesktopAssetManager;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.input.controls.ActionListener;
import com.jme3.input.dummy.DummyKeyInput;
import com.jme3.input.dummy.DummyMouseInput;
import com.jme3.renderer.Camera;
import com.jme3.renderer.ViewPort;
import com.jme3.system.AppSettings;
import com.jme3.system.JmeContext;
import java.io.FileNotFoundException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.Main;

import static org.junit.jupiter.api.Assertions.*;
import static toniarts.openkeeper.video.tgq.TgqFixture.*;

/**
 * Runs the movie state against an application that is only assembled, never
 * started: the input manager, view port, asset manager and context are
 * replaced with headless ones.
 */
class MovieStateTest {

    private static final class State extends MovieState {

        final CountDownLatch ended = new CountDownLatch(1);

        State(String movie) throws FileNotFoundException {
            super(movie);
        }

        @Override
        protected void onPlayingEnd() {
            ended.countDown();
        }
    }

    private Main app;

    private static void set(Object target, String name, Object value) throws Exception {
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.set(target, value);
                return;
            } catch (NoSuchFieldException ex) {
                // look in the super class
            }
        }
        throw new NoSuchFieldException(name);
    }

    /**
     * A movie that ends carries on on the render thread, which is the test thread here: run what it enqueues
     * while waiting for the end
     */
    private boolean awaitEnd(State state) throws Exception {
        java.util.Queue<?> tasks = (java.util.Queue<?>) taskQueue();
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < end) {
            Object task;
            while ((task = tasks.poll()) != null) {
                java.lang.reflect.Method invoke = task.getClass().getDeclaredMethod("invoke");
                invoke.setAccessible(true);
                invoke.invoke(task);
            }
            if (state.ended.await(50, TimeUnit.MILLISECONDS)) {
                return true;
            }
        }
        return false;
    }

    private Object taskQueue() throws Exception {
        Field f = com.jme3.app.LegacyApplication.class.getDeclaredField("taskQueue");
        f.setAccessible(true);
        return f.get(app);
    }

    @BeforeEach
    void createApplication() throws Exception {
        FakeMixerProvider.LINES.clear();
        System.setProperty("javax.sound.sampled.SourceDataLine", FakeMixerProvider.class.getName() + "#FakeMixer");
        Constructor<Main> constructor = Main.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        app = constructor.newInstance();
        JmeContext context = (JmeContext) Proxy.newProxyInstance(JmeContext.class.getClassLoader(), new Class<?>[]{JmeContext.class},
                (proxy, method, args) -> method.getName().equals("getSettings") ? new AppSettings(true) : null);
        set(app, "assetManager", new DesktopAssetManager(true));
        set(app, "context", context);
        set(app, "inputManager", new InputManager(new DummyMouseInput(), new DummyKeyInput(), null, null));
        set(app, "guiViewPort", new ViewPort("Gui", new Camera(1280, 720)));
    }

    @AfterEach
    void restore() {
        System.clearProperty("javax.sound.sampled.SourceDataLine");
    }

    private static Path movie(Path dir) throws Exception {
        Path movie = dir.resolve("movie.tgq");
        Files.write(movie, cat(
                chunk("SCHl", audioHeaderBody(0, 2, 7, 28)),
                chunk("SCDl", adpcmBody(0x11, 0x88, 0x11)),
                chunk("pIQT", videoFrame(16, 16, 10, macroblock(30, "")).array())));
        return movie;
    }

    @Test
    void movieMustExist(@TempDir Path dir) {
        assertThrows(FileNotFoundException.class, () -> new State(dir.resolve("none.tgq").toString()));
    }

    @Test
    @Timeout(30)
    void playsTheMovieAndDetachesItself(@TempDir Path dir) throws Exception {
        State state = new State(movie(dir).toString());
        AppStateManager manager = app.getStateManager();

        state.initialize(manager, app);

        assertTrue(state.isInitialized());
        assertEquals(1, app.getGuiNode().getQuantity(), "the movie screen is shown");
        assertEquals("MovieScreen", app.getGuiNode().getChild(0).getName());
        assertTrue(awaitEnd(state), "the movie ends");
        state.update(0.1f);
        state.cleanup();

        assertEquals(0, app.getGuiNode().getQuantity(), "the movie screen is removed");
    }

    @Test
    @Timeout(30)
    void skippingStopsThePlayback(@TempDir Path dir) throws Exception {
        State state = new State(movie(dir).toString());
        state.initialize(app.getStateManager(), app);
        InputManager input = app.getInputManager();

        ActionListener listener = null;
        for (Field f : MovieState.class.getDeclaredFields()) {
            if (f.getType() == ActionListener.class) {
                f.setAccessible(true);
                listener = (ActionListener) f.get(state);
            }
        }
        assertNotNull(listener);
        assertTrue(input.hasMapping("skip"));
        listener.onAction("other", false, 0);
        listener.onAction("skip", true, 0);
        listener.onAction("skip", false, 0);

        assertTrue(awaitEnd(state));
        state.cleanup();
        assertFalse(input.hasMapping("skip"));
    }

    @Test
    void cleanupWithoutPlayback(@TempDir Path dir) throws Exception {
        State state = new State(movie(dir).toString());
        set(state, "inputManager", app.getInputManager());
        set(state, "app", app);

        state.cleanup();
    }
}
