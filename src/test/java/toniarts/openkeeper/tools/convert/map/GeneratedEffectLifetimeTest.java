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

import com.jme3.effect.ParticleEmitter;
import com.jme3.math.FastMath;
import com.jme3.scene.Node;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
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
