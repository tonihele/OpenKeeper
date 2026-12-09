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

import com.jme3.app.state.AppStateManager;
import com.jme3.asset.AssetManager;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.simsilica.es.EntityData;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Constructor;
import java.nio.file.Path;
import java.util.Collection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.data.CampaignLevel;
import toniarts.openkeeper.game.data.GameResult;
import toniarts.openkeeper.game.data.Settings;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.IKwdMap;
import toniarts.openkeeper.tools.convert.map.KeeperDefeatFixtures;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.view.lighting.LightRules;
import toniarts.openkeeper.view.map.MapViewController;
import toniarts.openkeeper.view.map.construction.HeroGateFrontEndConstructor;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The main menu with a stand-in for its 3D scene (the front end level needs
 * the game files): turning the menu on and off puts the scene in place and
 * takes it away, the camera is restored for the debriefing, and the lights
 * of the scene are kept up to date
 */
class MainMenuSceneTest {

    private static final int CUTSCENE_LEVEL = 1;
    private static final String[] BRIEFING = {"Hidden Lake", "Level 1", "Kill the heroes", "Find gold", "", "Build a lair"};

    @TempDir
    Path dkFolder;

    private MainMenuFixture menu;
    private AppStateManager stateManager;
    private EntityData entityData;
    private HeadlessSound sound;
    private boolean useCursors;

    /** Only made, to give the lights of the scene */
    abstract static class SceneMap extends MapViewController {

        private SceneMap() {
            super(null, null, null, (short) 0, false, false);
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        // The cursors are converted from the game files
        useCursors = Settings.getInstance().getBoolean(Settings.Setting.USE_CURSORS);
        Settings.getInstance().setSetting(Settings.Setting.USE_CURSORS, false);
        menu = new MainMenuFixture(dkFolder);
        menu.withScene();
        stateManager = menu.headless.app().getStateManager();

        sound = new HeadlessSound().category("MUSIC", 1).category("AMBIENCE", 3);
        stateManager.attach(new SoundState(false));

        Player keeper = KeeperDefeatFixtures.player(Player.KEEPER1_ID, false);
        toniarts.openkeeper.tools.convert.map.GameLevel gameLevel = KeeperDefeatFixtures.level();
        IKwdFile frontEnd = HeadlessApp.proxy(IKwdFile.class, (method, args) -> switch (method.getName()) {
            case "getPlayer" -> keeper;
            case "getGameLevel" -> gameLevel;
            default -> HeadlessApp.defaultValue(method.getReturnType());
        });
        HeadlessApp.set(menu.state, "frontEndKwd", frontEnd);

        // The entity view of the menu, made like the menu makes it
        entityData = new DefaultEntityData();
        Class<?> viewType = Class.forName(MainMenuState.class.getName() + "$MainMenuEntityViewState");
        Constructor<?> constructor = viewType.getDeclaredConstructor(MainMenuState.class, IKwdFile.class, AssetManager.class,
                EntityData.class, short.class, toniarts.openkeeper.view.text.TextParser.class, Node.class);
        constructor.setAccessible(true);
        Object view = constructor.newInstance(menu.state, frontEnd, menu.headless.app().getAssetManager(), entityData,
                Player.KEEPER1_ID, null, menu.state.menuNode);
        HeadlessApp.set(menu.state, "mainMenuEntityViewState", view);
        stateManager.attach((com.jme3.app.state.AppState) view);
        stateManager.update(0);
    }

    @AfterEach
    void tearDown() throws Exception {
        menu.close();
        if (entityData != null) {
            entityData.close();
        }
        if (sound != null) {
            sound.close();
        }
        Settings.getInstance().setSetting(Settings.Setting.USE_CURSORS, useCursors);
    }

    @SuppressWarnings("unchecked")
    private Collection<Object> states() throws ReflectiveOperationException {
        return (Collection<Object>) HeadlessApp.get(AppStateManager.class, stateManager, "states");
    }

    private Node rootNode() {
        return menu.headless.app().getRootNode();
    }

    @Test
    void turningTheMenuOnAndOffPutsTheSceneInPlaceAndAway() {
        menu.state.setEnabled(true);
        assertTrue(rootNode().hasChild(menu.state.menuNode), "the scene is shown");
        menu.run(0.2f);
        assertEquals(IMainMenuScreenController.SCREEN_START_ID, menu.nifty.getCurrentScreen().getScreenId());

        menu.state.setEnabled(false);
        assertFalse(rootNode().hasChild(menu.state.menuNode));
        menu.headless.update();
        assertEquals(IMainMenuScreenController.SCREEN_EMPTY_ID, menu.nifty.getCurrentScreen().getScreenId());
    }

    @Test
    void aLostGameIsDebriefedWhereTheCameraWas() throws Exception {
        menu.state.setEnabled(true);
        menu.run(0.2f);
        menu.state.setEnabled(false);
        Vector3f before = menu.headless.app().getCamera().getLocation().clone();

        IKwdMap map = MainMenuFixture.map("Level2", 1, null, BRIEFING);
        menu.state.doDebriefing(new GameResult(), MainMenuFixture.level(map), null);
        menu.run(0.2f);

        assertEquals(IMainMenuScreenController.SCREEN_DEBRIEFING_ID, menu.nifty.getCurrentScreen().getScreenId());
        assertEquals(before, menu.headless.app().getCamera().getLocation(), "the camera is restored");
        assertNotNull(menu.state.getDebriefingLevel());
        assertFalse(menu.state.isDebriefingLevelWon());
    }

    @Test
    void withoutAResultTheMenuOpensAtTheStart() throws Exception {
        CampaignLevel level = new CampaignLevel(CampaignLevel.LevelType.Level, 2);
        IKwdMap map = MainMenuFixture.map("Level2", 1, null, BRIEFING);
        HeadlessApp.set(toniarts.openkeeper.game.data.GeneralLevel.class, level, "kwdMap", map);
        menu.state.selectedLevel = level;

        menu.state.doDebriefing(null, null, null);
        menu.run(0.2f);

        assertEquals(IMainMenuScreenController.SCREEN_START_ID, menu.nifty.getCurrentScreen().getScreenId());
        assertSame(level, menu.state.getDebriefingCampaignLevel(), "the selected campaign level");
    }

    @Test
    void theLightsOfTheSceneAreKeptUpToDate() throws Exception {
        SceneMap scene = PlayerFixture.allocate(ConcreteSceneMap.class);
        HeadlessApp.set(MapViewController.class, scene, "lightRules", new LightRules());
        HeadlessApp.set(menu.state, "mapViewController", scene);
        Node creature = new Node(HeroGateFrontEndConstructor.MPD_CREATURE_NODE_NAME);
        menu.state.menuNode.attachChild(creature);
        menu.state.setEnabled(true);

        menu.state.update(0.1f);
        menu.state.update(0.1f);

        assertNotNull(scene.getLightRules());
        menu.state.setEnabled(false);
        menu.state.update(0.1f);
    }

    @Test
    void aWonCampaignLevelShowsItsCutsceneBeforeTheDebriefing() throws Exception {
        CampaignLevel level = new CampaignLevel(CampaignLevel.LevelType.Level, CUTSCENE_LEVEL);
        IKwdMap map = MainMenuFixture.map("Level" + CUTSCENE_LEVEL, 1, null, BRIEFING);
        GameResult won = new GameResult();
        won.setData(GameResult.ResultType.LEVEL_WON, true);

        menu.state.doDebriefing(won, MainMenuFixture.level(map), level);
        menu.run(0.2f);

        assertTrue(menu.state.isDebriefingLevelWon());
        assertEquals("${speech.1417}", HeadlessApp.get(menu.controller, "cutsceneMovieName"), "the cutscene was shown");
        // Without the speech and the movie of the game it is over at once, the debriefing follows
        assertEquals(IMainMenuScreenController.SCREEN_DEBRIEFING_ID, menu.nifty.getCurrentScreen().getScreenId());
    }

    @Test
    void closingTheMenuTakesTheSceneAndItsStatesAway() {
        menu.state.setEnabled(true);
        menu.run(0.2f);
        assertNull(menu.state.getChatService(), "no connection");
        menu.state.chatTextSend("hello");
        assertFalse(menu.state.isHosting());

        stateManager.detach(menu.state);
        stateManager.update(0);

        assertNull(menu.state.menuNode);
        assertFalse(rootNode().hasChild(menu.state.menuNode));
    }

    /** The scene map that can be made without its constructor */
    static final class ConcreteSceneMap extends SceneMap {

        @Override
        protected void updateProgress(float progress) {
            // Not loaded
        }
    }
}
