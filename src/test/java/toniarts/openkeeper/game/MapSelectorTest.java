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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.tools.convert.map.GameLevel.LevFlag;
import toniarts.openkeeper.tools.convert.map.IKwdMap;
import toniarts.openkeeper.tools.convert.map.KwdFixtureWorld;
import toniarts.openkeeper.utils.PathUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The map selection of the skirmish, multiplayer and My Pet Dungeon menus, on
 * a Dungeon Keeper II folder with synthetic level files
 */
class MapSelectorTest {

    @TempDir
    Path dkFolder;

    private String originalDkFolder;

    @BeforeEach
    void writeMaps() throws IOException {
        originalDkFolder = PathUtils.getDKIIFolder();

        // The fixture names every level "TestLevel", the copies get other names of the same length
        long skirmish = LevFlag.IS_SKIRMISH_LEVEL.getFlagValue();
        long multiplayer = LevFlag.IS_MULTIPLAYER_LEVEL.getFlagValue();
        long mpd = LevFlag.IS_MY_PET_DUNGEON_LEVEL.getFlagValue();
        Path maps = KwdFixtureWorld.writeFiles(dkFolder, true, (int) mpd).getParent();
        byte[] petLevel = Files.readAllBytes(maps.resolve("TestLevel.kwd"));
        KwdFixtureWorld.writeFiles(dkFolder, true, (int) skirmish);
        byte[] skirmishLevel = Files.readAllBytes(maps.resolve("TestLevel.kwd"));
        KwdFixtureWorld.writeFiles(dkFolder, true, (int) (skirmish | multiplayer));

        Files.write(maps.resolve("Abyssland.kwd"), rename(skirmishLevel, "Abyssland"));
        Files.write(maps.resolve("PetLevel1.kwd"), rename(petLevel, "PetLevel1"));
        Files.writeString(maps.resolve("readme.txt"), "not a level");

        PathUtils.setDKIIFolder(dkFolder.toString() + java.io.File.separator);
    }

    @AfterEach
    void restoreFolder() {
        PathUtils.setDKIIFolder(originalDkFolder == null ? "" : originalDkFolder);
    }

    private static byte[] rename(byte[] level, String name) {
        byte[] from = "TestLevel".getBytes(StandardCharsets.UTF_16LE);
        byte[] to = name.getBytes(StandardCharsets.UTF_16LE);
        assertEquals(from.length, to.length);
        byte[] result = level.clone();
        for (int i = 0; i + from.length <= result.length; i++) {
            boolean match = true;
            for (int j = 0; j < from.length && match; j++) {
                match = result[i + j] == from[j];
            }
            if (match) {
                System.arraycopy(to, 0, result, i, to.length);
                return result;
            }
        }
        throw new AssertionError("no level name in the file");
    }

    private static List<String> names(List<IKwdMap> maps) {
        return maps.stream().map(map -> map.getGameLevel().getName()).toList();
    }

    @Test
    void theLevelsAreSortedIntoTheirModes() {
        MapSelector selector = new MapSelector();

        assertFalse(selector.isSkirmish());
        assertFalse(selector.isMPD());
        assertEquals(List.of("TestLevel"), names(selector.getMaps()), "multiplayer by default");

        selector.setSkirmish(true);
        assertTrue(selector.isSkirmish());
        assertEquals(List.of("Abyssland", "TestLevel"), names(selector.getMaps()), "sorted by name");

        selector.setSkirmish(false);
        selector.setMPD(true);
        assertTrue(selector.isMPD());
        assertEquals(List.of("PetLevel1"), names(selector.getMaps()));
    }

    @Test
    void aRandomPickNeverRepeatsTheCurrentMap() {
        MapSelector selector = new MapSelector();
        selector.setSkirmish(true);

        IKwdMap first = selector.getMap();
        assertNotNull(first);
        assertSame(first, selector.getMap(), "the pick is kept");
        for (int i = 0; i < 10; i++) {
            IKwdMap previous = selector.getMap();
            selector.random();
            assertNotSame(previous, selector.getMap());
        }
    }

    @Test
    void theOnlyMapIsAlwaysPicked() {
        MapSelector selector = new MapSelector();
        IKwdMap only = selector.getMaps().get(0);

        selector.random();
        assertSame(only, selector.getMap());
        selector.random();
        assertSame(only, selector.getMap());
    }

    @Test
    void changingTheModeForgetsTheMap() {
        MapSelector selector = new MapSelector();
        IKwdMap multiplayerMap = selector.getMap();

        selector.setSkirmish(false);
        assertSame(multiplayerMap, selector.getMap(), "same mode, same map");

        selector.setMPD(true);
        assertEquals("PetLevel1", selector.getMap().getGameLevel().getName());
        selector.setMPD(true);
        assertEquals("PetLevel1", selector.getMap().getGameLevel().getName());

        selector.reset();
        assertFalse(selector.isMPD());
        assertFalse(selector.isSkirmish());
        assertSame(multiplayerMap, selector.getMap());
    }

    @Test
    void mapsCanBeSelectedByIndexAndByName() {
        MapSelector selector = new MapSelector();
        selector.setSkirmish(true);

        selector.selectMap(1);
        assertEquals("TestLevel", selector.getMap().getGameLevel().getName());

        IKwdMap abyss = selector.getMap("Abyssland");
        assertNotNull(abyss);
        assertEquals("Abyssland", abyss.getGameLevel().getName());
        assertSame(abyss, selector.getMap(), "found by name, it is the current map");

        assertNull(selector.getMap("Nowhere"));
        assertSame(abyss, selector.getMap(), "an unknown name keeps the current map");
    }

    @Test
    void withoutMapsThereIsNoPick() throws IOException {
        try (var files = Files.list(dkFolder.resolve(PathUtils.DKII_MAPS_FOLDER))) {
            for (Path file : files.toList()) {
                if (file.toString().endsWith(".kwd")) {
                    Files.delete(file);
                }
            }
        }
        MapSelector selector = new MapSelector();

        assertTrue(selector.getMaps().isEmpty());
        assertNull(selector.getMap());
        assertNull(selector.getMap("TestLevel"));
    }

    @Test
    void aMissingMapFolderGivesNoMaps(@TempDir Path empty) {
        PathUtils.setDKIIFolder(empty.toString() + java.io.File.separator);
        MapSelector selector = new MapSelector();

        selector.setSkirmish(true);
        assertTrue(selector.getMaps().isEmpty());
        selector.setMPD(true);
        assertTrue(selector.getMaps().isEmpty());
    }
}
