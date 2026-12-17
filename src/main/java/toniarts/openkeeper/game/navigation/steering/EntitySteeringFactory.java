/*
 * Copyright (C) 2014-2016 OpenKeeper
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

import com.badlogic.gdx.ai.steer.behaviors.FollowPath;
import com.badlogic.gdx.ai.steer.behaviors.ReachOrientation;
import com.badlogic.gdx.ai.steer.utils.paths.LinePath;
import com.badlogic.gdx.math.Vector2;
import com.jme3.math.FastMath;
import toniarts.openkeeper.utils.Point;
import java.util.List;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * A steering factory, static methods for constructing steerings for entities
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class EntitySteeringFactory {

    private EntitySteeringFactory() {
    }

    public static EntitySteeringBehavior navigateToPoint(List<Vector2> path, final Point faceTarget, final ISteerableEntity steerable, final Point p) {
        if (path.size() > 1 || faceTarget != null) {

            EntitySteeringBehavior prioritySteering = new EntitySteeringBehavior(steerable);

            if (path.size() > 1) {
                // Add regular avoidance
//                CollisionAvoidance<Vector2> ca = new CollisionAvoidance<>(creature, new ProximityBase<Vector2>(creature, null) {
//
//                    @Override
//                    public int findNeighbors(Proximity.ProximityCallback<Vector2> callback) {
//                        List<CreatureControl> creatures = new ArrayList<>(creature.getVisibleCreatures());
//                        int neighborCount = 0;
//                        int agentCount = creatures.size();
//                        for (int i = 0; i < agentCount; i++) {
//                            Steerable<Vector2> currentAgent = creatures.get(i);
//
//                            // Skip if this is us, when sharing collission avoidance i.e. this can contain us
//                            if (!currentAgent.equals(owner)) {
//                                if (callback.reportNeighbor(currentAgent)) {
//                                    neighborCount++;
//                                }
//                            }
//                        }
//
//                        return neighborCount;
//                    }
//                });
//                prioritySteering.add(ca);

                // Navigate
                FollowPath<Vector2, LinePath.LinePathParam> followPath = new FollowPath(steerable,
                        new LinePath<>(SteeringUtils.pathToArray(path), true), 0.2f);
                followPath.setDecelerationRadius(0.2f);
                // A creature facing furniture stops moving as soon as the path ends.
                // Bring it within the work position tolerance before it turns.
                followPath.setArrivalTolerance(faceTarget == null ? 0.1f : 0.05f);
                prioritySteering.add(followPath);
            }

            if (faceTarget != null) {

                // Add reach orientation, from where the path ends. That can be off the middle of the tile, even on
                // the tile to face
                ReachOrientation orient = new ReachOrientation(steerable,
                        new TargetLocation(WorldUtils.pointToVector2(faceTarget),
                                path.isEmpty() ? WorldUtils.pointToVector2(p) : path.getLast()));
                // The turn slows down over the whole half turn. With a tiny radius the creature turns at full speed
                // until the last 0.2 rad, cannot brake in time and swings past the facing and back (#1538)
                orient.setDecelerationRadius(FastMath.PI);
                orient.setTimeToTarget(0.001f);
                orient.setAlignTolerance(0.1f);
                prioritySteering.add(orient);
            }

            return prioritySteering;
        }

        return null;
    }

}
