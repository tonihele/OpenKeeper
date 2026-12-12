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
package toniarts.openkeeper.tools.convert.kmf;

import com.jme3.asset.AssetKey;
import com.jme3.asset.DesktopAssetManager;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.asset.plugins.FileLocator;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.tools.convert.KmfAssetInfo;
import toniarts.openkeeper.tools.convert.KmfModelLoader;

import static org.junit.jupiter.api.Assertions.*;

class KmfModelLoaderTest {

    private static Node load(byte[] data, Path dir) throws Exception {
        for (String name : new String[]{"rock_a", "rock_b", "glass"}) {
            Path file = dir.resolve("Textures").resolve(name + ".png");
            Files.createDirectories(file.getParent());
            ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB), "png", file.toFile());
        }
        var assets = new DesktopAssetManager(true);
        assets.registerLocator(dir.toString(), FileLocator.class);
        var info = new KmfAssetInfo(assets, new AssetKey<>("model.kmf"), new KmfFile(data), false);
        return (Node) new KmfModelLoader().load(info);
    }

    @Test
    void meshBecomesAGeometryPerSprite(@TempDir Path dir) throws Exception {
        Node root = load(KmfFileTest.mesh(), dir);
        Node mesh = (Node) root.getChild("Cube");
        assertNotNull(mesh);
        // Y and Z are swapped and mirrored from the file's coordinate system
        assertEquals(1f, mesh.getLocalTranslation().x);
        assertEquals(-3f, mesh.getLocalTranslation().y);
        assertEquals(2f, mesh.getLocalTranslation().z);
        int[] triangles = {0};
        int[] geometries = {0};
        mesh.depthFirstTraversal(spatial -> {
            if (spatial instanceof Geometry geometry) {
                geometries[0]++;
                triangles[0] += geometry.getMesh().getTriangleCount();
                assertNotNull(geometry.getMaterial().getTextureParam("DiffuseMap"));
            }
        });
        // Only the first level of detail is used: two triangles in the first sprite, the second has none
        assertEquals(2, triangles[0]);
        assertTrue(geometries[0] >= 1);
    }

    @Test
    void groupBecomesLinksToTheParts(@TempDir Path dir) throws Exception {
        Node root = load(KmfFileTest.grop(), dir);
        Node group = (Node) root.getChild("MeshGroup");
        assertEquals(2, group.getQuantity());
        assertEquals("PartA", group.getChild(0).getUserData(KmfModelLoader.GROUP_PART_NAME));
        assertEquals(1f, group.getChild(0).getLocalTranslation().x);
        assertEquals(-3f, group.getChild(0).getLocalTranslation().y);
    }

    @Test
    void animationKeepsTheFrameFactorFunction(@TempDir Path dir) throws Exception {
        Node root = load(KmfFileTest.animWithShortIndices(), dir);
        Node anim = (Node) root.getChild("Walk");
        assertEquals("WRAP", anim.getUserData(KmfModelLoader.FRAME_FACTOR_FUNCTION));
        assertNotNull(anim.getControl(com.jme3.anim.AnimComposer.class));
        assertNotNull(anim.getControl(com.jme3.anim.AnimComposer.class).getAnimClips());
        assertNotNull(anim.getUserData(KmfModelLoader.ANIM_FRONT_POINT));
        assertEquals(1, anim.getQuantity());
        // The control point refers to a sprite that does not exist, so it is ignored
        assertNull(anim.getUserData(KmfModelLoader.ANIM_CONTROL_POINT + 3));
    }
}
