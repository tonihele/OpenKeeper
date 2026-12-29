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
package toniarts.openkeeper.view.effect;

import com.jme3.effect.Particle;
import com.jme3.effect.ParticleMesh;
import com.jme3.math.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests the animation of an effect's particles
 */
class EffectParticleEmitterTest {

    @Test
    void theAnimationGoesOnOneFrameATurnAndStaysOnTheLastOne() {
        // The blood, 8 frames in a life of 32 to 64 turns
        EffectParticleEmitter emitter = emitter();
        emitter.setAnimation(8, false);

        assertEquals(0, imageAt(emitter, 1.96f));
        assertEquals(1, imageAt(emitter, 1.94f));
        assertEquals(6, imageAt(emitter, 1.69f));
        assertEquals(7, imageAt(emitter, 1.64f));
        assertEquals(7, imageAt(emitter, 0.5f));
    }

    @Test
    void aLoopingAnimationStartsAgain() {
        // 8 images over 16 turns, like the mist
        EffectParticleEmitter emitter = emitter();
        emitter.setAnimation(16, true);

        assertEquals(7, imageAt(emitter, 1.24f));
        assertEquals(0, imageAt(emitter, 1.19f));
        assertEquals(1, imageAt(emitter, 1.09f));
    }

    private static EffectParticleEmitter emitter() {
        EffectParticleEmitter emitter = new EffectParticleEmitter("blood", ParticleMesh.Type.Triangle, 1, 0, 0, false, 0);
        emitter.setImagesX(8);
        return emitter;
    }

    private static int imageAt(EffectParticleEmitter emitter, float life) {
        Particle particle = new Particle();
        particle.startlife = 2f;
        particle.life = life;
        emitter.updateParticle(particle, 0.01f, new Vector3f(), new Vector3f());
        return particle.imageIndex;
    }
}
