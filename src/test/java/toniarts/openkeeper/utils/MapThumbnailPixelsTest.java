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
package toniarts.openkeeper.utils;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.awt.image.IndexColorModel;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.map.GameMap;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.Terrain.TerrainFlag;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The map thumbnail picks a palette index for each kind of tile. The palette itself comes from the game files, so
 * a synthetic one stands in.
 */
class MapThumbnailPixelsTest {

    private static final short ROCK = 1;
    private static final short PATH = 2;
    private static final short WALL = 3;
    private static final short GOLD = 4;
    private static final short GEMS = 5;
    private static final short IMPENETRABLE = 6;
    private static final short LAVA = 7;
    private static final short WATER = 8;
    private static final short ROOM = 9;
    private static final short CLAIMED = 10;
    private static final short UNKNOWN = 11;
    private static final short KEEPER = 3;

    private static Object previousColorModel;
    private static Field colorModelField;

    @BeforeAll
    static void installPalette() throws Exception {
        colorModelField = MapThumbnailGenerator.class.getDeclaredField("cm");
        colorModelField.setAccessible(true);
        previousColorModel = colorModelField.get(null);
        byte[] shades = new byte[64];
        for (int i = 0; i < shades.length; i++) {
            shades[i] = (byte) (i * 4);
        }
        colorModelField.set(null, new IndexColorModel(8, 64, shades, shades, shades));
    }

    @AfterAll
    static void restorePalette() throws Exception {
        colorModelField.set(null, previousColorModel);
    }

    private static Terrain terrain(short id, int gold, TerrainFlag... flags) {
        return TerrainFixtures.withMaxManaGain(TerrainFixtures.terrain(id, TerrainFixtures.flags(flags), gold, 0, 0, id), 0);
    }

    private static IKwdFile level(GameMap map) {
        Map<Short, Terrain> terrains = new HashMap<>();
        terrains.put(ROCK, terrain(ROCK, 0, TerrainFlag.SOLID));
        terrains.put(PATH, terrain(PATH, 0));
        terrains.put(WALL, terrain(WALL, 0, TerrainFlag.SOLID, TerrainFlag.OWNABLE));
        terrains.put(GOLD, terrain(GOLD, 500, TerrainFlag.SOLID, TerrainFlag.OWNABLE));
        terrains.put(GEMS, terrain(GEMS, 500, TerrainFlag.IMPENETRABLE));
        terrains.put(IMPENETRABLE, terrain(IMPENETRABLE, 0, TerrainFlag.IMPENETRABLE));
        terrains.put(LAVA, terrain(LAVA, 0, TerrainFlag.LAVA));
        terrains.put(WATER, terrain(WATER, 0, TerrainFlag.WATER));
        terrains.put(ROOM, terrain(ROOM, 0, TerrainFlag.OWNABLE, TerrainFlag.ROOM));
        terrains.put(CLAIMED, terrain(CLAIMED, 0, TerrainFlag.OWNABLE));
        terrains.put(UNKNOWN, terrain(UNKNOWN, 0, TerrainFlag.OWNABLE, TerrainFlag.SOLID));
        WorldFixtures.setLiquids(map, terrains.get(WATER), terrains.get(LAVA));
        return (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "getMap" -> map;
            case "getTerrain" -> terrains.get((Short) args[0]);
            default -> throw new UnsupportedOperationException(method.getName());
        });
    }

    private static int[] indexes(BufferedImage image) {
        byte[] data = ((DataBufferByte) image.getRaster().getDataBuffer()).getData();
        int[] result = new int[data.length];
        for (int i = 0; i < data.length; i++) {
            result[i] = data[i] & 0xff;
        }
        return result;
    }

    /** A 5x5 map: the border and an inner 3x3 filled with the given terrains row by row */
    private static GameMap map(short... inner) {
        short[][] terrains = new short[5][5];
        short[][] owners = new short[5][5];
        for (int y = 0; y < 5; y++) {
            for (int x = 0; x < 5; x++) {
                boolean edge = x == 0 || y == 0 || x == 4 || y == 4;
                terrains[y][x] = edge ? ROCK : inner[(y - 1) * 3 + (x - 1)];
                owners[y][x] = KEEPER;
            }
        }
        return TerrainFixtures.map(terrains, owners);
    }

    @Test
    void everyKindOfTileHasItsOwnPaletteIndex() {
        IKwdFile kwd = level(map(LAVA, WATER, GEMS,
                IMPENETRABLE, GOLD, ROCK,
                PATH, ROOM, CLAIMED));

        BufferedImage image = MapThumbnailGenerator.generateMap(kwd, null, null, false);

        assertEquals(5, image.getWidth());
        int[] pixels = indexes(image);
        assertEquals(46, pixels[0], "The edge of the map");
        assertEquals(46, pixels[4 * 5 + 4]);
        assertEquals(10, pixels[1 * 5 + 1], "Lava");
        assertEquals(8, pixels[1 * 5 + 2], "Water");
        assertEquals(4, pixels[1 * 5 + 3], "Gems");
        assertEquals(2, pixels[2 * 5 + 1], "Impenetrable rock");
        assertEquals(6, pixels[2 * 5 + 2], "Gold");
        assertEquals(1, pixels[3 * 5 + 1], "Dirt path");
        assertEquals(35 + KEEPER, pixels[3 * 5 + 2], "Room of keeper 1");
        assertEquals(25 + KEEPER, pixels[3 * 5 + 3], "Claimed path of keeper 1");
    }

    @Test
    void wallsAreRockWhenNotOwnableAndOwnedWhenOwnable() {
        IKwdFile kwd = level(map(ROCK, WALL, UNKNOWN,
                ROCK, ROCK, ROCK,
                ROCK, ROCK, ROCK));

        int[] pixels = indexes(MapThumbnailGenerator.generateMap(kwd, null, null, false));

        assertEquals(3, pixels[1 * 5 + 1], "Rock");
        assertEquals(15 + KEEPER, pixels[1 * 5 + 2], "Claimed wall");
        assertEquals(15 + KEEPER, pixels[1 * 5 + 3]);
    }

    @Test
    void imageIsScaledToTheWantedSizeKeepingTheAspectRatioIfAsked() {
        IKwdFile kwd = level(map(PATH, PATH, PATH, PATH, PATH, PATH, PATH, PATH, PATH));

        BufferedImage byWidth = MapThumbnailGenerator.generateMap(kwd, 20, null, true);
        assertEquals(20, byWidth.getWidth());
        assertEquals(20, byWidth.getHeight());

        BufferedImage byHeight = MapThumbnailGenerator.generateMap(kwd, null, 10, true);
        assertEquals(10, byHeight.getWidth());
        assertEquals(10, byHeight.getHeight());

        BufferedImage stretched = MapThumbnailGenerator.generateMap(kwd, 30, 10, false);
        assertEquals(30, stretched.getWidth());
        assertEquals(10, stretched.getHeight());

        // A size that is not a multiple of the map is super sampled into an RGB image
        BufferedImage sampled = MapThumbnailGenerator.generateMap(kwd, 12, 12, false);
        assertEquals(BufferedImage.TYPE_INT_RGB, sampled.getType());
        assertEquals(12, sampled.getWidth());
    }
}
