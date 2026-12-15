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
import com.jme3.asset.plugins.FileLocator;
import com.jme3.material.Material;
import com.jme3.texture.Texture;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.ArtResource.ArtResourceFlag;
import toniarts.openkeeper.tools.convert.map.ArtResource.ArtResourceType;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Animated textures put together from the frame images found by the asset manager. The images are made in a
 * temporary folder instead of the game's converted assets.
 */
class AssetUtilsTexturesTest {

    @TempDir
    Path assets;

    private DesktopAssetManager assetManager;

    @BeforeEach
    void setUp() throws IOException {
        assetManager = new DesktopAssetManager(true);
        assetManager.registerLocator(assets.toString(), FileLocator.class);
        Files.createDirectories(assets.resolve("Textures"));
    }

    private void frames(String name, int count, boolean alpha) throws IOException {
        for (int i = 0; i < count; i++) {
            BufferedImage image = new BufferedImage(4, 4, alpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
            image.setRGB(0, 0, 0xFF000000 | (i * 40) << 8);
            ImageIO.write(image, "png", assets.resolve("Textures").resolve(name + i + ".png").toFile());
        }
    }

    @Test
    void frameCountIsTheNumberOfConsecutiveImagesAndOneWithoutAnimation() throws IOException {
        frames("torchFlameTest", 3, true);
        ArtResource animated = WorldFixtures.artResource("torchFlameTest", ArtResourceType.ALPHA, 10, ArtResourceFlag.ANIMATING_TEXTURE);
        ArtResource missing = WorldFixtures.artResource("noSuchFramesTest", ArtResourceType.ALPHA, 10, ArtResourceFlag.ANIMATING_TEXTURE);
        ArtResource still = WorldFixtures.artResource("torchFlameTest", ArtResourceType.ALPHA, 10);

        assertEquals(3, AssetUtils.getAnimationFrameCount(animated, assetManager));
        assertEquals(1, AssetUtils.getAnimationFrameCount(missing, assetManager), "At least one");
        assertEquals(1, AssetUtils.getAnimationFrameCount(still, assetManager));
        // The second time comes from the cache
        assertEquals(3, AssetUtils.getAnimationFrameCount(animated, assetManager));
    }

    @Test
    void lightingSpriteMaterialHoldsAllTheFramesSideBySide() throws IOException {
        frames("sparkleSpriteTest", 4, true);
        ArtResource resource = WorldFixtures.artResource("sparkleSpriteTest", ArtResourceType.ALPHA, 12, ArtResourceFlag.ANIMATING_TEXTURE);

        Material material = AssetUtils.createLightningSpriteMaterial(resource, assetManager);

        assertEquals(4, material.getParam("NumberOfTiles").getValue());
        assertEquals(12, material.getParam("Speed").getValue());
        assertTrue(material.isTransparent());
        Texture texture = (Texture) material.getParam("DiffuseMap").getValue();
        assertEquals(16, texture.getImage().getWidth());
        assertEquals(4, texture.getImage().getHeight());
        // Cloned from the cache the next time
        assertNotNull(AssetUtils.createLightningSpriteMaterial(resource, assetManager));
    }

    @Test
    void opaqueAnimationsHaveNoAlphaAndNonAnimatedResourcesNoSpriteMaterial() throws IOException {
        frames("plainSpriteTest", 2, false);
        ArtResource opaque = WorldFixtures.artResource("plainSpriteTest", ArtResourceType.ADDITIVE_ALPHA, 0, ArtResourceFlag.ANIMATING_TEXTURE);
        ArtResource still = WorldFixtures.artResource("plainSpriteTest", ArtResourceType.ALPHA, 5);
        ArtResource selection = WorldFixtures.artResource("plainSpriteTest", ArtResourceType.ALPHA, 5, ArtResourceFlag.ANIMATING_TEXTURE,
                ArtResourceFlag.USE_ANIMATING_TEXTURE_FOR_SELECTION);

        Material material = AssetUtils.createLightningSpriteMaterial(opaque, assetManager);

        assertFalse(material.isTransparent());
        assertNull(AssetUtils.createLightningSpriteMaterial(still, assetManager));
        assertNull(AssetUtils.createLightningSpriteMaterial(selection, assetManager));
    }

    @Test
    void missingFramesLeaveAMaterialWithoutTexture() {
        ArtResource resource = WorldFixtures.artResource("ghostSpriteTest", ArtResourceType.ALPHA, 12, ArtResourceFlag.ANIMATING_TEXTURE);

        Material material = AssetUtils.createLightningSpriteMaterial(resource, assetManager);

        assertEquals(0, material.getParam("NumberOfTiles").getValue());
        assertNull(material.getParam("DiffuseMap"));
    }

    @Test
    void particleMaterialsGetTheirBlendModeFromTheArtType() throws IOException {
        frames("mistParticleTest", 2, true);
        ArtResource additive = WorldFixtures.artResource("mistParticleTest", ArtResourceType.ADDITIVE_ALPHA, 8, ArtResourceFlag.ANIMATING_TEXTURE);
        ArtResource alpha = WorldFixtures.artResource("mistParticleTest", ArtResourceType.ALPHA, 8, ArtResourceFlag.ANIMATING_TEXTURE);

        Material a = AssetUtils.createParticleMaterial(additive, assetManager);
        Material b = AssetUtils.createParticleMaterial(alpha, assetManager);

        assertEquals(com.jme3.material.RenderState.BlendMode.Additive, a.getAdditionalRenderState().getBlendMode());
        assertEquals(com.jme3.material.RenderState.BlendMode.Alpha, b.getAdditionalRenderState().getBlendMode());
        assertNotNull(a.getParam("Texture"));
    }
}
