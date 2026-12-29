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

import com.jme3.asset.AssetManager;
import com.jme3.effect.Particle;
import com.jme3.effect.ParticleEmitter;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.Color;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.effect.EffectElementControl;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.effect.VisualEffect;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests that what an effect makes stays above the floor, like in DK II
 */
class EffectFloorTest {

    private static final float TICK = 0.05f;

    private final Node world = new Node();
    private final Effect effect = effect();
    private final EffectElement element = element();

    @Test
    void particleThatStartsUnderTheFloorIsPutOnIt() {
        Particle particle = play(WorldUtils.FLOOR_HEIGHT);

        update(1);
        assertEquals(0, particle.position.y, 0.002f);
    }

    @Test
    void elasticParticleStartsAboveTheFloorByAPartOfItsDepth() {
        element.setElasticity(0.5f);
        Particle particle = play(WorldUtils.FLOOR_HEIGHT);

        update(1);
        assertEquals(0.25f, particle.position.y, 0.001f);
    }

    @Test
    void particleKeepsItsSpeedWhenItIsPutOnTheFloor() {
        element.setMinSpeedYz(2);
        element.setMaxSpeedYz(2);
        Particle particle = play(WorldUtils.FLOOR_HEIGHT);

        update(1);
        assertEquals(2 * TICK, particle.position.y, 0.001f);
    }

    @Test
    void particleThatFallsBackLiesOnTheFloor() {
        element.setMinSpeedYz(0.5f);
        element.setMaxSpeedYz(0.5f);
        element.setMass(0.05f);
        Particle particle = play(WorldUtils.FLOOR_HEIGHT);

        update(30);
        assertEquals(0, particle.position.y, 0.002f);
        assertTrue(particle.life > 0);
    }

    @Test
    void particleThatDiesOnSolidGroundEndsThere() {
        element.setFlags(EnumSet.of(EffectElement.EffectElementFlag.DIE_WHEN_HIT_SOLID));
        element.setMass(0.05f);
        play(WorldUtils.FLOOR_HEIGHT);

        update(3);
        assertEquals(0, emitter().getNumVisibleParticles());
    }

    @Test
    void particleOfAnEffectInAHoleStaysThere() {
        Particle particle = play(WorldUtils.UNDERFLOOR_HEIGHT);

        update(1);
        assertEquals(-0.5f, particle.position.y, 0.001f);
    }

    @Test
    void meshThatStartsUnderTheFloorKeepsItsSpeed() {
        element.setMinSpeedYz(2);
        element.setMaxSpeedYz(2);
        element.setMinHp(20);
        Node parent = new Node();
        parent.setLocalTranslation(0, WorldUtils.FLOOR_HEIGHT, 0);
        Node mesh = new Node();
        mesh.setLocalTranslation(0, -0.5f, 0);
        parent.attachChild(mesh);
        mesh.addControl(new EffectElementControl(element, 0, 0, 0, 0) {
            @Override
            public void onDie(Vector3f location) {
            }

            @Override
            public void onHit(Vector3f location) {
            }
        });

        mesh.updateLogicalState(TICK);
        assertEquals(2 * TICK, mesh.getLocalTranslation().y, 0.001f);
        mesh.updateLogicalState(TICK);
        assertEquals(4 * TICK, mesh.getLocalTranslation().y, 0.001f);
    }

    @Test
    void effectMadeByAnEffectStartsOnTheFloorToo() {
        Effect parent = effect();
        parent.setFlags(EnumSet.of(Effect.EffectFlag.GENERATE_EFFECTS));
        parent.setGenerateIds(List.of(1));

        VisualEffect visual = load(parent, WorldUtils.FLOOR_HEIGHT);

        Spatial child = visual.getEffectNode().getChild(effect.getName());
        assertEquals(0, child.getLocalTranslation().y, 0.001f);
    }

    private Particle play(float height) {
        load(effect, height);
        return emitter().getParticles()[0];
    }

    private VisualEffect load(Effect definition, float height) {
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getEffect" -> effect;
                    case "getEffectElement" -> element;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        AssetManager assets = PortalGemEffectFixtures.assets();
        return new VisualEffect(new EffectManagerState(kwdFile, assets), world, new Vector3f(3, height, 5), definition, false);
    }

    private ParticleEmitter emitter() {
        return (ParticleEmitter) world.getChild(element.getName());
    }

    private void update(int ticks) {
        for (int i = 0; i < ticks; i++) {
            emitter().updateFromControl(TICK);
        }
    }

    private static Effect effect() {
        Effect effect = new Effect();
        effect.setName("Rising earth");
        effect.setFlags(EnumSet.of(Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS));
        effect.setGenerationType(Effect.GenerationType.CUBE_GEN);
        effect.setGenerateIds(List.of(1));
        effect.setElementsPerTurn((short) 1);
        effect.setLowerHeightLimit(-128);
        effect.setUpperHeightLimit(-128);
        return effect;
    }

    private static EffectElement element() {
        ArtResource art = new ArtResource();
        art.setData(ArtResource.KEY_WIDTH, 1f);
        art.setName("chip");
        art.setType(ArtResource.ArtResourceType.ALPHA);
        art.setFlags(EnumSet.noneOf(ArtResource.ArtResourceFlag.class));
        art.setData(ArtResource.KEY_FRAMES, 1);
        EffectElement element = new EffectElement();
        element.setName("Rock chip");
        element.setArtResource(art);
        element.setFlags(EnumSet.noneOf(EffectElement.EffectElementFlag.class));
        element.setColor(new Color(10, 10, 10));
        element.setMinHp(48);
        element.setMaxHp(48);
        element.setMinScale(0.1f);
        element.setMaxScale(0.1f);
        return element;
    }
}
