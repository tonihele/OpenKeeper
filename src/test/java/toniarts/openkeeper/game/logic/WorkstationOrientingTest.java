/*
 * Copyright (C) 2014-2025 OpenKeeper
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
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A creature walks to its work spot beside a piece of furniture (the Workshop
 * workstation, 0.7 tiles from the furniture's middle) and turns to face the
 * furniture. Synthetic data only, the real navigation is the MovementSystem.
 */
class WorkstationOrientingTest {

    /**
     * The movement runs once a logic tick, 4 a second
     */
    private static final float TPF = 1 / 4f;
    private static final float MAX_OVERSHOOT = 0.00001f;

    /**
     * Even the half turn of a creature that walked up with its back to the
     * furniture is over within this
     */
    private static final float MAX_TURN_SECONDS = 1.5f;
    private static final Point FURNITURE = new Point(15, 23);

    /**
     * A creature must turn to face the furniture in one smooth motion, the
     * heading may not swing past the facing and come back
     */
    @Test
    void creatureTurnsToTheFurnitureInOneMotion() {
        StringBuilder failures = new StringBuilder();
        for (int workAngle = 0; workAngle < 360; workAngle += 45) {
            float a = workAngle * FastMath.DEG_TO_RAD;
            Vector2 work = new Vector2(FURNITURE.x + FastMath.sin(a) * 0.7f, FURNITURE.y + FastMath.cos(a) * 0.7f);
            for (int approachAngle = 0; approachAngle < 360; approachAngle += 90) {
                float b = approachAngle * FastMath.DEG_TO_RAD;
                Vector2 start = new Vector2(work.x + FastMath.sin(b) * 3, work.y + FastMath.cos(b) * 3);
                String result = check(start, work);
                if (result != null) {
                    failures.append("\n work spot ").append(work).append(" from ").append(start).append(": ").append(result);
                }
            }
        }
        assertEquals("", failures.toString(), "creature does not settle in one turn:");
    }

    /**
     * @return null if fine, else what is wrong
     */
    private static String check(Vector2 start, Vector2 work) {
        EntityData entityData = new DefaultEntityData();
        EntityId creature = entityData.createEntity();
        Point workTile = new Point(Math.round(work.x), Math.round(work.y));
        entityData.setComponents(creature, new Position(0, new Vector3f(start.x, 0, start.y)), new Mobile(false, false, false, 1.5f),
                new Navigation(workTile, FURNITURE, new ArrayList<>(List.of(new Vector2(start), new Vector2(work)))));
        MovementSystem movementSystem = new MovementSystem(entityData, dryLand());

        float previous = 0;
        float heading = 0;
        float headingAtArrival = 0;
        float highest = Float.NEGATIVE_INFINITY;
        float lowest = Float.POSITIVE_INFINITY;
        int arrivedFrame = -1;
        int frame = 0;
        for (; frame < 10 / TPF && entityData.getComponent(creature, Navigation.class) != null; frame++) {
            movementSystem.processTick(TPF);
            Position position = entityData.getComponent(creature, Position.class);

            // The heading without the wrap around at a half turn
            heading += FastMath.normalize(position.rotation - previous, -FastMath.PI, FastMath.PI);
            previous = position.rotation;

            // The walk ends within half a radius of its last point, the radius is a quarter tile here
            if (arrivedFrame < 0 && Math.hypot(position.position.x - work.x, position.position.z - work.y) < 0.15) {
                arrivedFrame = frame;
                headingAtArrival = heading;
            }
            if (arrivedFrame >= 0) {
                highest = Math.max(highest, heading);
                lowest = Math.min(lowest, heading);
            }
        }
        if (entityData.getComponent(creature, Navigation.class) != null) {
            return "still navigating after 10 seconds";
        }

        float expected = (float) Math.atan2(FURNITURE.x - work.x, FURNITURE.y - work.y);
        assertEquals(expected, entityData.getComponent(creature, Position.class).rotation, 0f);

        // How far the heading went past where it came to rest, before coming back
        float overshoot = heading >= headingAtArrival ? highest - heading : heading - lowest;
        float secondsTurning = (frame - arrivedFrame) * TPF;
        if (overshoot > MAX_OVERSHOOT || secondsTurning > MAX_TURN_SECONDS) {
            return "swings " + overshoot + " rad past the facing, " + secondsTurning + " s from arrival to rest";
        }
        return null;
    }

    private static IMapInformation dryLand() {
        return (IMapInformation) Proxy.newProxyInstance(IMapInformation.class.getClassLoader(), new Class<?>[]{IMapInformation.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "isWater", "isLava", "isSolid" -> false;
                    default -> throw new AssertionError(method.getName());
                });
    }
}
