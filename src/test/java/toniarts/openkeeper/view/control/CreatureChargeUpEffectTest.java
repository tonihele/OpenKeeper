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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import toniarts.openkeeper.game.component.CastShot;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.map.EffectElement;
import toniarts.openkeeper.tools.convert.map.PortalGemEffectFixtures;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.effect.PortalGemEffect;

import static org.junit.jupiter.api.Assertions.*;

class CreatureChargeUpEffectTest {

    private final DefaultEntityData data = new DefaultEntityData();
    private final EntityId id = data.createEntity();
    private final Node model = new Node("Creature");
    private final Mesh mesh = new Mesh();
    private final Node animation = new Node("Animation");
    private final CreatureViewControl control = new CreatureViewControl(id, data,
            PortalGemEffectFixtures.creature(), null, null, null, null);

    CreatureChargeUpEffectTest() {
        data.setComponent(id, new Owner((short) 1, (short) 1));
        control.setEffectManager(new EffectManagerState(PortalGemEffectFixtures.level(), PortalGemEffectFixtures.assets()));
        control.setUnfinishedExtras(true);

        // An animation with the hand on the first launch point, 3000, like the casters have
        mesh.setBuffer(VertexBuffer.Type.Position, 3, new float[]{0, 1, 0, 0, 0, 0});
        animation.attachChild(new Geometry("Body", mesh));
        animation.setUserData(KmfModelLoader.ANIM_CONTROL_POINT + 3000, "0 0");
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
    void castingCreatureChargesUpAtItsHandUntilTheShotLeaves() {
        control.update(0.05f);
        assertNull(chargeUp());

        data.setComponent(id, new CastShot((short) 13, id, 5, 10));
        control.update(0.05f);
        PortalGemEffect chargeUp = chargeUp();
        assertNotNull(chargeUp);
        model.updateGeometricState();
        control.controlRender(null, null);
        control.update(0.05f);
        assertEquals(2, emittedAt(chargeUp, new Vector3f(4, 1, 7)));

        // The hand moves and the charge up goes with it, still one effect
        mesh.getFloatBuffer(VertexBuffer.Type.Position).put(0, 0.3f);
        model.updateGeometricState();
        control.controlRender(null, null);
        control.update(0.05f);
        assertEquals(2, emittedAt(chargeUp, new Vector3f(4.3f, 1, 7)));
        assertEquals(4, chargeUp.getNumVisibleParticles());

        data.removeComponent(id, CastShot.class);
        control.update(0.05f);
        assertNull(chargeUp.getParent());
    }

    @Test
    void noChargeUpWithTheUnfinishedExtrasOff() {
        control.setUnfinishedExtras(false);
        data.setComponent(id, new CastShot((short) 13, id, 5, 10));
        control.update(0.05f);
        assertNull(chargeUp());
    }

    @Test
    void newCastGetsItsOwnChargeUp() {
        data.setComponent(id, new CastShot((short) 13, id, 5, 10));
        control.update(0.05f);
        assertEquals("Charge up Effect spiral", chargeUp().getName());

        data.setComponent(id, new CastShot((short) 1, id, 6, 11));
        control.update(0.05f);
        assertEquals("Fire Flame Effect", chargeUp().getName());
    }

    @Test
    void chargeUpIsHandSized() {

        // Nearly all of the charge up elements shrink in the data
        control.setEffectManager(new EffectManagerState(PortalGemEffectFixtures.level(EffectElement.EffectElementFlag.SHRINK),
                PortalGemEffectFixtures.assets()));
        data.setComponent(id, new CastShot((short) 13, id, 5, 10));
        control.update(0.05f);
        model.updateGeometricState();
        control.controlRender(null, null);
        control.update(0.05f);
        PortalGemEffect chargeUp = chargeUp();
        assertEquals(2, chargeUp.getNumVisibleParticles());
        chargeUp.updateLogicalState(0.1f);

        // A fortieth of the element's size in the data, 0.1 to 0.15 across in the fixture
        for (Particle particle : chargeUp.getParticles()) {
            if (particle.life > 0) {
                assertTrue(particle.size >= 0.00120f && particle.size <= 0.00188f, "size " + particle.size);
            }
        }
    }

    @ParameterizedTest
    @CsvSource({
        "1, Fire Flame Effect, 0.3, 0.12",
        "3, Frost Ball, 0.12, 0.015",
        "10, Vampire Drain Charge., 0.06, 0",
        "4, Lightning charge up effect, 0.1, 0",
        "13, Charge up Effect spiral, 0.025, 0"})
    void spellChargesUpWithItsOwnEffectAtItsOwnSize(short spellId, String effectName, float sizeFactor, float speedFactor) {
        data.setComponent(id, new CastShot(spellId, id, 5, 10));
        control.update(0.05f);
        model.updateGeometricState();
        control.controlRender(null, null);
        control.update(0.05f);
        PortalGemEffect chargeUp = chargeUp();
        assertEquals(effectName, chargeUp.getName());
        assertEquals(2, chargeUp.getNumVisibleParticles());

        // The element is 0.1 to 0.15 across in the fixture. The fire and frost elements rise at 1 a second, the others
        // stand still
        for (Particle particle : chargeUp.getParticles()) {
            if (particle.life > 0) {
                assertTrue(particle.size >= 0.05f * sizeFactor - 0.0001f && particle.size <= 0.075f * sizeFactor + 0.0001f,
                        "size " + particle.size);
                assertEquals(1.25f * speedFactor, particle.velocity.y, 0.0001f);
            }
        }
    }

    @Test
    void creatureWithoutTheLaunchPointShowsNoChargeUp() {

        // The Elven Archer has its head on 3001 and no 3000
        animation.setUserData(KmfModelLoader.ANIM_CONTROL_POINT + 3000, null);
        animation.setUserData(KmfModelLoader.ANIM_CONTROL_POINT + 3001, "0 0");
        data.setComponent(id, new CastShot((short) 13, id, 5, 10));
        control.update(0.05f);
        model.updateGeometricState();
        control.controlRender(null, null);
        control.update(0.05f);
        assertEquals(0, chargeUp().getNumVisibleParticles());
    }

    /**
     * The elements start at the point, a fortieth of the data's 290 to 310
     * (1.13 to 1.21 tiles) above it
     */
    private static int emittedAt(PortalGemEffect effect, Vector3f point) {
        int count = 0;
        for (Particle particle : effect.getParticles()) {
            float above = particle.position.y - point.y;
            if (particle.life > 0 && Math.abs(particle.position.x - point.x) < 0.0001f
                    && Math.abs(particle.position.z - point.z) < 0.0001f
                    && above >= 290 * 16f / 4096 / 40 - 0.0001f && above <= 310 * 16f / 4096 / 40 + 0.0001f) {
                count++;
            }
        }
        return count;
    }

    private PortalGemEffect chargeUp() {
        for (Spatial child : model.getChildren()) {
            if (child instanceof PortalGemEffect effect) {
                return effect;
            }
        }
        return null;
    }
}
