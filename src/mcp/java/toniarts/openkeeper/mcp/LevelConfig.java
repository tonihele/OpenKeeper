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
package toniarts.openkeeper.mcp;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import toniarts.openkeeper.utils.PathUtils;
import toniarts.openkeeper.utils.SettingUtils;

/**
 * Where the user's Dungeon Keeper II files and the converted assets are, and the check that a level can be
 * loaded from them. Everything that is missing is a {@link ToolException} that says what to configure.
 *
 * @param dk2Folder the Dungeon Keeper II folder, {@code null} if none is configured
 * @param assetsFolder the folder of the converted assets (the game's {@code assets/Converted}), {@code null} if
 * none is configured
 */
record LevelConfig(String dk2Folder, String assetsFolder) {

    static final String DK2_PROPERTY = "mcpWorld.dk2";
    static final String DK2_ENVIRONMENT = "OPENKEEPER_DK2";
    static final String ASSETS_PROPERTY = "mcpWorld.assets";
    static final String ASSETS_ENVIRONMENT = "OPENKEEPER_ASSETS";
    static final String DEFAULT_ASSETS = "assets/Converted";
    static final String SETTINGS_KEY = "DungeonKeeperIIFolder";
    private static final String MAPS = "Data/editor/maps/";
    private static final Pattern NUMBERED = Pattern.compile("(?i)(?:level[ _-]?)?(\\d{1,2}[a-z]?)");
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9 _'-]{0,40}");

    /** What the level needs from the files, and where it found it */
    record Source(Path dk2, Path mapFile, String name, Path textsFolder, String textsName) {

    }

    /**
     * The configuration of the process: the DK2 folder from the system property {@value #DK2_PROPERTY}, else the
     * environment variable {@value #DK2_ENVIRONMENT}, else the folder in the game's {@code openkeeper.properties}
     * in the working directory. The assets from {@value #ASSETS_PROPERTY}, {@value #ASSETS_ENVIRONMENT} or
     * {@value #DEFAULT_ASSETS} in the working directory.
     */
    static LevelConfig fromEnvironment() {
        String dk2 = firstSet(System.getProperty(DK2_PROPERTY), System.getenv(DK2_ENVIRONMENT));
        if (dk2 == null) {
            try {
                dk2 = firstSet(SettingUtils.getInstance().getSettings().getString(SETTINGS_KEY));
            } catch (RuntimeException | LinkageError e) {
                dk2 = null;
            }
        }
        String assets = firstSet(System.getProperty(ASSETS_PROPERTY), System.getenv(ASSETS_ENVIRONMENT), DEFAULT_ASSETS);
        return new LevelConfig(dk2, assets);
    }

    private static String firstSet(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    /**
     * Checks that a level can be loaded
     *
     * @param level the level: a number ("1", "level 1", "6a") or the name of a map file ("Alcatraz")
     * @return the files of the level
     */
    Source resolve(String level) {
        Matcher numbered = NUMBERED.matcher(level.trim());
        String name = numbered.matches() ? "level" + numbered.group(1).toLowerCase(Locale.ROOT) : level.trim();
        if (!NAME.matcher(name).matches()) {
            throw new ToolException("'" + level + "' is not a level name, give a number like 1 or a map name like level1");
        }
        if (dk2Folder == null) {
            throw new ToolException("no Dungeon Keeper II folder is configured: set the system property " + DK2_PROPERTY
                    + " or the environment variable " + DK2_ENVIRONMENT + " to the folder of your Dungeon Keeper II installation "
                    + "(or run the game once so that openkeeper.properties has it)");
        }
        Path dk2 = Paths.get(dk2Folder);
        if (!Files.isDirectory(dk2)) {
            throw new ToolException("the Dungeon Keeper II folder '" + dk2Folder + "' is not a folder, check " + DK2_PROPERTY
                    + " or " + DK2_ENVIRONMENT);
        }
        // The game derives its folder names from this setting, before it first looks at them
        SettingUtils.getInstance().getSettings().putString(SETTINGS_KEY, dk2Folder);
        Path mapFile;
        try {
            mapFile = Paths.get(PathUtils.getRealFileName(PathUtils.fixFilePath(dk2.toString()), MAPS + name + ".kwd"));
        } catch (IOException e) {
            throw new ToolException("the Dungeon Keeper II folder '" + dk2Folder + "' has no level '" + name + "' (" + MAPS
                    + name + ".kwd). Is it the folder of the installation?");
        }
        if (assetsFolder == null) {
            throw new ToolException("no converted assets are configured: set " + ASSETS_PROPERTY + " or " + ASSETS_ENVIRONMENT
                    + " to the game's assets/Converted folder");
        }
        Path texts = Paths.get(assetsFolder).resolve("Interface").resolve("Texts");
        if (!Files.isRegularFile(texts.resolve("Text.properties"))) {
            throw new ToolException("the converted assets are missing: no " + texts.resolve("Text.properties")
                    + ". Start the game once to convert the Dungeon Keeper II data, or point " + ASSETS_PROPERTY
                    + " or " + ASSETS_ENVIRONMENT + " to the game's assets/Converted folder");
        }
        String textsName = name.toUpperCase(Locale.ROOT);
        return new Source(dk2, mapFile, name, texts, Files.isRegularFile(texts.resolve(textsName + ".properties")) ? textsName : null);
    }
}
