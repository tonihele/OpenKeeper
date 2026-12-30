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

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The objective image of the briefing and the debriefing is found by the name
 * of the level
 */
class ObjectiveImageTest {

    @Test
    void theNameOfALevelCanBeAPath() {
        assertEquals("Textures/Obj_Shots/D__Maps_Track-0.png", getObjectiveImage("D:\\Maps\\Track", 0));
    }

    @Test
    void campaignLevelsKeepTheirName() {
        assertEquals("Textures/Obj_Shots/Level6a-1.png", getObjectiveImage("Level6a", 1));
    }

    private static String getObjectiveImage(String levelName, int index) {
        return MainMenuScreenController.getObjectiveImage(levelName, index).replace('\\', '/');
    }
}
