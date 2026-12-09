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
package toniarts.openkeeper.view.control;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.asset.TextureKey;
import com.jme3.material.Material;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer;
import com.jme3.scene.shape.Quad;
import com.jme3.texture.Image;
import com.jme3.texture.Texture2D;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.view.map.construction.SyntheticModels;

import static org.junit.jupiter.api.Assertions.*;

class SmallControlsTest {

    private static float[] heights(Geometry geometry) {
        FloatBuffer buffer = (FloatBuffer) geometry.getMesh().getBuffer(VertexBuffer.Type.Position).getData();
        float[] result = new float[buffer.limit() / 3];
        for (int i = 0; i < result.length; i++) {
            result[i] = buffer.get(i * 3 + 1);
        }
        return result;
    }

    @Test
    void lavaWavesMoveTheSurfaceVertically() {
        Geometry lava = new Geometry("lava", new Quad(4, 4));
        lava.addControl(new LavaWaveControl());
        float[] flat = heights(lava);

        lava.updateLogicalState(0.3f);
        lava.updateLogicalState(0.3f);

        float[] waving = heights(lava);
        boolean moved = false;
        for (int i = 0; i < flat.length; i++) {
            moved |= Math.abs(waving[i] - flat[i]) > 1e-4f;
            assertTrue(Math.abs(waving[i] - flat[i]) <= 0.08f + 1e-4f);
        }
        assertTrue(moved);
    }

    @Test
    void lavaWavesNeedAGeometryWithPositions() {
        Node node = new Node("node");
        node.addControl(new LavaWaveControl());
        node.updateLogicalState(0.1f);

        Geometry empty = new Geometry("empty", new Mesh());
        empty.addControl(new LavaWaveControl());
        empty.updateLogicalState(0.1f);
        empty.updateLogicalState(0.1f);

        assertNull(empty.getMesh().getBuffer(VertexBuffer.Type.Position));
    }

    @Test
    void aLavaWaveControlCanBeClonedForAnotherSpatial() {
        LavaWaveControl control = new LavaWaveControl();

        assertNotNull(control.cloneForSpatial(new Geometry("other", new Quad(1, 1))));
        assertNotSame(control, control.cloneForSpatial(null));
    }

    @Test
    void aTorchGetsAFlameThatIsSharedBetweenTorches() {
        var assets = SyntheticModels.assets();
        Node first = new Node("torch1");
        Node second = new Node("torch2");

        first.addControl(new TorchControl(null, assets, 0f));
        second.addControl(new TorchControl(null, assets, 1f));

        assertNotNull(first.getChild("torch flame"));
        assertNotNull(second.getChild("torch flame"));
        assertNotSame(first.getChild("torch flame"), second.getChild("torch flame"));
        first.updateLogicalState(0.1f);
        first.removeControl(TorchControl.class);
    }

    private static Geometry textured(String texture) {
        Geometry geometry = new Geometry("g", new Quad(1, 1));
        Material material = new Material(new DesktopAssetManager(true), "MatDefs/DkLighting/Flat.j3md");
        Texture2D diffuse = new Texture2D(new Image(Image.Format.RGBA8, 1, 1, BufferUtils.createByteBuffer(4), null,
                com.jme3.texture.image.ColorSpace.sRGB));
        diffuse.setKey(new TextureKey(texture));
        material.setTexture("DiffuseMap", diffuse);
        geometry.setMaterial(material);
        return geometry;
    }

    @Test
    void uniqueTexturesReplaceTheCommonOnesWhenTheGameHasThem() {
        Geometry geometry = textured("Textures/Imp.png");
        Material before = geometry.getMaterial();
        Node model = new Node("model");
        model.attachChild(geometry);

        CreatureVariantTextures.apply(model, SyntheticModels.assets());

        assertNotSame(before, geometry.getMaterial());
        assertEquals("Textures/Unique_Imp.png", geometry.getMaterial().getTextureParam("DiffuseMap").getTextureValue().getKey().getName());
        assertEquals("Textures/Imp.png", before.getTextureParam("DiffuseMap").getTextureValue().getKey().getName());
    }

    @Test
    void textureThatAreUniqueAlreadyOrHaveNoUniqueVersionStayAsTheyAre() {
        Geometry unique = textured("Textures/Unique_Imp.png");
        Geometry plain = textured("Textures/Imp.png");
        Geometry noDiffuse = new Geometry("flat", new Quad(1, 1));
        noDiffuse.setMaterial(new Material(new DesktopAssetManager(true), "Common/MatDefs/Misc/Unshaded.j3md"));
        Node model = new Node("model");
        model.attachChild(unique);
        model.attachChild(plain);
        model.attachChild(noDiffuse);
        Material uniqueBefore = unique.getMaterial();
        Material plainBefore = plain.getMaterial();

        CreatureVariantTextures.apply(model, new DesktopAssetManager(true));

        assertSame(uniqueBefore, unique.getMaterial());
        assertSame(plainBefore, plain.getMaterial());
    }
}
