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
package toniarts.openkeeper.view.map.construction;

import com.jme3.asset.AssetManager;
import com.jme3.asset.DesktopAssetManager;
import com.jme3.asset.MaterialKey;
import com.jme3.asset.TextureKey;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.BatchNode;
import com.jme3.scene.Geometry;
import com.jme3.scene.shape.Quad;
import com.jme3.texture.Texture2D;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.utils.AssetUtils;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A water surface in a room's floor, like the pool of the Temple, has to stay
 * the animated, see-through surface it was made as. A burnt tile, of a wooden
 * bridge, gets the second material of its model, and only that tile
 */
class RoomConstructorTest {

    @Test
    void theWaterOfARoomKeepsItsMaterialAndStaysOutOfTheFloorBatch() {
        AssetManager assetManager = new DesktopAssetManager(true);

        Material sprite = new Material(assetManager, "MatDefs/LightingSprite.j3md");
        sprite.setInt("NumberOfTiles", 16);
        sprite.setInt("Speed", 8);
        sprite.setTransparent(true);
        sprite.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
        Material surface = AssetUtils.createDkSurfaceMaterial(assetManager, sprite);
        Geometry water = new Geometry("Water", new Quad(1, 1));
        water.setMaterial(surface);
        water.setQueueBucket(RenderQueue.Bucket.Transparent);

        Material stone = new Material(assetManager, "Common/MatDefs/Light/Lighting.j3md");
        Geometry floor = new Geometry("Floor", new Quad(1, 1));
        floor.setMaterial(stone);

        RoomInstance roomInstance = new RoomInstance(new Room());
        roomInstance.addCoordinate(new Point(0, 0));
        RoomConstructor constructor = new RoomConstructor(assetManager, roomInstance) {
            @Override
            protected BatchNode constructFloor() {
                BatchNode root = new BatchNode();
                root.attachChild(floor);
                root.attachChild(water);
                return root;
            }
        };
        constructor.construct(IFogOfWarInformation.ALWAYS_VISIBLE);

        // The water is as it was made, and gets the lights of the room
        assertSame(surface, water.getMaterial());
        assertEquals(16, (int) water.getMaterial().getParamValue("NumberOfTiles"));
        assertEquals(RenderState.BlendMode.Alpha, water.getMaterial().getAdditionalRenderState().getBlendMode());
        assertFalse(water.isGrouped());
        assertEquals(RenderQueue.Bucket.Transparent, water.getQueueBucket());
        assertTrue(constructor.getLightingMaterials().contains(surface));

        // The floor still is swapped and batched
        assertNotSame(stone, floor.getMaterial());
        assertTrue(AssetUtils.isVertexMaterial(floor.getMaterial()));
        assertTrue(floor.isGrouped());
    }

    @Test
    void onlyTheBurntTileGetsTheBurntMaterial() {
        Material planks = createPlanks("Materials/Planks_0.j3m", "Planks.png");
        Material burnt = createPlanks("Materials/Planks_1.j3m", "PlanksBurnt.png");
        AssetManager assetManager = new DesktopAssetManager(true) {
            @Override
            public Material loadMaterial(String name) {
                assertEquals("Materials/Planks_1.j3m", name);
                return burnt;
            }
        };
        List<Geometry> tiles = new ArrayList<>();
        RoomInstance roomInstance = new RoomInstance(new Room());
        roomInstance.addCoordinate(new Point(0, 0));
        roomInstance.addCoordinate(new Point(1, 0));
        RoomConstructor constructor = new RoomConstructor(assetManager, roomInstance) {
            @Override
            protected BatchNode constructFloor() {
                BatchNode root = new BatchNode();
                for (Point p : roomInstance.getCoordinates()) {
                    Geometry tile = new Geometry("Tile", new Quad(1, 1));
                    tile.setMaterial(planks);
                    tile.setUserData(KmfModelLoader.MATERIAL_ALTERNATIVE_TEXTURES, List.of("Planks.png", "PlanksBurnt.png"));
                    attachFloorTile(root, p, tile);
                    tiles.add(tile);
                }
                return root;
            }
        };
        constructor.setBurntTiles(List.of(new Point(1, 0)));

        constructor.construct(IFogOfWarInformation.ALWAYS_VISIBLE);

        assertSame(planks, tiles.get(0).getMaterial());
        assertSame(burnt, tiles.get(1).getMaterial());
    }

    private static Material createPlanks(String asset, String texture) {
        Texture2D diffuse = new Texture2D();
        diffuse.setKey(new TextureKey(texture));
        Material material = new Material(new DesktopAssetManager(true), AssetUtils.VERTEX_MATDEF);
        material.setKey(new MaterialKey(asset));
        material.setTexture("DiffuseMap", diffuse);
        return material;
    }
}
