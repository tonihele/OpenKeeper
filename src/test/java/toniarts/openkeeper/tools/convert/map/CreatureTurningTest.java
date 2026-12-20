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

import com.badlogic.gdx.math.Vector2;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.logic.MovementSystem;
import toniarts.openkeeper.game.navigation.steering.SteeringUtils;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CreatureTurningTest {

    private static final float UNIT = (float) (2 * Math.PI / 2048);
    private final EntityData data = new DefaultEntityData();

    @Test
    void quantizesBeforeConvertingToRadiansPerSecond() {
        assertEquals(0f, SteeringUtils.angularSpeed(0, 20));
        assertEquals(20 * UNIT, SteeringUtils.angularSpeed(1, 20), 1e-7f);
        assertEquals(1000 * UNIT, SteeringUtils.angularSpeed(1019, 20), 1e-6f);
        assertEquals(65535 * UNIT, SteeringUtils.angularSpeed(65535, 1), 1e-4f);
    }

    @Test
    void walkingAndStationaryCreaturesRespectTheirOwnLimits() {
        Point east = new Point(1, 0);
        EntityId walking = spawn(0, 0, new Navigation(east, null, List.of(new Vector2(), new Vector2(1, 0))));
        EntityId turning = spawn(1, 0, new Navigation(new Point(), east, List.of()));
        EntityId fixed = spawn(2, 0, new Navigation(new Point(), east, List.of()));
        MovementSystem movement = movement(619, 1200, 0);
        for (int frame = 1; frame <= 3; frame++) {
            movement.processTick(1 / 60f);
            assertEquals(frame * 10 * UNIT, rotation(walking), 1e-6f);
            assertEquals(frame * 20 * UNIT, rotation(turning), 1e-6f);
            assertEquals(0f, rotation(fixed));
        }
        assertNull(data.getComponent(fixed, Navigation.class));
    }

    @Test
    void crossesHalfTurnBoundaryAndStopsOnTheExactHeading() {
        Point target = new Point(-1, -20);
        EntityId id = spawn(0, (float) Math.PI - 0.02f, new Navigation(new Point(), target, List.of()));
        MovementSystem movement = movement(600);
        movement.processTick(1 / 60f);
        assertEquals(-(float) Math.PI - 0.02f + 10 * UNIT, rotation(id), 1e-6f);
        movement.processTick(1 / 60f);
        movement.processTick(1 / 60f);
        assertEquals((float) Math.atan2(-1, -20), rotation(id));
        assertNull(data.getComponent(id, Navigation.class));
    }

    @ParameterizedTest
    @CsvSource({"false,false", "true,true"})
    void startsOnTheFrameThatAlignmentCompletes(boolean worker, boolean running) {
        EntityId id = spawn(0, 0, route(new Vector2(), new Vector2(4, 0)));
        CreatureComponent creature = data.getComponent(id, CreatureComponent.class);
        creature.worker = worker;
        data.setComponents(id, creature, new Mobile(true, false, false, running ? 2 : 1, running));
        MovementSystem movement = movement(1000);
        // 50 units per tick. The last 12 units of a quarter turn fit in tick 11.
        for (int tick = 1; tick <= 10; tick++) {
            movement.processTick(0.05f);
            assertEquals(0f, position(id).x);
            assertEquals(tick * 50 * UNIT, rotation(id), 1e-6f);
            assertNotNull(data.getComponent(id, Navigation.class));
        }
        movement.processTick(0.05f);
        assertEquals((float) Math.PI / 2, rotation(id));
        assertTrue(position(id).x > 0);
    }

    @Test
    void zeroRateAllowsOnlyAnAlreadyAlignedPath() {
        EntityId aligned = spawn(0, 0, route(new Vector2(), new Vector2(0, 2)));
        EntityId blocked = spawn(0, 0, route(new Vector2(), new Vector2(2, 0)));
        MovementSystem movement = movement(0);
        movement.processTick(1 / 60f);
        assertTrue(position(aligned).z > 0);
        assertEquals(0f, rotation(blocked));
        assertEquals(0f, position(blocked).x);
        assertNotNull(data.getComponent(blocked, Navigation.class));
    }

    @Test
    void aNewPathToTheSameTileChangesTheFirstHeading() {
        Vector2 end = new Vector2(0, 3);
        EntityId id = spawn(0, 0, route(new Vector2(), end));
        MovementSystem movement = movement(1024);
        data.setComponent(id, route(new Vector2(), new Vector2(1, 0), new Vector2(1, 3), end));
        movement.processTick(1 / 60f);
        assertEquals(1020 * UNIT / 60, rotation(id), 1e-6f);
        assertEquals(0f, position(id).z);
    }

    @Test
    void reversingAnActiveRouteBrakesWithoutCancellingMomentum() {
        EntityId id = spawn(0, 0, route(new Vector2(), new Vector2(0, 5)));
        MovementSystem movement = movement(1024);
        for (int frame = 0; frame < 60; frame++) {
            movement.processTick(1 / 60f);
        }
        float before = position(id).z;
        data.setComponent(id, route(new Vector2(0, before), new Vector2(0, -3)));
        movement.processTick(1 / 60f);
        assertEquals((1 - 4 / 60f) / 60, position(id).z - before, 1e-6f);
        assertEquals(1020 * UNIT / 60, Math.abs(rotation(id)), 1e-6f);
        assertArrives(id, movement, 1020, new Vector2(0, -3), pos -> Math.abs(pos.x) < 0.5f);
    }

    @ParameterizedTest
    @CsvSource({"682,1", "1024,1.5", "2048,3"})
    void followsCornersWithoutSnapping(int rate, float speed) {
        Vector2 end = new Vector2(3, 0);
        EntityId id = spawn(0, 0, route(new Vector2(), new Vector2(0, 3), new Vector2(3, 3), end));
        data.setComponent(id, new Mobile(true, false, false, speed));
        assertArrives(id, movement(rate), rate / 20 * 20, end,
                pos -> pos.z <= 3.5f && pos.x <= 3.5f && (pos.x <= 0.5f || pos.z >= 2.5f || pos.x >= 2.5f));
    }

    private void assertArrives(EntityId id, MovementSystem movement, int effectiveRate, Vector2 target,
            Predicate<Vector3f> onPath) {
        for (int frame = 0; frame < 1800 && data.getComponent(id, Navigation.class) != null; frame++) {
            float before = rotation(id);
            movement.processTick(1 / 60f);
            assertTrue(onPath.test(position(id)), () -> "Left the path tiles at " + position(id));
            double change = Math.IEEEremainder(rotation(id) - before, 2 * Math.PI);
            assertTrue(Math.abs(change) <= effectiveRate * UNIT / 60 + 1e-6);
        }
        assertNull(data.getComponent(id, Navigation.class), () -> "Still navigating at " + position(id));
        assertTrue(target.dst(position(id).x, position(id).z) <= 0.11f, () -> "Stopped at " + position(id));
    }

    private Navigation route(Vector2... points) {
        Vector2 end = points[points.length - 1];
        return new Navigation(new Point(Math.round(end.x), Math.round(end.y)), null, List.of(points));
    }

    private Vector3f position(EntityId id) {
        return data.getComponent(id, Position.class).position;
    }

    private float rotation(EntityId id) {
        return data.getComponent(id, Position.class).rotation;
    }

    private EntityId spawn(int type, float rotation, Navigation navigation) {
        EntityId id = data.createEntity();
        CreatureComponent creature = new CreatureComponent();
        creature.creatureId = (short) type;
        data.setComponents(id, creature, new Position(rotation, new Vector3f()), new Mobile(true, false, false, 1), navigation);
        return id;
    }

    private MovementSystem movement(int... rates) {
        GameLevel game = new GameLevel();
        game.setTicksPerSec(20);
        IKwdFile level = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getGameLevel" -> game;
                    case "getCreature" -> {
                        Creature creature = new Creature();
                        creature.setTurningRate(rates[(short) args[0]]);
                        yield creature;
                    }
                    default -> throw new AssertionError(method.getName());
                });
        return new MovementSystem(data, null, level);
    }
}
