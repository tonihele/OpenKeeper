/*
 * Copyright (C) 2014-2018 OpenKeeper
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

import com.badlogic.gdx.ai.pfa.GraphPath;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import java.util.ArrayList;
import java.util.List;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Some common methods used by steering
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class SteeringUtils {

    private SteeringUtils() {
        // Nope...
    }

    /**
     * DKII truncates to whole angular units per simulation tick. Convert that
     * increment to radians per second for the separate steering loop.
     */
    public static float angularSpeed(int turningRate, int ticksPerSecond) {
        if (turningRate == 0) {
            return 0;
        }
        int unitsPerTick = Math.max(1, turningRate / ticksPerSecond);
        return (float) (unitsPerTick * ticksPerSecond * (2 * Math.PI / 2048));
    }

    public static float calculateVectorToAngle(Vector2 vector) {
        return (float) Math.atan2(-vector.x, vector.y);
    }

    /** Signed, bounded change toward a yaw, using the shortest circular arc. */
    public static float calculateTurnDelta(float current, float target, float maxChange) {
        float fullTurn = (float) (Math.PI * 2);
        current = (current % fullTurn + fullTurn) % fullTurn;
        target = (target % fullTurn + fullTurn) % fullTurn;
        float difference = target - current;
        if (difference > fullTurn * 0.5f) {
            difference -= fullTurn;
        } else if (difference < -fullTurn * 0.5f) {
            difference += fullTurn;
        }
        return Math.copySign(Math.min(Math.abs(difference), maxChange), difference);
    }

    public static Vector2 calculateAngleToVector(Vector2 outVector, float angle) {
        outVector.x = -(float) Math.sin(angle);
        outVector.y = (float) Math.cos(angle);
        return outVector;
    }

    public static Array<Vector2> pathToArray(List<Vector2> inPath) {
        Array<Vector2> path = new Array<>(inPath.size());
        for (Vector2 vector : inPath) {
            path.add(vector);
        }
        return path;
    }

    /**
     * Leads a path of tile centers to an exact spot on the last tile. The path
     * starts where the creature is and skips the middle of the last tile:
     * stepping back from there to a spot between the last two tiles would turn
     * the path back on itself, and following such a path goes round in
     * circles.
     *
     * @param path the path from the creature's tile to the target tile, tile
     * centers
     * @param position where the creature is
     * @param workPosition the exact spot on the target tile
     * @return the path, changed in place
     */
    public static List<Vector2> pathToPosition(List<Vector2> path, Vector2 position, Vector2 workPosition) {
        if (path.size() > 1) {
            path.removeLast();
        }
        if (path.isEmpty()) {
            path.add(position);
        } else {
            path.set(0, position);
        }
        path.add(workPosition);
        return path;
    }

    public static List<Vector2> pathToList(GraphPath<IMapTileInformation> inPath) {
        List<Vector2> path = new ArrayList<>(inPath.getCount());
        for (IMapTileInformation tile : inPath) {
            path.add(WorldUtils.pointToVector2(tile.getLocation()));
        }
        return path;
    }

}
