/*
 * Copyright (C) 2026 OpenKeeper
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package toniarts.openkeeper.view;

import com.jme3.app.SimpleApplication;
import com.jme3.app.state.AppStateManager;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import com.simsilica.event.EventBus;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.event.ClientEvents;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Shot;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.effect.VisualEffect;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;
import static org.junit.jupiter.api.Assertions.*;

class PossessionEffectViewTest {

    @Test
    void possessionHitUsesTheRenderThreadModelWithoutSingleComponentLookups() throws Exception {
        Shot shot = new Shot();
        set(shot, "processType", Shot.ProcessType.POSSESS_CREATURE);
        set(shot, "creationEffectId", 102);
        set(shot, "hitThingEffectId", 103);
        set(shot, "shotProcessFlags", EnumSet.of(Shot.ShotProcessFlag.AT_START));
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (p, m, a) -> switch (m.getName()) {
                    case "getShotById" -> (short) a[0] == 7 ? shot : null;
                    case "getGameLevel" -> new GameLevel();
                    default -> null;
                });
        boolean[] visible = {true};
        IFogOfWarInformation fog = (IFogOfWarInformation) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IFogOfWarInformation.class}, (p, m, a) -> visible[0]);
        var positions = new ArrayList<Vector3f>();
        var effectIds = new ArrayList<Integer>();
        var effects = new EffectManagerState(level, null) {
            @Override
            public VisualEffect load(Node parent, Vector3f position, int id, boolean infinite) {
                assertFalse(infinite);
                positions.add(position);
                effectIds.add(id);
                return null;
            }
        };
        var app = new QueuedApplication();
        var states = new AppStateManager(app);
        states.attach(effects);
        var server = new DefaultEntityData();
        EntityId id = server.createEntity();
        server.setComponent(id, new Position(0, new Vector3f(50, 0, 60)));
        var client = new ClientEntityData(server);
        assertThrows(UnsupportedOperationException.class, () -> client.getComponent(id, Position.class));
        Node[] model = {new Node()};
        model[0].setLocalTranslation(4, 1, 6);
        var view = new PlayerEntityViewState(level, null, client, (short) 3, null, new Node(), null, fog) {
            @Override
            public Spatial getEntitySpatial(EntityId entity) {
                assertEquals(id, entity);
                return model[0];
            }
        };
        try {
            view.initialize(states, app);
            publish(id, 7);
            assertTrue(positions.isEmpty(), "Effects wait for the render thread");
            model[0].setLocalTranslation(8, 1, 9);
            app.drain();
            assertEquals(List.of(102, 103), effectIds);
            assertEquals(List.of(new Vector3f(8, 1, 9), new Vector3f(8, 1, 9)), positions);
            model[0].setLocalTranslation(10, 1, 12);
            assertEquals(new Vector3f(8, 1, 9), positions.getFirst(), "Effects keep their starting position");

            // The Chicken and Turncoat spells hit a creature at once too
            set(shot, "processType", Shot.ProcessType.CHICKEN);
            publish(id, 7);
            set(shot, "processType", Shot.ProcessType.TURNCOAT);
            publish(id, 7);
            app.drain();
            assertEquals(List.of(102, 103, 102, 103, 102, 103), effectIds);

            visible[0] = false;
            publish(id, 7);
            app.drain();
            visible[0] = true;
            model[0] = null;
            publish(id, 7);
            publish(null, 7);
            publish(id, 99);
            app.drain();
            model[0] = new Node();
            set(shot, "processType", Shot.ProcessType.NONE);
            publish(id, 7);
            app.drain();
            assertEquals(6, positions.size(), "Fog, missing targets and unrelated shots produce no effects");

            set(shot, "processType", Shot.ProcessType.POSSESS_CREATURE);
            publish(id, 7);
        } finally {
            view.cleanup();
            app.drain();
            server.close();
        }
        assertEquals(6, positions.size(), "Queued events are ignored after cleanup");
        publish(id, 7);
        app.drain();
        assertEquals(6, positions.size(), "Cleanup removes the event listener");
    }

    private static void publish(EntityId id, int shotId) {
        EventBus.publish(ClientEvents.GAME_EVENT, new GameEvent(GameEventType.SHOT_HIT,
                GameEvent.ThingFlag.SHOT, shotId, null, 0, id, null));
    }

    private static void set(Object object, String name, Object value) throws Exception {
        var field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(object, value);
    }

    private static final class QueuedApplication extends SimpleApplication {
        @Override
        public void simpleInitApp() {
        }

        void drain() {
            runQueuedTasks();
        }
    }
}
