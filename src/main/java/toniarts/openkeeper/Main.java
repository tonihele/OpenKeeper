/*
 * Copyright (C) 2014-2015 OpenKeeper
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

import com.jme3.app.DebugKeysAppState;
import com.jme3.app.DetailedProfilerState;
import com.jme3.app.SimpleApplication;
import com.jme3.app.StatsAppState;
import com.jme3.app.state.ScreenshotAppState;
import com.jme3.app.state.VideoRecorderAppState;
import com.jme3.asset.AssetEventListener;
import com.jme3.asset.AssetKey;
import com.jme3.asset.AssetManager;
import com.jme3.asset.TextureKey;
import com.jme3.asset.plugins.FileLocator;
import com.jme3.light.AmbientLight;
import com.jme3.math.ColorRGBA;
import com.jme3.niftygui.NiftyJmeDisplay;
import com.jme3.post.FilterPostProcessor;
import com.jme3.post.ssao.SSAOFilter;
import com.jme3.post.filters.TranslucentBucketFilter;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.opengl.GLRenderer;
import com.jme3.system.AppSettings;
import com.jme3.system.lwjgl.LwjglWindow;
import com.jme3.system.JmeSystem;
import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.render.batch.BatchRenderConfiguration;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.lang.management.ManagementFactory;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Queue;
import java.util.ResourceBundle;
import javax.imageio.ImageIO;
import javax.swing.JFrame;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.opengl.*;
import toniarts.openkeeper.audio.plugins.MP2Loader;
import toniarts.openkeeper.cinematics.CameraSweepDataLoader;
import toniarts.openkeeper.game.data.Settings;
import toniarts.openkeeper.game.sound.AudioOutput;
import toniarts.openkeeper.game.sound.AudioOutputMode;
import toniarts.openkeeper.game.sound.SoundCategory;
import toniarts.openkeeper.game.sound.GlobalCategory;
import toniarts.openkeeper.game.sound.SoundManager;
 import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.PlayerCameraState;
import toniarts.openkeeper.game.state.MainMenuState;
import toniarts.openkeeper.game.state.SoundState;
import toniarts.openkeeper.game.state.loading.TitleScreenState;
import toniarts.openkeeper.game.state.session.LocalGameSession;
import toniarts.openkeeper.gui.nifty.jme.HdImageNiftyJmeDisplay;
import toniarts.openkeeper.setup.DKConverter;
import toniarts.openkeeper.setup.DKFolderSelector;
import toniarts.openkeeper.setup.IFrameClosingBehavior;
import toniarts.openkeeper.tools.convert.AssetsConverter;
import toniarts.openkeeper.utils.PathUtils;
import toniarts.openkeeper.utils.SettingUtils;
import toniarts.openkeeper.utils.Utils;
import toniarts.openkeeper.video.MovieState;

/**
 * Main entry point of OpenKeeper
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class Main extends SimpleApplication {

    private static final Logger logger = System.getLogger(Main.class.getName());
    
    private static boolean folderOk = false;
    private static boolean conversionOk = false;
    public static final String VERSION = "*ALPHA*";
    public static final String TITLE = "OpenKeeper";
    private static final String USER_HOME_FOLDER = System.getProperty("user.home").concat(File.separator).concat(".").concat(TITLE).concat(File.separator);
    private static final String SCREENSHOTS_FOLDER = USER_HOME_FOLDER.concat("SCRSHOTS").concat(File.separator);
    private static final Object LOCK = new Object();
    private static Map<String, String> params;
    private static boolean debug;

    private NiftyJmeDisplay niftyDisplay;
    private byte[] gameUiXml;

    private Main() {
        super(new StatsAppState(), new DebugKeysAppState());
    }

    public static void main(String[] args) throws InvocationTargetException, InterruptedException {

        // Create main application instance
        parseArguments(args);
        debug = params.containsKey("debug");

        // set a better logging format
        System.setProperty("java.util.logging.SimpleFormatter.format", "%1$tF %1$tT %4$s %2$s - %5$s%6$s%n");
        suppressMissingAssetWarnings();

        // macOS spawns a child JVM without -XstartOnFirstThread to run the Swing setup dialogs
        if (params.containsKey("setuponly")) {
            boolean ok = needsChildSetupProcess() ? runSetupInChildProcess() : runSetupDialogs();
            System.exit(ok ? 0 : 1);
            return;
        }

        final Main app = new Main();
        app.setPauseOnLostFocus(false);

        // Read settings and convert resources if needed
        app.showSettings = false;
        initSettings(app);
        if (debug)
            app.settings.putBoolean("RendererDebug", true); // create a debug GL context

        // Finally start it if everything went ok
        if (checkSetup(app)) {
            app.start();
        } else {
            logger.log(Level.WARNING, "Application setup not complete!!");
        }
    }

    private static void suppressMissingAssetWarnings() {
        java.util.logging.Logger assetManagerLogger = java.util.logging.Logger.getLogger(AssetManager.class.getName());
        java.util.logging.Filter existingFilter = assetManagerLogger.getFilter();
        assetManagerLogger.setFilter(record -> !"Cannot locate resource: {0}".equals(record.getMessage())
                && (existingFilter == null || existingFilter.isLoggable(record)));
    }

    /**
     * Parse application parameters
     *
     * @param args the arguments list
     */
    private static void parseArguments(String[] args) {
        params = HashMap.newHashMap(args.length);

        // Go through the params
        int i = 0;
        while (i < args.length) {

            // Skip values etc
            if (!args[i].startsWith("-")) {
                i++;
                continue;
            }

            // If the next parameter doesn't have a "-", it is the value for the param
            String value = null;
            if (i + 1 < args.length && !args[i + 1].startsWith("-")) {
                value = args[i + 1];
            }

            // Add it
            params.put(args[i].substring(1).toLowerCase(), value);

            i++;
        }
    }

    /**
     * Check that we have all we need to run this app
     *
     * @param app the app (we need asset managers etc.)
     * @return true if the app is ok for running!
     * @throws InterruptedException lots of threads waiting
     */
    private static boolean checkSetup(final Main app) throws InterruptedException {
        boolean needsFolder = !PathUtils.checkDkFolder(getDkIIFolder());
        boolean needsConversion = needsFolder || AssetsConverter.isConversionNeeded(Main.getSettings());
        if (!needsFolder && !needsConversion) {
            folderOk = true;
            conversionOk = true;
            return true;
        }

        // On macOS the main process runs with -XstartOnFirstThread for GLFW/LWJGL3,
        // which deadlocks AWT/Swing. Run the setup dialogs in a child JVM without it.
        if (needsChildSetupProcess()) {
            if (!runSetupInChildProcess()) {
                return false;
            }
            SettingUtils.getInstance().reloadSettings();
            folderOk = PathUtils.checkDkFolder(getDkIIFolder());
            conversionOk = folderOk && !AssetsConverter.isConversionNeeded(Main.getSettings());
            return folderOk && conversionOk;
        }

        return runSetupDialogs();
    }

    private static boolean needsChildSetupProcess() {
        if (!Utils.isMac()) {
            return false;
        }
        if (Boolean.getBoolean("java.awt.headless")) {
            return true;
        }
        return ManagementFactory.getRuntimeMXBean().getInputArguments().contains("-XstartOnFirstThread");
    }

    private static boolean runSetupDialogs() throws InterruptedException {
        boolean saveSetup = false;

        // First and foremost, the folder
        if (!PathUtils.checkDkFolder(getDkIIFolder())) {
            logger.log(Level.INFO, "Dungeon Keeper II folder not found or valid! Prompting user!");
            saveSetup = true;

            // Let the user select
            setLookNFeel();
            DKFolderSelector frame = new DKFolderSelector() {
                @Override
                protected void continueOk(String path) {
                    PathUtils.setDKIIFolder(PathUtils.fixFilePath(path));
                    folderOk = true;
                }
            };
            openFrameAndWait(frame);
        } else {
            folderOk = true;
        }

        // If the folder is ok, check the conversion
        if (folderOk && (AssetsConverter.isConversionNeeded(Main.getSettings()))) {
            logger.log(Level.INFO, "Need to convert the assets!");
            saveSetup = true;

            // Convert
            setLookNFeel();
            AssetManager assetManager = JmeSystem.newAssetManager(
                    Thread.currentThread().getContextClassLoader()
                            .getResource("com/jme3/asset/Desktop.cfg")); // Get temporary asset manager instance since we not yet have one ourselves
            assetManager.registerLocator(AssetsConverter.getAssetsFolder(), FileLocator.class);
            DKConverter frame = new DKConverter(getDkIIFolder(), assetManager) {
                @Override
                protected void continueOk() {
                    conversionOk = true;
                }
            };
            openFrameAndWait(frame);
        } else if (folderOk) {
            conversionOk = true;
        }

        // If everything is ok, we might need to save the setup
        boolean result = folderOk && conversionOk;
        if (result && saveSetup) {
            SettingUtils.getInstance().saveSettings();
        }

        return result;
    }

    /**
     * Spawns a child JVM without {@code -XstartOnFirstThread}, headless mode,
     * or JDWP debugger options so Swing setup dialogs can run on macOS before
     * GLFW takes Thread 0.
     */
    private static boolean runSetupInChildProcess() throws InterruptedException {
        List<String> command = buildSetupChildCommand(
                System.getProperty("java.home"),
                ManagementFactory.getRuntimeMXBean().getInputArguments(),
                System.getProperty("java.class.path"));

        try {
            ProcessBuilder builder = new ProcessBuilder(command).inheritIO();
            clearJvmOptionEnvVars(builder.environment());
            Process process = builder.start();
            int exitCode = process.waitFor();
            if (exitCode != 0) {
                logger.log(Level.WARNING, "Setup process exited with code {0}", exitCode);
                return false;
            }
            return true;
        } catch (IOException ex) {
            logger.log(Level.ERROR, "Failed to launch setup process!", ex);
            return false;
        }
    }

    /**
     * Builds the command line for the macOS Swing setup helper JVM, filtering
     * out flags that deadlock AWT/Swing or conflict with parent debugger ports.
     *
     * @param javaHome the parent JVM home directory
     * @param inputArguments the parent JVM input arguments
     * @param classPath the classpath to forward
     * @return command line tokens for {@link ProcessBuilder}
     */
    public static List<String> buildSetupChildCommand(String javaHome, List<String> inputArguments, String classPath) {
        List<String> command = new ArrayList<>();
        command.add(Paths.get(javaHome, "bin", "java").toString());
        for (String arg : inputArguments) {
            if (isExcludedSetupJvmArg(arg)) {
                continue;
            }
            command.add(arg);
        }
        command.add("-Djava.awt.headless=false");
        command.add("-cp");
        command.add(classPath);
        command.add(Main.class.getName());
        command.add("-setuponly");
        return command;
    }

    private static boolean isExcludedSetupJvmArg(String arg) {
        return "-XstartOnFirstThread".equals(arg)
                || "-Djava.awt.headless".equals(arg)
                || arg.startsWith("-Djava.awt.headless=")
                || arg.startsWith("-agentlib:jdwp")
                || arg.startsWith("-Xrunjdwp")
                || "-Xdebug".equals(arg);
    }

    /**
     * Removes JVM option-injection environment variables from the child process
     * environment after effective arguments have already been copied.
     *
     * @param environment the mutable child process environment map
     */
    public static void clearJvmOptionEnvVars(Map<String, String> environment) {
        environment.remove("JAVA_TOOL_OPTIONS");
        environment.remove("JDK_JAVA_OPTIONS");
        environment.remove("_JAVA_OPTIONS");
    }

    private static void initSettings(Main app) {

        // Create some folders
        try {
            Files.createDirectories(Paths.get(USER_HOME_FOLDER));
        } catch (IOException ex) {
            logger.log(Level.ERROR, "Failed to create folder " + USER_HOME_FOLDER + "!", ex);
        }
        try {
            Files.createDirectories(Paths.get(SCREENSHOTS_FOLDER));
        } catch (IOException ex) {
            logger.log(Level.ERROR, "Failed to create folder " + SCREENSHOTS_FOLDER + "!", ex);
        }

        // Init the user settings (which in JME are app settings)
        app.settings = Settings.getInstance().getAppSettings();
        seedMacFirstRunDisplay(app.settings);
    }

    /**
     * jME defaults to a 640x480 window when no user settings file exists yet.
     * On macOS, seed native fullscreen once on first launch so the window isn't
     * tiny, leaving any subsequent user choices untouched.
     */
    private static void seedMacFirstRunDisplay(AppSettings appSettings) {
        if (!Utils.isMac()) {
            return;
        }
        Path userSettingsFile = Paths.get(USER_HOME_FOLDER, "openkeeper.properties");
        if (Files.exists(userSettingsFile)) {
            return;
        }
        if (!GLFW.glfwInit()) {
            logger.log(Level.WARNING, "Could not initialize GLFW to detect macOS display mode.");
            return;
        }
        try {
            long monitor = GLFW.glfwGetPrimaryMonitor();
            GLFWVidMode mode = monitor == 0L ? null : GLFW.glfwGetVideoMode(monitor);
            if (mode == null) {
                return;
            }
            appSettings.setResolution(mode.width(), mode.height());
            appSettings.setFrequency(mode.refreshRate());
            appSettings.setFullscreen(true);
            appSettings.setVSync(true);
            Settings.getInstance().save();
            logger.log(Level.INFO, "Seeded first-run macOS fullscreen mode: {0}x{1} @ {2} Hz",
                    mode.width(), mode.height(), mode.refreshRate());
        } catch (IOException | RuntimeException ex) {
            logger.log(Level.WARNING, "Failed to seed macOS fullscreen defaults!", ex);
        } finally {
            GLFW.glfwTerminate();
        }
    }

    /**
     * Was the game started straight into a level with the {@code -level}
     * argument
     *
     * @return true if so
     */
    public static boolean isLevelArgumentGiven() {
        return params != null && params.containsKey("level");
    }

    /**
     * The user settings, main settings
     *
     * @return the user settings
     */
    public static Settings getUserSettings() {
        return Settings.getInstance();
    }

    /**
     * Get the application settings, global OpenKeeper settings, nothing much
     * here
     *
     * @see #getUserSettings()
     * @return application settings
     */
    public static AppSettings getSettings() {
        return SettingUtils.getInstance().getSettings();
    }

    /**
     * A minimised window reports a 0x0 framebuffer. Resizing the cameras, the
     * post processors and Nifty to that breaks them (NaN aspect ratio, empty
     * layouts), so keep the last real size until the window is restored.
     * <p>
     * jME 3.9 passes the 0x0 size on. jME 3.10 keeps the reported sizes at
     * 16x16 or more, see jME issue
     * <a href="https://github.com/jMonkeyEngine/jmonkeyengine/issues/2618">#2618</a>
     * and its fix
     * <a href="https://github.com/jMonkeyEngine/jmonkeyengine/pull/2619">#2619</a>.
     * Remove this override once OpenKeeper is on jME 3.10 or later.
     *
     * @param w the new width
     * @param h the new height
     */
    @Override
    public void reshape(int w, int h) {
        if (w <= 0 || h <= 0) {
            return;
        }
        super.reshape(w, h);
    }

    /**
     * Sets SWING look and feel
     */
    private static void setLookNFeel() {
        /* Set the Nimbus look and feel */
        //<editor-fold defaultstate="collapsed" desc=" Look and feel setting code (optional) ">
        /* If Nimbus (introduced in Java SE 6) is not available, stay with the default look and feel.
         * For details see http://download.oracle.com/javase/tutorial/uiswing/lookandfeel/plaf.html
         */
        try {
            for (javax.swing.UIManager.LookAndFeelInfo info : javax.swing.UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    javax.swing.UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
        } catch (ClassNotFoundException | InstantiationException | IllegalAccessException | javax.swing.UnsupportedLookAndFeelException ex) {
            System.getLogger(DKFolderSelector.class.getName()).log(Level.ERROR, (String) null, ex);
        }
    }

    /**
     * Opens up a given frame and waits for it to finish
     *
     * @param frame the frame to open
     * @throws InterruptedException
     */
    private static void openFrameAndWait(final JFrame frame) throws InterruptedException {
        frame.setVisible(true);

        Thread t = new Thread() {
            @Override
            public void run() {
                synchronized (LOCK) {
                    while (frame.isVisible()) {
                        try {
                            LOCK.wait();
                        } catch (InterruptedException e) {
                            logger.log(Level.WARNING, "Lock interrupted!");
                        }
                    }
                }
            }
        };
        t.start();

        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent arg0) {

                // See if it is allowed
                if (frame instanceof IFrameClosingBehavior && !((IFrameClosingBehavior) frame).canCloseWindow()) {
                    return; // You shall not pass!
                }

                synchronized (LOCK) {
                    frame.dispose();
                    LOCK.notify();
                }
            }
        });

        // Special
        if (frame instanceof DKConverter) {
            ((DKConverter) frame).startConversion();
        }

        // Wait the dialog to finish
        t.join();
    }

    /**
     * Advances the sound engine once per frame, independent of the state that
     * happens to be active.
     */
    @Override
    public void update() {
        super.update();

        // The player camera sets the listener itself, it listens from where it looks at, not from where it hovers
        if (getCamera() != null && stateManager.getState(PlayerCameraState.class) == null) {
            SoundManager.setListener(WorldUtils.vectorToPoint(getCamera().getLocation()));
        }
        SoundManager.tick();
    }

    /**
     * Turns the window into a borderless window that covers the primary
     * monitor. The monitor's current mode is kept, so there is no video mode
     * switch and the window is not minimised when it loses the focus.
     */
    private void setBorderless() {
        long window = ((LwjglWindow) context).getWindowHandle();
        GLFWVidMode mode = GLFW.glfwGetVideoMode(GLFW.glfwGetPrimaryMonitor());
        if (mode == null) {
            return;
        }
        GLFW.glfwSetWindowAttrib(window, GLFW.GLFW_DECORATED, GLFW.GLFW_FALSE);
        GLFW.glfwSetWindowPos(window, 0, 0);
        GLFW.glfwSetWindowSize(window, mode.width(), mode.height());
    }

    @Override
    public void simpleInitApp() {

        // Borderless fullscreen, a monitor sized window without decorations
        if (Settings.getInstance().getBoolean(Settings.Setting.BORDERLESS)) {
            setBorderless();
        }

        // Escape opens the game menu (PAUSE_OR_OPTIONS), it must not quit the application
        if (inputManager.hasMapping(INPUT_MAPPING_EXIT)) {
            inputManager.deleteMapping(INPUT_MAPPING_EXIT);
        }

        if (debug) {
            ((GLRenderer)renderer).setDebugEnabled(true); // get debug names for GL objects
            if (GL.getCapabilities().OpenGL43) {
                GLUtil.setupDebugMessageCallback();
                GL43C.glDebugMessageControl(GL43.GL_DEBUG_SOURCE_APPLICATION, GL43.GL_DONT_CARE, GL43.GL_DONT_CARE, (int[]) null, false);
            }
        }

        // Distribution locator
        getAssetManager().registerLocator(AssetsConverter.getAssetsFolder(), FileLocator.class);

        // Init nifty while in render thread so it will get initialized before it is updated, otherwise we might hit a rare race-condition
        Nifty nifty = getNifty();

        // Initiate the title screen
        TitleScreenState gameLoader = new TitleScreenState(this, "Title Screen") {

            @Override
            public void onLoad() {
                try {
                    // Asset loaders
                    // Sound
                    getAssetManager().registerLoader(MP2Loader.class, MP2Loader.FILE_EXTENSION);
                    SoundManager.init(Main.this);
                    AudioOutput.apply(
                            AudioOutputMode.fromSetting(
                                    getUserSettings().getSetting(Settings.Setting.AUDIO_OUTPUT_MODE)));
                    applySoundSettings();
                    // Camera sweep files
                    getAssetManager().registerLoader(CameraSweepDataLoader.class, CameraSweepDataLoader.FILE_EXTENSION);

                    // Set the anisotropy asset listener
                    setAnisotropy();

                    // Allow people to take screenshots
                    ScreenshotAppState screenShotState = new ScreenshotAppState(SCREENSHOTS_FOLDER);
                    getStateManager().attach(screenShotState);

                    // Recording video
                    if (params.containsKey("record")) {
                        float quality = Settings.getInstance().getFloat(Settings.Setting.RECORDER_QUALITY);
                        int frameRate = Settings.getInstance().getInteger(Settings.Setting.RECORDER_FPS);
                        getSettings().setFrameRate(frameRate);
                        VideoRecorderAppState recorder = new VideoRecorderAppState(quality, frameRate);
                        String folder = params.get("record");
                        if (folder == null) {
                            folder = SCREENSHOTS_FOLDER;
                        }

                        // The global settings carry no title, the game's own app settings do
                        String title = Settings.getInstance().getAppSettings().getTitle();
                        folder = PathUtils.fixFilePath(folder).concat(title != null ? title : "OpenKeeper").concat("-").concat(String.valueOf(System.currentTimeMillis() / 1000)).concat(".avi");
                        recorder.setFile(new File(folder));

                        getStateManager().attach(recorder);
                    }

                    // Nifty
                    nifty.setGlobalProperties(new Properties());
                    nifty.getGlobalProperties().setProperty("MULTI_CLICK_TIME", "1");
                    nifty.getGlobalProperties().setProperty("VERSION", VERSION);
                    setupNiftyResourceBundles(nifty);
                    setupNiftySound(nifty);

                    // Load the XMLs, since we also validate them, Nifty will read them twice
                    byte[] mainMenuUiXml = PathUtils.readInputStream(Main.this.getClass().getResourceAsStream("/Interface/MainMenu.xml"));
                    gameUiXml = PathUtils.readInputStream(Main.this.getClass().getResourceAsStream("/Interface/GameHUD.xml"));
                    List<Map.Entry<String, byte[]>> guiXmls = new ArrayList<>(2);
                    guiXmls.add(Map.entry("Interface/MainMenu.xml", mainMenuUiXml));
                    guiXmls.add(Map.entry("Interface/GameHUD.xml", gameUiXml));

                    // Validate the XML, great for debuging purposes
                    for (Map.Entry<String, byte[]> xml : guiXmls) {
                        try {
                            nifty.validateXml(new ByteArrayInputStream(xml.getValue()));
                        } catch (Exception e) {
                            throw new RuntimeException("GUI file " + xml.getKey() + " failed to validate!", e);
                        }
                    }

                    // Initialize persistent app states
                    MainMenuState mainMenuState = new MainMenuState(!params.containsKey("level"), assetManager, Main.this);
                    DetailedProfilerState detailedProfilerState = new DetailedProfilerState();
                    detailedProfilerState.setEnabled(false); // F6
                    getStateManager().getState(StatsAppState.class).toggleStats(); // F5

                    getStateManager().attach(new SoundState(false));
                    loadSounds();

                    getStateManager().attach(mainMenuState);
                    getStateManager().attach(detailedProfilerState);

                    // Eventually we are going to use Nifty, the XML files take some time to parse
                    nifty.addXml(new ByteArrayInputStream(mainMenuUiXml));
                } catch (Exception e) {
                    logger.log(Level.ERROR, "Failed to load the game!", e);
                    app.stop();
                }
            }

            @Override
            public void onLoadComplete() {

                // FIXME: We need ambient light, but it may be different for different states. There just seems to be a bug in BatchNodes concerning the removal of the light. So this is temporary perhaps
                AmbientLight al = new AmbientLight();
                al.setColor(ColorRGBA.White);
                rootNode.addLight(al);

                if (params.containsKey("nomovies") || params.containsKey("level")) {
                    startGame();
                } else {
                    // The fireworks!
                    playIntro();
                }
            }

            private void loadSounds() {
                for (String cat : GlobalCategory.getCategories()) {
                    SoundCategory.load(cat, true);
                }
            }

            private void setupNiftyResourceBundles(Nifty nifty) {

                // For main menu
                nifty.addResourceBundle("menu", Main.getResourceBundle("Interface/Texts/Text"));
                nifty.addResourceBundle("speech", Main.getResourceBundle("Interface/Texts/Speech"));
                nifty.addResourceBundle("mpd1", Main.getResourceBundle("Interface/Texts/LEVELMPD1_BRIEFING"));
                nifty.addResourceBundle("mpd2", Main.getResourceBundle("Interface/Texts/LEVELMPD2_BRIEFING"));
                nifty.addResourceBundle("mpd3", Main.getResourceBundle("Interface/Texts/LEVELMPD3_BRIEFING"));
                nifty.addResourceBundle("mpd4", Main.getResourceBundle("Interface/Texts/LEVELMPD4_BRIEFING"));
                nifty.addResourceBundle("mpd5", Main.getResourceBundle("Interface/Texts/LEVELMPD5_BRIEFING"));
                nifty.addResourceBundle("mpd6", Main.getResourceBundle("Interface/Texts/LEVELMPD6_BRIEFING"));
            }
        };
        this.stateManager.attach(gameLoader);
    }

    public static void setupNiftySound(Nifty nifty) {
        Settings s = getUserSettings();

        float musicVolume = s.getFloat(Settings.Setting.MASTER_VOLUME) * s.getFloat(Settings.Setting.MUSIC_VOLUME);
        nifty.getSoundSystem().setMusicVolume(s.getBoolean(Settings.Setting.VOICE_ENABLED) ? musicVolume : 0);
        nifty.getSoundSystem().setSoundVolume(s.getFloat(Settings.Setting.MASTER_VOLUME));
    }

    /**
     * Feeds the sound engine with the volume settings of the game.
     */
    public static void applySoundSettings() {
        Settings s = getUserSettings();

        SoundManager.applyVolumes(s.getFloat(Settings.Setting.MASTER_VOLUME), s.getFloat(Settings.Setting.MUSIC_VOLUME),
                s.getFloat(Settings.Setting.VOICE_VOLUME), s.getFloat(Settings.Setting.SFX_VOLUME));
    }

    public byte[] getGameUiXml() {
        return gameUiXml;
    }

    /**
     * Adds an asset listener to the asset manager that automatically sets
     * anisotropy level to any textures loaded
     */
    private void setAnisotropy() {
        AssetEventListener asl = new AssetEventListener() {
            @Override
            public void assetLoaded(AssetKey key) {
            }

            @Override
            public void assetRequested(AssetKey key) {
                if (key.getExtension().equals("png") || key.getExtension().equals("jpg") || key.getExtension().equals("dds")) {
                    TextureKey tkey = (TextureKey) key;
                    tkey.setAnisotropy(Settings.getInstance().getInteger(Settings.Setting.ANISOTROPY));
                }
            }

            @Override
            public void assetDependencyNotFound(AssetKey parentKey, AssetKey dependentAssetKey) {
            }
        };
        assetManager.addAssetEventListener(asl);
    }

    /**
     * Get the application icons
     *
     * @return array of application icons
     */
    public static BufferedImage[] getApplicationIcons() {
        ImageIO.setUseCache(false);
        try {
            return new BufferedImage[]{
                readIcon("/Icons/openkeeper256.png"),
                readIcon("/Icons/openkeeper256.png"),
                readIcon("/Icons/openkeeper128.png"),
                readIcon("/Icons/openkeeper64.png"),
                readIcon("/Icons/openkeeper48.png"),
                readIcon("/Icons/openkeeper32.png"),
                readIcon("/Icons/openkeeper24.png"),
                readIcon("/Icons/openkeeper16.png")
            };
        } catch (IOException ex) {
            logger.log(Level.ERROR, "Failed to load the application icons!", ex);
        }
        return null;
    }

    private static BufferedImage readIcon(String path) throws IOException {
        try (InputStream is = Main.class.getResourceAsStream(path);
                BufferedInputStream bis = new BufferedInputStream(is)) {
            return ImageIO.read(bis);
        }
    }

    /**
     * Gets the DK II folder, convenience method (this is also stored in the
     * settings)
     *
     * @return the DK II folder
     */
    public static String getDkIIFolder() {
        return PathUtils.getDKIIFolder();
    }

    @Override
    public void restart() {
        try {
            settings = Settings.getInstance().getAppSettings();
            super.restart();

            // FIXME: This should go to handle error
            try {

                // Continue to save the settings
                Settings.getInstance().save();
            } catch (IOException ex) {
                logger.log(Level.WARNING, "Can not save the settings!", ex);
            }

        } catch (Exception e) {
            logger.log(Level.WARNING, "Failed to restart display context!", e);
        }
    }

    /**
     * (re-)Sets scene processors to the view port
     */
    public void setViewProcessors() {

        // Clear the old ones
        viewPort.clearProcessors();

        // Add SSAO
        if (Settings.getInstance().getBoolean(Settings.Setting.SSAO)) {
            FilterPostProcessor fpp = new FilterPostProcessor(assetManager);
            SSAOFilter ssaoFilter = new SSAOFilter(Settings.getInstance().getFloat(Settings.Setting.SSAO_SAMPLE_RADIUS),
                    Settings.getInstance().getFloat(Settings.Setting.SSAO_INTENSITY),
                    Settings.getInstance().getFloat(Settings.Setting.SSAO_SCALE),
                    Settings.getInstance().getFloat(Settings.Setting.SSAO_BIAS));
            fpp.addFilter(ssaoFilter);
            // Render flames/particles after water, using the original scene depth.
            fpp.addFilter(new TranslucentBucketFilter());
            viewPort.addProcessor(fpp);
        }
    }

    /**
     * Gets current locale's resource bundle (UTF-8)
     *
     * @param baseName base name of the bundle
     * @return the resource bundle
     */
    public static ResourceBundle getResourceBundle(String baseName) {
        Path file = Paths.get(AssetsConverter.getAssetsFolder());
        try {
            URL[] urls = {file.toUri().toURL()};
            ClassLoader loader = new URLClassLoader(urls);
            return ResourceBundle.getBundle(baseName, Locale.getDefault(), loader);
        } catch (Exception e) {
            logger.log(Level.ERROR, "Failed to locate the resource bundle " + baseName + " in " + file + "!", e);
        }

        // Works only from the IDE
        return ResourceBundle.getBundle(baseName);
    }

    @Override
    public void simpleRender(RenderManager rm) {
        //TODO: add render code
    }

    /**
     * Starts the game, opens up the start menu / level
     */
    private void startGame() {
        if (params.containsKey("level")) {
            try {
                LocalGameSession.createLocalGame(params.get("level"), false, stateManager, this, null);
            } catch (IOException ex) {
                throw new RuntimeException("Failed to start the game!", ex);
            }
        } else {

            // Enable the start menu
            stateManager.getState(MainMenuState.class).setEnabled(true);
        }
    }

    /**
     * Plays the intro movies, after which the game is started
     */
    private void playIntro() {

        // The intro sequence
        Queue<String> introSequence = new ArrayDeque<>(2);
        try {
            introSequence.add(PathUtils.getRealFileName(getDkIIFolder(), PathUtils.DKII_MOVIES_FOLDER + "BullfrogIntro.tgq"));
        } catch (IOException ex) {
            logger.log(Level.INFO, "Could not find the Bullfrog intro!", ex);
        }
        try {
            introSequence.add(PathUtils.getRealFileName(getDkIIFolder(), PathUtils.DKII_MOVIES_FOLDER + "INTRO.TGQ"));
        } catch (IOException ex) {
            logger.log(Level.INFO, "Could not find the game intro!", ex);
        }
        playMovie(introSequence);
    }

    /**
     * Plays single movie, and advances to the next or if not available, starts
     * the game
     *
     * @param introSequence movie queue
     */
    private void playMovie(final Queue<String> introSequence) {

        String movieFile = introSequence.poll();
        if (movieFile != null) {
            try {
                MovieState movieState = new MovieState(movieFile) {
                    @Override
                    protected void onPlayingEnd() {
                        playMovie(introSequence);
                    }
                };
                stateManager.attach(movieState);
            } catch (Exception e) {
                logger.log(Level.WARNING, "Failed to initiate playing " + movieFile + "!", e);

                // Continue with the movie list
                playMovie(introSequence);
            }
        } else {
            startGame();
        }
    }

    /**
     * Get Nifty, warning this also initializes and attaches Nifty (if not
     * initialized already) and is not synchronized
     *
     * @return the Nifty instance
     */
    private NiftyJmeDisplay getNiftyDisplay() {
        if (niftyDisplay == null) {

            // Batching
            BatchRenderConfiguration config = new BatchRenderConfiguration();
            config.atlasHeight = 2048;
            config.atlasWidth = 2048;
            config.fillRemovedImagesInAtlas = false;
            config.disposeImagesBetweenScreens = false;
            config.useHighQualityTextures = true;

            // Init Nifty, the cuts of the HD interface images are in their original's pixels
            niftyDisplay = new HdImageNiftyJmeDisplay(assetManager,
                    inputManager,
                    getAudioRenderer(),
                    getGuiViewPort(), config);

            // Attach the nifty display to the gui view port as a processor
            getGuiViewPort().addProcessor(niftyDisplay);
        }
        return niftyDisplay;
    }

    public Nifty getNifty() {
        return getNiftyDisplay().getNifty();
    }

    /**
     * Whether the debug flag is on
     *
     * @return debug
     */
    public static boolean isDebug() {
        return debug;
    }

}
