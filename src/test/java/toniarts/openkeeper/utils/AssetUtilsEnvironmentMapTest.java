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

import com.jme3.asset.AssetInfo;
import com.jme3.asset.AssetKey;
import com.jme3.asset.AssetLocator;
import com.jme3.asset.AssetManager;
import com.jme3.asset.DesktopAssetManager;
import com.jme3.asset.TextureKey;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.scene.Geometry;
import com.jme3.scene.shape.Quad;
import com.jme3.texture.Image;
import com.jme3.texture.Texture2D;
import com.jme3.util.BufferUtils;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The Portal Gem reflects its environment map, nothing else does
 */
class AssetUtilsEnvironmentMapTest {

    private static final String ENVIRONMENT = "Textures/EnvmapK.png";

    /**
     * Which maps were found is remembered for good
     */
    @BeforeEach
    void forgetTheMapsFound() throws Exception {
        Field cache = AssetUtils.class.getDeclaredField("TEXTURE_MAP_CACHE");
        cache.setAccessible(true);
        ((Map<?, ?>) cache.get(null)).clear();
    }

    @Test
    void portalGemReflectsItsEnvironmentMap() {
        AssetManager assetManager = assetManager(true);
        Material gem = material(assetManager, "Textures/128gem1.png");

        AssetUtils.assignMapsToMaterial(geometry(gem), assetManager);

        assertEquals(ENVIRONMENT, gem.getTextureParam("EnvironmentMap").getTextureValue().getKey().getName());
        assertEquals(RenderState.FaceCullMode.Back, gem.getAdditionalRenderState().getFaceCullMode());
    }

    @Test
    void otherMaterialsHaveNoReflection() {
        AssetManager assetManager = assetManager(true);
        Material reaper = material(assetManager, "Textures/Horny_body.png");

        AssetUtils.assignMapsToMaterial(geometry(reaper), assetManager);

        assertNull(reaper.getParam("EnvironmentMap"));
        assertEquals(RenderState.FaceCullMode.Off, reaper.getAdditionalRenderState().getFaceCullMode());
    }

    @Test
    void gemIsDrawnWithoutReflectionWhenTheMapIsMissing() {
        AssetManager assetManager = assetManager(false);
        Material gem = material(assetManager, "Textures/128gem1.png");

        AssetUtils.assignMapsToMaterial(geometry(gem), assetManager);

        assertNull(gem.getParam("EnvironmentMap"));
    }

    private static AssetManager assetManager(boolean withEnvironmentMap) {
        DesktopAssetManager assetManager = new DesktopAssetManager(true);
        if (withEnvironmentMap) {
            assetManager.registerLocator("", EnvironmentMapLocator.class);
        }
        return assetManager;
    }

    private static Material material(AssetManager assetManager, String texture) {
        Texture2D diffuse = new Texture2D(new Image(Image.Format.RGBA8, 1, 1, BufferUtils.createByteBuffer(4)));
        diffuse.setKey(new TextureKey(texture, false));
        Material material = new Material(assetManager, AssetUtils.VERTEX_MATDEF);
        material.setTexture("DiffuseMap", diffuse);
        material.getAdditionalRenderState().setFaceCullMode(RenderState.FaceCullMode.Off);
        return material;
    }

    private static Geometry geometry(Material material) {
        Geometry geometry = new Geometry("geometry", new Quad(1, 1));
        geometry.setMaterial(material);
        return geometry;
    }

    /**
     * Has only the environment map
     */
    public static class EnvironmentMapLocator implements AssetLocator {

        @Override
        public void setRootPath(String rootPath) {
        }

        @Override
        public AssetInfo locate(AssetManager manager, AssetKey key) {
            if (!ENVIRONMENT.equals(key.getName())) {
                return null;
            }
            return new AssetInfo(manager, key) {
                @Override
                public InputStream openStream() {
                    try {
                        ByteArrayOutputStream png = new ByteArrayOutputStream();
                        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", png);
                        return new ByteArrayInputStream(png.toByteArray());
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }
            };
        }
    }
}
