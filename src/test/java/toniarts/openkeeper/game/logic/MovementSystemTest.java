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
package toniarts.openkeeper.game.logic;

import com.badlogic.gdx.math.Vector2;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityComponent;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.ObjectsController;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.ServerGameEventService;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.game.sound.GameEventSounds;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.SoundFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MovementSystemTest {

    private final List<GameEvent> events = new ArrayList<>();

    /**
     * A creature standing on 15,23 turns on the spot to face 16,25. Facing is
     * (sin r, cos r) on x, z for the Position rotation r.
     */
    @ParameterizedTest
    @ValueSource(floats = {0f, -0.46f, 1f, -1f, 3f, -3f})
    void turnsOnTheSpotToFaceTheTarget(float rotation) {
        EntityData entityData = new DefaultEntityData();
        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature, new Position(rotation, new Vector3f(15, 0, 23)), new Mobile(false, false, false, 1),
                new Navigation(new Point(15, 23), new Point(16, 25), new ArrayList<>()));
        MovementSystem movementSystem = movementSystem(entityData, map(false, false));

        for (int frame = 0; frame < 180 && entityData.getComponent(creature, Navigation.class) != null; frame++) {
            movementSystem.processTick(1 / 60f);
        }

        assertNull(entityData.getComponent(creature, Navigation.class), "still turning after 3 seconds");
        float facing = entityData.getComponent(creature, Position.class).rotation;
        double cos = (Math.sin(facing) * 1 + Math.cos(facing) * 2) / Math.sqrt(5);
        assertTrue(cos > Math.cos(0.2), "facing " + Math.toDegrees(Math.acos(cos)) + " degrees away");
    }

    /**
     * Walking through water halves the speed and lava speeds it up by half
     * (DKII.EXE 0x488930), flying is not slowed
     */
    @Test
    void waterHalvesAndLavaRaisesTheWalkingSpeed() {
        assertEquals(1f, walkedInASecond(map(false, false), false), 0.1f);
        assertEquals(0.5f, walkedInASecond(map(true, false), false), 0.1f);
        assertEquals(1.5f, walkedInASecond(map(false, true), false), 0.1f);
        assertEquals(1f, walkedInASecond(map(true, false), true), 0.1f);
    }

    /**
     * A creature other than a worker walks at half speed below a fifth of its
     * health (DKII.EXE 0x488930), on top of the water and lava change
     */
    @Test
    void lowHealthHalvesTheWalkingSpeed() {
        assertEquals(1f, walkedInASecond(map(false, false), false, new Health(20, 100), creature(false)), 0.1f);
        assertEquals(0.5f, walkedInASecond(map(false, false), false, new Health(19, 100), creature(false)), 0.1f);
        assertEquals(0.25f, walkedInASecond(map(true, false), false, new Health(19, 100), creature(false)), 0.05f);
        assertEquals(1f, walkedInASecond(map(false, false), false, new Health(19, 100), creature(true)), 0.1f);
    }

    @Test
    void chickenFlapsOnEverySecondArrivalAcrossChickens() {
        EntityData entityData = new DefaultEntityData();
        MovementSystem system = movementSystem(entityData, map(false, false));
        short chickenId = ObjectsController.OBJECT_CHICKEN_ID;

        EntityId first = walker(entityData, chickenId, 20);
        for (int frame = 0; frame < 20; frame++) {
            system.processTick(1 / 60f);
        }
        assertTrue(events.isEmpty(), "still walking");
        finishRoute(entityData, system, first);
        assertTrue(events.isEmpty(), "first arrival is quiet");

        EntityId interrupted = walker(entityData, chickenId, 21);
        system.processTick(1 / 60f);
        assertTrue(entityData.removeComponent(interrupted, Navigation.class));
        system.processTick(1 / 60f);
        assertTrue(events.isEmpty(), "cancelled route is quiet");

        finishRoute(entityData, system, walker(entityData, (short) 4, 22));
        assertTrue(events.isEmpty(), "another object cannot advance the cadence");

        EntityId second = walker(entityData, chickenId, 23);
        finishRoute(entityData, system, second);
        finishRoute(entityData, system, walker(entityData, chickenId, 24));
        assertEquals(1, events.size());

        GameEvent flap = events.getFirst();
        assertEquals(GameEventType.CHICKEN_FLAPPED, flap.type);
        assertEquals(second, flap.entity);
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> {
                    assertEquals("getObject", method.getName());
                    assertEquals((int) chickenId, args[0]);
                    return SoundFixtures.object("OBJECT_CHICKEN");
                });
        assertEquals(List.of(new GameEventSounds.Sound("OBJECT_CHICKEN", 0x110, new Point(12, 23))),
                GameEventSounds.getSounds(flap, level));

        system.stop();
        entityData.close();
    }

    private MovementSystem movementSystem(EntityData entityData, IMapInformation map) {
        PlayerService playerService = (PlayerService) Proxy.newProxyInstance(PlayerService.class.getClassLoader(),
                new Class<?>[]{PlayerService.class}, (proxy, method, args) -> {
                    assertEquals("sendEvent", method.getName());
                    assertNull(args[7], "positional cue is sent to all players");
                    events.add(new GameEvent((GameEventType) args[0], (GameEvent.ThingFlag) args[1], (int) args[2],
                            (GameEvent.ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]));
                    return null;
                });
        return new MovementSystem(entityData, map, new ServerGameEventService(entityData, playerService));
    }

    private static EntityId walker(EntityData entityData, short objectId, int row) {
        EntityId entity = entityData.createEntity();
        entityData.setComponents(entity, new ObjectComponent(objectId, null),
                new Position(0, new Vector3f(10, 0, row)), new Mobile(false, false, false, 1),
                new Navigation(new Point(12, row), null, List.of(new Vector2(10, row), new Vector2(12, row))));
        return entity;
    }

    private static void finishRoute(EntityData entityData, MovementSystem system, EntityId entity) {
        for (int frame = 0; frame < 300 && entityData.getComponent(entity, Navigation.class) != null; frame++) {
            system.processTick(1 / 60f);
        }
        assertNull(entityData.getComponent(entity, Navigation.class), "the route should finish");
    }

    private static CreatureComponent creature(boolean worker) {
        CreatureComponent creature = new CreatureComponent();
        creature.worker = worker;
        return creature;
    }

    /**
     * Distance walked east at 1 tile a second, in the second after getting up
     * to speed
     */
    private float walkedInASecond(IMapInformation map, boolean canFly, EntityComponent... components) {
        EntityData entityData = new DefaultEntityData();
        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature, new Position(0, new Vector3f(10, 0, 23)), new Mobile(canFly, true, true, 1),
                new Navigation(new Point(20, 23), null, List.of(new Vector2(10, 23), new Vector2(20, 23))));
        entityData.setComponents(creature, components);
        MovementSystem movementSystem = movementSystem(entityData, map);
        for (int frame = 0; frame < 60; frame++) {
            movementSystem.processTick(1 / 60f);
        }
        float start = entityData.getComponent(creature, Position.class).position.x;
        for (int frame = 0; frame < 60; frame++) {
            movementSystem.processTick(1 / 60f);
        }
        return entityData.getComponent(creature, Position.class).position.x - start;
    }

    private static IMapInformation map(boolean water, boolean lava) {
        return (IMapInformation) Proxy.newProxyInstance(IMapInformation.class.getClassLoader(), new Class<?>[]{IMapInformation.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "isWater" -> water;
                    case "isLava" -> lava;
                    default -> throw new AssertionError(method.getName());
                });
    }
}
