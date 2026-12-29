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

import com.jme3.asset.AssetManager;
import com.jme3.asset.TextureKey;
import com.jme3.material.Material;
import com.jme3.material.MaterialDef;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Quad;
import com.jme3.shader.VarType;
import com.jme3.texture.Image;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.controller.room.FiveByFiveRotatedController;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.utils.AssetUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The Dungeon Heart's texture follows its health
 */
class DungeonHeartHealthTest {

    private static final List<String> TEXTURES = List.of("DHeart.png", "DHeartDecay1.png", "DHeartDecay2.png",
            "DHeartDecay3.png", "DHeartDecay4.png");

    private final EntityData entityData = new DefaultEntityData();
    private final EntityId heart = entityData.createEntity();
    private final Geometry geometry = new Geometry("Heart", new Quad(1, 1));

    @Test
    void heartDecaysAFifthAtATime() {
        AssetManager assetManager = (AssetManager) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{AssetManager.class}, (proxy, method, args) -> {
                    Texture2D texture = new Texture2D(1, 1, Image.Format.RGBA8);
                    texture.setKey((TextureKey) args[0]);
                    return texture;
                });
        MaterialDef materialDef = new MaterialDef(assetManager, "Vertex");
        materialDef.addMaterialParamTexture(VarType.Texture2D, "DiffuseMap", ColorSpace.sRGB, null);
        geometry.setMaterial(new Material(materialDef));
        geometry.setUserData(KmfModelLoader.MATERIAL_ALTERNATIVE_TEXTURES, new ArrayList<>(TEXTURES));

        // Not an animation, so it stays without the assets
        geometry.setUserData(AssetUtils.USER_DATA_KEY_REMOVABLE, false);
        Node model = new Node();
        model.attachChild(geometry);
        entityData.setComponent(heart, new Health(300, 1000));
        ObjectViewControl control = new ObjectViewControl(heart, entityData,
                GameObjectFixtures.gameObject(FiveByFiveRotatedController.OBJECT_HEART_ID, null),
                new ObjectViewState(), assetManager, null);
        model.addControl(control);

        // It may have lost health when we first see it
        assertEquals("DHeartDecay3.png", textureAt(control, 300));

        // It heals
        assertEquals("DHeart.png", textureAt(control, 1000));
        assertEquals("DHeart.png", textureAt(control, 810));
        assertEquals("DHeartDecay1.png", textureAt(control, 790));
        assertEquals("DHeartDecay2.png", textureAt(control, 500));
        assertEquals("DHeartDecay4.png", textureAt(control, 100));
        assertEquals("DHeartDecay4.png", textureAt(control, 0));
        control.cleanup();
    }

    private String textureAt(ObjectViewControl control, int health) {
        entityData.setComponent(heart, new Health(health, 1000));
        control.controlUpdate(0.1f);
        return geometry.getMaterial().getTextureParam("DiffuseMap").getTextureValue().getKey().getName();
    }
}
