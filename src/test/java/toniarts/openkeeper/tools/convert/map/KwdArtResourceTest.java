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

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.tools.convert.map.ArtResource.ArtResourceType;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Each art resource type carries different data words
 */
class KwdArtResourceTest {

    private static final int SPRITE = 1;
    private static final int ALPHA = 2;
    private static final int ADDITIVE_ALPHA = 3;
    private static final int TERRAIN_MESH = 4;
    private static final int MESH = 5;
    private static final int PROCEDURAL_MESH = 7;
    private static final int MESH_COLLECTION = 8;
    private static final int UNKNOWN = 12;

    private static ArtResource load(Path base, KwdBytes art) throws IOException {
        Path level = KwdFixtureWorld.writeFiles(base, true);
        byte[] terrain = KwdBytes.block(MapDataTypeEnum.TERRAIN, 111, 112, 1, KwdItems.terrain("T", 20, 0, 0, art));
        KwdFixtureWorld.writeFile(base, "Data/editor/Terrain.kwd", terrain);
        return KwdFile.load(base.toString(), level).getTerrain((short) 20).getCompleteResource();
    }

    @Test
    void spriteTypesHaveSizeAndFrames(@TempDir Path base) throws IOException {
        for (int type : new int[]{SPRITE, ALPHA, ADDITIVE_ALPHA}) {
            Path dir = base.resolve("t" + type);
            ArtResource art = load(dir, new KwdBytes().art("Sprite", 0x4 | 0x2, type, 8192, 12288, 5));
            assertEquals(2f, art.getData(ArtResource.KEY_WIDTH).floatValue());
            assertEquals(3f, art.getData(ArtResource.KEY_HEIGHT).floatValue());
            assertEquals(5, art.getData(ArtResource.KEY_FRAMES).intValue());
            assertTrue(art.getFlags().contains(ArtResource.ArtResourceFlag.PLAYER_COLOURED));
            assertTrue(art.getDataKeys().contains("unknown_n"));
        }
    }

    @Test
    void meshHasScaleAndFrames(@TempDir Path base) throws IOException {
        ArtResource art = load(base, new KwdBytes().art("Mesh", 0, MESH, 6144, 9, 10));
        assertEquals(ArtResourceType.MESH, art.getType());
        assertEquals(1.5f, art.getData(ArtResource.KEY_SCALE).floatValue());
        assertEquals(9, art.getData(ArtResource.KEY_FRAMES).intValue());
        assertEquals(10, art.getData("unknown_1").intValue());
    }

    @Test
    void proceduralMeshHasAnId(@TempDir Path base) throws IOException {
        ArtResource art = load(base, new KwdBytes().art("Proc", 0, PROCEDURAL_MESH, 77, 1, 2));
        assertEquals(77, art.getData(ArtResource.KEY_ID).intValue());
        assertEquals(2, art.getData("unknown_2").intValue());
    }

    @Test
    void meshCollectionAndUnknownKeepTheRawWords(@TempDir Path base) throws IOException {
        ArtResource collection = load(base.resolve("a"), new KwdBytes().art("Group", 0, MESH_COLLECTION, 1, 2, 3));
        assertEquals(ArtResourceType.MESH_COLLECTION, collection.getType());
        assertEquals(3, collection.getData("unknown_3").intValue());
        ArtResource unknown = load(base.resolve("b"), new KwdBytes().art("Other", 0, UNKNOWN, 4, 5, 6));
        assertEquals(ArtResourceType.UNKNOWN, unknown.getType());
        assertEquals(4, unknown.getData("unknown_1").intValue());
    }

    @Test
    void terrainMeshKeepsTheRawWords(@TempDir Path base) throws IOException {
        ArtResource art = load(base, new KwdBytes().art("Terrain", 0, TERRAIN_MESH, 1, 2, 3));
        assertEquals(2, art.getData("unknown_2").intValue());
    }

    @Test
    void nameLessResourcesAreDropped(@TempDir Path base) throws IOException {
        assertNull(load(base, new KwdBytes().art("", 0, MESH, 1, 2, 3)));
    }
}
