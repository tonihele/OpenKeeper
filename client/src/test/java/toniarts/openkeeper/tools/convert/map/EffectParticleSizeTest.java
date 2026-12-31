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

import com.jme3.effect.Particle;
import com.jme3.effect.ParticleEmitter;
import com.jme3.scene.Node;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.map.ArtResource.ArtResourceFlag;
import toniarts.openkeeper.tools.convert.map.ArtResource.ArtResourceType;
import toniarts.openkeeper.tools.convert.map.EffectElement.EffectElementFlag;
import toniarts.openkeeper.utils.Color;
import toniarts.openkeeper.view.effect.EffectManagerState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The size of the particles of an effect. jME's size of a particle is half its
 * width
 */
class EffectParticleSizeTest {

    private final ArtResource resource = new ArtResource("sprite", ArtResourceType.ADDITIVE_ALPHA);
    private final EffectElement element = new EffectElement();
    private final Node root = new Node();

    EffectParticleSizeTest() {
        resource.setFlags(EnumSet.noneOf(ArtResourceFlag.class));
        resource.setData(ArtResource.KEY_FRAMES, 1);
        resource.setData(ArtResource.KEY_WIDTH, 1f);
        element.setName("element");
        element.setArtResource(resource);
        element.setFlags(EnumSet.noneOf(EffectElementFlag.class));
        element.setColor(new Color(255, 255, 255));
        element.setMinHp(40);
        element.setMaxHp(40);
        element.setMinScale(0.4f);
        element.setMaxScale(0.4f);
        element.setScaleRatio(3);
    }

    @Test
    void theScaleOfASpriteIsItsWholeWidth() {
        assertEquals(0.2f, particles().getFirst().size, 0.0001f);
    }

    @Test
    void aSpriteIsAsMuchWiderAsItsArt() {
        resource.setData(ArtResource.KEY_WIDTH, 1.5f);
        assertEquals(0.3f, particles().getFirst().size, 0.0001f);
    }

    @Test
    void theScaleOfAFlatElementIsHalfItsWidth() {
        resource.setFlags(EnumSet.of(ArtResourceFlag.FLAT));
        assertEquals(0.4f, particles().getFirst().size, 0.0001f);
    }

    @Test
    void everyParticleHasItsOwnScaleForItsWholeLife() {
        element.setMinScale(0.2f);
        List<Particle> particles = particles();
        List<Float> sizes = particles.stream().map(particle -> particle.size).toList();
        assertTrue(sizes.stream().distinct().count() > 1);
        assertTrue(sizes.stream().allMatch(size -> size >= 0.1f && size <= 0.2f));

        root.updateLogicalState(1f);
        assertEquals(sizes, particles.stream().map(particle -> particle.size).toList());
    }

    @Test
    void anExpandingParticleGrowsFromItsOwnScaleByTheScaleRatio() {
        element.setMinScale(0.2f);
        element.setFlags(EnumSet.of(EffectElementFlag.EXPAND));
        assertHalfwayFactor(2);
    }

    @Test
    void aShrinkingParticleShrinksFromItsOwnScaleByTheScaleRatio() {
        element.setMinScale(0.2f);
        element.setScaleRatio(0.2f);
        element.setFlags(EnumSet.of(EffectElementFlag.SHRINK));
        assertHalfwayFactor(0.6f);
    }

    /**
     * @param factor the size after half the life, compared to the start
     */
    private void assertHalfwayFactor(float factor) {
        List<Particle> particles = particles();
        List<Float> sizes = particles.stream().map(particle -> particle.size).toList();
        root.updateLogicalState(1f);
        for (int i = 0; i < sizes.size(); i++) {
            assertEquals(sizes.get(i) * factor, particles.get(i).size, 0.002f);
        }
    }

    /**
     * @return the particles of a new effect, that lives for two seconds
     */
    private List<Particle> particles() {
        Effect effect = new Effect();
        effect.setName("effect");
        effect.setFlags(EnumSet.of(Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS));
        effect.setGenerationType(Effect.GenerationType.CUBE_GEN);
        effect.setGenerateIds(List.of(1));
        effect.setElementsPerTurn((short) 10);
        effect.setMinHp(1);
        effect.setMaxHp(1);
        var data = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getEffect" -> effect;
                    case "getEffectElement" -> element;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        new EffectManagerState(data, PortalGemEffectFixtures.assets()).load(root, null, 1, false);
        root.updateLogicalState(0.001f);
        root.updateGeometricState();
        ParticleEmitter emitter = root.descendantMatches(ParticleEmitter.class).getFirst();
        return List.of(emitter.getParticles());
    }
}
