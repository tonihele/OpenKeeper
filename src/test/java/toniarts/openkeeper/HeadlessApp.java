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
package toniarts.openkeeper;

import com.jme3.asset.AssetInfo;
import com.jme3.asset.AssetKey;
import com.jme3.asset.AssetLoader;
import com.jme3.asset.AssetLocator;
import com.jme3.asset.AssetManager;
import com.jme3.asset.DesktopAssetManager;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import toniarts.openkeeper.cinematics.CameraSweepData;
import toniarts.openkeeper.cinematics.CameraSweepDataEntry;
import toniarts.openkeeper.cinematics.CameraSweepDataLoader;
import com.jme3.audio.Listener;
import com.jme3.input.InputManager;
import com.jme3.input.dummy.DummyKeyInput;
import com.jme3.input.dummy.DummyMouseInput;
import com.jme3.niftygui.NiftyJmeDisplay;
import com.jme3.renderer.Camera;
import com.jme3.renderer.ViewPort;
import com.jme3.system.AppSettings;
import com.jme3.system.JmeContext;
import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.spi.time.impl.AccurateTimeProvider;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.Enumeration;
import java.util.ResourceBundle;
import toniarts.openkeeper.utils.Utils;

/**
 * An OpenKeeper application that is only assembled, never started: no window,
 * no OpenGL and no sound device. The input manager, the view ports, the asset
 * manager and the context are headless ones, and Nifty runs on a render device
 * that draws nothing, so the real screen XMLs and their controllers can be
 * driven in the tests.
 * <p>
 * The texts of the game come from its converted assets, which the tests don't
 * have. Every text bundle here answers with the key itself.
 */
public final class HeadlessApp implements AutoCloseable {

    public static final int WIDTH = 1280;
    public static final int HEIGHT = 720;

    private final Main app;
    private final Nifty nifty;
    private final ResourceBundle originalTexts;

    public HeadlessApp() {
        try {
            Constructor<Main> constructor = Main.class.getDeclaredConstructor();
            constructor.setAccessible(true);
            app = constructor.newInstance();
            // The size is a part of the setup, the defaults of the settings change with jME
            AppSettings settings = new AppSettings(true);
            settings.setResolution(WIDTH, HEIGHT);
            JmeContext context = proxy(JmeContext.class, (method, args) -> switch (method.getName()) {
                case "getSettings" -> settings;
                case "isCreated", "isRenderable" -> false;
                default -> defaultValue(method.getReturnType());
            });
            set(app, "assetManager", new DesktopAssetManager(true));
            set(app, "context", context);
            DummyMouseInput mouse = new DummyMouseInput();
            mouse.initialize();
            DummyKeyInput keys = new DummyKeyInput();
            keys.initialize();
            set(app, "inputManager", new InputManager(mouse, keys, null, null));
            Camera cam = new Camera(WIDTH, HEIGHT);
            set(app, "cam", cam);
            set(app, "viewPort", new ViewPort("Default", cam));
            set(app, "guiViewPort", new ViewPort("Gui", new Camera(WIDTH, HEIGHT)));
            set(app, "listener", new Listener());

            // The default states of a simple application (statistics, fly camera, debug keys...) need a
            // renderer, none of them is a part of the game
            for (String states : new String[]{"initializing", "states", "terminating"}) {
                Object list = get(com.jme3.app.state.AppStateManager.class, app.getStateManager(), states);
                if (list instanceof java.util.Collection<?> collection) {
                    collection.clear();
                }
            }

            nifty = new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class),
                    new AccurateTimeProvider());
            for (String bundle : new String[]{"menu", "speech", "level", "mpd1", "mpd2", "mpd3", "mpd4", "mpd5", "mpd6"}) {
                nifty.addResourceBundle(bundle, keyEchoBundle());
            }
            NiftyJmeDisplay display = new NiftyJmeDisplay();
            set(display, "nifty", nifty);
            set(app, "niftyDisplay", display);

            originalTexts = (ResourceBundle) get(Utils.class, null, "bundle");
            set(Utils.class, null, "bundle", keyEchoBundle());
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Can not assemble the headless application", ex);
        }
    }

    public Main app() {
        return app;
    }

    /**
     * Every camera sweep of the game ({@code Paths/*.csd}) is a short synthetic
     * one here, so the cinematic transitions run without the game files
     *
     * @return this
     */
    public HeadlessApp withCameraSweeps() {
        app.getAssetManager().registerLocator("/", CameraSweepLocator.class);
        app.getAssetManager().registerLoader(CameraSweepLoader.class, CameraSweepDataLoader.FILE_EXTENSION);
        return this;
    }

    /**
     * Every texture of the game that is not in the assets is a 1x1 white
     * image here, like the loading screens that are converted from the game
     * files
     *
     * @return this
     */
    public HeadlessApp withPlaceholderTextures() {
        app.getAssetManager().registerLocator("/", PlaceholderTextureLocator.class);
        return this;
    }

    /**
     * Finds a 1x1 white PNG for any image
     */
    public static final class PlaceholderTextureLocator implements AssetLocator {

        private static final byte[] PNG = png();

        private static byte[] png() {
            try {
                java.awt.image.BufferedImage image = new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                image.setRGB(0, 0, 0xFFFFFFFF);
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                javax.imageio.ImageIO.write(image, "png", out);
                return out.toByteArray();
            } catch (java.io.IOException ex) {
                throw new IllegalStateException(ex);
            }
        }

        @Override
        public void setRootPath(String rootPath) {
            // Nothing is read from the disk
        }

        @Override
        public AssetInfo locate(AssetManager manager, AssetKey key) {
            String name = key.getName().toLowerCase(java.util.Locale.ROOT);
            if (!name.endsWith(".png")) {
                return null;
            }
            return new AssetInfo(manager, key) {
                @Override
                public InputStream openStream() {
                    return new ByteArrayInputStream(PNG);
                }
            };
        }
    }

    /**
     * Finds any camera sweep, the content comes from {@link CameraSweepLoader}
     */
    public static final class CameraSweepLocator implements AssetLocator {

        @Override
        public void setRootPath(String rootPath) {
            // Nothing is read from the disk
        }

        @Override
        public AssetInfo locate(AssetManager manager, AssetKey key) {
            if (!key.getName().endsWith("." + CameraSweepDataLoader.FILE_EXTENSION)) {
                return null;
            }
            return new AssetInfo(manager, key) {
                @Override
                public InputStream openStream() {
                    return new ByteArrayInputStream(new byte[0]);
                }
            };
        }
    }

    /**
     * A camera sweep of three points that rises from the start location
     */
    public static final class CameraSweepLoader implements AssetLoader {

        @Override
        public Object load(AssetInfo assetInfo) {
            List<CameraSweepDataEntry> entries = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                entries.add(new CameraSweepDataEntry(new Vector3f(0, i, -i), new Quaternion(), 45f, 0.1f));
            }
            return new CameraSweepData(entries);
        }
    }

    public Nifty nifty() {
        return nifty;
    }

    /**
     * Loads a screen XML of the game from the assets (for example
     * {@code Interface/MainMenu.xml}) without starting any of its screens
     *
     * @param file the XML file
     * @return the Nifty
     */
    public Nifty load(String file) {
        nifty.fromXmlWithoutStartScreen(file);
        return nifty;
    }

    /**
     * Shows the given screen and lets Nifty run its start effects
     *
     * @param screen the screen id
     */
    public void goToScreen(String screen) {
        nifty.gotoScreen(screen);
        update();
    }

    /**
     * Runs one Nifty frame and the queued application tasks
     */
    public void update() {
        nifty.update();
        nifty.update();
        runQueuedTasks();
    }

    /**
     * Runs what was enqueued to the application, the render thread here is the
     * test thread
     */
    public void runQueuedTasks() {
        try {
            Object queue = get(com.jme3.app.LegacyApplication.class, app, "taskQueue");
            java.util.Queue<?> tasks = (java.util.Queue<?>) queue;
            Object task;
            while ((task = tasks.poll()) != null) {
                java.lang.reflect.Method invoke = task.getClass().getDeclaredMethod("invoke");
                invoke.setAccessible(true);
                invoke.invoke(task);
            }
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Override
    public void close() {
        // Nifty keeps its subscribers in one event bus for the whole JVM, the closed game would stay
        // in memory through them. Only one headless application is open at a time
        org.bushe.swing.event.EventService events = nifty.getEventService();
        if (events instanceof org.bushe.swing.event.ThreadSafeEventService service) {
            service.clearAllSubscribers();
            service.clearCache();
        }
        try {
            set(Utils.class, null, "bundle", originalTexts);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /**
     * A text bundle that has every key, the text is the key itself
     *
     * @return the bundle
     */
    public static ResourceBundle keyEchoBundle() {
        return new ResourceBundle() {
            @Override
            protected Object handleGetObject(String key) {
                return key;
            }

            @Override
            public Enumeration<String> getKeys() {
                return Collections.emptyEnumeration();
            }

            @Override
            public boolean containsKey(String key) {
                return true;
            }
        };
    }

    /**
     * Stubs an interface, the methods return the default values (and stubs for
     * interfaces). Render devices and images are 1280x720 and 64x64 in size.
     *
     * @param <T> the type
     * @param type the interface
     * @return the stub
     */
    @SuppressWarnings("unchecked")
    public static <T> T stub(Class<T> type) {
        return proxy(type, (method, args) -> {
            if (method.getReturnType() == int.class) {
                if (method.getName().equals("getWidth")) {
                    return type == RenderDevice.class ? WIDTH : 64;
                }
                if (method.getName().equals("getHeight")) {
                    return type == RenderDevice.class ? HEIGHT : 64;
                }
            }
            if (method.getReturnType() == java.util.EnumMap.class && method.getName().equals("getLimits")) {
                // jME 3.10: the RenderManager reads the limits of the renderer when it is created
                return new java.util.EnumMap<>(com.jme3.renderer.Limits.class);
            }
            if (method.getReturnType().isInterface()) {
                return stub(method.getReturnType());
            }
            return defaultValue(method.getReturnType());
        });
    }

    /**
     * What a call to a proxied interface does
     */
    @FunctionalInterface
    public interface Handler {

        Object invoke(java.lang.reflect.Method method, Object[] args);
    }

    @SuppressWarnings("unchecked")
    public static <T> T proxy(Class<T> type, Handler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "equals":
                    if (method.getParameterCount() == 1) {
                        return proxy == args[0];
                    }
                    break;
                case "hashCode":
                    if (method.getParameterCount() == 0) {
                        return System.identityHashCode(proxy);
                    }
                    break;
                case "toString":
                    if (method.getParameterCount() == 0) {
                        return type.getSimpleName() + " stub";
                    }
                    break;
                default:
                    break;
            }
            return handler.invoke(method, args);
        });
    }

    public static Object defaultValue(Class<?> type) {
        if (type == boolean.class) {
            return false;
        }
        if (type == int.class || type == short.class || type == byte.class) {
            return type == int.class ? (Object) 0 : type == short.class ? (Object) (short) 0 : (Object) (byte) 0;
        }
        if (type == long.class) {
            return 0L;
        }
        if (type == float.class) {
            return 0f;
        }
        if (type == double.class) {
            return 0d;
        }
        if (type == char.class) {
            return '\0';
        }
        return null;
    }

    public static void set(Object target, String name, Object value) throws ReflectiveOperationException {
        set(target.getClass(), target, name, value);
    }

    public static void set(Class<?> type, Object target, String name, Object value) throws ReflectiveOperationException {
        field(type, name).set(target, value);
    }

    public static Object get(Object target, String name) throws ReflectiveOperationException {
        return get(target.getClass(), target, name);
    }

    public static Object get(Class<?> type, Object target, String name) throws ReflectiveOperationException {
        return field(type, name).get(target);
    }

    private static Field field(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ex) {
                // look in the super class
            }
        }
        throw new NoSuchFieldException(name);
    }
}
