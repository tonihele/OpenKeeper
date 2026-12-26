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
package toniarts.openkeeper.game.data;

import com.jme3.system.AppSettings;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SettingsLevelResultTest {

    private final Settings settings = Settings.getInstance();
    private final AppSettings userSettings = new AppSettings(false);
    private final CampaignLevel level8 = new CampaignLevel(CampaignLevel.LevelType.Level, 8);
    private final CampaignLevel level9 = new CampaignLevel(CampaignLevel.LevelType.Level, 9);

    @BeforeEach
    void clearSettings() {
        // Start from the defaults, not the user's settings file, and put the user's settings back after
        userSettings.copyFrom(settings.getAppSettings());
        settings.getAppSettings().clear();
    }

    @AfterEach
    void restoreSettings() {
        settings.getAppSettings().clear();
        settings.getAppSettings().copyFrom(userSettings);
    }

    @Test
    void wonLevelIsCompletedAndRated() {
        settings.recordLevelResult(level8, true, 1234);

        assertEquals(Settings.LevelStatus.COMPLETED, settings.getLevelStatus(level8));
        assertEquals(9, settings.getSetting(Settings.Setting.LEVEL_NUMBER));
        assertEquals(1234, settings.getOverallEvilRating());
        assertEquals(0, settings.getLevelAttempts(level8));
    }

    @Test
    void lostLevelIsAnAttemptAndStaysOpen() {
        settings.recordLevelResult(level9, false, 50);
        settings.recordLevelResult(level9, false, 60);

        assertEquals(Settings.LevelStatus.NOT_COMPLETED, settings.getLevelStatus(level9));
        assertEquals(2, settings.getLevelAttempts(level9));
        assertEquals(60, settings.getOverallEvilRating());
    }

    @Test
    void wonSecretOrMyPetDungeonLevelDoesNotMoveTheCampaignOn() {
        CampaignLevel secret1 = new CampaignLevel(CampaignLevel.LevelType.Secret, 1);
        CampaignLevel mpd1 = new CampaignLevel(CampaignLevel.LevelType.MPD, 1);
        Object levelNumber = settings.getSetting(Settings.Setting.LEVEL_NUMBER);

        settings.recordLevelResult(secret1, true, 10);
        settings.recordLevelResult(mpd1, true, 10);

        assertEquals(levelNumber, settings.getSetting(Settings.Setting.LEVEL_NUMBER));
        assertEquals(Settings.LevelStatus.COMPLETED, settings.getLevelStatus(mpd1));
    }

    @Test
    void wonSecretLevelIsCompleted() {
        CampaignLevel secret1 = new CampaignLevel(CampaignLevel.LevelType.Secret, 1);

        settings.recordLevelResult(secret1, true, 10);

        assertEquals(Settings.SecretLevelStatus.COMPLETED, settings.getSecredLevelStatus(secret1));
    }

    @Test
    void secretLevelCountsItsAttemptsApart() {
        CampaignLevel secret1 = new CampaignLevel(CampaignLevel.LevelType.Secret, 1);
        CampaignLevel level1 = new CampaignLevel(CampaignLevel.LevelType.Level, 1);
        settings.recordLevelResult(secret1, false, 10);

        // The secret level adds nothing to the overall Evil Rating either
        assertEquals(1, settings.getLevelAttempts(secret1));
        assertEquals(0, settings.getLevelAttempts(level1));
        assertEquals(0, settings.getOverallEvilRating());
    }

    @Test
    void newCampaignClearsTheAttemptsOfEveryKindOfLevel() {
        CampaignLevel secret5 = new CampaignLevel(CampaignLevel.LevelType.Secret, 5);
        CampaignLevel mpd6 = new CampaignLevel(CampaignLevel.LevelType.MPD, 6);
        settings.recordLevelResult(level9, false, 10);
        settings.recordLevelResult(secret5, false, 10);
        settings.recordLevelResult(mpd6, false, 10);

        settings.resetCampaignProgress();

        assertEquals(0, settings.getLevelAttempts(level9));
        assertEquals(0, settings.getLevelAttempts(secret5));
        assertEquals(0, settings.getLevelAttempts(mpd6));
    }
}
