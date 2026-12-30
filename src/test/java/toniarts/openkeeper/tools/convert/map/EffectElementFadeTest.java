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
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Node;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.Color;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.effect.VisualEffect;
import toniarts.openkeeper.view.lighting.LightRules;

import static org.junit.jupiter.api.Assertions.*;

/**
 * How DK II fades an effect element with the FADE flag: the colour goes to
 * black at the end of its life, the alpha only by its fade percentage.
 */
class EffectElementFadeTest {

    /**
     * The Blood Pool Element (294, fade percentage 70, 128 hp) keeps its full
     * alpha for 70 % of its life and then fades out over the rest.
     */
    @Test
    void bloodPoolHoldsItsAlphaThenFadesOutOverTheLastPartOfItsLife() {
        EffectElement element = element("Blood Pool Element", 70, new Color(10, 10, 10), 128);
        element.getArtResource().setFlags(EnumSet.of(ArtResource.ArtResourceFlag.FLAT, ArtResource.ArtResourceFlag.BLOOD));
        Node root = new Node();
        ParticleEmitter emitter = emitter(root, element, 52);

        // 89.5 of the 128 steps: 38.5 left, the fade starts under 128 - 128 * 70 / 100 = 39
        advance(root, 4.475f);
        assertColor(emitter, 52, new ColorRGBA(10 / 255f, 10 / 255f, 10 / 255f, 1));

        // 37.5 left
        advance(root, 0.05f);
        assertColor(emitter, 52, new ColorRGBA(10 / 255f, 10 / 255f, 10 / 255f, (38 * 255 / 39) / 255f));

        // Last step, the colour has gone too
        advance(root, 1.85f);
        assertColor(emitter, 52, new ColorRGBA(0, 0, 0, (255 / 39) / 255f));
    }

    /**
     * Vampire's Drain Shot Element 1 (287, fade percentage 100, 24 hp, colour
     * 75, 2, 65) darkens from the start, because its brightest channel is
     * above its life, and stays opaque.
     */
    @Test
    void drainShotFadesToBlackAndStaysOpaque() {
        Node root = new Node();
        ParticleEmitter emitter = emitter(root, element("Vapire's Drain Shot Element 1", 100, new Color(75, 2, 65), 24), 4);
        assertColor(emitter, 4, new ColorRGBA(75 / 255f, 2 / 255f, 65 / 255f, 1));

        // Each step multiplies the channels by (remaining - 1) / remaining
        for (int step = 0; step < 12; step++) {
            advance(root, 0.05f);
        }
        assertColor(emitter, 4, new ColorRGBA(33 / 255f, 0, 29 / 255f, 1));

        for (int step = 12; step < 23; step++) {
            advance(root, 0.05f);
        }
        assertColor(emitter, 4, new ColorRGBA(0, 0, 0, 1));
    }

    @Test
    void additiveParticlesKeepAuthoredBrightnessAndFadeRgbWithOpaqueAlpha() {
        EffectElement element = element("Additive sparkle", 100, new Color(120, 60, 30), 24);
        element.getArtResource().setType(ArtResource.ArtResourceType.ADDITIVE_ALPHA);
        ColorRGBA authored = new ColorRGBA().setAsSrgb(120 / 255f, 60 / 255f, 30 / 255f, 1);
        Node fadingRoot = new Node();
        ParticleEmitter fading = emitter(fadingRoot, element, 1);
        assertColor(fading, 1, authored);

        element.setFlags(EnumSet.noneOf(EffectElement.EffectElementFlag.class));
        Node steadyRoot = new Node();
        ParticleEmitter steady = emitter(steadyRoot, element, 1);
        for (int step = 0; step < 23; step++) {
            advance(fadingRoot, 0.05f);
            advance(steadyRoot, 0.05f);
        }
        assertColor(fading, 1, new ColorRGBA(0, 0, 0, 1));
        assertColor(steady, 1, authored);
    }

    private static void advance(Node root, float tpf) {
        root.updateLogicalState(tpf);
        root.updateGeometricState();
    }

    private static void assertColor(ParticleEmitter emitter, int count, ColorRGBA color) {
        assertEquals(count, emitter.getNumVisibleParticles());
        for (Particle particle : emitter.getParticles()) {
            assertEquals(color.r, particle.color.r, 0.00001f);
            assertEquals(color.g, particle.color.g, 0.00001f);
            assertEquals(color.b, particle.color.b, 0.00001f);
            assertEquals(color.a, particle.color.a, 0.00001f);
        }
    }

    private static ParticleEmitter emitter(Node root, EffectElement element, int count) {
        Effect effect = new Effect();
        effect.setName("Effect of " + element.getName());
        effect.setFlags(EnumSet.of(Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS));
        effect.setGenerateIds(List.of(1));
        effect.setGenerationType(Effect.GenerationType.CUBE_GEN);
        effect.setElementsPerTurn((short) count);
        effect.setMinHp(1);
        effect.setMaxHp(1);
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getEffectElement" -> element;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        EffectManagerState manager = new EffectManagerState(kwdFile, PortalGemEffectFixtures.assets());
        manager.setLightRulesSupplier(LightRules::new);
        VisualEffect visualEffect = new VisualEffect(manager, root, effect);
        // In the dark, so the particles show their own colour
        visualEffect.update(0);
        return (ParticleEmitter) visualEffect.getEffectNode().getChild(0);
    }

    private static EffectElement element(String name, int fadePercentage, Color color, int hp) {
        ArtResource art = new ArtResource();
        art.setData(ArtResource.KEY_WIDTH, 1f);
        art.setName(name);
        art.setType(ArtResource.ArtResourceType.ALPHA);
        art.setFlags(EnumSet.noneOf(ArtResource.ArtResourceFlag.class));
        EffectElement element = new EffectElement();
        element.setName(name);
        element.setArtResource(art);
        element.setFlags(EnumSet.of(EffectElement.EffectElementFlag.FADE));
        element.setFadePercentage((short) fadePercentage);
        element.setColor(color);
        element.setMinHp(hp);
        element.setMaxHp(hp);
        element.setMinScale(0.06f);
        element.setMaxScale(0.1f);
        return element;
    }
}
