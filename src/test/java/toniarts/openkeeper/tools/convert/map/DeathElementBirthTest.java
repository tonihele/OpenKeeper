/* SPDX-License-Identifier: GPL-3.0-or-later */
package toniarts.openkeeper.tools.convert.map;

import com.jme3.effect.ParticleEmitter;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.Color;
import toniarts.openkeeper.view.effect.EffectManagerState;

import static org.junit.jupiter.api.Assertions.*;

class DeathElementBirthTest {
    @Test
    void unlistedReplacementUsesOneSlotAndItsExactWorldPosition() {
        verifyReplacement(false);
    }

    @Test
    void aListedReplacementReusesThePacketEmitterAtItsExactWorldPosition() {
        verifyReplacement(true);
    }

    private void verifyReplacement(boolean listed) {
        Effect generator = ShotEffectFixtures.timedCube(2);
        generator.setGenerateIds(listed ? List.of(1, 2) : List.of(1));
        generator.setGenerationSlots(generator.getGenerateIds());
        generator.setElementsPerTurn((short) 2);
        generator.setMinSpeedYz(2);
        generator.setMaxSpeedYz(2);
        generator.setLowerHeightLimit(40);
        generator.setUpperHeightLimit(40);
        EffectElement source = element(1, 1);
        source.setDeathElementId(2);
        EffectElement replacement = element(2, 20);
        IKwdFile data = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getEffect" -> generator;
                    case "getEffectElement" -> ((Number) args[0]).intValue() == 1 ? source : replacement;
                    default -> null;
                });
        var manager = new EffectManagerState(data, PortalGemEffectFixtures.assets());
        var scene = new Node();
        scene.setLocalTranslation(3, 2, 4);
        scene.rotate(0, FastMath.HALF_PI, 0);
        var effect = manager.loadSustained(scene, null, 1).getEffectNode();
        manager.update(.05f);

        ParticleEmitter sourceEmitter = (ParticleEmitter) effect.getChild("element1");
        assertEquals(2, sourceEmitter.getNumVisibleParticles());
        sourceEmitter.getParticles()[0].position.x += .25f;
        sourceEmitter.getParticles()[1].position.x -= .25f;
        var first = sourceEmitter.localToWorld(sourceEmitter.getParticles()[0].position, null);
        var second = sourceEmitter.localToWorld(sourceEmitter.getParticles()[1].position, null);
        manager.update(.05f);

        List<ParticleEmitter> emitters = effect.getChildren().stream()
                .filter(s -> "element2".equals(s.getName())).map(ParticleEmitter.class::cast).toList();
        assertEquals(listed ? 1 : 2, emitters.size());
        if (!listed) {
            assertTrue(emitters.stream().allMatch(emitter -> emitter.getMaxNumParticles() == 1));
        }
        var positions = emitters.stream().flatMap(emitter -> Arrays.stream(emitter.getParticles())
                .filter(particle -> particle.life > 0)
                .map(particle -> emitter.localToWorld(particle.position, null))).toList();
        assertTrue(positions.stream().anyMatch(world -> world.isSimilar(first, .0001f)));
        assertTrue(positions.stream().anyMatch(world -> world.isSimilar(second, .0001f)));
    }

    private static EffectElement element(int id, int hp) {
        EffectElement element = new EffectElement();
        element.setEffectElementId(id);
        element.setName("element" + id);
        element.setArtResource(new ArtResource("TestReplacement", ArtResource.ArtResourceType.ALPHA));
        element.setColor(new Color(255, 255, 255));
        element.setFlags(EnumSet.noneOf(EffectElement.EffectElementFlag.class));
        element.setMinHp(hp);
        element.setMaxHp(hp);
        element.setMinScale(1);
        element.setMaxScale(1);
        return element;
    }
}
