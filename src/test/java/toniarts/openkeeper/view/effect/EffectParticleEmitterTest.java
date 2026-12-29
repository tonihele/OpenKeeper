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
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.lighting.LightRules;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Tests the colour and the animation of the particles of an effect
 */
class EffectParticleEmitterTest {

    // The rock chips of element 561
    private static final ColorRGBA OWN = new ColorRGBA(50 / 255f, 40 / 255f, 10 / 255f, 1f);

    @Test
    void theLightIsAddedToTheParticlesOwnColour() {
        EffectParticleEmitter emitter = emitter();

        assertColor(OWN, update(emitter, 1f));

        emitter.setLight(new ColorRGBA(0.25f, 0.5f, 2f, 1f));
        assertColor(new ColorRGBA(OWN.r + 0.25f, OWN.g + 0.5f, 1f, 1f), update(emitter, 1f));
    }

    @Test
    void onlyTheOwnColourFades() {
        EffectParticleEmitter emitter = emitter();
        emitter.setColorFade(new ParticleColorFade(OWN, true, false));
        emitter.setLight(new ColorRGBA(0.25f, 0.25f, 0.25f, 1f));

        // In its last step the own colour is black, the light stays
        assertColor(new ColorRGBA(0.25f, 0.25f, 0.25f, 1f), update(emitter, 1 / 20f));
    }

    @Test
    void eachParticleIsLitAtItsOwnPlace() {
        LightRules lightRules = new LightRules();
        // The light of a Claimed Path tile, objects and creatures don't get it
        lightRules.addTerrainLight(new Point(), new Vector3f(0, 1.5f, 0), 115, 97, 65);
        EffectParticleEmitter emitter = emitter();
        emitter.setLight(ColorRGBA.White);
        emitter.updateLights(lightRules);

        assertColor(new ColorRGBA(165 / 255f, 137 / 255f, 75 / 255f, 1f), update(emitter, 1f, new Vector3f(0, 1, 0)));
        assertColor(OWN, update(emitter, 1f, new Vector3f(0, 3, 0)));
        assertEquals(ColorRGBA.Black, lightRules.computeFlatLight(new Vector3f(0, 1, 0)));
    }

    private static EffectParticleEmitter emitter() {
        EffectParticleEmitter emitter = new EffectParticleEmitter("chips", ParticleMesh.Type.Triangle, 1, 0, 0, false, 0);
        emitter.setStartColor(OWN);
        emitter.setEndColor(OWN);
        return emitter;
    }

    private static Particle update(EffectParticleEmitter emitter, float life) {
        return update(emitter, life, new Vector3f());
    }

    private static Particle update(EffectParticleEmitter emitter, float life, Vector3f position) {
        Particle particle = new Particle();
        particle.position.set(position);
        particle.startlife = 2f;
        particle.life = life;
        emitter.updateParticle(particle, 0.01f, new Vector3f(), new Vector3f());
        return particle;
    }

    private static void assertColor(ColorRGBA expected, Particle particle) {
        assertEquals(expected.r, particle.color.r, 0.001f);
        assertEquals(expected.g, particle.color.g, 0.001f);
        assertEquals(expected.b, particle.color.b, 0.001f);
    }

    @Test
    void theAnimationGoesOnOneFrameATurnAndStaysOnTheLastOne() {
        // The blood, 8 frames in a life of 32 to 64 turns
        EffectParticleEmitter emitter = blood();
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
        EffectParticleEmitter emitter = blood();
        emitter.setAnimation(16, true);

        assertEquals(7, imageAt(emitter, 1.24f));
        assertEquals(0, imageAt(emitter, 1.19f));
        assertEquals(1, imageAt(emitter, 1.09f));
    }

    private static EffectParticleEmitter blood() {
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
