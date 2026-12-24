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
package toniarts.openkeeper.view.effect;

import com.jme3.effect.ParticleMesh;
import com.jme3.renderer.queue.RenderQueue.Bucket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The sprites of effects are drawn after the ambient occlusion, which leaves the translucent bucket alone
 */
class EffectSpriteQueueTest {

    @Test
    void particlesAreDrawnAfterTheAmbientOcclusion() {
        var particles = new EffectParticleEmitter("mist", ParticleMesh.Type.Triangle, 1, 0, 0, false, 0);

        assertEquals(Bucket.Translucent, particles.getQueueBucket());
    }

    @Test
    void animatedSpritesAreDrawnAfterTheAmbientOcclusion() {
        assertEquals(Bucket.Translucent, new EffectGeometry("smoke").getQueueBucket());
    }
}
