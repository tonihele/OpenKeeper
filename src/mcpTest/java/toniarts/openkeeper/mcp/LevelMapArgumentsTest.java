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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.Point;

/** The parts of level_map that need no game: the rectangles of a group and the fog setting of the start */
class LevelMapArgumentsTest {

    @Test
    void theRectanglesCoverExactlyTheTiles() {
        // An L: a block of 4x2 and one tile below its left end
        List<Point> tiles = new ArrayList<>();
        for (int x = 30; x <= 33; x++) {
            tiles.add(new Point(x, 12));
            tiles.add(new Point(x, 13));
        }
        tiles.add(new Point(30, 14));
        assertEquals(List.of(List.of(30, 12, 33, 13), List.of(30, 14, 30, 14)), LevelMapTools.rectangles(tiles));
        // A ring keeps its hole
        List<Point> ring = new ArrayList<>();
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 3; x++) {
                if (x != 1 || y != 1) {
                    ring.add(new Point(x, y));
                }
            }
        }
        assertEquals(List.of(List.of(0, 0, 2, 0), List.of(0, 1, 0, 2), List.of(2, 1, 2, 2), List.of(1, 2, 1, 2)),
                LevelMapTools.rectangles(ring));
    }

    @Test
    void onlyTheStartOfTheGameSwitchesTheFogOn() throws IOException {
        assertFalse(LevelMapTools.fogFromStart(null), "off without -PmcpFog");
        assertFalse(LevelMapTools.fogFromStart("false"));
        assertTrue(LevelMapTools.fogFromStart(""), "-PmcpFog has an empty value");
        assertTrue(LevelMapTools.fogFromStart("true"));
        // and runWithMcp hands it to the game under the name the tool reads
        String gradle = Files.readString(Path.of("gradle", "mcp-world.gradle"));
        assertTrue(gradle.contains("systemProperty '" + LevelMapTools.FOG_PROPERTY + "', project.property('mcpFog')"), gradle);
    }
}
