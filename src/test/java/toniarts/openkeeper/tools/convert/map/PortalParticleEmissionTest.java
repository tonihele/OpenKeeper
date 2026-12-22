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

import com.jme3.effect.Particle;
import com.jme3.effect.ParticleEmitter;
import com.jme3.effect.ParticleMesh;
import com.jme3.effect.shapes.EmitterPointShape;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.effect.EffectParticleInfluencer;
import toniarts.openkeeper.view.effect.VisualEffect;

import static org.junit.jupiter.api.Assertions.*;

class PortalParticleEmissionTest {
    @Test
    void delayedUpdatesEmitOnePacketAndAdvanceLifeByElapsedNativeSteps() throws Exception {
        Fixture f = new Fixture();
        f.effect.generateThroughoutLifetime();
        assertEquals(0, f.emitter.getParticlesPerSec());
        assertEquals(0, f.emitter.getNumVisibleParticles());
        assertTrue(f.emitter.getMaxNumParticles() >= 6 * 40);
        assertTrue(f.effect.update(0.4f)); // Eight native steps, one packet.
        assertEquals(6, f.emitter.getNumVisibleParticles());
        assertTrue(f.effect.update(0.55f)); // Eleven native steps, one packet.
        assertEquals(12, f.emitter.getNumVisibleParticles());
        assertTrue(f.effect.update(0.6f)); // Twelve native steps; generator expires.
        assertEquals(18, f.emitter.getNumVisibleParticles());
        assertTrue(f.effect.update(0.5f));
        assertEquals(18, f.emitter.getNumVisibleParticles(), "Existing particles survive generator expiry");
    }

    @Test
    void regularUpdatesEmitForThirtyNativeSteps() throws Exception {
        Fixture f = new Fixture();
        f.effect.generateThroughoutLifetime();
        assertTrue(f.effect.update(0.025f));
        assertEquals(0, f.emitter.getNumVisibleParticles());
        assertTrue(f.effect.update(0.025f));
        assertEquals(6, f.emitter.getNumVisibleParticles());
        for (int step = 1; step < 30; step++) {
            assertTrue(f.effect.update(0.05f));
        }
        assertEquals(180, f.emitter.getNumVisibleParticles());
        assertTrue(f.effect.update(0.05f));
        assertEquals(180, f.emitter.getNumVisibleParticles());
    }

    @Test
    void particleUsesAuthoredVerticalSpeedWithoutAdditionalRandomizationOrCap() {
        EffectElement element = new EffectElement();
        element.setMinSpeedYz(3);
        element.setMaxSpeedYz(3);
        Particle particle = new Particle();
        new EffectParticleInfluencer(element).influenceParticle(particle, new EmitterPointShape(Vector3f.ZERO));
        assertEquals(0, particle.velocity.x, 0f);
        assertEquals(3 * 20f / 16f, particle.velocity.y, 0f);
        assertEquals(0, particle.velocity.z, 0f);
    }

    @Test
    void stationaryCoverupRemainsStationary() {
        Particle particle = new Particle();
        new EffectParticleInfluencer(new EffectElement()).influenceParticle(particle, new EmitterPointShape(Vector3f.ZERO));
        assertEquals(0, particle.velocity.length(), 0f);
    }

    @Test
    void removingSourceRemovesCoverupAndStopsEffect() throws Exception {
        Fixture f = new Fixture();
        f.effect.removeEffect();
        assertEquals(0, f.root.getQuantity());
        f.effect.generateThroughoutLifetime();
        assertFalse(f.effect.update(0.1f));
    }

    @Test
    void invisibleMovingGeneratorLeavesStationaryParticlesAtSuccessiveOrigins() throws Exception {
        Fixture f = new Fixture();
        f.definition.setMinSpeedYz(2f);
        f.definition.setMaxSpeedYz(2f);
        f.effect.generateThroughoutLifetime();
        var originField = VisualEffect.class.getDeclaredField("generationOrigin");
        originField.setAccessible(true);
        f.emitter.setParticleInfluencer(new EffectParticleInfluencer(new EffectElement(),
                (Vector3f) originField.get(f.effect)));
        f.effect.update(.05f);
        Particle first = java.util.Arrays.stream(f.emitter.getParticles()).filter(p -> p.life > 0).findFirst().orElseThrow();
        assertEquals(.125f, first.position.y, 1e-6);
        f.effect.update(.05f);
        assertEquals(.125f, first.position.y, 1e-6, "Earlier trail elements do not follow the generator");
        assertEquals(6, java.util.Arrays.stream(f.emitter.getParticles())
                .filter(p -> p.life > 0 && Math.abs(p.position.y - .25f) < 1e-6).count());
    }

    @Test
    void chainedAndGeneratedEffectsAlsoGenerateThroughoutTheirOwnLifetimes() throws Exception {
        Effect parent = ShotEffectFixtures.emptyEffect();
        parent.setGenerationType(Effect.GenerationType.CUBE_GEN);
        parent.setFlags(EnumSet.of(Effect.EffectFlag.GENERATE_EFFECTS));
        parent.setGenerateIds(List.of(120));
        parent.setNextEffectId(121);
        parent.setMinHp(4); parent.setMaxHp(4); parent.setElementsPerTurn((short) 1);
        Effect child = ShotEffectFixtures.emptyEffect();
        child.setGenerationType(Effect.GenerationType.CUBE_GEN);
        child.setMinHp(3); child.setMaxHp(3);
        IKwdFile data = (IKwdFile) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (p, m, a) -> m.getName().equals("getEffect")
                        ? (((Number) a[0]).intValue() == 119 ? parent : child) : null);
        var effect = new EffectManagerState(data, null).loadSustained(new Node(), null, 119);
        var childrenField = VisualEffect.class.getDeclaredField("effects");
        childrenField.setAccessible(true);
        var lifeField = VisualEffect.class.getDeclaredField("generationStepsRemaining");
        lifeField.setAccessible(true);
        var children = (List<?>) childrenField.get(effect);
        assertEquals(1, children.size(), "Only the next effect initializes immediately");
        assertEquals(3, lifeField.getInt(children.get(0)));

        effect.update(.09f);

        assertEquals(2, children.size());
        assertEquals(2, lifeField.getInt(children.get(0)));
        assertEquals(3, lifeField.getInt(children.get(1)), "New effects keep full HP on creation");
        effect.update(.015f); // Crosses the shared tick boundary using the prior remainder.
        assertEquals(3, children.size());
        assertEquals(2, lifeField.getInt(children.get(1)));
    }

    @Test
    void enablingSustainedGenerationAgainDoesNotRestartIt() throws Exception {
        Fixture f = new Fixture();
        f.effect.generateThroughoutLifetime();
        f.effect.update(.05f);

        assertEquals(6, f.emitter.getNumVisibleParticles());

        f.effect.generateThroughoutLifetime();

        assertEquals(6, f.emitter.getNumVisibleParticles(),
                "Repeated activation must not clear existing particles");

        f.effect.update(.05f);
        assertEquals(12, f.emitter.getNumVisibleParticles());
    }

    @Test
    void delayedUpdateMovesOnceAndLeavesTheFinalPacketAlive() throws Exception {
        Fixture f = new Fixture(true);
        f.definition.setMinSpeedYz(2f);
        f.definition.setMaxSpeedYz(2f);
        f.resetGeneration();

        var originField = VisualEffect.class.getDeclaredField("generationOrigin");
        originField.setAccessible(true);

        f.effect.update(2f);

        Vector3f origin = (Vector3f) originField.get(f.effect);

        assertEquals(.125f, origin.y, 1e-6, "Movement takes one step despite forty elapsed ticks");
        assertEquals(6, f.emitter.getNumVisibleParticles(),
                "A delayed update still emits only one packet");
        assertTrue(f.effect.update(.05f));
        assertEquals(.25f, origin.y, 1e-6, "Movement continues while existing particles drain");
        assertEquals(6, f.emitter.getNumVisibleParticles(), "Expired generators stop emitting");
    }

    @Test
    void generatorAppliesGravityThenDragBeforeMoving() throws Exception {
        Fixture f = new Fixture(true);
        f.definition.setMass(-.2f);
        f.definition.setAirFriction(.01f);
        var originField = VisualEffect.class.getDeclaredField("generationOrigin");
        originField.setAccessible(true);

        f.effect.update(.05f);

        assertEquals(.0105f, ((Vector3f) originField.get(f.effect)).y, 1e-6);
    }

    @Test
    void shotAttachmentHoldsRootEmissionUntilRelease() throws Exception {
        Fixture f = new Fixture();
        f.effect.generateThroughoutLifetime();
        f.effect.attachToShot(f.root);
        f.effect.update(2f);
        f.effect.update(.05f);
        assertEquals(12, f.emitter.getNumVisibleParticles());

        f.effect.finishShotAttachment(false);
        assertTrue(f.effect.update(.05f));
        assertEquals(12, f.emitter.getNumVisibleParticles());
    }

    @Test
    void briefShotEventGivesItsRootOnlyOneGenerationOpportunity() throws Exception {
        Fixture f = new Fixture();
        f.effect.generateThroughoutLifetime();
        f.effect.allowOneGenerationUpdate();
        f.effect.update(.01f);
        assertEquals(0, f.emitter.getNumVisibleParticles());

        f.effect.update(.07f);
        f.effect.update(.05f);
        assertEquals(6, f.emitter.getNumVisibleParticles());
    }

    @Test
    void detachedChainKeepsItsPositionAndTracksFogAfterShotCleanup() throws Exception {
        Effect parent = ShotEffectFixtures.timedCube(2);
        parent.setNextEffectId(120);
        Effect child = ShotEffectFixtures.timedCube(3);
        IKwdFile data = (IKwdFile) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (p, m, a) -> m.getName().equals("getEffect")
                        ? (((Number) a[0]).intValue() == 119 ? parent : child) : null);
        Node scene = new Node();
        Node shot = new Node();
        shot.setLocalTranslation(2, 0, 0);
        scene.attachChild(shot);
        var effect = new EffectManagerState(data, null).loadSustained(shot, null, 119);
        Node chain = (Node) effect.getEffectNode().getChild(0);

        effect.attachToShot(scene);
        var visible = new java.util.concurrent.atomic.AtomicBoolean(false);
        effect.setFogVisibility(position -> position.x != 2 || visible.get());
        shot.setLocalTranslation(4, 0, 0);
        effect.finishShotAttachment(true);
        assertSame(scene, chain.getParent());
        assertEquals(2, chain.getWorldTranslation().x);
        assertEquals(Node.CullHint.Always, chain.getLocalCullHint());
        visible.set(true);
        assertTrue(effect.update(.05f));
        assertEquals(Node.CullHint.Inherit, chain.getLocalCullHint());
        assertTrue(effect.update(.05f));
        assertFalse(effect.update(.05f));
        assertNull(chain.getParent());
    }

    @Test
    void infiniteGeneratorResetsItsOriginAndClock() throws Exception {
        Effect definition = ShotEffectFixtures.timedCube(1);
        definition.setMinSpeedYz(2f);
        definition.setMaxSpeedYz(2f);
        IKwdFile data = (IKwdFile) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (p, m, a) -> m.getName().equals("getEffect") ? definition : null);
        var effect = new EffectManagerState(data, null).loadSustained(new Node(), null, 119, true);
        var origin = VisualEffect.class.getDeclaredField("generationOrigin");
        origin.setAccessible(true);
        var life = VisualEffect.class.getDeclaredField("generationStepsRemaining");
        life.setAccessible(true);

        assertTrue(effect.update(.07f));
        assertEquals(Vector3f.ZERO, origin.get(effect));
        assertEquals(1, life.getInt(effect));
        assertTrue(effect.update(.03f));
        assertEquals(1, life.getInt(effect));
        effect.removeEffect();
        assertFalse(effect.update(.05f));
    }

    @Test
    void latePortalActivationKeepsElapsedMovementAndStopsMovingAtExpiry() throws Exception {
        Fixture f = new Fixture();
        f.definition.setMinSpeedYz(2);
        f.definition.setMaxSpeedYz(2);
        f.effect.generateThroughoutLifetime();

        f.effect.update(.4f);
        var field = VisualEffect.class.getDeclaredField("generationOrigin");
        field.setAccessible(true);
        var origin = (Vector3f) field.get(f.effect);
        assertEquals(1, origin.y, .0001f);

        f.effect.update(2f);
        float finalPosition = origin.y;
        f.effect.update(.05f);
        assertEquals(finalPosition, origin.y);
        assertEquals(12, f.emitter.getNumVisibleParticles());
    }

    @Test
    void lateActivatedInfiniteEffectRestartsWithFreshLifetimeAndOrigin() throws Exception {
        Effect definition = ShotEffectFixtures.timedCube(2);
        definition.setMinSpeedYz(2);
        definition.setMaxSpeedYz(2);
        var effect = new VisualEffect(new EffectManagerState(null, null), new Node(), null, definition, true);
        effect.generateThroughoutLifetime();
        var field = VisualEffect.class.getDeclaredField("generationOrigin");
        field.setAccessible(true);

        effect.update(.05f);
        assertEquals(.125f, ((Vector3f) field.get(effect)).y, .0001f);
        effect.update(.05f);
        assertEquals(Vector3f.ZERO, field.get(effect), "The origin resets when the old cycle drains");
        effect.update(.05f);
        assertEquals(.125f, ((Vector3f) field.get(effect)).y, .0001f);
    }

    private static final class Fixture {
        final Node root = new Node();
        final ParticleEmitter emitter = new ParticleEmitter("mist", ParticleMesh.Type.Triangle, 6);
        final VisualEffect effect;
        final Effect definition = new Effect();

        Fixture() throws Exception {
            this(false);
        }

        @SuppressWarnings("unchecked")
        Fixture(boolean nativeCube) throws Exception {
            definition.setFlags(EnumSet.of(Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS));
            definition.setGenerateIds(List.of());
            definition.setElementsPerTurn((short) 6);
            definition.setMinHp(30);
            definition.setMaxHp(30);
            if (nativeCube) {
                definition.setGenerationType(Effect.GenerationType.CUBE_GEN);
                definition.setGenerateIds(List.of(1));
                var data = (IKwdFile) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                        new Class<?>[]{IKwdFile.class}, (p, m, a) -> m.getName().equals("getEffect") ? definition : null);
                effect = new EffectManagerState(data, null).loadSustained(root, null, 119);
                var pools = VisualEffect.class.getDeclaredField("cubeEmitters");
                pools.setAccessible(true);
                ((Map<Integer, Spatial>) pools.get(effect)).put(1, emitter);
                emitter.setNumParticles(18);
                emitter.setParticlesPerSec(0);
            } else {
                effect = new VisualEffect(new EffectManagerState(null, null), root, definition);
            }
            EffectElement element = new EffectElement();
            element.setMaxHp(40);
            // Inject a plain jME emitter to test lifecycle without a graphics context or converted DKII assets.
            var field = VisualEffect.class.getDeclaredField("effectElements");
            field.setAccessible(true);
            ((Map<Spatial, EffectElement>) field.get(effect)).put(emitter, element);
            ((Node) root.getChild(0)).attachChild(emitter);
        }
        void resetGeneration() throws Exception {
            var reset = VisualEffect.class.getDeclaredMethod("resetGeneration");
            reset.setAccessible(true);
            reset.invoke(effect);
        }
    }
}
