/*
 * Copyright (C) 2014-2025 OpenKeeper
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
package toniarts.openkeeper.view.lighting;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.asset.plugins.FileLocator;
import com.jme3.material.Material;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.shape.Box;
import com.jme3.texture.Texture;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.AssetUtils;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The terrain lights shine on a creature from all sides, by the place it
 * stands on
 */
class CreatureTerrainLightTest {

    private static final int TERRAIN_FLAG = 128;

    private final DesktopAssetManager assetManager = new DesktopAssetManager(true);
    private final LightRules lightRules = new LightRules();

    CreatureTerrainLightTest() {
        assetManager.registerLocator("assets", FileLocator.class);
    }

    @Test
    void creatureIsLitByThePlaceItStandsOn() {
        Geometry creature = createModel();
        creature.setLocalTranslation(3, 1, 4);
        AssetUtils.applyVertexLight(assetManager, creature, lightRules, false, false);
        assertEquals(new Vector3f(3, 1, 4), creature.getMaterial().getParamValue("CreaturePlace"));

        creature.setLocalTranslation(3.5f, 1, 4);
        AssetUtils.applyVertexLight(assetManager, creature, lightRules, false, false);
        assertEquals(new Vector3f(3.5f, 1, 4), creature.getMaterial().getParamValue("CreaturePlace"));
    }

    @Test
    void objectIsLitByItsFaces() {
        Geometry object = createModel();
        AssetUtils.applyVertexLight(assetManager, object, lightRules, false);
        assertNull(object.getMaterial().getParam("CreaturePlace"));
    }

    @Test
    void onlyTheLightOfATerrainIsMarked() {
        lightRules.addTorchLight(new Point(1, 1), Vector3f.ZERO, 100, 100, 100, 1f, 1.5f);
        lightRules.addTerrainLight(new Point(1, 1), Vector3f.ZERO, 100, 100, 100);
        Geometry model = createModel();
        lightRules.bindMaterials(List.of(model.getMaterial()));
        lightRules.update(0, null);

        Texture lightData = model.getMaterial().getTextureParam("LightData").getTextureValue();
        assertEquals(0, getFlags(lightData, 0) & TERRAIN_FLAG);
        assertEquals(TERRAIN_FLAG, getFlags(lightData, 1) & TERRAIN_FLAG);
    }

    /**
     * One texel of header, then three for every light, the last with its flags
     */
    private static int getFlags(Texture lightData, int light) {
        return (int) lightData.getImage().getData(0).asFloatBuffer().get((3 + 3 * light) * 4);
    }

    private Geometry createModel() {
        Geometry geometry = new Geometry("model", new Box(1, 1, 1));
        geometry.setMaterial(new Material(assetManager, "MatDefs/DkLighting/Vertex.j3md"));
        return geometry;
    }
}
