/* SPDX-License-Identifier: GPL-3.0-or-later */
package toniarts.openkeeper.view.effect;

import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.ShotEffectFixtures;
import toniarts.openkeeper.view.lighting.LightRules;

import static org.junit.jupiter.api.Assertions.*;

class EffectCleanupTest {
    @Test
    void explicitRemovalClearsRootChainAndPendingLightsAfterRegistryBecomesUnavailable() throws Exception {
        var scene = new Node();
        var rules = new LightRules();
        var supplier = new AtomicReference<>(rules);
        var manager = manager();
        manager.setLightRulesSupplier(supplier::get);
        var root = manager.loadSustained(scene, null, 1);
        var fields = VisualEffect.class.getDeclaredField("effects");
        fields.setAccessible(true);
        var chain = ((List<?>) fields.get(root)).getFirst();
        manager.spawnParticleEffect(scene, Vector3f.UNIT_X, 2, (short) 0, 0, root);
        var pending = pendingEffect(manager);
        assertNotNull(rules.getThingLight(root));
        assertNotNull(rules.getThingLight(chain));
        assertNotNull(rules.getThingLight(pending));

        supplier.set(null);
        root.removeEffect();

        assertNull(rules.getThingLight(root));
        assertNull(rules.getThingLight(chain));
        assertNull(rules.getThingLight(pending));
        assertEquals(0, scene.getQuantity());
    }

    @Test
    void managerCleanupClearsActiveAndPendingLightOwners() throws Exception {
        var scene = new Node();
        var manager = manager();
        var rules = new LightRules();
        manager.setLightRulesSupplier(() -> rules);
        var active = manager.loadSustained(scene, null, 2);
        manager.spawnParticleEffect(scene, Vector3f.UNIT_Z, 2, (short) 0, 0, null);
        var pending = pendingEffect(manager);
        assertNotNull(rules.getThingLight(active));
        assertNotNull(rules.getThingLight(pending));

        manager.cleanup();

        assertEquals(0, scene.getQuantity());
        assertNull(rules.getThingLight(active));
        assertNull(rules.getThingLight(pending));
    }

    private static Object pendingEffect(EffectManagerState manager) throws ReflectiveOperationException {
        var field = EffectManagerState.class.getDeclaredField("particleEffects");
        field.setAccessible(true);
        return ((List<?>) field.get(manager)).getFirst();
    }

    private static EffectManagerState manager() {
        var chained = ShotEffectFixtures.litTimedCube(3, 0);
        var root = ShotEffectFixtures.litTimedCube(3, 2);
        var data = (IKwdFile) Proxy.newProxyInstance(EffectCleanupTest.class.getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> method.getName().equals("getEffect")
                        ? (((Number) args[0]).intValue() == 1 ? root : chained) : null);
        return new EffectManagerState(data, null);
    }
}
