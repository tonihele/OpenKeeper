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
package toniarts.openkeeper.tools.convert.conversion.task;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.KwdFixtureWorld;

import static org.junit.jupiter.api.Assertions.*;

class ConvertMapThumbnailsTest {

    @Test
    void failingThumbnailsAreNotFatal(@TempDir Path root) throws Exception {
        // The colour palette comes from the converted assets, which do not exist here
        KwdFixtureWorld.writeFiles(root, true, (int) GameLevel.LevFlag.IS_SKIRMISH_LEVEL.getFlagValue());
        Path out = root.resolve("thumbs");
        Files.createDirectories(out);
        Files.writeString(out.resolve("stale.png"), "old");

        ConvertMapThumbnails task = new ConvertMapThumbnails(root.toString() + File.separator, out.toString(), true);
        task.executeTask();

        assertFalse(Files.exists(out.resolve("stale.png")), "the destination is cleaned first");
        assertFalse(Files.exists(out.resolve("TestLevel.png")));
        assertEquals(toniarts.openkeeper.tools.convert.AssetsConverter.ConvertProcess.MAP_THUMBNAILS, task.getConvertProcess());
    }

    @Test
    void campaignMapsAreSkipped(@TempDir Path root) throws Exception {
        KwdFixtureWorld.writeFiles(root, true, (int) GameLevel.LevFlag.IS_SPECIAL_LEVEL.getFlagValue());
        Path out = root.resolve("thumbs");
        new ConvertMapThumbnails(root.toString() + File.separator, out.toString(), true).executeTask();
        try (var files = Files.list(out)) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void missingMapFolderIsNotFatal(@TempDir Path root) throws Exception {
        Path out = root.resolve("thumbs");
        new ConvertMapThumbnails(root.toString() + File.separator, out.toString(), true).executeTask();
        assertTrue(Files.isDirectory(out));
    }
}
