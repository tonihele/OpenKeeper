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
import com.jme3.asset.ModelKey;
import com.jme3.effect.ParticleEmitter;
import com.jme3.math.FastMath;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.Color;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.effect.VisualEffect;

import static org.junit.jupiter.api.Assertions.*;

/**
 * An effect that generates other effects, like the Inferno effect (107) with
 * its Inferno Data 1 (106): DK II runs the generator of every effect on each
 * of its turns while its hp lasts (0x434E80), also of the generated ones.
 */
class GeneratedEffectLifetimeTest {

    @Test
    void generatedEffectEmitsItsElementsOnEveryTurnOfItsOwnLife() {
        Effect generated = effect("Data", Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS, 3, 10);
        Effect generator = effect("Generator", Effect.EffectFlag.GENERATE_EFFECTS, 1, 1);
        VisualEffect visualEffect = visualEffect(generator, generated);
        ParticleEmitter emitter = (ParticleEmitter) ((Node) visualEffect.getEffectNode().getChild(0)).getChild(0);

        visualEffect.generateThroughoutLifetime();

        // 3 elements on each of the 10 turns the generated effect lives
        for (int turn = 1; turn <= 10; turn++) {
            assertTrue(visualEffect.update(0.05f));
            assertEquals(3 * turn, emitter.getNumVisibleParticles());
        }
        assertTrue(visualEffect.update(0.05f));
        assertEquals(30, emitter.getNumVisibleParticles(), "Nothing more once its hp is used up");
    }

    @Test
    void aGeneratorWithRandomnessSkipsTurns() {
        FastMath.rand.setSeed(660);
        Effect generated = effect("Data", Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS, 3, 40);
        generated.setGenerateRandomness(3);
        VisualEffect visualEffect = visualEffect(effect("Generator", Effect.EffectFlag.GENERATE_EFFECTS, 1, 1), generated);
        ParticleEmitter emitter = (ParticleEmitter) ((Node) visualEffect.getEffectNode().getChild(0)).getChild(0);

        visualEffect.generateThroughoutLifetime();
        for (int turn = 0; turn < 40; turn++) {
            visualEffect.update(0.05f);
        }

        // One turn in four, so about 10 of the 40
        int emittingTurns = emitter.getNumVisibleParticles() / 3;
        assertEquals(0, emitter.getNumVisibleParticles() % 3);
        assertTrue(emittingTurns >= 4 && emittingTurns <= 18, emittingTurns + " turns");
    }

    @Test
    void anEffectMakesOtherEffectsOnEveryTurnOfItsLife() {
        Effect generated = effect("Firework", Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS, 3, 1);
        Effect generator = effect("Fireworks", Effect.EffectFlag.GENERATE_EFFECTS, 2, 10);
        VisualEffect visualEffect = visualEffect(generator, generated);

        visualEffect.generateThroughoutLifetime();

        // The generated ones stay for the 40 turns of their elements
        for (int turn = 1; turn <= 10; turn++) {
            assertTrue(visualEffect.update(0.05f));
            assertEquals(2 * turn, visualEffect.getEffectNode().getQuantity());
        }
        assertTrue(visualEffect.update(0.05f));
        assertEquals(20, visualEffect.getEffectNode().getQuantity(), "Nothing more once its hp is used up");
    }

    @Test
    void theCasinosFireworksSkipTurnsAndPickOneEffectAtATime() {
        FastMath.rand.setSeed(320);
        Effect generator = effect("Fireworks", Effect.EffectFlag.GENERATE_EFFECTS, 1, 150);
        generator.setFlags(EnumSet.of(Effect.EffectFlag.GENERATE_EFFECTS, Effect.EffectFlag.RANDOM_DISTRIBUTION));
        generator.setGenerateIds(List.of(1, 2, 3, 4));
        generator.setGenerateRandomness(4);
        VisualEffect visualEffect = visualEffect(generator, effect("Firework", Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS, 3, 1));

        visualEffect.generateThroughoutLifetime();
        int generated = 0;
        int before = visualEffect.getEffectNode().getQuantity();
        assertEquals(0, before);
        for (int turn = 0; turn < 40; turn++) {
            assertTrue(visualEffect.update(0.05f), "It goes on when a turn made nothing");
            int now = visualEffect.getEffectNode().getQuantity();
            assertTrue(now - before <= 1, "One at a time");
            generated += now - before;
            before = now;
        }

        // One turn in five, so about 8 of the 40
        assertTrue(generated >= 3 && generated <= 15, generated + " fireworks");
    }

    @Test
    void everyMeshComesOnEveryTurn() {
        VisualEffect visualEffect = meshEffect(EnumSet.of(Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS));

        assertEquals(30, countMeshes(visualEffect, "Mesh1"));
        assertEquals(30, countMeshes(visualEffect, "Mesh2"));
    }

    @Test
    void aRandomDistributionSharesTheElementsOfATurnBetweenTheMeshes() {
        FastMath.rand.setSeed(91);
        VisualEffect visualEffect = meshEffect(EnumSet.of(Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS, Effect.EffectFlag.RANDOM_DISTRIBUTION));

        int first = countMeshes(visualEffect, "Mesh1");
        int second = countMeshes(visualEffect, "Mesh2");
        assertEquals(30, first + second);
        assertTrue(first > 0 && second > 0, first + " and " + second);
    }

    /**
     * An effect with two mesh elements, 3 elements a turn, after the 10 turns
     * of its life
     */
    private static VisualEffect meshEffect(EnumSet<Effect.EffectFlag> flags) {
        Effect effect = effect("Meshes", Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS, 3, 10);
        effect.setFlags(flags);
        effect.setGenerateIds(List.of(1, 2));
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getEffectElement" -> meshElement((int) args[0]);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        VisualEffect visualEffect = new VisualEffect(new EffectManagerState(kwdFile, new DesktopAssetManager() {
            @Override
            public Spatial loadModel(ModelKey key) {
                return new Node(key.getName());
            }
        }), new Node(), effect);

        visualEffect.generateThroughoutLifetime();
        for (int turn = 0; turn < 12; turn++) {
            assertTrue(visualEffect.update(0.05f));
        }
        return visualEffect;
    }

    private static EffectElement meshElement(int id) {
        ArtResource art = new ArtResource("Mesh" + id, ArtResource.ArtResourceType.MESH);
        art.setData(ArtResource.KEY_SCALE, 1f);
        EffectElement element = new EffectElement();
        element.setEffectElementId(id);
        element.setName("Element");
        element.setArtResource(art);
        element.setFlags(EnumSet.noneOf(EffectElement.EffectElementFlag.class));
        element.setMinHp(100);
        element.setMaxHp(100);
        return element;
    }

    private static int countMeshes(VisualEffect visualEffect, String mesh) {
        AtomicInteger count = new AtomicInteger();
        visualEffect.getEffectNode().depthFirstTraversal(spatial -> {
            if (spatial.getName() != null && spatial.getName().contains(mesh)) {
                count.incrementAndGet();
            }
        });
        return count.get();
    }

    private static VisualEffect visualEffect(Effect generator, Effect generated) {
        EffectElement element = new EffectElement();
        element.setName("Carpet");
        ArtResource art = new ArtResource();
        art.setData(ArtResource.KEY_WIDTH, 1f);
        art.setName("Carpet");
        art.setType(ArtResource.ArtResourceType.ALPHA);
        art.setFlags(EnumSet.noneOf(ArtResource.ArtResourceFlag.class));
        element.setArtResource(art);
        element.setFlags(EnumSet.noneOf(EffectElement.EffectElementFlag.class));
        element.setColor(new Color(255, 255, 255));
        element.setMinHp(40);
        element.setMaxHp(40);

        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getEffect" -> generated;
                    case "getEffectElement" -> element;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        return new VisualEffect(new EffectManagerState(kwdFile, PortalGemEffectFixtures.assets()),
                new Node(), generator);
    }

    private static Effect effect(String name, Effect.EffectFlag generates, int elementsPerTurn, int hp) {
        Effect effect = new Effect();
        effect.setName(name);
        effect.setFlags(EnumSet.of(generates));
        effect.setGenerateIds(List.of(1));
        effect.setGenerationType(Effect.GenerationType.CUBE_GEN);
        effect.setElementsPerTurn((short) elementsPerTurn);
        effect.setMinHp(hp);
        effect.setMaxHp(hp);
        return effect;
    }
}
