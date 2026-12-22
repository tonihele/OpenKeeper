/*
 * Copyright (C) 2026 OpenKeeper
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
