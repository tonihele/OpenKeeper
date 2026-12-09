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
package toniarts.openkeeper.game.state;

import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.screen.Screen;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.ListResourceBundle;
import java.util.ResourceBundle;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.MapSelector;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.IKwdMap;
import toniarts.openkeeper.tools.convert.map.KeeperDefeatFixtures;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.utils.PathUtils;

/**
 * The main menu of the game on a headless application: the real menu XML, the
 * real state and screen controller, a Dungeon Keeper II folder without any
 * maps and synthetic camera sweeps. The menu scene itself (the 3D front end
 * level) needs the game files and is never loaded.
 */
final class MainMenuFixture implements AutoCloseable {

    final HeadlessApp headless;
    final MainMenuState state;
    final MainMenuScreenController controller;
    final Nifty nifty;
    private final String originalDkFolder;

    MainMenuFixture(Path dkFolder) throws Exception {
        originalDkFolder = PathUtils.getDKIIFolder();
        Files.createDirectories(dkFolder.resolve(PathUtils.DKII_MAPS_FOLDER));
        PathUtils.setDKIIFolder(dkFolder.toString() + java.io.File.separator);

        headless = new HeadlessApp().withCameraSweeps();
        state = new MainMenuState(false, headless.app().getAssetManager(), headless.app());
        headless.app().getStateManager().attach(state);
        headless.app().getStateManager().update(0);
        state.mapSelector = new MapSelector();
        nifty = headless.load("Interface/MainMenu.xml");
        controller = (MainMenuScreenController) HeadlessApp.get(state, "screen");
    }

    /**
     * Gives the menu a scene node and a camera start location, as the loaded
     * front end level would, so that the cinematic transitions can run
     */
    void withScene() throws ReflectiveOperationException {
        state.menuNode = new Node("Main menu");
        HeadlessApp.set(state, "startLocation", new Vector3f());
    }

    Screen goTo(String screen) {
        headless.goToScreen(screen);
        return nifty.getCurrentScreen();
    }

    /**
     * Runs the attached states (the cinematics) for the given time
     *
     * @param seconds the time
     */
    void run(float seconds) {

        // The screen has to be away before the flight ends, Nifty does not change the screen in the middle
        // of a change
        headless.update();
        for (float t = 0; t < seconds; t += 0.1f) {
            headless.app().getStateManager().update(0.1f);
            headless.update();
        }
    }

    @Override
    public void close() {
        headless.close();
        PathUtils.setDKIIFolder(originalDkFolder);
    }

    /**
     * Adds a map to the maps of the skirmish, multiplayer or My Pet Dungeon
     * selection
     *
     * @param list skirmishMaps, multiplayerMaps or mpdMaps
     * @param map the map
     */
    @SuppressWarnings("unchecked")
    void addMap(String list, IKwdMap map) throws ReflectiveOperationException {
        ((List<IKwdMap>) HeadlessApp.get(state.mapSelector, list)).add(map);
    }

    /**
     * A map with the given name and briefing texts (0 = level name, 1 = title,
     * 2 = main objective, 3-5 = sub objectives)
     */
    static IKwdMap map(String name, int players, IKwdFile level, String[] briefing, GameLevel.LevFlag... flags) throws ReflectiveOperationException {
        GameLevel gameLevel = KeeperDefeatFixtures.level(flags);
        HeadlessApp.set(gameLevel, "name", name);
        HeadlessApp.set(gameLevel, "playerCount", (short) players);
        HeadlessApp.set(gameLevel, "lvlFlags", flags.length == 0 ? EnumSet.noneOf(GameLevel.LevFlag.class) : EnumSet.of(flags[0], flags));
        HeadlessApp.set(gameLevel, "resourceBundle", bundle(briefing));
        GameMap gameMap = TerrainFixtures.map(new short[][]{{1, 1}, {1, 1}, {1, 1}}, new short[][]{{0, 0}, {0, 0}, {0, 0}});
        IKwdMap[] self = new IKwdMap[1];
        self[0] = HeadlessApp.proxy(IKwdMap.class, (method, args) -> switch (method.getName()) {
            case "getGameLevel" -> gameLevel;
            case "getMap" -> gameMap;
            case "load" -> level;
            case "compareTo" -> name.compareTo(((IKwdMap) args[0]).getGameLevel().getName());
            default -> HeadlessApp.defaultValue(method.getReturnType());
        });
        return self[0];
    }

    /**
     * The whole level of a map, only its game level is there
     */
    static IKwdFile level(IKwdMap map) {
        GameLevel gameLevel = map.getGameLevel();
        return HeadlessApp.proxy(IKwdFile.class, (method, args) -> switch (method.getName()) {
            case "getGameLevel" -> gameLevel;
            case "getMap" -> map.getMap();
            default -> HeadlessApp.defaultValue(method.getReturnType());
        });
    }

    static ResourceBundle bundle(String[] texts) {
        return new ListResourceBundle() {
            @Override
            protected Object[][] getContents() {
                Object[][] contents = new Object[texts.length][];
                for (int i = 0; i < texts.length; i++) {
                    contents[i] = new Object[]{Integer.toString(i), texts[i]};
                }
                return contents;
            }
        };
    }
}
