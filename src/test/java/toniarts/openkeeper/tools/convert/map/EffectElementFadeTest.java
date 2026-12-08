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
 * The Blood Pool Element (fade percentage 70, 128 hp) keeps its full alpha for
 * 70 % of its life and then fades out over the rest, like in DK II.
 */
class EffectElementFadeTest {

    @Test
    void bloodPoolHoldsItsAlphaThenFadesOutOverTheLastPartOfItsLife() {
        Node root = new Node();
        VisualEffect effect = new VisualEffect(new EffectManagerState(bloodPool(), PortalGemEffectFixtures.assets()),
                root, bloodPoolEffect());
        ParticleEmitter emitter = (ParticleEmitter) effect.getEffectNode().getChild(0);
        assertEquals(52, emitter.getNumVisibleParticles());

        // 89.5 of the 128 steps: 38.5 left, the fade starts under 128 - 128 * 70 / 100 = 39
        advance(root, 4.475f);
        assertAlpha(emitter, 1f);

        // 37.5 left
        advance(root, 0.05f);
        assertAlpha(emitter, (38 * 255 / 39) / 255f);

        // Last step
        advance(root, 1.85f);
        assertAlpha(emitter, (255 / 39) / 255f);
    }

    private static void advance(Node root, float tpf) {
        root.updateLogicalState(tpf);
        root.updateGeometricState();
    }

    private static void assertAlpha(ParticleEmitter emitter, float alpha) {
        assertEquals(52, emitter.getNumVisibleParticles());
        for (Particle particle : emitter.getParticles()) {
            assertEquals(alpha, particle.color.a, 0.00001f);
        }
    }

    private static Effect bloodPoolEffect() {
        Effect effect = new Effect();
        effect.setName("Blood Pool Effect");
        effect.setFlags(EnumSet.of(Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS));
        effect.setGenerateIds(List.of(294));
        effect.setGenerationType(Effect.GenerationType.CUBE_GEN);
        effect.setElementsPerTurn((short) 52);
        effect.setMinHp(1);
        effect.setMaxHp(1);
        return effect;
    }

    private static IKwdFile bloodPool() {
        ArtResource art = new ArtResource();
        art.setName("bloodpool");
        art.setType(ArtResource.ArtResourceType.ALPHA);
        art.setFlags(EnumSet.of(ArtResource.ArtResourceFlag.FLAT, ArtResource.ArtResourceFlag.BLOOD));
        EffectElement element = new EffectElement();
        element.setName("Blood Pool Element");
        element.setArtResource(art);
        element.setFlags(EnumSet.of(EffectElement.EffectElementFlag.DIE_WHEN_HIT_SOLID,
                EffectElement.EffectElementFlag.EXPAND, EffectElement.EffectElementFlag.FADE));
        element.setFadePercentage((short) 70);
        element.setColor(new Color(10, 10, 10));
        element.setMinHp(128);
        element.setMaxHp(128);
        element.setMinScale(0.06f);
        element.setMaxScale(0.1f);
        return (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getEffectElement" -> element;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
