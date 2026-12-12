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

import com.jme3.asset.DesktopAssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Quad;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.view.lighting.LightRules;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The model lighting and blueprint helpers, with the real material definitions of the game
 */
class AssetUtilsLightingTest {

    private DesktopAssetManager assetManager;
    private LightRules lightRules;

    @BeforeEach
    void setUp() {
        assetManager = new DesktopAssetManager(true);
        lightRules = new LightRules();
    }

    private Geometry geometry(Material material) {
        Geometry geometry = new Geometry("geometry", new Quad(1, 1));
        geometry.setMaterial(material);
        return geometry;
    }

    private Node modelOf(Geometry geometry) {
        Node root = new Node();
        root.attachChild(geometry);
        return root;
    }

    private Material flat() {
        return new Material(assetManager, "MatDefs/DkLighting/Flat.j3md");
    }

    @Test
    void flatLightIsTakenFromTheLightRulesOnFlatMaterialsOnly() {
        Geometry flatGeometry = geometry(flat());
        Geometry unshadedGeometry = geometry(new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md"));
        Node model = new Node();
        model.attachChild(flatGeometry);
        model.attachChild(unshadedGeometry);
        lightRules.setGlobalAmbient(new ColorRGBA(0.1f, 0.2f, 0.3f, 1f));
        model.setLocalTranslation(3, 0, 4);

        AssetUtils.applyFlatLight(model, lightRules);
        AssetUtils.applyFlatLight(model, lightRules, true);

        assertEquals(new ColorRGBA(0.1f, 0.2f, 0.3f, 1f), flatGeometry.getMaterial().getParam("GlobalAmbient").getValue());
        assertNotNull(flatGeometry.getMaterial().getParam("FlatLight"));
        assertNull(unshadedGeometry.getMaterial().getParam("FlatLight"));
    }

    @Test
    void fullLightMakesFlatMaterialsWhite() {
        Geometry flatGeometry = geometry(flat());

        AssetUtils.applyFullLight(modelOf(flatGeometry));

        assertEquals(ColorRGBA.White, flatGeometry.getMaterial().getParam("FlatLight").getValue());
        assertEquals(ColorRGBA.BlackNoAlpha, flatGeometry.getMaterial().getParam("GlobalAmbient").getValue());
    }

    @Test
    void vertexLightReplacesTheFlatMaterialsAndSetsTheLightingParameters() {
        Material original = flat();
        original.setFloat("AlphaDiscardThreshold", 0.4f);
        Geometry geometry = geometry(original);
        Node model = modelOf(geometry);
        model.setLocalTranslation(2, 0, 5);

        AssetUtils.applyVertexLight(assetManager, model, lightRules, true);

        Material vertex = geometry.getMaterial();
        assertTrue(AssetUtils.isVertexMaterial(vertex));
        assertFalse(AssetUtils.isVertexMaterial(original));
        assertEquals(0.4f, (float) vertex.getParam("AlphaDiscardThreshold").getValue());
        assertEquals(0f, (float) vertex.getParam("MinLight").getValue());
        assertEquals(true, vertex.getParam("IgnoreObjectLights").getValue());
        assertEquals(1f, (float) vertex.getParam("AmbientScale").getValue());
        assertNotNull(vertex.getParam("MeshCenter"));

        // Already vertex lit, the material stays and the tile ambient can be left out
        AssetUtils.applyVertexLight(assetManager, model, lightRules, false, false);
        assertSame(vertex, geometry.getMaterial());
        assertEquals(0f, (float) vertex.getParam("AmbientScale").getValue());
        assertEquals(false, vertex.getParam("IgnoreObjectLights").getValue());
    }

    @Test
    void vertexLitModelsGoToFullBrightnessInTheHand() {
        Geometry geometry = geometry(flat());
        Node model = modelOf(geometry);
        AssetUtils.applyVertexLight(assetManager, model, lightRules, false);

        AssetUtils.applyFullLight(model);

        assertEquals(1f, (float) geometry.getMaterial().getParam("MinLight").getValue());
        assertEquals(1f, (float) geometry.getMaterial().getParam("RockFloor").getValue());
    }

    @Test
    void vertexMaterialKeepsTheAmbientAndTransparencyOfTheOriginal() {
        Material original = flat();
        original.setName("floor");
        original.setTransparent(true);

        Material vertex = AssetUtils.createVertexMaterial(assetManager, original, ColorRGBA.Blue);

        assertEquals("floor", vertex.getName());
        assertTrue(vertex.isTransparent());
        assertEquals(ColorRGBA.Blue, vertex.getParam("Ambient").getValue());
        assertTrue(AssetUtils.isVertexMaterial(vertex));
    }

    @Test
    void surfaceMaterialIsLitLikeTheGround() {
        Material original = flat();
        original.getAdditionalRenderState().setBlendMode(com.jme3.material.RenderState.BlendMode.Alpha);

        Material surface = AssetUtils.createDkSurfaceMaterial(assetManager, original);

        assertTrue(AssetUtils.isVertexMaterial(surface));
        assertEquals(com.jme3.material.RenderState.BlendMode.Alpha, surface.getAdditionalRenderState().getBlendMode());
        assertEquals(ColorRGBA.Black, surface.getParam("Ambient").getValue());
    }

    @Test
    void blueprintReplacesTheMaterialsAndRemovingItBringsThemBack() {
        Material original = flat();
        Geometry geometry = geometry(original);
        Geometry fixed = geometry(flat());
        fixed.setUserData(AssetUtils.USER_DATA_KEY_REMOVABLE, false);
        Node model = new Node();
        model.attachChild(geometry);
        model.attachChild(fixed);

        AssetUtils.setBlueprint(assetManager, model);

        assertEquals("Common/MatDefs/Misc/Unshaded.j3md", geometry.getMaterial().getMaterialDef().getAssetName());
        assertEquals(new ColorRGBA(0, 0, 0.8f, 0.4f), geometry.getMaterial().getParam("Color").getValue());
        assertFalse(AssetUtils.isVertexMaterial(fixed.getMaterial()));
        assertEquals("MatDefs/DkLighting/Flat.j3md", fixed.getMaterial().getMaterialDef().getAssetName(), "Not removable things are left alone");

        // A second blueprint pass must not lose the original
        AssetUtils.setBlueprint(assetManager, model);
        AssetUtils.removeBlueprint(model);

        assertSame(original, geometry.getMaterial());
    }

    @Test
    void modelsCanBePlacedOnTilesAndScaled() {
        Node model = new Node();

        AssetUtils.translateToTile(model, new Point(3, 7));
        AssetUtils.scale(model);

        assertEquals(new Vector3f(3, 0, 7), model.getLocalTranslation());
        assertEquals(new Vector3f(WorldUtils.TILE_WIDTH, WorldUtils.TILE_HEIGHT, WorldUtils.TILE_WIDTH), model.getLocalScale());
    }
}
