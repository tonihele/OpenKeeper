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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import toniarts.openkeeper.utils.PathUtils;

/**
 * Writes a complete small map (the level file and every catalog it refers
 * to) in the KWD format to a directory.
 */
public final class KwdFixtureWorld {

    /**
     * The paths the level lists itself, the effect catalogs are added by the parser
     */
    static final int PATH_COUNT = 14;

    public static final String LEVEL_FILE = "Data/editor/maps/TestLevel.kwd";
    static final String MAP_FILE = "Data/editor/maps/TestLevelMap.kld";

    private KwdFixtureWorld() {
    }

    static IKwdFile write(Path base) throws IOException {
        Path level = writeFiles(base, true);
        return KwdFile.load(base.toString(), level);
    }

    /**
     * @return the level file
     */
    static Path writeFiles(Path base, boolean extendedLevel) throws IOException {
        return writeFiles(base, extendedLevel, 0x0001);
    }

    /**
     * @param levelFlags the level flags, see GameLevel.LevFlag
     * @return the level file
     */
    public static Path writeFiles(Path base, boolean extendedLevel, int levelFlags) throws IOException {
        Map<MapDataTypeEnum, String> paths = new LinkedHashMap<>();
        paths.put(MapDataTypeEnum.MAP, MAP_FILE);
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

        // The unlisted ones, the parser adds these
        writeFile(base, PathUtils.DKII_EDITOR_FOLDER + "Effects.kwd", effects());
        writeFile(base, PathUtils.DKII_EDITOR_FOLDER + "EffectElements.kwd", effectElements());

        writeFile(base, MAP_FILE, map());
        writeFile(base, "Data/editor/Terrain.kwd", terrain());
        writeFile(base, "Data/editor/Rooms.kwd", rooms());
        writeFile(base, "Data/editor/Traps.kwd", traps());
        writeFile(base, "Data/editor/Doors.kwd", doors());
        writeFile(base, "Data/editor/KeeperSpells.kwd", keeperSpells());
        writeFile(base, "Data/editor/CreatureSpells.kwd", creatureSpells());
        writeFile(base, "Data/editor/Creatures.kwd", creatures());
        writeFile(base, "Data/editor/Objects.kwd", objects());
        writeFile(base, "Data/editor/Shots.kwd", shots());
        writeFile(base, "Data/editor/maps/TestLevelPlayers.kld", players());
        writeFile(base, "Data/editor/maps/TestLevelThings.kld", things());
        writeFile(base, "Data/editor/maps/TestLevelTriggers.kld", triggers());
        writeFile(base, "Data/editor/maps/TestLevelVariables.kld", variables());
        return writeFile(base, LEVEL_FILE, level(paths, extendedLevel, levelFlags));
    }

    static Path writeFile(Path base, String relative, byte[] data) throws IOException {
        Path file = base.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.write(file, data);
        return file;
    }

    static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : parts) {
            out.writeBytes(part);
        }
        return out.toByteArray();
    }

    private static byte[] items(byte[]... items) {
        return concat(items);
    }

    static byte[] level(Map<MapDataTypeEnum, String> paths, boolean extended) {
        return level(paths, extended, 0x0001);
    }

    static byte[] level(Map<MapDataTypeEnum, String> paths, boolean extended, int levelFlags) {
        KwdBytes w = new KwdBytes();
        w.utf16("TestLevel.kwd", 64).utf16("A test level", 1024).utf16("Tester", 64).utf16("test@example.com", 64)
                .utf16("Some info", 1024);
        levelTexts(w, levelFlags);
        w.u8(2).u8(2);
        levelPlayers(w);
        w.str("Terr", 32);
        if (extended) {
            w.u8(1).u8(4).u8(1).u8(2).u16(88).u16(89).u16(90).u16(91).u16(92).u16(93).utf16("Hero", 32);
        }
        KwdBytes pathData = new KwdBytes();
        paths.forEach((type, path) -> pathData.i32(type.getValue()).i32(0).str(path, 64));
        pathData.i32(0).i32(1234);
        int dataSize = w.size() + 8 - 8;
        w.i32(222).i32(pathData.size());
        return KwdBytes.levelBlock(w.toBytes(), dataSize, paths.size(), 2, pathData.toBytes());
    }

    /** The size, the unknown bytes, the texts and the sound of the level header */
    private static void levelTexts(KwdBytes w, int levelFlags) {
        w.u16(66).u16(20);
        for (int i = 0; i < 520; i++) {
            w.u8(i & 0xFF);
        }
        for (int i = 0; i < 512; i++) {
            w.utf16(i == 0 ? "Hello" : i == 7 ? "World" : "", 20);
        }
        w.u16(levelFlags).str("LevelSound", 32).u8(3);
        for (int i = 0; i < 4; i++) {
            w.u8(i == 0 ? 1 : 0);
        }
        for (int i = 0; i < 4; i++) {
            w.u8(i == 1 ? 2 : 0);
        }
    }

    /** The player counts, the gold and the start positions of the level header */
    private static void levelPlayers(KwdBytes w) {
        w.u16(11).u16(12).u16(13).u16(14).u16(15).u16(16).u16(17).u16(18).u16(19);
        for (int i = 0; i < 8; i++) {
            w.u8(i == 0 ? 5 : i == 1 ? 6 : 0);
        }
        for (int i = 0; i < 8; i++) {
            w.u16(i == 0 ? 500 : i == 1 ? 600 : 0);
        }
    }

    static byte[] map() {
        KwdBytes w = new KwdBytes();
        // 3 x 2 tiles, row by row
        int[][] data = {{20, 0, 0, 1}, {20, 1, 1, 2}, {21, 1, 0, 3}, {22, 0, 0, 4}, {23, 1, 2, 5}, {20, 2, 2, 9}};
        for (int[] tile : data) {
            w.u8(tile[0]).u8(tile[1]).u8(tile[2]).u8(tile[3]);
        }
        return KwdBytes.mapBlock(3, 2, w.toBytes());
    }

    static byte[] terrain() {
        long solid = 0x1 | 0x20;
        KwdBytes rock = new KwdBytes().art("RockMesh", 0, 4, 7, 8, 9);
        byte[] payload = items(
                KwdItems.terrain("Rock", 20, solid, 14, rock),
                KwdItems.terrain("PortalTerrain", 21, 0x10, 0, new KwdBytes().noArt()),
                KwdItems.terrain("HeartTerrain", 22, 0x10, 0, new KwdBytes().noArt()),
                KwdItems.terrain("Water", 30, 0x80, 0, new KwdBytes().noArt()),
                KwdItems.terrain("Lava", 31, 0x100, 0, new KwdBytes().noArt()));
        return KwdBytes.block(MapDataTypeEnum.TERRAIN, 111, 112, 5, payload);
    }

    static byte[] rooms() {
        KwdBytes torch = new KwdBytes().artAnim("Torch", 0x8 | 0x10, 24, 12, 2, 3, 6, 8);
        byte[] payload = items(
                KwdItems.room("Portal", 3, 21, 0, 750, new KwdBytes().noArt()),
                KwdItems.room("Dungeon Heart", 5, 22, Room.RoomFlag.PLACEABLE_ON_LAND.getFlagValue(), 0, torch));
        return KwdBytes.block(MapDataTypeEnum.ROOMS, 121, 122, 2, payload);
    }

    static byte[] traps() {
        return KwdBytes.block(MapDataTypeEnum.TRAPS, 131, 132, 1, KwdItems.trap("Boulder", 4, 0, 300, 2));
    }

    static byte[] doors() {
        return KwdBytes.block(MapDataTypeEnum.DOORS, 141, 142, 1, KwdItems.door("Wooden", 2, 0, 200));
    }

    static byte[] keeperSpells() {
        return KwdBytes.block(MapDataTypeEnum.KEEPER_SPELLS, 151, 152, 1, KwdItems.keeperSpell("Lightning", 6, 0, 2));
    }

    static byte[] creatureSpells() {
        return KwdBytes.block(MapDataTypeEnum.CREATURE_SPELLS, 161, 162, 1, KwdItems.creatureSpell("Fireball", 9, 1));
    }

    static byte[] creatures() {
        KwdBytes walk = new KwdBytes().art("Walk", 0, 5, 0, 0, 0);
        byte[] first = items(
                KwdItems.creature("Imp", 1, 0x1 | 0x80, 0, 0, new KwdBytes().noArt()),
                KwdItems.creature("Horned", 3, 0x10000, 1, 2, walk));
        byte[] second = KwdItems.creatureExtra("Dwarf", 2, 0x1, 0);
        return concat(KwdBytes.block(MapDataTypeEnum.CREATURES, 171, 172, 2, first),
                KwdBytes.block(MapDataTypeEnum.CREATURES, 171, 172, 1, second));
    }

    static byte[] objects() {
        return KwdBytes.block(MapDataTypeEnum.OBJECTS, 241, 242, 1,
                KwdItems.object("Gem", 7, GameObject.ObjectFlag.OBJECT_TYPE_LEVEL_GEM.getFlagValue()));
    }

    static byte[] shots() {
        return KwdBytes.block(MapDataTypeEnum.SHOTS, 261, 262, 1, KwdItems.shot("Arrow", 12, 0, 1));
    }

    static byte[] effects() {
        return KwdBytes.block(MapDataTypeEnum.EFFECTS, 271, 272, 1, KwdItems.effect("Puff", 40, 0, new int[]{41, 0, 42}, 1));
    }

    static byte[] effectElements() {
        return KwdBytes.block(MapDataTypeEnum.EFFECT_ELEMENTS, 251, 252, 1, KwdItems.effectElement("Spark", 50, 0));
    }

    static byte[] players() {
        byte[] payload = items(KwdItems.player("Keeper 1", 1, 5000, true, 0, 7), KwdItems.player("Keeper 0", 0, 100, false, 1, 0));
        return KwdBytes.block(MapDataTypeEnum.PLAYERS, 181, 182, 2, payload);
    }

    static byte[] things() {
        byte[] payload = items(
                KwdItems.thingObject(8, 9, 7, 3, 250, 1),
                KwdItems.thingTrap(1, 2, 4, 1, 3),
                KwdItems.thingDoor(3, 4, 2, 1, 0x40),
                KwdItems.thingActionPoint(1, 2, 3, 4, 1, 2, "Start", 0),
                KwdItems.thingActionPoint(5, 6, 7, 8, 2, 0, "End", 0),
                KwdItems.thingNeutral(1, 2, 3, 6, 4, 0),
                KwdItems.thingGood(1, 2, 3, 7, 5, 1, 9),
                KwdItems.thingKeeper(1, 2, 3, 8, 6, 2),
                KwdItems.thingHeroParty("Party", 1, new int[]{4, 5}),
                KwdItems.thingDeadBody(1, 2, 3, 2, 1),
                KwdItems.thingEffectGenerator(5, 6, new int[]{40, 0, 0, 0}, 10, 2),
                KwdItems.thingRoom(5, 6, 1, 1, 3),
                KwdItems.thingCamera(1.5f, 1, 1),
                KwdItems.thing(999, new byte[6]));
        return KwdBytes.block(MapDataTypeEnum.THINGS, 191, 192, 14, payload);
    }

    static byte[] triggers() {
        byte[] gold = new KwdBytes().u8(4).u8(0).u8(1).u8(1).i32(1500).toBytes();
        byte[] create = new KwdBytes().u8(3).u8(1).u8(2).u8(0).u16(300).u16(400).toBytes();
        byte[] payload = items(
                KwdItems.triggerGeneric(30, 4, gold, 10, 11, 12),
                KwdItems.triggerAction(1, 1, create, 11, 0, 0),
                new KwdBytes().i32(99).i32(4).i32(0).toBytes());
        return KwdBytes.triggersBlock(2, 1, payload);
    }

    static byte[] variables() {
        byte[] payload = items(
                KwdItems.variable(Variable.CREATURE_POOL, 3, 40, 1),
                KwdItems.variable(Variable.AVAILABILITY, 1 | (2 << 16), 3, 3),
                KwdItems.variable(Variable.RESEARCH_ORDER, 1, 4, 80),
                KwdItems.variable(Variable.SACRIFICES_ID, 1 | (2 << 8) | (1 << 16) | (3 << 24), 0, 5),
                KwdItems.variable(Variable.CREATURE_STATS_ID, 1, 101, 2),
                KwdItems.variable(Variable.CREATURE_FIRST_PERSON_ID, 1, 55, 0),
                KwdItems.variable(Variable.PLAYER_ALLIANCE, 1, 2, 3),
                KwdItems.variable(Variable.UNKNOWN_77, 1, 2, 3),
                KwdItems.variable(3, 25, 0, 0));
        return KwdBytes.block(MapDataTypeEnum.VARIABLES, 231, 232, 9, payload);
    }
}
