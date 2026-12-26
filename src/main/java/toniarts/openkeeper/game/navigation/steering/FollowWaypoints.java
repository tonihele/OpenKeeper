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
package toniarts.openkeeper.game.navigation.steering;

import com.badlogic.gdx.ai.steer.SteeringAcceleration;
import com.badlogic.gdx.ai.steer.SteeringBehavior;
import com.badlogic.gdx.math.Vector2;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/**
 * Walks a creature from waypoint to waypoint the way DK II's follow_path
 * steering does (0x4D3C40). The creature heads for its next waypoint from
 * wherever it is, so one pushed aside is not pulled back onto a line.
 * <br>
 * A waypoint is passed within 1.2 of the creature's radii, the walk ends
 * within half a radius of the last one. Workers pass a waypoint within half a
 * tile and stop within a tenth of a tile.
 * <br>
 * DK II works the steering out once a game tick, as a change of the velocity
 * of a tick, and adds it with the weight 0.35 (0x4D56E0, 0x4D4760). It is
 * worked out here once a logic update too, see {@link #setUpdateInterval}.
 * <br>
 * A creature slows down for a crowd round its next waypoint: the share of the
 * way it wants to cover in a tick drops by the sum of the radii of the
 * creatures there, up to 1 (0x4D15E0). Most creatures nearly stop for a crowd
 * of 1, workers don't. At the last waypoint a walk arrives, a chase too: the
 * flag 2 of a chase's path is an access rule of the path search, not a way to
 * walk (0x471D10, 0x4D0F60, 0x4C8BD0).
 * <br>
 * Each tick the creature first turns to its waypoint, by its turn speed at
 * most (0x4B2AE0). Until it faces the waypoint it doesn't head for it, it
 * brakes: the velocity it wants is nothing.
 * <br>
 * A waypoint inside an obstacle, which holds the creature off it, is passed
 * within 0.8 tiles (0x4D2850).
 * <br>
 * Each tick the creature notes whether it got no nearer the end of its walk.
 * Held up in 5 of the last 15 ticks, it walks through the obstacles until that
 * is down to 2 (0x4D3C40, 0x4D4760, 0x4D31D0).
 */
public final class FollowWaypoints extends SteeringBehavior<Vector2> {

    /**
     * DK II's pilot caps every steering force to 1.5 tiles a tick (0x4D5B30)
     */
    public static final float MAX_FORCE = 1.5f;

    /**
     * The weight of the path following (0x4D56E0)
     */
    public static final float WEIGHT = 0x5999 / 65536f;
    private static final float PASS_RADII = 0x13333 / 65536f;
    private static final float WORKER_PASS_DISTANCE = 0.5f;
    private static final float FINISH_RADII = 0.5f;
    private static final float WORKER_FINISH_DISTANCE = 0x1999 / 65536f;
    private static final float OBSTACLE_PASS_DISTANCE = 0xCCCC / 65536f;

    /**
     * Of the last 15 ticks, with 5 without headway the obstacles let a
     * creature through, with 2 or fewer they hold it again (0x4D3C40)
     */
    private static final int LAST_15_TICKS = 0x7FFF;
    private static final int HELD_UP = 5;
    private static final int CLEAR = 2;

    /**
     * The velocity of a tick a creature wants, as a share of the way to its
     * waypoint
     */
    private static final float SEEK_SHARE = 0x1051E / 65536f;
    private static final float WORKER_SEEK_SHARE = 0x1D332 / 65536f;

    /**
     * At the last waypoint a creature slows down to reach it in two ticks
     */
    private static final float ARRIVAL_TICKS = 2;

    private final ISteerableEntity walker;
    private final List<Vector2> waypoints;
    private final ToDoubleFunction<Vector2> crowd;
    private final Predicate<Vector2> inObstacle;
    private final boolean worker;
    private float tick;
    private int waypoint;
    private boolean finished;
    private int stalls;
    private float remaining = Float.MAX_VALUE;
    private boolean throughObstacles;
    private boolean endInObstacle;

    /**
     * Follows the waypoints from the first one the creature hasn't walked past
     * yet
     *
     * @param owner the walking creature, its bounding radius is its radius
     * @param waypoints the waypoints, the first one is where the walk started
     * @param crowd the sum of the radii of the creatures round a waypoint
     * @param inObstacle whether a point is inside an obstacle
     * @param worker whether the creature is a worker
     */
    public FollowWaypoints(ISteerableEntity owner, List<Vector2> waypoints, ToDoubleFunction<Vector2> crowd,
            Predicate<Vector2> inObstacle, boolean worker) {
        super(owner);

        this.walker = owner;
        this.waypoints = waypoints;
        this.crowd = crowd;
        this.inObstacle = inObstacle;
        this.worker = worker;

        // Rebuilt half way, the creature is already past the waypoints it is nearer to the next one than they are
        Vector2 position = owner.getPosition();
        while (waypoint < waypoints.size() - 1
                && position.dst2(waypoints.get(waypoint + 1)) < waypoints.get(waypoint).dst2(waypoints.get(waypoint + 1))) {
            waypoint++;
        }
    }

    /**
     * How near its last point a walker has to come to finish its walk
     *
     * @param worker whether it walks like a worker
     * @param boundingRadius the radius of the walker
     * @return the distance in tiles
     */
    public static float getFinishDistance(boolean worker, float boundingRadius) {
        return worker ? WORKER_FINISH_DISTANCE : FINISH_RADII * boundingRadius;
    }

    @Override
    protected SteeringAcceleration<Vector2> calculateRealSteering(SteeringAcceleration<Vector2> steering) {
        steering.setZero();
        if (finished) {
            return steering;
        }

        Vector2 position = owner.getPosition();
        int last = waypoints.size() - 1;
        float passDistance = worker ? WORKER_PASS_DISTANCE : PASS_RADII * owner.getBoundingRadius();
        if (!worker && waypoint < last && inObstacle.test(waypoints.get(waypoint))) {
            passDistance = Math.max(passDistance, OBSTACLE_PASS_DISTANCE);
        }
        if (waypoint < last && position.dst(waypoints.get(waypoint)) < passDistance) {
            waypoint++;
        }
        Vector2 target = waypoints.get(waypoint);
        float distance = position.dst(target);
        if (waypoint == last && distance < getFinishDistance(worker, owner.getBoundingRadius())) {
            finished = true;
            return steering;
        }

        // The velocity of a tick wanted, less with a crowd round the waypoint (0x4D15E0)
        Vector2 desired = steering.linear.set(target).sub(position);
        if (!turnTo(desired)) {
            desired.setZero();
        } else if (worker) {
            desired.scl(WORKER_SEEK_SHARE - (float) Math.min(crowd.applyAsDouble(target), 1));
        } else if (waypoint < last) {
            desired.scl(SEEK_SHARE - (float) Math.min(crowd.applyAsDouble(target), 1));
        } else {
            desired.scl(Math.min(owner.getMaxLinearSpeed() * tick, distance / ARRIVAL_TICKS) / distance);
        }

        // Its change of the velocity of a tick, as the acceleration that makes it in the tick
        desired.mulAdd(owner.getLinearVelocity(), -tick).limit(MAX_FORCE).scl(WEIGHT / (tick * tick));
        return steering;
    }

    /**
     * Turns the creature to its waypoint by what its turn speed allows in a
     * tick (0x4B2AE0). A creature with no turn speed faces it at once.
     *
     * @param toWaypoint the way to the waypoint
     * @return true if the creature faces its waypoint now
     */
    private boolean turnTo(Vector2 toWaypoint) {
        float left = SteeringUtils.calculateTurnDelta(-walker.getOrientation(), -SteeringUtils.calculateVectorToAngle(toWaypoint),
                (float) Math.PI);
        float most = walker.getMaxAngularSpeed() * tick;
        float turn = most > 0 ? Math.copySign(Math.min(Math.abs(left), most), left) : left;
        walker.setOrientation((walker.getOrientation() - turn) % (float) (Math.PI * 2));
        walker.setAngularVelocity(-turn / tick);
        return turn == left;
    }

    /**
     * Notes at the end of a game tick whether the creature got nearer the end
     * of its walk
     */
    public void countHeadway() {
        float left = owner.getPosition().dst(waypoints.get(waypoint));
        for (int i = waypoint + 1; i < waypoints.size(); i++) {
            left += waypoints.get(i - 1).dst(waypoints.get(i));
        }
        stalls = (stalls << 1 | (left >= remaining ? 1 : 0)) & LAST_15_TICKS;
        remaining = left;
        int heldUp = Integer.bitCount(stalls);
        if (heldUp >= HELD_UP) {
            throughObstacles = true;
        } else if (heldUp <= CLEAR) {
            throughObstacles = false;
        }
    }

    /**
     * Whether the obstacles let the creature through: it is held up too long,
     * or it is near the end of a walk that may end inside one
     *
     * @return true if the obstacles don't hold it
     */
    public boolean isThroughObstacles() {
        return isHeldUp() || endInObstacle && isNearTheEnd() && !finished;
    }

    /**
     * Whether the creature is held up too long, wherever on its walk
     *
     * @return true if it makes too little headway
     */
    public boolean isHeldUp() {
        return throughObstacles && !finished;
    }

    private boolean isNearTheEnd() {
        return waypoint == waypoints.size() - 1 && getOctagonalDistance(getEnd().x - owner.getPosition().x,
                getEnd().y - owner.getPosition().y) <= owner.getBoundingRadius() + 1;
    }

    /**
     * DK II's distance, the longer side plus half the shorter one
     */
    private static float getOctagonalDistance(float dx, float dy) {
        return Math.max(Math.abs(dx), Math.abs(dy)) + Math.min(Math.abs(dx), Math.abs(dy)) / 2;
    }

    /**
     * Lets the walk end inside an obstacle. DK II's pilot doesn't hold such a
     * walk off obstacles on its last leg within a tile and the creature's
     * radius of the end (0x4D0F60, 0x4D31D0)
     *
     * @param endInObstacle whether the walk may end inside an obstacle
     */
    public void setEndInObstacle(boolean endInObstacle) {
        this.endInObstacle = endInObstacle;
    }

    /**
     * Whether the creature gets to the end of a walk that may end inside an
     * obstacle within a game tick at its velocity. DK II's pilot then puts it
     * on the end and stops it (0x4D4760). The walks of a worker to its jobs
     * and the withdraw are such walks (0x4651A0, 0x4611D0).
     *
     * @param velocity the velocity of the creature
     * @return true if it lands on the end
     */
    public boolean isLanding(Vector2 velocity) {
        return endInObstacle && !finished && waypoint == waypoints.size() - 1
                && getOctagonalDistance(getEnd().x - owner.getPosition().x, getEnd().y - owner.getPosition().y)
                < getOctagonalDistance(velocity.x, velocity.y) * tick;
    }

    /**
     * Where the walk ends
     *
     * @return the last waypoint
     */
    public Vector2 getEnd() {
        return waypoints.get(waypoints.size() - 1);
    }

    /**
     * Sets the length of the game tick the steering is worked out for. DK II's
     * values are a tick's, the velocities here are a second's.
     *
     * @param tick the length of the tick, in seconds
     */
    public void setUpdateInterval(float tick) {
        this.tick = tick;
    }

    /**
     * Whether the creature heads for the last waypoint
     *
     * @return true on the last leg of the walk
     */
    public boolean isOnLastLeg() {
        return waypoint == waypoints.size() - 1;
    }

    /**
     * Whether the walk is over
     *
     * @return true once the creature got to the end or stopped short of it
     */
    public boolean isFinished() {
        return finished;
    }

    /**
     * Ends the walk where the creature is, short of its end
     */
    public void finish() {
        finished = true;
    }

}
