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
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.OnFire;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.map.PortalGemEffectFixtures;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.effect.PortalGemEffect;

import static org.junit.jupiter.api.Assertions.*;

class CreatureFireEffectTest {

    private final DefaultEntityData data = new DefaultEntityData();
    private final EntityId id = data.createEntity();
    private final Node model = new Node("Creature");
    private final CreatureViewControl control = new CreatureViewControl(id, data,
            PortalGemEffectFixtures.creature(), null, null, null, null);

    CreatureFireEffectTest() {
        data.setComponent(id, new Owner((short) 1, (short) 1));
        control.setEffectManager(new EffectManagerState(PortalGemEffectFixtures.level(), PortalGemEffectFixtures.assets()));

        // An animation with the head and shoulder fire points, 2000 and 2001, like the creatures have
        Node animation = new Node("Animation");
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, new float[]{0, 1, 0, 0.2f, 0.8f, 0, 0, 0, 0});
        animation.attachChild(new Geometry("Body", mesh));
        animation.setUserData(KmfModelLoader.ANIM_CONTROL_POINT + 2000, "0 0");
        animation.setUserData(KmfModelLoader.ANIM_CONTROL_POINT + 2001, "0 1");
        model.attachChild(animation);
        model.setLocalTranslation(4, 0, 7);
        model.addControl(control);
        model.updateGeometricState();
    }

    @AfterEach
    void close() {
        control.cleanup();
        data.close();
    }

    @Test
    void burningCreatureGivesOffFireAtEachFirePoint() {
        data.setComponent(id, new OnFire(10));
        control.update(0.05f);
        PortalGemEffect fire = fire();
        assertNotNull(fire);
        model.updateGeometricState();

        // Drawn in two viewports, still one request a point
        control.controlRender(null, null);
        control.controlRender(null, null);
        control.update(0.05f);
        assertEquals(4, fire.getNumVisibleParticles());
        assertEquals(2, emittedAt(fire, new Vector3f(4, 1, 7)));
        assertEquals(2, emittedAt(fire, new Vector3f(4.2f, 0.8f, 7)));
    }

    private static int emittedAt(PortalGemEffect fire, Vector3f point) {
        int count = 0;
        for (Particle particle : fire.getParticles()) {
            if (particle.life > 0 && particle.position.distance(point) < 0.0001f) {
                count++;
            }
        }
        return count;
    }

    @Test
    void fireGoesWhenTheFireEndsOrTheCreatureDies() {
        control.update(0.05f);
        assertNull(fire());

        data.setComponent(id, new OnFire(10));
        control.update(0.05f);
        PortalGemEffect fire = fire();
        assertNotNull(fire);
        data.removeComponent(id, OnFire.class);
        control.update(0.05f);
        assertNull(fire.getParent());

        data.setComponent(id, new OnFire(10));
        control.update(0.05f);
        assertNotNull(fire());
        data.setComponent(id, new Death(0));
        control.update(0.05f);
        assertNull(fire());
    }

    private PortalGemEffect fire() {
        for (Spatial child : model.getChildren()) {
            if (child instanceof PortalGemEffect effect) {
                return effect;
            }
        }
        return null;
    }
}
