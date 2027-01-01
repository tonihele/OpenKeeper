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
package toniarts.openkeeper.view;

import com.jme3.app.SimpleApplication;
import com.jme3.app.state.AppStateManager;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.VertexBuffer;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import com.simsilica.event.EventBus;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.event.ClientEvents;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.GeneratedEffect;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.map.Effect;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.control.IEntityViewControl;
import toniarts.openkeeper.view.effect.VisualEffect;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;
import static org.junit.jupiter.api.Assertions.*;

class GeneratedEffectViewTest {
    @Test
    void finiteEffectsUseExactCoordinatesAndAreSuppressedInFog() throws Exception {
        var data = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (p, m, a) -> switch (m.getName()) {
                    case "getEffect" -> new Effect();
                    case "getGameLevel" -> new GameLevel();
                    default -> null;
                });
        boolean[] visible = {false};
        var fog = (IFogOfWarInformation) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IFogOfWarInformation.class}, (p, m, a) -> visible[0]);
        var positions = new ArrayList<Vector3f>();
        var effects = new EffectManagerState(data, null) {
            @Override public VisualEffect load(Node parent, Vector3f position, int id, boolean infinite) {
                assertEquals(123, id);
                assertFalse(infinite);
                positions.add(position.clone());
                return null;
            }
        };
        var app = new SimpleApplication() {
            @Override public void simpleInitApp() { }
        };
        var states = new AppStateManager(app);
        states.attach(effects);
        var entities = new DefaultEntityData();
        try {
            var view = new PlayerEntityViewState(data, null, entities, (short) 3, null, new Node(), null, fog);
            view.initialize(states, app);
            try {
                var show = PlayerEntityViewState.class.getDeclaredMethod("showGeneratedEffect", GeneratedEffect.class);
                show.setAccessible(true);
                var effect = new GeneratedEffect(123, new Vector3f(10.25f, 1f, 20.75f), .5f);
                show.invoke(view, effect);
                assertTrue(positions.isEmpty());
                visible[0] = true;
                show.invoke(view, effect);
                assertEquals(java.util.List.of(effect.position()), positions);
            } finally {
                view.cleanup();
            }
        } finally {
            entities.close();
        }
    }

    /**
     * The main menu's view stays while a level is played. It made a copy of every effect of the level
     */
    @Test
    void aDisabledViewShowsNoEffects() {
        var data = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (p, m, a) -> switch (m.getName()) {
                    case "getEffect" -> new Effect();
                    case "getGameLevel" -> new GameLevel();
                    case "getRoomById" -> RoomFixtures.roomWithEffects(123);
                    default -> null;
                });
        var fog = (IFogOfWarInformation) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IFogOfWarInformation.class}, (p, m, a) -> true);
        var shown = new ArrayList<Integer>();
        var effects = new EffectManagerState(data, null) {
            @Override public VisualEffect load(Node parent, Vector3f position, int id, boolean infinite) {
                shown.add(id);
                return null;
            }
        };
        var app = new SimpleApplication() {
            @Override public void simpleInitApp() { }

            void nextFrame() {
                runQueuedTasks();
            }
        };
        var states = new AppStateManager(app);
        states.attach(effects);
        var entities = new DefaultEntityData();
        var view = new PlayerEntityViewState(data, null, entities, (short) 3, null, new Node(), null, fog);
        view.initialize(states, app);
        try {
            for (boolean enabled : new boolean[]{true, false}) {
                view.setEnabled(enabled);
                EventBus.publish(ClientEvents.GENERATED_EFFECT, new GeneratedEffect(456, new Vector3f(10, 1, 20), 0));
                EventBus.publish(ClientEvents.GAME_EVENT, new GameEvent(GameEventType.SACRIFICE_REWARD,
                        GameEvent.ThingFlag.ROOM, 1, null, 0, null, new Point(10, 20)));
                app.nextFrame();
                assertEquals(java.util.List.of(456, 123), shown);
            }
        } finally {
            view.cleanup();
            entities.close();
        }
    }

    @Test
    void scytheBloodDripShowsOnlyWithTheUnfinishedExtrasOn() throws Exception {
        var data = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (p, m, a) -> switch (m.getName()) {
                    case "getEffect" -> new Effect();
                    case "getGameLevel" -> new GameLevel();
                    default -> null;
                });
        var fog = (IFogOfWarInformation) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IFogOfWarInformation.class}, (p, m, a) -> true);
        var shown = new ArrayList<Integer>();
        var effects = new EffectManagerState(data, null) {
            @Override public VisualEffect load(Node parent, Vector3f position, int id, boolean infinite) {
                shown.add(id);
                return null;
            }
        };
        var app = new SimpleApplication() {
            @Override public void simpleInitApp() { }
        };
        var states = new AppStateManager(app);
        states.attach(effects);
        var entities = new DefaultEntityData();
        try {
            var view = new PlayerEntityViewState(data, null, entities, (short) 3, null, new Node(), null, fog);
            view.initialize(states, app);
            try {
                var show = PlayerEntityViewState.class.getDeclaredMethod("showGeneratedEffect", GeneratedEffect.class);
                show.setAccessible(true);

                // Off by default: the drip (280) is left out, the melee hit effect (237) isn't
                show.invoke(view, new GeneratedEffect(280, new Vector3f(10, 0, 20), 0));
                show.invoke(view, new GeneratedEffect(237, new Vector3f(10, 0, 20), 0));
                assertEquals(java.util.List.of(237), shown);

                view.setUnfinishedExtras(true);
                show.invoke(view, new GeneratedEffect(280, new Vector3f(10, 0, 20), 0));
                assertEquals(java.util.List.of(237, 280), shown);
            } finally {
                view.cleanup();
            }
        } finally {
            entities.close();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void effectOnAnEntityIsAtItsControlPointOrElseAtItsOwnPosition() throws Exception {
        var data = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (p, m, a) -> switch (m.getName()) {
                    case "getEffect" -> new Effect();
                    case "getGameLevel" -> new GameLevel();
                    default -> null;
                });
        var fog = (IFogOfWarInformation) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IFogOfWarInformation.class}, (p, m, a) -> true);
        var positions = new ArrayList<Vector3f>();
        var effects = new EffectManagerState(data, null) {
            @Override public VisualEffect load(Node parent, Vector3f position, int id, boolean infinite) {
                positions.add(position.clone());
                return null;
            }
        };
        var app = new SimpleApplication() {
            @Override public void simpleInitApp() { }
        };
        var states = new AppStateManager(app);
        states.attach(effects);

        // A creature at (10, 0, 20) whose shown animation has its strike point (0) half a tile up and in front
        var mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, new float[]{9, 9, 9, 0, .5f, .25f});
        var animation = new Node();
        animation.attachChild(new Geometry("swing", mesh));
        animation.setUserData(KmfModelLoader.ANIM_CONTROL_POINT + 0, "0 1");
        var creature = new Node();
        creature.attachChild(animation);
        creature.setLocalTranslation(10, 0, 20);
        creature.updateGeometricState();
        var entities = new DefaultEntityData();
        var attacker = entities.createEntity();
        try {
            var view = new PlayerEntityViewState(data, null, entities, (short) 3, null, new Node(), null, fog);
            view.initialize(states, app);
            try {
                var controls = PlayerEntityViewState.class.getDeclaredField("entityViewControls");
                controls.setAccessible(true);
                ((Map<EntityId, IEntityViewControl>) controls.get(view)).put(attacker,
                        (IEntityViewControl) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[]{IEntityViewControl.class},
                                (p, m, a) -> m.getName().equals("getSpatial") ? creature : null));
                var show = PlayerEntityViewState.class.getDeclaredMethod("showGeneratedEffect", GeneratedEffect.class);
                show.setAccessible(true);
                var target = new Vector3f(10, 0, 20.75f);
                show.invoke(view, new GeneratedEffect(123, target, 0, attacker, 0));
                show.invoke(view, new GeneratedEffect(123, target, 0, attacker, 5000));
                show.invoke(view, new GeneratedEffect(123, target, 0, entities.createEntity(), 0));
                assertEquals(java.util.List.of(new Vector3f(10, .5f, 20.25f), target, target), positions);
            } finally {
                view.cleanup();
            }
        } finally {
            entities.close();
        }
    }
}
