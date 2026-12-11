/* SPDX-License-Identifier: GPL-3.0-or-later */
package toniarts.openkeeper.tools.convert.map;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.asset.TextureKey;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.AssetUtils;
import static org.junit.jupiter.api.Assertions.assertEquals;

class AdditiveParticleTest {
    @Test
    void additiveSparklesUseOneOneRatherThanMultiplyingByTextureAlphaAgain() {
        var assets = new DesktopAssetManager(true) {
            @Override public Texture loadTexture(TextureKey key) { return new Texture2D(); }
        };
        ArtResource art = art(ArtResource.ArtResourceType.ADDITIVE_ALPHA, "synthetic additive sparkle");
        assertEquals(BlendMode.Additive,
                AssetUtils.createParticleMaterial(art, assets).getAdditionalRenderState().getBlendMode());
        ArtResource plain = art(ArtResource.ArtResourceType.ALPHA, "synthetic alpha particle");
        assertEquals(BlendMode.Alpha,
                AssetUtils.createParticleMaterial(plain, assets).getAdditionalRenderState().getBlendMode());
    }

    private static ArtResource art(ArtResource.ArtResourceType type, String name) {
        var art = new ArtResource();
        art.setType(type);
        art.setName(name);
        art.setFlags(EnumSet.noneOf(ArtResource.ArtResourceFlag.class));
        return art;
    }
}
