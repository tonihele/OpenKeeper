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
package toniarts.openkeeper.view.effect;

import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.tools.convert.map.Effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The control that moves an effect: its scale over its life, its flight with
 * gravity and air friction, and its end
 */
class EffectControlTest {

    private final List<Vector3f> deaths = new ArrayList<>();
    private final Node world = new Node("world");

    /**
     * An effect that lives for exactly {@code ticks} effect ticks
     */
    private static Effect effect(int ticks, float minScale, float maxScale, Effect.EffectFlag... flags)
            throws ReflectiveOperationException {
        Effect effect = new Effect();
        EnumSet<Effect.EffectFlag> set = EnumSet.noneOf(Effect.EffectFlag.class);
        set.addAll(List.of(flags));
        HeadlessApp.set(effect, "flags", set);
        HeadlessApp.set(effect, "minHp", ticks);
        HeadlessApp.set(effect, "maxHp", ticks);
        HeadlessApp.set(effect, "minScale", minScale);
        HeadlessApp.set(effect, "maxScale", maxScale);
        return effect;
    }

    private Node attach(Effect effect) {
        Node node = new Node("effect");
        world.attachChild(node);
        node.addControl(new EffectControl(effect) {
            @Override
            public void onDie(Vector3f location) {
                deaths.add(location.clone());
            }

            @Override
            public void onHit(Vector3f location) {
                throw new AssertionError("Effects don't hit anything yet");
            }
        });
        return node;
    }

    @Test
    void aShrinkingEffectGoesFromItsLargestToItsSmallestSize() throws ReflectiveOperationException {
        Node node = attach(effect(20, 1f, 3f, Effect.EffectFlag.SHRINK));
        assertEquals(3f, node.getLocalScale().x, 0.0001f);

        node.updateLogicalState(0.5f);

        assertEquals(2f, node.getLocalScale().x, 0.0001f);
    }

    @Test
    void anExpandingEffectGrowsToItsLargestSizeAndEnds() throws ReflectiveOperationException {
        Node node = attach(effect(20, 1f, 3f, Effect.EffectFlag.EXPAND));
        assertEquals(1f, node.getLocalScale().x, 0.0001f);

        node.updateLogicalState(0.5f);
        assertEquals(2f, node.getLocalScale().x, 0.0001f);
        node.updateLogicalState(0.6f);

        assertEquals(3f, node.getLocalScale().x, 0.0001f, "No larger than its largest size");
        assertEquals(1, deaths.size(), "It has lived its second");
        assertNull(node.getParent());
        assertNull(node.getControl(EffectControl.class));
    }

    @Test
    void anEffectThatExpandsThenShrinksPeaksHalfwayThroughItsLife() throws ReflectiveOperationException {
        Node node = attach(effect(40, 1f, 3f, Effect.EffectFlag.EXPAND_THEN_SHRINK));

        node.updateLogicalState(0.5f);
        node.updateLogicalState(0.5f);
        assertEquals(3f, node.getLocalScale().x, 0.0001f, "At the peak");

        node.updateLogicalState(0.5f);
        assertTrue(node.getLocalScale().x < 3f, "And on its way back");
    }

    @Test
    void aDisabledEffectStandsStill() throws ReflectiveOperationException {
        Node node = attach(effect(1, 1f, 3f, Effect.EffectFlag.SHRINK));
        EffectControl control = node.getControl(EffectControl.class);
        control.setEnabled(false);

        node.updateLogicalState(1f);
        control.controlUpdate(1f);

        assertEquals(3f, node.getLocalScale().x, 0.0001f);
        assertSame(world, node.getParent());
        assertTrue(deaths.isEmpty());
    }

    @Test
    void anEffectWithoutAnOrientationRangeFacesStraight() {
        assertSame(Quaternion.IDENTITY, EffectControl.randomOrientation(0));
        assertEquals(0f, EffectControl.randomSpread(0));
        assertEquals(0f, EffectControl.randomSpinRate(0));
    }

    @Test
    void theControlForSerializationHasNoEffect() {
        EffectControl control = new EffectControl() {
            @Override
            public void onDie(Vector3f location) {
            }

            @Override
            public void onHit(Vector3f location) {
            }
        };

        control.render(null, null);
        control.update(1f);

        assertNull(control.getSpatial());
    }
}
