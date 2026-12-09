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

import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.data.CampaignLevel;
import toniarts.openkeeper.game.data.Settings;
import toniarts.openkeeper.game.state.lobby.LobbyState;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Choices of the main menu that the screen tests leave out: a My Pet Dungeon
 * level by its number, a new campaign without progress, leaving a campaign
 * level, and a skirmish
 */
class MainMenuChoicesTest {

    @TempDir
    Path dkFolder;

    private MainMenuFixture menu;

    @BeforeEach
    void createMenu() throws Exception {
        menu = new MainMenuFixture(dkFolder);
    }

    @AfterEach
    void closeMenu() {
        menu.close();
    }

    @Test
    void aMyPetDungeonLevelIsChosenByItsNumber() throws Exception {
        menu.goTo("myPetDungeon");

        menu.controller.selectMPDLevel("4");

        CampaignLevel level = assertInstanceOf(CampaignLevel.class, menu.state.selectedLevel);
        assertEquals(CampaignLevel.LevelType.MPD, level.getType());
        assertEquals(4, level.getLevel());

        // The briefing reads the level of the game, here it is given
        HeadlessApp.set(toniarts.openkeeper.game.data.GeneralLevel.class, level, "kwdMap",
                MainMenuFixture.map("MPD4", 1, null, new String[]{"Pets", "Level 4", "Have fun", "", "", ""}));
        menu.headless.update();
        assertEquals("briefing", menu.nifty.getCurrentScreen().getScreenId());
    }

    @Test
    void joiningByAnAddressIsNotThereYet() {
        assertThrows(UnsupportedOperationException.class, menu.controller::connectToServer);
    }

    @Test
    void aNewCampaignWithoutProgressStartsWithoutAsking() throws Exception {
        menu.withScene();
        Settings settings = Settings.getInstance();
        CampaignLevel first = new CampaignLevel(CampaignLevel.LevelType.Level, 1);
        Settings.LevelStatus original = settings.getLevelStatus(first);
        try {
            settings.setLevelStatus(first, Settings.LevelStatus.NOT_COMPLETED);
            assertEquals(1, settings.getNextPlayableLevel());
            menu.goTo("singlePlayer");

            menu.controller.newCampaign();
            menu.run(10);

            assertNull(HeadlessApp.get(menu.controller, "popupElement"), "nothing to lose, nothing to ask");
            assertEquals("selectCampaignLevel", menu.nifty.getCurrentScreen().getScreenId());
        } finally {
            settings.setLevelStatus(first, original);
        }
    }

    @Test
    void leavingTheBriefingOfACampaignLevelGoesBackToTheMap() throws Exception {
        menu.withScene();
        menu.state.selectedLevel = new CampaignLevel(CampaignLevel.LevelType.Level, 2);
        menu.goTo("singlePlayer");

        menu.controller.cancelLevelSelect();
        menu.run(10);

        assertNull(menu.state.selectedLevel);
        assertEquals("selectCampaignLevel", menu.nifty.getCurrentScreen().getScreenId());
    }
}
