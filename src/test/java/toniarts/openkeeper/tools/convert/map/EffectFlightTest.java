/* SPDX-License-Identifier: GPL-3.0-or-later */
package toniarts.openkeeper.tools.convert.map;

import com.jme3.effect.Particle;
import com.jme3.effect.ParticleEmitter;
import com.jme3.effect.ParticleMesh;
import com.jme3.effect.shapes.EmitterPointShape;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.effect.EffectParticleInfluencer;
import toniarts.openkeeper.view.effect.EmitterCubeGenShape;
import toniarts.openkeeper.view.effect.VisualEffect;
import toniarts.openkeeper.view.lighting.LightRules;
import static org.junit.jupiter.api.Assertions.*;

/**
 * An effect without art of its own flies by its own speed and mass. Synthetic
 * values; no fixtures extracted from the original game.
 */
class EffectFlightTest {

    private static final int BALL = 900;
    private static final int FIZZLE = 901;
    private static final float TICK = 0.05f;

    private final List<Integer> made = new ArrayList<>();

    private static Effect effect(String name, Effect.GenerationType type, Effect.EffectFlag... flags) {
        Effect effect = new Effect();
        effect.setName(name);
        effect.setGenerationType(type);
        effect.setFlags(flags.length == 0 ? EnumSet.noneOf(Effect.EffectFlag.class) : EnumSet.of(flags[0], flags));
        effect.setGenerateIds(List.of());
        effect.setElementsPerTurn((short) 1);
        effect.setMinHp(64);
        effect.setMaxHp(64);
        return effect;
    }

    private EffectManagerState effects(Effect ball, Effect other, LightRules rules) {
        var data = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (p, m, a) -> {
                    if (!m.getName().equals("getEffect")) {
                        return null;
                    }
                    made.add((Integer) a[0]);
                    return (Integer) a[0] == BALL ? ball : other;
                });
        var effects = new EffectManagerState(data, null);
        effects.setLightRulesSupplier(() -> rules);
        return effects;
    }

    @Test
    @SuppressWarnings("unchecked")
    void effectWithoutArtGoesUpOverAndDownAndLeavesItsTrailBehind() throws Exception {
        Effect ball = effect("ball", Effect.GenerationType.CUBE_GEN, Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS,
                Effect.EffectFlag.DIE_WHEN_HIT_SOLID);
        ball.setMass(0.3f);
        ball.setElasticity(0.85f);
        ball.setMinSpeedYz(4);
        ball.setMaxSpeedYz(4);
        ball.setMinSpeedXy(0.8f);
        ball.setMaxSpeedXy(0.8f);
        ball.setHitSolidEffectId(FIZZLE);
        Light light = new Light();
        light.setColor(200, 150, 100, 255);
        light.setRadius(1);
        light.setFlags(EnumSet.noneOf(Light.LightFlag.class));
        light.setmKPos(0, 0, 0);
        ball.setLight(light);
        LightRules rules = new LightRules();
        EffectManagerState effects = effects(ball, effect("fizzle", Effect.GenerationType.CUBE_GEN,
                Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS), rules);
        Node root = new Node();

        // One tile above the floor, facing east
        Vector3f start = new Vector3f(5, WorldUtils.FLOOR_HEIGHT + 1, 5);
        VisualEffect visual = effects.load(root, start, BALL, false);
        visual.getEffectNode().rotate(0, FastMath.HALF_PI, 0);
        var originField = VisualEffect.class.getDeclaredField("origin");
        originField.setAccessible(true);
        var elementsField = VisualEffect.class.getDeclaredField("effectElements");
        elementsField.setAccessible(true);
        var trail = new ParticleEmitter("synthetic trail", ParticleMesh.Type.Triangle, 1);
        trail.setInWorldSpace(false);
        trail.setShape(new EmitterCubeGenShape(ball, (Vector3f) originField.get(visual)));
        trail.setGravity(0, 0, 0);
        trail.setLowLife(0.5f);
        trail.setHighLife(0.5f);
        EffectElement element = new EffectElement();
        element.setMaxHp(10);
        ((Map<Spatial, EffectElement>) elementsField.get(visual)).put(trail, element);
        visual.getEffectNode().attachChild(trail);
        visual.generateThroughoutLifetime();

        float top = 0;
        Vector3f landed = null;
        int particlesAtLanding = 0;
        for (int tick = 0; tick < 200 && visual.getEffectNode().getParent() != null; tick++) {
            root.updateLogicalState(TICK);
            effects.update(TICK);
            if (rules.getThingLight(visual) == null) {
                break;
            }
            Vector3f position = rules.getThingLight(visual).getPosition();
            top = Math.max(top, position.y);
            if (tick == 9) {
                float lowest = Float.MAX_VALUE;
                float highest = -Float.MAX_VALUE;
                for (Particle particle : trail.getParticles()) {
                    if (particle.life > 0) {
                        lowest = Math.min(lowest, particle.position.y);
                        highest = Math.max(highest, particle.position.y);
                    }
                }
                assertEquals(10, trail.getNumVisibleParticles());
                assertTrue(highest - lowest > 0.7f, "Each trail particle stays where the effect was when it made it");
                assertEquals(start.y + highest, position.y, 0.001f, "The newest particle and the light are where the effect is");
            }
            if (landed == null && made.contains(FIZZLE)) {
                landed = position.clone();
                particlesAtLanding = trail.getNumVisibleParticles();
            } else if (landed != null) {
                assertTrue(trail.getNumVisibleParticles() <= particlesAtLanding, "A landed effect makes no more elements");
            }
        }

        // 4 tiles a second upwards against 0.3 * 25 tiles a second squared, in steps of a twentieth of a second:
        // 0.97 tiles up, 1.25 seconds in the air
        assertEquals(start.y + 0.97f, top, 0.02f);
        assertNotNull(landed, "It comes down on the floor and leaves its hit effect there");
        assertEquals(5 + 0.8f * 1.25f, landed.x, 0.02f);
        assertEquals(5, landed.z, 0.001f);
        assertEquals(1, made.stream().filter(id -> id == FIZZLE).count());
        assertNull(visual.getEffectNode().getParent(), "It ends once its last elements are gone");
        assertNull(rules.getThingLight(visual));
    }

    @Test
    void passedOnVelocityIsAddedToTheParticlesOwn() {
        EffectElement element = new EffectElement();
        element.setMinSpeedYz(1);
        element.setMaxSpeedYz(1);
        Particle particle = new Particle();
        new EffectParticleInfluencer(element, new Vector3f(0.5f, 3, -2))
                .influenceParticle(particle, new EmitterPointShape(Vector3f.ZERO));
        assertEquals(new Vector3f(0.5f, 4, -2), particle.velocity);
    }

    @Test
    void generatedFlyingEffectsEachGoTheirOwnWay() {
        Effect burst = effect("burst", Effect.GenerationType.TEST_3, Effect.EffectFlag.GENERATE_EFFECTS);
        burst.setGenerateIds(List.of(FIZZLE, FIZZLE, FIZZLE, FIZZLE));
        Effect flying = effect("flying", Effect.GenerationType.CUBE_GEN, Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS);
        flying.setMinSpeedXy(1);
        flying.setMaxSpeedXy(1);
        VisualEffect visual = effects(burst, flying, null).load(new Node(), Vector3f.ZERO, BALL, false);
        assertEquals(4, visual.getEffectNode().getQuantity());
        assertTrue(visual.getEffectNode().getChildren().stream()
                .anyMatch(child -> !child.getLocalRotation().equals(Quaternion.IDENTITY)));

        Effect still = effect("still", Effect.GenerationType.CUBE_GEN, Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS);
        visual = effects(burst, still, null).load(new Node(), Vector3f.ZERO, BALL, false);
        assertTrue(visual.getEffectNode().getChildren().stream()
                .allMatch(child -> child.getLocalRotation().equals(Quaternion.IDENTITY)));
    }
}
