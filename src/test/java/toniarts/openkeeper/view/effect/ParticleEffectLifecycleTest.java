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

import com.jme3.effect.ParticleMesh;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.map.EffectElement;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.ShotEffectFixtures;

import static org.junit.jupiter.api.Assertions.*;

class ParticleEffectLifecycleTest {
    @Test
    void solidSpawnIsRejectedWithoutElementDeath() {
        var emitter = emitter();
        var deaths = new AtomicInteger();
        emitter.setSolidTiles((x, z) -> x == 1);
        emitter.setDeathElement(position -> deaths.incrementAndGet());
        emitter.emitAt(new Vector3f(1, 2, 0));
        emitter.advanceParticles(.1f);

        assertEquals(0, emitter.getNumVisibleParticles());
        assertEquals(0, deaths.get());
    }

    @Test
    void solidCollisionKillsOnlyTheParticleThatHitsTheWall() {
        var emitter = emitter();
        var deaths = new AtomicInteger();
        emitter.setSolidTiles((x, z) -> x == 1);
        emitter.setDiesOnSolid(true);
        emitter.setDeathElement(position -> deaths.incrementAndGet());
        emitter.emitAt(new Vector3f(.4f, 2, 0));
        emitter.emitAt(new Vector3f(0, 2, 0));
        emitter.getParticles()[0].velocity.x = 4;
        emitter.advanceParticles(.05f);

        assertEquals(1, deaths.get());
        assertEquals(1, java.util.Arrays.stream(emitter.getParticles()).filter(p -> p.life > 0).count());
        assertEquals(0, java.util.Arrays.stream(emitter.getParticles()).filter(p -> p.life > 0)
                .findFirst().orElseThrow().position.x);
    }

    @Test
    void survivingParticleReflectsEvenWithZeroElasticity() {
        var emitter = emitter();
        emitter.setSolidTiles((x, z) -> x == 1);
        emitter.emitAt(new Vector3f(.4f, 2, 0));
        var particle = emitter.getParticles()[0];
        particle.velocity.x = 4;
        emitter.advanceParticles(.05f);

        assertTrue(particle.life > 0);
        assertEquals(-4, particle.velocity.x);
        assertEquals(.4f, particle.position.x, 1e-5);
    }

    @Test
    void nativeNextEffectUsesPreMovementPoseAndIncludesExpirationUpdate() {
        var emitter = emitter();
        var positions = new ArrayList<Vector3f>();
        var angles = new ArrayList<Float>();
        emitter.setNextEffect((position, angle) -> {
            positions.add(position);
            angles.add(angle);
        });
        emitter.emitAt(new Vector3f(0, 2, 0));
        var particle = emitter.getParticles()[0];
        particle.velocity.x = 4;
        particle.angle = .75f;

        emitter.updateFromControl(.05f);
        assertEquals(.1f, particle.life, "Scene traversal cannot age a new native particle");
        emitter.advanceParticles(.05f);
        emitter.advanceParticles(.1f);
        assertEquals(List.of(new Vector3f(0, 2, 0), new Vector3f(.2f, 2, 0)), positions);
        assertEquals(List.of(.75f, .75f), angles);
        assertEquals(0, emitter.getNumVisibleParticles());
    }

    @Test
    void particleNextEffectStartsAtFullLifeAndAdvancesOnNextManagerPass() {
        var data = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> method.getName().equals("getEffect")
                        ? ShotEffectFixtures.timedCube(1) : null);
        var manager = new EffectManagerState(data, null);
        var root = new Node();
        var emitter = emitter();
        emitter.setNextEffect((position, angle) ->
                manager.spawnParticleEffect(root, position, 337, (short) 0, angle, null));
        emitter.emitAt(new Vector3f(2, 3, 4));
        emitter.advanceParticles(.05f);
        assertEquals(1, root.getQuantity());
        assertEquals(new Vector3f(2, 3, 4), root.getChild(0).getLocalTranslation());

        manager.update(.025f);
        assertEquals(1, root.getQuantity());
        manager.update(.025f);
        assertEquals(0, root.getQuantity());
    }

    @Test
    void independentEffectsUseWorldYawAndRefreshFogAtTheirOwnPosition() {
        var definition = ShotEffectFixtures.timedCube(20);
        var manager = new EffectManagerState(effectData(definition), null);
        var scene = new Node();
        var parent = new Node();
        scene.attachChild(parent);
        parent.rotate(0, FastMath.HALF_PI, 0);
        var origin = manager.loadSustained(parent, Vector3f.ZERO, 1);
        var visible = new AtomicBoolean(false);
        var position = new Vector3f(2, 3, 4);
        origin.setFogVisibility(world -> !world.isSimilar(position, .0001f) || visible.get());

        manager.spawnParticleEffect(parent, position, 2, (short) 0, 0, origin);

        var child = parent.getChild(1);
        assertTrue(child.getWorldTranslation().isSimilar(position, .0001f));
        assertTrue(child.getWorldRotation().mult(Vector3f.UNIT_Z).isSimilar(Vector3f.UNIT_Z, .0001f));
        assertEquals(Node.CullHint.Always, child.getLocalCullHint());
        visible.set(true);
        manager.update(.05f);
        assertEquals(Node.CullHint.Inherit, child.getLocalCullHint());
        visible.set(false);
        manager.update(.05f);
        assertEquals(Node.CullHint.Always, child.getLocalCullHint());

        parent.removeFromParent();
        manager.update(.05f);
        assertNull(child.getParent(), "Independent effects do not survive scene detachment");
    }

    @Test
    void explicitOriginRemovalAlsoRemovesPendingIndependentlyParentedEffects() {
        var manager = new EffectManagerState(effectData(ShotEffectFixtures.timedCube(20)), null);
        var parent = new Node();
        var origin = manager.loadSustained(parent, Vector3f.ZERO, 1);
        manager.spawnParticleEffect(parent, Vector3f.UNIT_X, 2, (short) 0, 0, origin);

        origin.removeEffect();
        assertEquals(0, parent.getQuantity());
        manager.update(.05f);
        assertEquals(0, parent.getQuantity());
    }

    private static IKwdFile effectData(toniarts.openkeeper.tools.convert.map.Effect definition) {
        return (IKwdFile) Proxy.newProxyInstance(ParticleEffectLifecycleTest.class.getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> method.getName().equals("getEffect")
                        ? definition : null);
    }

    private static EffectParticleEmitter emitter() {
        var result = new EffectParticleEmitter("effect", ParticleMesh.Type.Triangle, 4, 0, 0, false, 0);
        result.setParticleInfluencer(new EffectParticleInfluencer(new EffectElement()));
        result.setGravity(0, 0, 0);
        result.setParticlesPerSec(0);
        result.setLowLife(.1f);
        result.setHighLife(.1f);
        result.setExternallyUpdated(true);
        return result;
    }
}
