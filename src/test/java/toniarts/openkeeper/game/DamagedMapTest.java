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
package toniarts.openkeeper.game;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.utils.PathUtils;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Damaged maps in the maps folder are skipped, they don't keep the game from
 * starting
 */
class DamagedMapTest {

    @TempDir
    Path dkFolder;

    private String previousDkFolder;

    @BeforeEach
    void setUp() {
        previousDkFolder = PathUtils.getDKIIFolder();
        PathUtils.setDKIIFolder(dkFolder.toString() + File.separator);
    }

    @AfterEach
    void tearDown() {
        PathUtils.setDKIIFolder(previousDkFolder == null ? "" : previousDkFolder);
    }

    @Test
    void damagedMapsAreSkipped() throws IOException {
        Path maps = Files.createDirectories(dkFolder.resolve(PathUtils.DKII_MAPS_FOLDER));
        Files.createFile(maps.resolve("Empty.kwd"));
        Files.write(maps.resolve("CutOff.kwd"), new byte[]{(byte) 0xDC, 0, 0, 0, 4, 0, 0, 0, 0, 0, 0});

        assertTrue(new MapSelector().getMaps().isEmpty());
    }
}
