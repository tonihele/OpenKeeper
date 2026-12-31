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
package toniarts.openkeeper.game.data;

import com.jme3.input.KeyInput;
import com.jme3.system.AppSettings;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.utils.display.GraphicsBackend;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.System.Logger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static toniarts.openkeeper.Main.TITLE;
import static toniarts.openkeeper.Main.getApplicationIcons;
import static toniarts.openkeeper.game.data.CampaignLevel.LevelType.Level;
import static toniarts.openkeeper.game.data.CampaignLevel.LevelType.Secret;

/**
 * Holds all kinds of game settings. These are per user, stored in user folder.
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class Settings {

    public enum SettingCategory {

        GRAPHICS, CAMPAIGN, CONTROLS, SOUND, MISCELLANEOUS
    }

    public enum LevelStatus {

        COMPLETED, IN_PROGRESS, NOT_COMPLETED
    }

    public enum SecretLevelStatus {

        NOT_DISCOVED, DISCOVERED, IN_PROGRESS, COMPLETED
    }

    /**
     * Settings
     */
    public enum Setting implements ISetting {

        // Campaign
        LEVEL_NUMBER(Integer.class, 0, SettingCategory.CAMPAIGN),
        LEVEL_ATTEMPTS(Integer.class, 0, SettingCategory.CAMPAIGN),
        LEVEL_EVIL_RATING(Integer.class, 0, SettingCategory.CAMPAIGN),
        LEVEL_STATUS(LevelStatus.class, LevelStatus.NOT_COMPLETED, SettingCategory.CAMPAIGN),
        SECRET_LEVEL_STATUS(LevelStatus.class, SecretLevelStatus.NOT_DISCOVED, SettingCategory.CAMPAIGN),
        MPD_LEVEL_STATUS(LevelStatus.class, LevelStatus.NOT_COMPLETED, SettingCategory.CAMPAIGN),
        // Graphic
        BORDERLESS(Boolean.class, false, SettingCategory.GRAPHICS),
        ANISOTROPY(Integer.class, 0, SettingCategory.GRAPHICS),
        SSAO(Boolean.class, false, SettingCategory.GRAPHICS),
        SSAO_SAMPLE_RADIUS(Float.class, 0.5f, SettingCategory.GRAPHICS), // In tiles
        SSAO_INTENSITY(Float.class, 3.92f, SettingCategory.GRAPHICS),
        SSAO_SCALE(Float.class, 0.33f, SettingCategory.GRAPHICS),
        SSAO_BIAS(Float.class, 0.1f, SettingCategory.GRAPHICS),
        // Effects that are in Dungeon Keeper II's data but the original never shows
        UNFINISHED_EXTRAS(Boolean.class, false, SettingCategory.GRAPHICS),
        // Lighting
        AMBIENT_LIGHT(Float.class, 0f, SettingCategory.GRAPHICS),
        CHEAP_LIGHTING(Boolean.class, false, SettingCategory.GRAPHICS),
        TORCHES_ENABLED(Boolean.class, true, SettingCategory.GRAPHICS),
        // Controls
        CAMERA_ZOOM_IN(Integer.class, KeyInput.KEY_LCONTROL, KeyInput.KEY_W, SettingCategory.CONTROLS, 124),
        CAMERA_ZOOM_OUT(Integer.class, KeyInput.KEY_LCONTROL, KeyInput.KEY_S, SettingCategory.CONTROLS, 125),
        CAMERA_UP(Integer.class, null, KeyInput.KEY_W, SettingCategory.CONTROLS, 118),
        CAMERA_DOWN(Integer.class, null, KeyInput.KEY_S, SettingCategory.CONTROLS, 119),
        CAMERA_LEFT(Integer.class, null, KeyInput.KEY_A, SettingCategory.CONTROLS, 106),
        CAMERA_RIGHT(Integer.class, null, KeyInput.KEY_D, SettingCategory.CONTROLS, 107),
        //CAMERA_ROTATE(Integer.class, null, KeyInput.KEY_LCONTROL, SettingCategory.CONTROLS, 120),
        CAMERA_ROTATE_LEFT(Integer.class, KeyInput.KEY_LCONTROL, KeyInput.KEY_A, SettingCategory.CONTROLS, 122),
        CAMERA_ROTATE_RIGHT(Integer.class, KeyInput.KEY_LCONTROL, KeyInput.KEY_D, SettingCategory.CONTROLS, 123),
        TOGGLE_SNIPER_MODE(Integer.class, null, KeyInput.KEY_INSERT, SettingCategory.CONTROLS, 1748),
        POSSESSED_PICK_LOCK_OR_DISARM(Integer.class, null, KeyInput.KEY_NUMPAD0, SettingCategory.CONTROLS, 1729),
        USE_ATTACK(Integer.class, null, KeyInput.KEY_SPACE, SettingCategory.CONTROLS, 2044),
        POSSESSED_CREEP(Integer.class, null, KeyInput.KEY_LCONTROL, SettingCategory.CONTROLS, 1730),
        POSSESSED_RUN(Integer.class, null, KeyInput.KEY_LSHIFT, SettingCategory.CONTROLS, 1732),
        POSSESSED_SELECT_MELEE(Integer.class, null, KeyInput.KEY_1, SettingCategory.CONTROLS, 1733),
        POSSESSED_SELECT_SPELL_1(Integer.class, null, KeyInput.KEY_2, SettingCategory.CONTROLS, 1734),
        POSSESSED_SELECT_SPELL_2(Integer.class, null, KeyInput.KEY_3, SettingCategory.CONTROLS, 1735),
        POSSESSED_SELECT_SPELL_3(Integer.class, null, KeyInput.KEY_4, SettingCategory.CONTROLS, 1736),
        POSSESSED_SELECT_ABILITY_1(Integer.class, null, KeyInput.KEY_5, SettingCategory.CONTROLS, 1737),
        POSSESSED_SELECT_ABILITY_2(Integer.class, null, KeyInput.KEY_6, SettingCategory.CONTROLS, 1738),
        POSSESSED_SELECT_GROUP(Integer.class, null, KeyInput.KEY_7, SettingCategory.CONTROLS, 1739),
        POSSESSED_REMOVE_FROM_GROUP(Integer.class, KeyInput.KEY_LCONTROL, KeyInput.KEY_G, SettingCategory.CONTROLS, 1740),
        //ZOOM_IN(Integer.class, null, KeyInput.KEY_HOME, SettingCategory.CONTROLS, 124),
        //ZOOM_OUT(Integer.class, null, KeyInput.KEY_END, SettingCategory.CONTROLS, 125),

        //UP(Integer.class, null, KeyInput.KEY_UP, SettingCategory.CONTROLS, 118),
        //DOWN(Integer.class, null, KeyInput.KEY_DOWN, SettingCategory.CONTROLS, 119,
        //LEFT(Integer.class, null, KeyInput.KEY_LEFT, SettingCategory.CONTROLS, 106),
        //RIGHT(Integer.class, null, KeyInput.KEY_RIGHT, SettingCategory.CONTROLS, 107),
        //ROTATE(Integer.class, null, KeyInput.KEY_LCONTROL, SettingCategory.CONTROLS, 120),

        SPEED_SCROLL(Integer.class, null, KeyInput.KEY_LSHIFT, SettingCategory.CONTROLS, 121),
        //ROTATE_VIEW_LEFT(Integer.class, null, KeyInput.KEY_DELETE, SettingCategory.CONTROLS, 122);
        //ROTATE_VIEW_RIGHT(Integer.class, null, KeyInput.KEY_PGDN, SettingCategory.CONTROLS, 123);
        PAUSE_OR_OPTIONS(Integer.class, null, KeyInput.KEY_ESCAPE, SettingCategory.CONTROLS, 1727),
        SCREEN_SHOT(Integer.class, null, KeyInput.KEY_SYSRQ, SettingCategory.CONTROLS, 1728),
        PICKUP_OBJECTS_ONLY(Integer.class, null, KeyInput.KEY_PGUP, SettingCategory.CONTROLS, 1744),
        SEND_MESSAGE_TO_All_PLAYERS(Integer.class, null, KeyInput.KEY_TAB, SettingCategory.CONTROLS, 2831),
        SEND_MESSAGE_TO_Allies(Integer.class, KeyInput.KEY_LMENU, KeyInput.KEY_A, SettingCategory.CONTROLS, 2830),
        SEND_MESSAGE_TO_PLAYER_1(Integer.class, KeyInput.KEY_LMENU, KeyInput.KEY_1, SettingCategory.CONTROLS, 2832),
        SEND_MESSAGE_TO_PLAYER_2(Integer.class, KeyInput.KEY_LMENU, KeyInput.KEY_2, SettingCategory.CONTROLS, 2833),
        SEND_MESSAGE_TO_PLAYER_3(Integer.class, KeyInput.KEY_LMENU, KeyInput.KEY_3, SettingCategory.CONTROLS, 2834),
        SEND_MESSAGE_TO_PLAYER_4(Integer.class, KeyInput.KEY_LMENU, KeyInput.KEY_4, SettingCategory.CONTROLS, 2835),
        DISPLAY_PLAYERS(Integer.class, KeyInput.KEY_LCONTROL, KeyInput.KEY_P, SettingCategory.CONTROLS, 2848),
        INCREASE_AMBIENT_LIGHT(Integer.class, null, KeyInput.KEY_EQUALS, SettingCategory.CONTROLS, 1749),
        DECREASE_AMBIENT_LIGHT(Integer.class, null, KeyInput.KEY_MINUS, SettingCategory.CONTROLS, 1750),
        ISOMETRIC_CAMERA(Integer.class, null, KeyInput.KEY_F1, SettingCategory.CONTROLS, 1741),
        TOP_DOWN_CAMERA(Integer.class, null, KeyInput.KEY_F2, SettingCategory.CONTROLS, 1742),
        OBLIQUE_CAMERA(Integer.class, null, KeyInput.KEY_F3, SettingCategory.CONTROLS, 1743),
        USER_CAMERA_1(Integer.class, null, KeyInput.KEY_F4, SettingCategory.CONTROLS, 1486),
        USER_CAMERA_2(Integer.class, null, KeyInput.KEY_F5, SettingCategory.CONTROLS, 1487),
        USER_CAMERA_3(Integer.class, null, KeyInput.KEY_F6, SettingCategory.CONTROLS, 1488),
        TOGGLE_ALLY_WINDOW(Integer.class, null, KeyInput.KEY_A, SettingCategory.CONTROLS, 1751),
        ZOOM_TO_NEXT_FIGHT(Integer.class, null, KeyInput.KEY_F, SettingCategory.CONTROLS, 126),
        TOGGLE_GUI(Integer.class, null, KeyInput.KEY_G, SettingCategory.CONTROLS, 1745),
        ZOOM_TO_DUNGEON_HEART(Integer.class, null, KeyInput.KEY_H, SettingCategory.CONTROLS, 1298),
        TOGGLE_PLAYER_INFORMATION(Integer.class, null, KeyInput.KEY_I, SettingCategory.CONTROLS, 1752),
        MAP(Integer.class, null, KeyInput.KEY_M, SettingCategory.CONTROLS, 533),
        ZOOM_TO_PORTAL(Integer.class, null, KeyInput.KEY_P, SettingCategory.CONTROLS, 1299),
        CAMERA_MOUSE_ROTATE(Integer.class, null, KeyInput.KEY_X, SettingCategory.CONTROLS, 1746),
        CAMERA_MOUSE_ZOOM(Integer.class, null, KeyInput.KEY_Z, SettingCategory.CONTROLS, 1747),
        INCREASE_GAMMA(Integer.class, KeyInput.KEY_LSHIFT, KeyInput.KEY_PERIOD, SettingCategory.CONTROLS, 1761),
        DECREASE_GAMMA(Integer.class, KeyInput.KEY_LSHIFT, KeyInput.KEY_COMMA, SettingCategory.CONTROLS, 1762),
        PITCH_CAMERA_UP(Integer.class, KeyInput.KEY_LCONTROL, KeyInput.KEY_HOME, SettingCategory.CONTROLS, 1757),
        PITCH_CAMERA_DOWN(Integer.class, KeyInput.KEY_LCONTROL, KeyInput.KEY_END, SettingCategory.CONTROLS, 1758),
        ROLL_CAMERA_LEFT(Integer.class, KeyInput.KEY_LCONTROL, KeyInput.KEY_INSERT, SettingCategory.CONTROLS, 1756),
        ROLL_CAMERA_RIGHT(Integer.class, KeyInput.KEY_LCONTROL, KeyInput.KEY_DELETE, SettingCategory.CONTROLS, 1755),
        YAW_CAMERA_LEFT(Integer.class, KeyInput.KEY_LCONTROL, KeyInput.KEY_PGUP, SettingCategory.CONTROLS, 1759),
        YAW_CAMERA_RIGHT(Integer.class, KeyInput.KEY_LCONTROL, KeyInput.KEY_PGDN, SettingCategory.CONTROLS, 1760),
        PICKUP_HIGH_LEVEL_CREATURE(Integer.class, KeyInput.KEY_LCONTROL, KeyInput.KEY_PERIOD, SettingCategory.CONTROLS, 1763),
        PICKUP_LOW_LEVEL_CREATURE(Integer.class, KeyInput.KEY_LCONTROL, KeyInput.KEY_COMMA, SettingCategory.CONTROLS, 1764),
        QUICK_LOAD(Integer.class, KeyInput.KEY_LCONTROL, KeyInput.KEY_L, SettingCategory.CONTROLS, 1753),
        QUICK_SAVE(Integer.class, KeyInput.KEY_LCONTROL, KeyInput.KEY_S, SettingCategory.CONTROLS, 1754),
        RESTART_LEVEL(Integer.class, KeyInput.KEY_LCONTROL, KeyInput.KEY_R, SettingCategory.CONTROLS, 1269),
        // Mouse Controls
        MOUSE_SENSITIVITY(Float.class, 1.0f, SettingCategory.MISCELLANEOUS, 1466),
        MOUSE_INVERT(Boolean.class, false, SettingCategory.MISCELLANEOUS, 2840),
        // Other Controls
        SCROLL_SPEED(Float.class, 1.0f, SettingCategory.MISCELLANEOUS, 1468),
        GAME_SPEED(Float.class, 1.0f, SettingCategory.MISCELLANEOUS, 1469),
        // Screen recorder
        RECORDER_QUALITY(Float.class, 0.8f, SettingCategory.MISCELLANEOUS),
        RECORDER_FPS(Integer.class, 60, SettingCategory.MISCELLANEOUS),
        // Cursor
        USE_CURSORS(Boolean.class, true, SettingCategory.MISCELLANEOUS),
        // Multiplayer settings
        PLAYER_NAME(String.class, System.getProperty("user.name"), SettingCategory.MISCELLANEOUS),
        GAME_NAME(String.class, "My OpenKeeper game", SettingCategory.MISCELLANEOUS),
        FOG_OF_WAR(Boolean.class, true, SettingCategory.MISCELLANEOUS), // Skirmish and multiplayer games only
        MULTIPLAYER_LAST_IP(String.class, "127.0.0.1", SettingCategory.MISCELLANEOUS),
        MULTIPLAYER_LAST_PORT(Integer.class, 7575, SettingCategory.MISCELLANEOUS),
        MANA_REGENERATION(OptionLevel.class, OptionLevel.NORMAL, SettingCategory.MISCELLANEOUS),
        // Computer players
        COMPUTER_PLAYER(Boolean.class, true, SettingCategory.MISCELLANEOUS),
        COMPUTER_PLAYER_LOG(Boolean.class, false, SettingCategory.MISCELLANEOUS),
        // Skirmish and multiplayer game options
        GOLD_DENSITY(OptionLevel.class, OptionLevel.NORMAL, SettingCategory.MISCELLANEOUS),
        // Sound settings
        AUDIO_OUTPUT_MODE(String.class, "AUTO", SettingCategory.SOUND),
        MASTER_VOLUME(Float.class, 1.0f, SettingCategory.SOUND),
        VOICE_VOLUME(Float.class, 1.0f, SettingCategory.SOUND),
        VOICE_ENABLED(Boolean.class, true, SettingCategory.SOUND),
        MUSIC_VOLUME(Float.class, 0.5f, SettingCategory.SOUND),
        MUSIC_ENABLED(Boolean.class, true, SettingCategory.SOUND),
        SFX_VOLUME(Float.class, 0.5f, SettingCategory.SOUND),
        SFX_ENABLED(Boolean.class, true, SettingCategory.SOUND);

        private Setting(Class clazz, Integer specialKey, Object defValue, SettingCategory category, Integer resourceKey) {
            this.clazz = clazz;
            this.specialKey = specialKey;
            this.defValue = defValue;
            this.category = category;
            this.resourceKey = resourceKey;
        }

        private Setting(Class clazz, Object defValue, SettingCategory category, Integer resourceKey) {
            this(clazz, null, defValue, category, resourceKey);
        }

        private Setting(Class clazz, Object defValue, SettingCategory category) {
            this(clazz, null, defValue, category, null);
        }

        @Override
        public Class getSettingClass() {
            return clazz;
        }

        @Override
        public String getKey() {
            String name = name().toLowerCase();
            StringBuilder sb = new StringBuilder(name.length());
            for (String word : name.split("_")) {
                sb.append(word.substring(0, 1).toUpperCase());
                sb.append(word.substring(1));
            }
            return sb.toString();
        }

        @Override
        public Object getDefaultValue() {
            return defValue.getClass().isEnum() ? defValue.toString() : defValue;
        }

        public Integer getSpecialKey() {
            return this.specialKey;
        }

        @Override
        public SettingCategory getCategory() {
            return category;
        }

        @Override
        public Integer getTranslationKey() {
            return resourceKey;
        }

        //@Override
        public static List<Setting> getSettings(SettingCategory category) {
            List<Setting> settings = new ArrayList<>();
            for (Setting setting : Setting.values()) {
                if (category != null && category.equals(setting.getCategory())) {
                    settings.add(setting);
                }
            }
            return settings;
        }
        private final Class clazz;
        private final Object defValue;
        private final SettingCategory category;
        private final Integer resourceKey;
        private final Integer specialKey;  // Control, Alt, Shift
    }
    
    private static final Logger logger = System.getLogger(Settings.class.getName());
    
    private static final Settings INSTANCE;
    private static final int MAX_FPS = 200;
    private static final Path USER_HOME_FOLDER = Paths.get(System.getProperty("user.home"), ".".concat(Main.TITLE));
    private static final Path USER_SETTINGS_FILE = USER_HOME_FOLDER.resolve("openkeeper.properties");
    public static final List<String> RENDERERS = Settings.getRenderers();
    public static final List<Integer> SAMPLES = new ArrayList<>(Arrays.asList(new Integer[]{0, 2, 4, 6, 8, 16}));
    public static final List<Integer> ANISOTROPHIES = new ArrayList<>(Arrays.asList(new Integer[]{0, 2, 4, 8, 16}));
    
    private final AppSettings settings;

    static {
        INSTANCE = new Settings(new AppSettings(true));
    }

    private Settings(final AppSettings settings) {

        // Init the settings
        this.settings = settings;
        // jME 3.10 defaults to ANGLE GLES3; retain OpenKeeper's prior LWJGL OpenGL default.
        this.settings.setRenderer(AppSettings.LWJGL_OPENGL32);

        if (Files.exists(USER_SETTINGS_FILE)) {
            try (InputStream in = Files.newInputStream(USER_SETTINGS_FILE);
                    BufferedInputStream bin = new BufferedInputStream(in)) {
                settings.load(bin);
            } catch (IOException ex) {
                logger.log(Logger.Level.WARNING, "Settings file failed to load from " + USER_SETTINGS_FILE + "!", ex);
            }
        }
        this.settings.setFrameRate(Math.max(MAX_FPS, settings.getFrequency()));

        // Ask jME for borderless fullscreen before it creates the SDL window.
        if (getBoolean(Setting.BORDERLESS)) {
            settings.setFullscreen(true);
            settings.setFullscreenMode(AppSettings.FULLSCREEN_MODE_BORDERLESS_WINDOW);
        }

        // Assing some app level settings
        settings.setTitle(TITLE);
        settings.setIcons(getApplicationIcons());

        // Gamma correction is on by default (AppSettings default), the user can toggle it in the graphics settings
    }

    /**
     * Get the settings instance
     *
     * @return the game settings
     */
    public static Settings getInstance() {
        return INSTANCE;
    }

    /**
     * Get the JME interface, should be used with care
     *
     * @return the JME app settings
     */
    public AppSettings getAppSettings() {
        return settings;
    }

    /**
     * @see com.jme3.system.AppSettings LWJGL_OPENGL constants
     * @return list of available renderers
     */
    public static List<String> getRenderers() {
        return GraphicsBackend.getRendererOptions();
    }

    /**
     * Save the settings
     *
     * @throws java.io.IOException may fail to save
     */
    public void save() throws IOException {
        try (OutputStream out = Files.newOutputStream(USER_SETTINGS_FILE);
                BufferedOutputStream bout = new BufferedOutputStream(out)) {
            settings.save(bout);
        } catch (IOException ex) {
            logger.log(Logger.Level.WARNING, "Settings file failed to save!", ex);
        }
    }

    /**
     * Get the setting value
     *
     * @param setting the setting
     * @return the setting value
     */
    public Object getSetting(ISetting setting) {
        return getSetting(setting.getKey(), setting.getDefaultValue());
    }

    private Object getSetting(String key, Object defaultValue) {
        Object value = settings.get(key);
        if (value == null) {
            value = defaultValue;
        }
        return value;
    }

    /**
     * Get the setting value as integer
     *
     * @param setting the setting
     * @return the setting value
     */
    public int getInteger(ISetting setting) {
        return (int) getSetting(setting);
    }

    /**
     * Get the setting value as boolean
     *
     * @param setting the setting
     * @return the setting value
     */
    public boolean getBoolean(ISetting setting) {
        return (boolean) getSetting(setting);
    }

    /**
     * Get the setting value as float
     *
     * @param setting the setting
     * @return the setting value
     */
    public float getFloat(ISetting setting) {
        return (float) getSetting(setting);
    }

    /**
     * Save a setting value
     *
     * @param setting setting to save
     * @param value the value to be saved
     */
    public void setSetting(ISetting setting, Object value) {
        setSetting(setting.getKey(), value);
    }

    private void setSetting(String key, Object value) {
        settings.put(key, (value.getClass().isEnum() ? value.toString() : value));
    }

    /**
     * Check whether the given key exists
     *
     * @param setting the setting
     * @return true if given setting exists
     */
    public boolean containsSetting(ISetting setting) {
        return settings.containsKey(setting.getKey());
    }

    /**
     * Get level attempts
     *
     * @param level the level
     * @return number of attempts to a level
     */
    public int getLevelAttempts(CampaignLevel level) {
        return (int) getSetting(getLevelAttemptsKey(level), Setting.LEVEL_ATTEMPTS.getDefaultValue());
    }

    /**
     * The secret and My Pet Dungeon levels count their attempts apart from the campaign levels of
     * the same number, as DK II does (0x53C830 reads them after the 25 campaign levels)
     */
    private static String getLevelAttemptsKey(CampaignLevel level) {
        return Setting.LEVEL_ATTEMPTS.toString() + (level.getType() == Level ? "" : level.getType()) + level.getLevel() + level.getVariation();
    }

    /**
     * Get level status (MPD or normal)
     *
     * @param level the level
     * @return the level status
     */
    public LevelStatus getLevelStatus(CampaignLevel level) {
        switch (level.getType()) {
            case Level:
                return LevelStatus.valueOf((String) getSetting(Setting.LEVEL_STATUS.toString() + level.getLevel() + level.getVariation(), Setting.LEVEL_STATUS.getDefaultValue()));
            case MPD:
                return LevelStatus.valueOf((String) getSetting(Setting.MPD_LEVEL_STATUS.toString() + level.getLevel() + level.getVariation(), Setting.MPD_LEVEL_STATUS.getDefaultValue()));
        }
        return null;
    }

    /**
     * Get secret level status
     *
     * @param level the secret level
     * @return the secret level status
     */
    public SecretLevelStatus getSecredLevelStatus(CampaignLevel level) {
        switch (level.getType()) {
            case Secret:
                return SecretLevelStatus.valueOf((String) getSetting(Setting.SECRET_LEVEL_STATUS.toString() + level.getLevel(), Setting.SECRET_LEVEL_STATUS.getDefaultValue()));
        }
        return null;
    }

    /**
     * Get level attempts
     *
     * @param level the level
     */
    public void increaseLevelAttempts(CampaignLevel level) {
        setSetting(getLevelAttemptsKey(level), getLevelAttempts(level) + 1);
    }

    /**
     * Set the Evil Rating of the last game of a campaign level. The variations
     * of a level share it.
     *
     * @param level the campaign level
     * @param evilRating the Evil Rating
     */
    public void setLevelEvilRating(CampaignLevel level, int evilRating) {
        setSetting(Setting.LEVEL_EVIL_RATING.toString() + level.getLevel(), evilRating);
    }

    /**
     * Record the end of a game of a campaign level. A won level is completed
     * and a campaign level moves the campaign on to the next one (0x4BE630 only
     * advances it for those), a lost game is an attempt
     * (DK II counts the lost games, 0x4BE630 calls 0x561940 on a loss). The
     * Evil Rating of the game replaces the earlier one of the level.
     *
     * @param level the campaign level
     * @param won true if the level was won
     * @param evilRating the Evil Rating of the game, can be {@code null}
     */
    public void recordLevelResult(CampaignLevel level, boolean won, Integer evilRating) {
        if (won) {
            setLevelStatus(level, LevelStatus.COMPLETED);
            if (level.getType() == CampaignLevel.LevelType.Level) {
                setSetting(Setting.LEVEL_NUMBER, level.getLevel() + 1);
            }
        } else {
            increaseLevelAttempts(level);
        }
        if (evilRating != null && level.getType() == CampaignLevel.LevelType.Level) {
            setLevelEvilRating(level, evilRating);
        }
    }

    /**
     * Get the overall Evil Rating of the campaign, the sum of the Evil Ratings
     * of the campaign levels
     *
     * @return the overall Evil Rating
     */
    public int getOverallEvilRating() {
        int evilRating = 0;
        for (int i = 1; i <= 20; i++) {
            evilRating += (int) getSetting(Setting.LEVEL_EVIL_RATING.toString() + i, Setting.LEVEL_EVIL_RATING.getDefaultValue());
        }
        return evilRating;
    }

    /**
     * Get level status (MPD or normal)
     *
     * @param level the level
     * @param status the level status
     */
    public void setLevelStatus(CampaignLevel level, LevelStatus status) {
        switch (level.getType()) {
            case Level:
                setSetting(Setting.LEVEL_STATUS.toString() + level.getLevel() + level.getVariation(), status);
                break;
            case MPD:
                setSetting(Setting.MPD_LEVEL_STATUS.toString() + level.getLevel(), status);
                break;
            case Secret:
                // DK II: PlayerCfg_setSecretLevelCompleted (0x5615F0)
                setSetting(Setting.SECRET_LEVEL_STATUS.toString() + level.getLevel(), SecretLevelStatus.COMPLETED);
                break;
        }
    }

    /**
     * Get secret level status
     *
     * @param level the secret level
     * @param status the secret level status
     */
    public void setSecredLevelStatus(CampaignLevel level, SecretLevelStatus status) {
        if (level.getType().equals(Secret)) {
            setSetting(Setting.SECRET_LEVEL_STATUS.toString() + level.getLevel(), status);
        }
    }

    /**
     * Returns the next playable campaign level number (1-20). A level is
     * considered completed if any of its variations is COMPLETED.
     *
     * @return the next level number to play, or 21 if all levels are completed
     */
    public int getNextPlayableLevel() {
        for (int i = 1; i <= 20; i++) {
            if (!isCampaignLevelCompleted(i)) {
                return i;
            }
        }
        return 21;
    }

    /**
     * Checks whether a campaign level (by number) is completed. For branching
     * levels (6, 11, 15) any variation being completed counts.
     *
     * @param levelNumber the level number (1-20)
     * @return true if the level is completed
     */
    public boolean isCampaignLevelCompleted(int levelNumber) {
        switch (levelNumber) {
            case 6:
                return isCampaignVariationCompleted(6, "a")
                        || isCampaignVariationCompleted(6, "b");
            case 11:
                return isCampaignVariationCompleted(11, "a")
                        || isCampaignVariationCompleted(11, "b")
                        || isCampaignVariationCompleted(11, "c");
            case 15:
                return isCampaignVariationCompleted(15, "a")
                        || isCampaignVariationCompleted(15, "b");
            default:
                return isCampaignVariationCompleted(levelNumber, null);
        }
    }

    /**
     * Checks whether winning the other branch of a forking level (6, 11, 15)
     * closed this level, like in DKII.EXE (CPlayer_4BE630)
     *
     * @param level the level
     * @return true if the level can no longer be played in the campaign
     */
    public boolean isLevelClosed(CampaignLevel level) {
        return level.getType() == CampaignLevel.LevelType.Level && !level.getVariation().isEmpty()
                && isCampaignLevelCompleted(level.getLevel())
                && !LevelStatus.COMPLETED.equals(getLevelStatus(level));
    }

    private boolean isCampaignVariationCompleted(int levelNumber, String variation) {
        CampaignLevel level = new CampaignLevel(CampaignLevel.LevelType.Level, levelNumber, variation);
        return LevelStatus.COMPLETED.equals(getLevelStatus(level));
    }

    /**
     * Resets all campaign progress: level statuses, level number, attempts,
     * and secret/MPD level statuses.
     */
    public void resetCampaignProgress() {
        // Reset the current level number back to the start
        setSetting(Setting.LEVEL_NUMBER, Setting.LEVEL_NUMBER.getDefaultValue());

        // Reset all campaign levels (1-20)
        for (int i = 1; i <= 20; i++) {
            // Handle branching levels
            switch (i) {
                case 6:
                    resetCampaignLevel(new CampaignLevel(Level, i, "a"));
                    resetCampaignLevel(new CampaignLevel(Level, i, "b"));
                    break;
                case 11:
                    resetCampaignLevel(new CampaignLevel(Level, i, "a"));
                    resetCampaignLevel(new CampaignLevel(Level, i, "b"));
                    resetCampaignLevel(new CampaignLevel(Level, i, "c"));
                    break;
                case 15:
                    resetCampaignLevel(new CampaignLevel(Level, i, "a"));
                    resetCampaignLevel(new CampaignLevel(Level, i, "b"));
                    break;
                default:
                    resetCampaignLevel(new CampaignLevel(Level, i));
            }
        }

        // Reset secret levels
        for (int i = 1; i < 6; i++) {
            CampaignLevel secretLevel = new CampaignLevel(Secret, i);
            setSetting(Setting.SECRET_LEVEL_STATUS.toString() + secretLevel.getLevel(), SecretLevelStatus.NOT_DISCOVED);
            setSetting(getLevelAttemptsKey(secretLevel), Setting.LEVEL_ATTEMPTS.getDefaultValue());
        }

        // Reset the attempts of the My Pet Dungeon levels, a new campaign clears all the counts (0x538B90)
        for (int i = 1; i <= 6; i++) {
            setSetting(getLevelAttemptsKey(new CampaignLevel(CampaignLevel.LevelType.MPD, i)), Setting.LEVEL_ATTEMPTS.getDefaultValue());
        }
    }

    private void resetCampaignLevel(CampaignLevel level) {
        setLevelStatus(level, LevelStatus.NOT_COMPLETED);
        setSetting(getLevelAttemptsKey(level), Setting.LEVEL_ATTEMPTS.getDefaultValue());
        setLevelEvilRating(level, 0);
    }
}
