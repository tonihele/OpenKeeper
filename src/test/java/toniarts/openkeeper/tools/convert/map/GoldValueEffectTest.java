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
package toniarts.openkeeper.tools.convert.map;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.asset.TextureKey;
import com.jme3.effect.ParticleEmitter;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.renderer.queue.RenderQueue.Bucket;
import com.jme3.scene.Node;
import com.jme3.texture.Image;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.jme3.texture.image.ColorSpace;
import com.jme3.util.BufferUtils;
import java.lang.reflect.Proxy;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.AssetUtils;
import toniarts.openkeeper.view.effect.EffectManagerState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The digits of a gold value
 */
class GoldValueEffectTest {

    private final DesktopAssetManager assetManager = new DesktopAssetManager(true) {
        @Override
        public Texture loadTexture(TextureKey key) {
            Texture texture = new Texture2D(new Image(Image.Format.RGBA8, 1, 1, BufferUtils.createByteBuffer(4), ColorSpace.Linear));
            texture.setKey(key);
            return texture;
        }
    };

    @Test
    void digitsAreUpright() {
        ArtResource image = new ArtResource("GoldValueEffectTestDigit", ArtResource.ArtResourceType.ALPHA);
        EffectElement seven = new EffectElement();
        seven.setName("InGameDigit7");
        seven.setArtResource(image);
        seven.setMinHp(48);
        seven.setMaxHp(48);
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> Map.of(33, seven));

        Node parent = new Node();
        new EffectManagerState(level, assetManager).loadGoldValue(parent, Vector3f.ZERO, 77, new Camera(800, 600));

        Node value = (Node) parent.getChild(0);
        assertEquals(2, value.getQuantity());
        for (var digit : value.getChildren()) {
            Texture texture = ((ParticleEmitter) digit).getMaterial().getTextureParam("Texture").getTextureValue();
            assertTrue(((TextureKey) texture.getKey()).isFlipY());
            assertEquals(Bucket.Translucent, digit.getQueueBucket());
        }

        // The other effects draw the same picture as before
        Texture shared = AssetUtils.createParticleMaterial(image, assetManager).getTextureParam("Texture").getTextureValue();
        assertFalse(((TextureKey) shared.getKey()).isFlipY());
    }
}
