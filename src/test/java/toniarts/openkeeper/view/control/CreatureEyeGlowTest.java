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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.PortalGemEffectFixtures;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.effect.PortalGemEffect;

import static org.junit.jupiter.api.Assertions.*;

class CreatureEyeGlowTest {

    private final DefaultEntityData data = new DefaultEntityData();
    private final EntityId id = data.createEntity();
    private final EntityId enemy = data.createEntity();
    private final EntityId otherEnemy = data.createEntity();
    private final Node model = new Node("Creature");
    private final Node animation = new Node("Animation");
    private CreatureViewControl control;

    CreatureEyeGlowTest() {
        data.setComponent(id, new Owner((short) 1, (short) 1));

        // An animation with the Horned Reaper's head point, 7000
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, new float[]{0, 0, 0, 0.1f, 1.2f, 0.3f});
        animation.attachChild(new Geometry("Body", mesh));
        animation.setUserData(KmfModelLoader.ANIM_CONTROL_POINT + 7000, "0 1");
        model.attachChild(animation);
        model.setLocalTranslation(4, 0, 7);
    }

    private void show(Creature creature) {
        control = new CreatureViewControl(id, data, creature, null, null, null, null);
        control.setEffectManager(new EffectManagerState(PortalGemEffectFixtures.level(), PortalGemEffectFixtures.assets()));
        control.setUnfinishedExtras(true);
        model.addControl(control);
        model.updateGeometricState();
    }

    @AfterEach
    void close() {
        control.cleanup();
        data.close();
    }

    @Test
    void reaperEyesGlowAtItsHeadPointWhenTheFightStarts() {
        show(PortalGemEffectFixtures.creature(Creature.CreatureFlag.IS_HORNY));
        control.update(0.05f);
        assertNull(eyeGlow());

        data.setComponent(id, new AttackTarget(enemy));
        control.update(0.05f);
        PortalGemEffect glow = eyeGlow();
        assertNotNull(glow);
        model.updateGeometricState();

        // Drawn in two viewports, still one request a frame
        control.controlRender(null, null);
        control.controlRender(null, null);
        control.update(0.05f);
        assertEquals(2, glow.getNumVisibleParticles());
        assertEquals(2, emittedAt(glow, new Vector3f(4.1f, 1.2f, 7.3f)));
    }

    @Test
    void glowLastsThreeSecondsAndANewTargetInTheFightDoesntStartItAgain() {
        show(PortalGemEffectFixtures.creature(Creature.CreatureFlag.IS_HORNY));
        data.setComponent(id, new AttackTarget(enemy));
        run(1);
        data.setComponent(id, new AttackTarget(otherEnemy));
        run(1.7f);
        assertNotNull(eyeGlow());
        run(0.5f);
        assertNull(eyeGlow());

        data.setComponent(id, new AttackTarget(enemy));
        run(1);
        assertNull(eyeGlow());

        // A short break between two targets is still the same fight
        data.removeComponent(id, AttackTarget.class);
        run(2);
        data.setComponent(id, new AttackTarget(otherEnemy));
        run(0.1f);
        assertNull(eyeGlow());
    }

    @Test
    void glowsAgainOnlyAfterFiveSecondsWithoutATarget() {
        show(PortalGemEffectFixtures.creature(Creature.CreatureFlag.IS_HORNY));
        data.setComponent(id, new AttackTarget(enemy));
        run(4);
        data.removeComponent(id, AttackTarget.class);
        run(4.5f);
        data.setComponent(id, new AttackTarget(enemy));
        run(0.1f);
        assertNull(eyeGlow());

        data.removeComponent(id, AttackTarget.class);
        run(5.5f);
        data.setComponent(id, new AttackTarget(enemy));
        run(0.1f);
        assertNotNull(eyeGlow());
    }

    @Test
    void glowStopsWhenTheReaperDies() {
        show(PortalGemEffectFixtures.creature(Creature.CreatureFlag.IS_HORNY));
        data.setComponent(id, new AttackTarget(enemy));
        control.update(0.05f);
        assertNotNull(eyeGlow());
        data.setComponent(id, new Death(0));
        control.update(0.05f);
        assertNull(eyeGlow());
    }

    private void run(float seconds) {
        for (int step = 0; step < Math.round(seconds * 10); step++) {
            control.update(0.1f);
        }
    }

    @Test
    void noGlowWhenTheShownAnimationHasNoHeadPoint() {
        animation.setUserData(KmfModelLoader.ANIM_CONTROL_POINT + 7000, null);
        show(PortalGemEffectFixtures.creature(Creature.CreatureFlag.IS_HORNY));
        data.setComponent(id, new AttackTarget(enemy));
        control.update(0.05f);
        PortalGemEffect glow = eyeGlow();
        model.updateGeometricState();
        control.controlRender(null, null);
        control.update(0.05f);
        assertEquals(0, glow.getNumVisibleParticles());
    }

    @Test
    void noGlowWithTheUnfinishedExtrasOff() {
        show(PortalGemEffectFixtures.creature(Creature.CreatureFlag.IS_HORNY));
        control.setUnfinishedExtras(false);
        data.setComponent(id, new AttackTarget(enemy));
        control.update(0.05f);
        assertNull(eyeGlow());
    }

    @Test
    void otherAttackersDontGlow() {
        show(PortalGemEffectFixtures.creature());
        data.setComponent(id, new AttackTarget(enemy));
        control.update(0.05f);
        assertNull(eyeGlow());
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

    private PortalGemEffect eyeGlow() {
        for (Spatial child : model.getChildren()) {
            // Effect 241, the other emitters (such as the Horned Reaper's feet) aren't the glow
            if (child instanceof PortalGemEffect effect && "Horney Eye Glow Effect".equals(effect.getName())) {
                return effect;
            }
        }
        return null;
    }
}
