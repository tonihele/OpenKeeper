/* SPDX-License-Identifier: GPL-3.0-or-later */
package toniarts.openkeeper.tools.convert.map;

import com.jme3.effect.Particle;
import com.jme3.effect.shapes.EmitterPointShape;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.view.effect.EffectParticleInfluencer;
import static org.junit.jupiter.api.Assertions.*;

class ParticleOrientationTest {

    private final EmitterPointShape shape =
            new EmitterPointShape(Vector3f.ZERO);

    @Test
    void healParticlesStayWithinAuthoredOrientationRange() {
        var influencer = new EffectParticleInfluencer(
                new EffectElement(), 64, 0);
        var particle = new Particle();

        boolean positive = false;
        boolean negative = false;

        for (int i = 0; i < 1000; i++) {
            influencer.influenceParticle(particle, shape);

            assertTrue(Math.abs(particle.angle - FastMath.PI)
                    <= FastMath.QUARTER_PI);
            assertEquals(0f, particle.rotateSpeed);

            positive |= particle.angle > FastMath.PI;
            negative |= particle.angle < FastMath.PI;
        }

        assertTrue(positive && negative);
    }

    @Test
    void spinIsIndependentlySampledInBothDirections() {
        var influencer = new EffectParticleInfluencer(
                new EffectElement(), 0, 32);
        var particle = new Particle();

        float maxSpin = 128f * FastMath.TWO_PI / 2048f * 20f;
        boolean positive = false;
        boolean negative = false;

        for (int i = 0; i < 1000; i++) {
            influencer.influenceParticle(particle, shape);

            assertEquals(FastMath.PI, particle.angle);
            assertTrue(Math.abs(particle.rotateSpeed)
                    <= maxSpin + 0.0001f);

            positive |= particle.rotateSpeed > 0;
            negative |= particle.rotateSpeed < 0;
        }

        assertTrue(positive && negative);
    }

    @Test
    void zeroRangesResetReusedParticleRotation() {
        var influencer = new EffectParticleInfluencer(
                new EffectElement(), 0, 0);
        var particle = new Particle();

        particle.angle = 2f;
        particle.rotateSpeed = 5f;

        influencer.influenceParticle(particle, shape);

        assertEquals(FastMath.PI, particle.angle);
        assertEquals(0f, particle.rotateSpeed);
    }
}
