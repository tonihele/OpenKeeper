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
package toniarts.openkeeper.view.control;

import com.jme3.effect.Particle;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.PortalGemEffectFixtures;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.effect.PortalGemEffect;

import static org.junit.jupiter.api.Assertions.*;

class CreatureFieryFeetTest {

    private static final Vector3f FOOT_ON_FLOOR = new Vector3f(4, WorldUtils.FLOOR_HEIGHT, 7);
    private static final Vector3f FOOT_IN_THE_AIR = new Vector3f(4.1f, WorldUtils.FLOOR_HEIGHT + 0.2f, 7);

    private final DefaultEntityData data = new DefaultEntityData();
    private final EntityId id = data.createEntity();
    private final Node model = new Node("Creature");

    @AfterEach
    void close() {
        data.close();
    }

    @Test
    void hornedReaperFeetBurnAndLeaveFireStepsWhereTheyTouchTheFloor() {
        CreatureViewControl control = attach(Creature.CreatureFlag.IS_HORNY);
        List<PortalGemEffect> effects = drawOnce(control);

        // Fiery feet, steaming feet and fire steps, in that order
        assertEquals(3, effects.size());
        assertEquals(2, emittedAt(effects.get(0), FOOT_ON_FLOOR));
        assertEquals(2, emittedAt(effects.get(0), FOOT_IN_THE_AIR));
        assertEquals(0, effects.get(1).getNumVisibleParticles());
        assertEquals(2, emittedAt(effects.get(2), FOOT_ON_FLOOR));
        assertEquals(0, emittedAt(effects.get(2), FOOT_IN_THE_AIR));
        control.cleanup();
    }

    @Test
    void onWaterTheFeetSteamAndLeaveNoFireSteps() {
        CreatureViewControl control = attach(Creature.CreatureFlag.IS_HORNY);
        control.setWaterCheck(position -> true);
        List<PortalGemEffect> effects = drawOnce(control);

        assertEquals(0, effects.get(0).getNumVisibleParticles());
        assertEquals(2, emittedAt(effects.get(1), FOOT_ON_FLOOR));
        assertEquals(2, emittedAt(effects.get(1), FOOT_IN_THE_AIR));
        assertEquals(0, effects.get(2).getNumVisibleParticles());
        control.cleanup();
    }

    @Test
    void onABridgeTheFireStepsAreLeftOnTheDeck() {
        CreatureViewControl control = attach(Creature.CreatureFlag.IS_HORNY);
        control.setFloorHeight(position -> WorldUtils.BRIDGE_HEIGHT);
        model.setLocalTranslation(4, WorldUtils.BRIDGE_HEIGHT, 7);
        List<PortalGemEffect> effects = drawOnce(control);

        assertEquals(2, emittedAt(effects.get(2), new Vector3f(4, WorldUtils.BRIDGE_HEIGHT, 7)));
        assertEquals(0, emittedAt(effects.get(2), new Vector3f(4.1f, WorldUtils.BRIDGE_HEIGHT + 0.2f, 7)));
        control.cleanup();
    }

    @Test
    void onlyALivingHornedReaperHasFieryFeet() {
        CreatureViewControl control = attach();
        assertTrue(drawOnce(control).isEmpty());
        control.cleanup();

        control = attach(Creature.CreatureFlag.IS_HORNY);
        assertEquals(3, drawOnce(control).size());
        data.setComponent(id, new Death(0));
        control.update(0.05f);
        assertTrue(effects().isEmpty());
        control.cleanup();
    }

    /**
     * A creature with the feet points 6000 on the floor and 6001 above it
     */
    private CreatureViewControl attach(Creature.CreatureFlag... flags) {
        model.removeControl(CreatureViewControl.class);
        model.detachAllChildren();
        data.setComponent(id, new Owner((short) 1, (short) 1));
        CreatureViewControl control = new CreatureViewControl(id, data,
                PortalGemEffectFixtures.creature(flags), null, null, null, null);
        control.setEffectManager(new EffectManagerState(PortalGemEffectFixtures.level(), PortalGemEffectFixtures.assets()));

        Node animation = new Node("Animation");
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, new float[]{0, 0, 0, 0.1f, 0.2f, 0, 0, 1, 0});
        animation.attachChild(new Geometry("Body", mesh));
        animation.setUserData(KmfModelLoader.ANIM_CONTROL_POINT + 6000, "0 0");
        animation.setUserData(KmfModelLoader.ANIM_CONTROL_POINT + 6001, "0 1");
        model.attachChild(animation);
        model.setLocalTranslation(4, WorldUtils.FLOOR_HEIGHT, 7);
        model.addControl(control);
        return control;
    }

    private List<PortalGemEffect> drawOnce(CreatureViewControl control) {
        control.update(0.05f);
        model.updateGeometricState();

        // Drawn in two viewports, still one request a point
        control.controlRender(null, null);
        control.controlRender(null, null);
        control.update(0.05f);
        return effects();
    }

    private List<PortalGemEffect> effects() {
        List<PortalGemEffect> effects = new ArrayList<>();
        for (Spatial child : model.getChildren()) {
            if (child instanceof PortalGemEffect effect) {
                effects.add(effect);
            }
        }
        return effects;
    }

    private static int emittedAt(PortalGemEffect effect, Vector3f point) {
        int count = 0;
        for (Particle particle : effect.getParticles()) {
            if (particle.life > 0 && particle.position.distance(point) < 0.0001f) {
                count++;
            }
        }
        return count;
    }
}
