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
package toniarts.openkeeper.tools.convert.map;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.utils.PathUtils;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Loading variations and failures of the map file reader
 */
class KwdFileLoadingTest {

    private static void doubleFile(Path base, String relative) throws IOException {
        Path file = base.resolve(relative);
        byte[] data = Files.readAllBytes(file);
        Files.write(file, KwdFixtureWorld.concat(data, data));
    }

    @Test
    void catalogsRepeatedInAFileOverrideTheEarlierOnes(@TempDir Path base) throws IOException {
        Path level = KwdFixtureWorld.writeFiles(base, true);
        for (String file : new String[]{"Terrain.kwd", "Rooms.kwd", "Traps.kwd", "Doors.kwd", "KeeperSpells.kwd",
            "CreatureSpells.kwd", "Objects.kwd", "Shots.kwd", "maps/TestLevelPlayers.kld", "maps/TestLevelThings.kld",
            "maps/TestLevelTriggers.kld", "maps/TestLevelVariables.kld"}) {
            doubleFile(base, "Data/editor/" + file);
        }
        doubleFile(base, PathUtils.DKII_EDITOR_FOLDER + "Effects.kwd");
        doubleFile(base, PathUtils.DKII_EDITOR_FOLDER + "EffectElements.kwd");
        doubleFile(base, KwdFixtureWorld.LEVEL_FILE);

        IKwdFile kwd = KwdFile.load(base.toString(), level);
        assertEquals(5, kwd.getTerrainList().size());
        assertEquals(2, kwd.getThings(Thing.Object.class).size(), "things are appended");
        assertEquals(1, kwd.getTraps().size());
        assertEquals(2, kwd.getPlayers().size());
        assertFalse(kwd.getVariables().isEmpty());
        assertEquals("TestLevel", kwd.getGameLevel().getName());
    }

    @Test
    void levelWithoutTheExtendedHeader(@TempDir Path base) throws IOException {
        Path level = KwdFixtureWorld.writeFiles(base, false);
        IKwdFile kwd = KwdFile.load(base.toString(), level);
        assertEquals("TestLevel", kwd.getGameLevel().getName());
        assertNull(kwd.getGameLevel().getHeroName());
        assertEquals(1, kwd.getGameLevel().getRewardPrev().size());
    }

    @Test
    void globalOverridesReplaceTheDefaultEffectCatalogs(@TempDir Path base) throws IOException {
        KwdFixtureWorld.writeFiles(base, true);
        Files.delete(base.resolve(PathUtils.DKII_EDITOR_FOLDER + "Effects.kwd"));
        Files.delete(base.resolve(PathUtils.DKII_EDITOR_FOLDER + "EffectElements.kwd"));
        KwdFixtureWorld.writeFile(base, "Data/editor/Globals.kwd",
                KwdFixtureWorld.concat(KwdFixtureWorld.effects(), KwdFixtureWorld.effectElements()));

        Map<MapDataTypeEnum, String> paths = new LinkedHashMap<>();
        paths.put(MapDataTypeEnum.GLOBALS, "Data/editor/Globals.kwd");
        paths.put(MapDataTypeEnum.MAP, KwdFixtureWorld.MAP_FILE);
        paths.put(MapDataTypeEnum.TERRAIN, "Data/editor/Terrain.kwd");
        paths.put(MapDataTypeEnum.ROOMS, "Data/editor/Rooms.kwd");
        paths.put(MapDataTypeEnum.TRAPS, "Data/editor/Traps.kwd");
        paths.put(MapDataTypeEnum.DOORS, "Data/editor/Doors.kwd");
        paths.put(MapDataTypeEnum.KEEPER_SPELLS, "Data/editor/KeeperSpells.kwd");
        paths.put(MapDataTypeEnum.CREATURE_SPELLS, "Data/editor/CreatureSpells.kwd");
        paths.put(MapDataTypeEnum.CREATURES, "Data/editor/Creatures.kwd");
        paths.put(MapDataTypeEnum.OBJECTS, "Data/editor/Objects.kwd");
        paths.put(MapDataTypeEnum.SHOTS, "Data/editor/Shots.kwd");
        paths.put(MapDataTypeEnum.PLAYERS, "Data/editor/maps/TestLevelPlayers.kld");
        paths.put(MapDataTypeEnum.THINGS, "Data/editor/maps/TestLevelThings.kld");
        paths.put(MapDataTypeEnum.TRIGGERS, "Data/editor/maps/TestLevelTriggers.kld");
        paths.put(MapDataTypeEnum.VARIABLES, "Data/editor/maps/TestLevelVariables.kld");
        Path level = KwdFixtureWorld.writeFile(base, KwdFixtureWorld.LEVEL_FILE, KwdFixtureWorld.level(paths, true));

        IKwdFile kwd = KwdFile.load(base.toString(), level);
        assertEquals(paths.size(), kwd.getGameLevel().getPaths().size());
        assertNotNull(kwd.getEffect(40));
        assertNotNull(kwd.getEffectElement(50));
        // The MAP is always read first
        assertEquals(MapDataTypeEnum.GLOBALS, kwd.getGameLevel().getPaths().get(0).getId());
    }

    @Test
    void infoCanBeLoadedWithoutTheCatalogs(@TempDir Path base) throws IOException {
        Path level = KwdFixtureWorld.writeFiles(base, true);
        IKwdMap info = KwdFile.loadInfo(base.toString() + File.separator, level);
        assertEquals("TestLevel", info.getGameLevel().getName());
        assertEquals(3, info.getMap().getWidth());
        assertEquals(2, info.getMap().getHeight());
        // Full data on request, and only once
        IKwdFile full = info.load();
        assertSame(full, info.load());
        assertEquals(5, full.getTerrainList().size());
        IKwdMap other = KwdFile.loadInfo(base.toString() + File.separator, level);
        assertEquals(0, info.compareTo(other));
    }

    @Test
    void infoLoadingAcceptsABaseFolderWithoutATrailingSeparator(@TempDir Path base) throws IOException {
        Path level = KwdFixtureWorld.writeFiles(base, true);
        IKwdMap info = KwdFile.loadInfo(base.toString(), level);
        assertEquals(3, info.getMap().getWidth());
        assertEquals(5, info.load().getTerrainList().size());
    }

    @Test
    void corruptedCreatureSpellCheckIsRejected(@TempDir Path base) throws IOException {
        Path level = KwdFixtureWorld.writeFiles(base, true);
        byte[] spells = Files.readAllBytes(base.resolve("Data/editor/CreatureSpells.kwd"));
        spells[12] = 99;
        Files.write(base.resolve("Data/editor/CreatureSpells.kwd"), spells);
        RuntimeException e = assertThrows(RuntimeException.class, () -> KwdFile.load(base.toString(), level));
        assertTrue(e.getCause().getMessage().contains("corrupted") || e.getCause().getCause().getMessage().contains("corrupted"));
    }

    @Test
    void missingCatalogFails(@TempDir Path base) throws IOException {
        Path level = KwdFixtureWorld.writeFiles(base, true);
        Files.delete(base.resolve("Data/editor/Shots.kwd"));
        assertThrows(RuntimeException.class, () -> KwdFile.load(base.toString(), level));
    }

    @Test
    void missingLevelFileFails(@TempDir Path base) {
        assertThrows(RuntimeException.class, () -> KwdFile.load(base.toString(), base.resolve("none.kwd")));
    }

    @Test
    void levelWithABadCheckValueIsRejected(@TempDir Path base) throws IOException {
        Path level = KwdFixtureWorld.writeFiles(base, true);
        byte[] data = Files.readAllBytes(level);
        // checkThree sits right before the content size, after the fixed part
        int pos = 56 + 25683;
        data[pos] = 1;
        Files.write(level, data);
        RuntimeException e = assertThrows(RuntimeException.class, () -> KwdFile.load(base.toString(), level));
        assertNotNull(e.getCause());
    }
}
