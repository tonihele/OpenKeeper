/* Copyright (C) 2026 OpenKeeper. SPDX-License-Identifier: GPL-3.0-or-later */
package toniarts.openkeeper.game.navigation.steering;

import com.badlogic.gdx.ai.utils.Location;
import com.badlogic.gdx.math.Vector2;
import com.simsilica.es.EntityId;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The steering behaviours of gdx-ai only see a creature, its target and the
 * spots they make as locations. All of them must agree how an angle and a
 * direction belong together: angle 0 faces +y and angles grow
 * counter-clockwise, so a quarter turn faces -x
 */
class SteeringLocationTest {

    private static final float EPSILON = 1e-5f;

    private final SteerableEntity creature = new SteerableEntity(new EntityId(7), 2f, .4f, 3f, 5f, 1f);

    @Test
    void everyLocationTurnsAnglesAndDirectionsTheSameWay() {
        List<Location<Vector2>> locations = List.of(creature, creature.newLocation(), new TargetLocation(0.5f),
                new TargetLocation(0.5f).newLocation());
        for (Location<Vector2> location : locations) {
            assertDirection(0, 1, location.angleToVector(new Vector2(), 0));
            assertDirection(-1, 0, location.angleToVector(new Vector2(), (float) Math.PI / 2));
            assertDirection(0, -1, location.angleToVector(new Vector2(), (float) Math.PI));
            assertEquals(0, location.vectorToAngle(new Vector2(0, 3)), EPSILON);
            assertEquals((float) Math.PI / 2, location.vectorToAngle(new Vector2(-2, 0)), EPSILON);
            for (float angle = -3f; angle <= 3f; angle += .5f) {
                assertEquals(angle, location.vectorToAngle(location.angleToVector(new Vector2(), angle)), EPSILON,
                        "an angle survives the way to a direction and back");
            }
        }
    }

    @Test
    void aNewLocationStartsAtTheOriginFacingAhead() {
        Location<Vector2> spot = creature.newLocation();

        assertEquals(new Vector2(), spot.getPosition());
        assertEquals(0, spot.getOrientation());
        spot.setOrientation(2f);
        assertEquals(2f, spot.getOrientation());
        assertNotSame(spot, creature.newLocation(), "each spot is its own");
        assertEquals(new Vector2(3f, 5f), creature.getPosition(), "the creature itself stays where it is");
        assertEquals(1f, creature.getOrientation());
    }

    @Test
    void aTargetLocationKeepsTheOrientationItIsGiven() {
        TargetLocation target = new TargetLocation(1.25f);
        assertEquals(new Vector2(), target.getPosition());
        assertEquals(1.25f, target.getOrientation());
        target.setOrientation(-.5f);
        assertEquals(-.5f, target.getOrientation());

        Location<Vector2> next = target.newLocation();
        assertEquals(-.5f, next.getOrientation(), "a new target location faces the same way");
        assertNotSame(target, next);

        // Facing from one point to another: looking from (0, 0) back towards (0, -1) faces +y
        assertEquals(0, new TargetLocation(new Vector2(0, 0), new Vector2(0, -1)).getOrientation(), EPSILON);
    }

    @Test
    void theLimitsOfACreatureCanBeChangedOneByOne() {
        assertFalse(creature.isTagged());
        creature.setTagged(true);
        assertTrue(creature.isTagged());

        creature.setMaxLinearAcceleration(6f);
        creature.setMaxAngularAcceleration(9f);
        creature.setMaxAngularSpeed(4f);
        creature.setZeroLinearSpeedThreshold(.05f);

        assertEquals(6f, creature.getMaxLinearAcceleration());
        assertEquals(9f, creature.getMaxAngularAcceleration());
        assertEquals(4f, creature.getMaxAngularSpeed());
        assertEquals(.05f, creature.getZeroLinearSpeedThreshold());
        assertEquals(2f, creature.getMaxLinearSpeed(), "the other limits stay");
        assertEquals(.4f, creature.getBoundingRadius());
        assertEquals(new EntityId(7), creature.getEntityId());
    }

    private static void assertDirection(float x, float y, Vector2 direction) {
        assertEquals(x, direction.x, EPSILON, "x of " + direction);
        assertEquals(y, direction.y, EPSILON, "y of " + direction);
    }
}
