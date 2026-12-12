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

import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.effect.EffectElementControl;
import toniarts.openkeeper.view.effect.EffectEmitter;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The emitter of the elements of an effect and the elements themselves: a
 * burst spreads its elements, an element that dies into itself comes back in
 * place, the elements grow, shrink, fall, bounce or stick on the floor, and
 * they can be paused
 */
class EffectEmitterTest {

    private final Node root = new Node("root");
    private final List<Vector3f> deaths = new ArrayList<>();
    private final List<Vector3f> hits = new ArrayList<>();
    private Effect effect;
    private EffectElement element;

    /** Tells which elements died */
    final class Emitter extends EffectEmitter {

        Emitter() {
            super(element, effect);
            setSpatial(new Node("element"));
        }

        @Override
        public void onDeath(Vector3f location) {
            deaths.add(location.clone());
        }

        @Override
        public void onHit(Vector3f location) {
            hits.add(location);
        }
    }

    @BeforeEach
    void setUp() {
        effect = new Effect();
        effect.setName("burst");
        effect.setFlags(EnumSet.noneOf(Effect.EffectFlag.class));
        effect.setGenerationType(Effect.GenerationType.CUBE_GEN);
        effect.setElementsPerTurn((short) 3);
        effect.setInnerOriginRange(4096);
        effect.setOuterOriginRange(8192);
        effect.setLowerHeightLimit(256);
        effect.setUpperHeightLimit(512);
        effect.setOrientationRange(255);

        element = element();
    }

    private static EffectElement element() {
        EffectElement element = new EffectElement();
        element.setName("spark");
        element.setEffectElementId(1);
        element.setDeathElementId(2);
        element.setFlags(EnumSet.noneOf(EffectElement.EffectElementFlag.class));
        element.setMinHp(2);
        element.setMaxHp(2);
        element.setMinScale(0.5f);
        element.setMaxScale(1.5f);
        return element;
    }

    private void run(int frames) {
        for (int frame = 0; frame < frames; frame++) {
            root.updateLogicalState(0.05f);
            root.updateGeometricState();
        }
    }

    @Test
    void theSettingsOfTheEmitterAreKept() {
        Emitter emitter = new Emitter();
        emitter.setLowLife(1);
        emitter.setHighLife(2);
        emitter.setStartSize(3);
        emitter.setEndSize(4);
        emitter.setGravity(5);
        emitter.setRotateSpeed(6);
        emitter.setInitialVelocity(Vector3f.UNIT_Y);

        assertEquals("spark", emitter.getName());
        assertEquals("element", emitter.getSpatial().getName());
        assertEquals(1, emitter.getLowLife());
        assertEquals(2, emitter.getHighLife());
        assertEquals(3, emitter.getStartSize());
        assertEquals(4, emitter.getEndSize());
        assertEquals(5, emitter.getGravity());
        assertEquals(6, emitter.getRotateSpeed());
        assertEquals(Vector3f.UNIT_Y, emitter.getInitialVelocity());
    }

    @Test
    void aBurstSpreadsItsElementsAroundTheEmitter() {
        effect.setFlags(EnumSet.of(Effect.EffectFlag.RANDOM_DISTRIBUTION));
        Emitter emitter = new Emitter();

        emitter.emitAllParticles();

        assertEquals(3, emitter.getQuantity());
        for (Spatial spark : emitter.getChildren()) {
            float distance = new Vector3f(spark.getLocalTranslation().x, 0, spark.getLocalTranslation().z).length();
            assertTrue(distance >= 23f - 0.01f && distance <= 46f + 0.01f, "in the ring: " + distance);
            assertTrue(spark.getLocalTranslation().y >= 1f - 0.01f && spark.getLocalTranslation().y <= 2f + 0.01f);
            assertNotNull(spark.getControl(EffectElementControl.class));
        }

        // One more, at the emitter itself
        effect.setFlags(EnumSet.of(Effect.EffectFlag.UNIFORM_DISTRIBUTION));
        emitter.emitOne();
        assertEquals(4, emitter.getQuantity());
        assertEquals(Vector3f.ZERO, emitter.getChild(3).getLocalTranslation());
        assertEquals(Quaternion.IDENTITY, emitter.getChild(3).getLocalRotation());

        emitter.killAllParticles();
        assertEquals(0, emitter.getQuantity());
    }

    @Test
    void anElementThatDiesIntoItselfComesBackInPlace() {
        element.setDeathElementId(1);
        effect.setGenerationType(Effect.GenerationType.DEFAULT);
        effect.setElementsPerTurn((short) 1);
        Emitter emitter = new Emitter();
        root.attachChild(emitter);
        emitter.emitAllParticles();
        Spatial first = emitter.getChild(0);
        first.setLocalTranslation(1, 2, 3);

        run(3);

        assertEquals(1, emitter.getQuantity());
        assertNotSame(first, emitter.getChild(0), "a fresh one");
        assertEquals(new Vector3f(1, 2, 3), emitter.getChild(0).getLocalTranslation());
        assertTrue(deaths.isEmpty());

        // And again, from the respawned one
        Spatial second = emitter.getChild(0);
        run(3);
        assertNotSame(second, emitter.getChild(0));
        assertTrue(deaths.isEmpty());
        assertTrue(hits.isEmpty());
    }

    @Test
    void anElementThatDiesIntoAnotherIsTold() {
        effect.setElementsPerTurn((short) 1);
        Emitter emitter = new Emitter();
        root.attachChild(emitter);
        emitter.emitAllParticles();

        run(3);

        assertEquals(0, emitter.getQuantity());
        assertEquals(1, deaths.size());
    }

    @Test
    void pausedElementsDoNotAge() {
        effect.setElementsPerTurn((short) 2);
        Emitter emitter = new Emitter();
        root.attachChild(emitter);
        emitter.emitAllParticles();

        emitter.setEnabled(false);
        assertFalse(emitter.isEnabled());
        run(5);
        assertEquals(2, emitter.getQuantity());

        emitter.setEnabled(true);
        assertTrue(emitter.isEnabled());
        run(3);
        assertEquals(0, emitter.getQuantity());
    }

    @Test
    void fallingElementsBounceOnTheFloor() {
        element.setMinHp(100);
        element.setMaxHp(100);
        element.setMinSpeedYz(-8);
        element.setMaxSpeedYz(-8);
        element.setElasticity(0.5f);
        element.setAirFriction(0.01f);
        element.setMass(0.1f);
        effect.setElementsPerTurn((short) 1);
        effect.setSpriteSpinRateRange(32);
        effect.setWhirlpoolRate(10);
        Emitter emitter = new Emitter();
        emitter.setLocalTranslation(0, 0, 0);
        root.attachChild(emitter);
        emitter.emitAllParticles();
        Spatial spark = emitter.getChild(0);
        spark.setLocalTranslation(0.5f, WorldUtils.FLOOR_HEIGHT + 0.2f, 0.5f);

        run(5);

        assertTrue(spark.getLocalTranslation().y >= WorldUtils.FLOOR_HEIGHT - 0.001f, "never under the floor");
        EffectElementControl control = spark.getControl(EffectElementControl.class);
        assertEquals(0, control.getSpinX(), "a bounce stops the spin");
        assertEquals(0, control.getSpinY());
        assertEquals(0, control.getSpinZ());
    }

    @Test
    void elementsWithDirectionalFrictionStickWhereTheyLand() {
        element.setMinHp(100);
        element.setMaxHp(100);
        element.setMinSpeedYz(-8);
        element.setMaxSpeedYz(-8);
        element.setFlags(EnumSet.of(EffectElement.EffectElementFlag.DIRECTIONAL_FRICTION));
        effect.setGenerationType(Effect.GenerationType.DEFAULT);
        effect.setElementsPerTurn((short) 1);
        Emitter emitter = new Emitter();
        root.attachChild(emitter);
        emitter.emitAllParticles();
        Spatial spark = emitter.getChild(0);
        spark.setLocalTranslation(0, WorldUtils.FLOOR_HEIGHT + 0.1f, 0);

        run(2);
        Vector3f landed = spark.getLocalTranslation().clone();
        run(3);

        assertEquals(WorldUtils.FLOOR_HEIGHT, landed.y, 0.001f);
        assertEquals(landed, spark.getLocalTranslation(), "it stays");
    }
}
