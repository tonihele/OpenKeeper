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
package toniarts.openkeeper.tools.convert;

import com.jme3.asset.AssetInfo;
import com.jme3.asset.AssetKey;
import com.jme3.asset.AssetLocator;
import com.jme3.asset.AssetManager;
import com.jme3.asset.DesktopAssetManager;
import com.jme3.asset.MaterialKey;
import com.jme3.material.Material;
import com.jme3.material.RenderState.FaceCullMode;
import com.jme3.material.plugin.export.material.J3MExporter;
import com.jme3.material.plugins.J3MLoader;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.kmf.KmfFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The Portal Gem reflects the environment map its model names. All the other
 * models name one too, but don't show it yet
 */
class PortalGemMaterialTest {

    private static final int DOUBLE_SIDED = 0x02;
    private static final int IS_SHININESS_SET = 0x40;

    private final AssetManager assetManager = assetManager();

    @Test
    void portalGemReflectsItsEnvironmentMap() throws Exception {
        Material gem = convert("gem128gem1", "128gem1", "EnvmapK");

        assertEquals("Textures/EnvmapK.png", gem.getTextureParam("EnvironmentMap").getTextureValue().getKey().getName());
        assertEquals(FaceCullMode.Back, gem.getAdditionalRenderState().getFaceCullMode());
    }

    @Test
    void otherMaterialsHaveNoReflection() throws Exception {
        Material axe = convert("axe", "axe", "DefaultEnvMap");

        assertNull(axe.getParam("EnvironmentMap"));
        assertEquals(FaceCullMode.Off, axe.getAdditionalRenderState().getFaceCullMode());
    }

    @Test
    void reflectionIsInTheMaterialFile() throws Exception {
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        new J3MExporter().save(convert("gem128gem1", "128gem1", "EnvmapK"), file);

        Material loaded = (Material) new J3MLoader().load(assetInfo(assetManager, new MaterialKey("Materials/gem128gem1.j3m"), file.toByteArray()));

        assertEquals("Textures/EnvmapK.png", loaded.getTextureParam("EnvironmentMap").getTextureValue().getKey().getName());
        assertEquals(FaceCullMode.Back, loaded.getAdditionalRenderState().getFaceCullMode());
    }

    @SuppressWarnings("unchecked")
    private Material convert(String name, String texture, String environmentMap) throws Exception {
        KmfFile model = new KmfFile(model(name, texture, environmentMap));
        var getMaterials = KmfModelLoader.class.getDeclaredMethod("getMaterials", KmfFile.class, boolean.class, AssetInfo.class);
        getMaterials.setAccessible(true);
        var materials = (Map<Integer, List<Material>>) getMaterials.invoke(new KmfModelLoader(), model, false,
                new KmfAssetInfo(assetManager, new AssetKey<>(name), model, false));
        return materials.get(0).get(0);
    }

    /**
     * A model file with one double sided material and no mesh
     */
    private static byte[] model(String name, String texture, String environmentMap) {
        ByteBuffer file = ByteBuffer.allocate(256).order(ByteOrder.LITTLE_ENDIAN);
        text(file, "KMSH").putInt(0).putInt(17);
        text(file, "HEAD").putInt(0).putInt(1).putInt(0);
        text(file, "MATL").putInt(0).putInt(1);
        text(file, "MAT2").putInt(0);
        text(file, name).put((byte) 0).putInt(1);
        text(file, texture).put((byte) 0).putInt(DOUBLE_SIDED | IS_SHININESS_SET).putFloat(0).putFloat(1);
        text(file, environmentMap).put((byte) 0);
        text(file, "NONE");
        return file.array();
    }

    private static ByteBuffer text(ByteBuffer file, String text) {
        return file.put(text.getBytes(StandardCharsets.US_ASCII));
    }

    private static AssetManager assetManager() {
        DesktopAssetManager assetManager = new DesktopAssetManager(true);
        assetManager.registerLocator("", TextureLocator.class);
        return assetManager;
    }

    private static AssetInfo assetInfo(AssetManager manager, AssetKey<?> key, byte[] data) {
        return new AssetInfo(manager, key) {
            @Override
            public InputStream openStream() {
                return new ByteArrayInputStream(data);
            }
        };
    }

    /**
     * Has every converted texture
     */
    public static class TextureLocator implements AssetLocator {

        @Override
        public void setRootPath(String rootPath) {
        }

        @Override
        public AssetInfo locate(AssetManager manager, AssetKey key) {
            if (!key.getName().startsWith("Textures/")) {
                return null;
            }
            try {
                ByteArrayOutputStream png = new ByteArrayOutputStream();
                ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", png);
                return assetInfo(manager, key, png.toByteArray());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

}
