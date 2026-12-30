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
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * A creature that follows a path around a corner must never step into the solid
 * tiles beside the corridor.
 */
class MovementSystemCornerTest {

    // An L-shaped corridor: y == 5 for x 5..10, then x == 10 for y 5..10. Tile i spans i-0.5..i+0.5
    private static boolean open(int x, int y) {
        return (y == 5 && x >= 5 && x <= 10) || (x == 10 && y >= 5 && y <= 10);
    }

    @ParameterizedTest
    @ValueSource(floats = {1f, 2f})
    void staysInTheCorridorAroundACorner(float speed) {
        assertEquals(0, framesInSolidTiles(speed), "entered a solid tile at speed " + speed);
    }

    private static int framesInSolidTiles(float speed) {
        return framesInSolidTiles(speed, speed, false);
    }

    /**
     * @param speed the speed the creature starts with
     * @param changedSpeed the speed after the first tick, as a slap changes it
     * @param lava whether the whole corridor is lava, which speeds walking up by half
     */
    private static int framesInSolidTiles(float speed, float changedSpeed, boolean lava) {
        EntityData entityData = new DefaultEntityData();
        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature, new Position(0, new Vector3f(5, 0, 5)), new Mobile(false, false, false, speed),
                new Navigation(new Point(10, 10), null, List.of(new Vector2(5, 5), new Vector2(10, 5), new Vector2(10, 10))));
        IMapInformation map = (IMapInformation) Proxy.newProxyInstance(IMapInformation.class.getClassLoader(),
                new Class<?>[]{IMapInformation.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "isWater" -> false;
                    case "isLava" -> lava;
                    default -> throw new AssertionError(method.getName());
                });
        MovementSystem movementSystem = new MovementSystem(entityData, map);

        int violations = 0;
        for (int frame = 0; frame < 60 * 20 && entityData.getComponent(creature, Navigation.class) != null; frame++) {
            movementSystem.processTick(1 / 60f);
            if (frame == 0 && changedSpeed != speed) {
                entityData.setComponent(creature, new Mobile(false, false, false, changedSpeed));
            }
            Position position = entityData.getComponent(creature, Position.class);
            if (!open(Math.round(position.position.x), Math.round(position.position.z))) {
                violations++;
            }
        }
        assertNull(entityData.getComponent(creature, Navigation.class), "the creature did not reach its target");
        return violations;
    }
}
