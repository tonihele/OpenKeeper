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
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.logic.MovementSystem;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.game.navigation.steering.SteeringUtils;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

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
        IMapInformation map = (IMapInformation) Proxy.newProxyInstance(IMapInformation.class.getClassLoader(), new Class<?>[]{IMapInformation.class},
                (proxy, method, args) -> false);
        return new MovementSystem(data, map, level);
    }
}
