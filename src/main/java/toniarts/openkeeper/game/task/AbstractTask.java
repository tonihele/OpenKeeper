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
package toniarts.openkeeper.game.task;

import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import toniarts.openkeeper.utils.Point;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Base class for all tasks
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public abstract class AbstractTask implements Task {

    private static final Logger logger = System.getLogger(AbstractTask.class.getName());
    
    private static final AtomicLong ID_GENENERATOR = new AtomicLong();

    private final long id;
    private final Instant taskCreated;
    protected final INavigationService navigationService;
    protected final IMapController mapController;
    private final Map<ICreatureController, Float> assignees = new HashMap<>();

    public AbstractTask(final INavigationService navigationService, final IMapController mapController) {
        this.taskCreated = Instant.now();
        this.navigationService = navigationService;
        this.mapController = mapController;
        this.id = ID_GENENERATOR.getAndIncrement();
    }

    @Override
    public long getId() {
        return id;
    }

    /**
     * Get the non-stop execution duration of a creature
     *
     * @param creature the executing creature
     * @return the execution duration, 0 if the creature isn't assigned
     */
    protected float getExecutionDuration(ICreatureController creature) {
        return assignees.getOrDefault(creature, 0f);
    }

    /**
     * Get the non-stop execution duration of a creature
     *
     * @param creature the executing creature
     * @param duration the execution duration to store
     */
    protected void setExecutionDuration(ICreatureController creature, float duration) {
        assignees.put(creature, duration);
    }

    /**
     * Tells whether a creature working on this task is due its next once a
     * second work step, and if so, marks the step as done. The steps are timed
     * from the start of the work, so they stay a second apart however often
     * the task is executed
     *
     * @param creature the executing creature
     * @param executionDuration the non-stop execution duration of the creature
     * @return true if the creature should do its work step now
     */
    protected boolean isWorkStepDue(ICreatureController creature, float executionDuration) {
        float lastStep = getExecutionDuration(creature);
        if (executionDuration - lastStep < 1.0f) {
            return false;
        }

        setExecutionDuration(creature, lastStep + 1.0f);
        return true;
    }

    @Override
    public Instant getTaskCreated() {
        return taskCreated;
    }

    @Override
    public int getMaxAllowedNumberOfAsignees() {
        return 1;
    }

    @Override
    public void assign(ICreatureController creature, boolean setToCreature) {
        if (assignees.size() == getMaxAllowedNumberOfAsignees()) {
            logger.log(Level.WARNING, "Task already has the maximum number of assignees!");
        }
        assignees.put(creature, 0.0f);
        if (setToCreature) {
            creature.setAssignedTask(this);
        }
    }

    @Override
    public void unassign(ICreatureController creature) {
        assignees.remove(creature);
    }

    @Override
    public int getAssigneeCount() {
        return assignees.size();
    }

    /**
     * The workers assigned to this task
     *
     * @return a copy of the assignees
     */
    public List<ICreatureController> getAssignees() {
        return List.copyOf(assignees.keySet());
    }

    /**
     * The worker takes the task over, if it can do it and get there. The ones
     * assigned to it lose it and look for work again
     *
     * @param creature the worker that wants the task
     * @return {@code true} if the task has room for the worker now
     */
    protected boolean takeOver(ICreatureController creature) {
        if (!isValid(creature) || !isReachable(creature)) {
            return false;
        }
        getAssignees().forEach(this::release);
        return true;
    }

    /**
     * Takes the task away from a worker, that looks for work again
     *
     * @param assignee the worker that loses the task
     */
    protected void release(ICreatureController assignee) {
        unassign(assignee);
        if (this.equals(assignee.getAssignedTask())) {
            assignee.unassingCurrentTask();
        }
    }

    /**
     * Takes the task over for a worker nearer to it than the ones assigned to
     * it, unless one of them is at the task already. A worker in the keeper's
     * hand has no position and isn't on its way, it always loses the task
     * (DKII.EXE 0x46AB50 for claiming, the same in the object and body
     * finders)
     *
     * @param creature the worker that wants the task
     * @return true if the task was taken over
     */
    protected boolean takeOverFromFartherWorker(ICreatureController creature) {
        for (ICreatureController assignee : getAssignees()) {
            if (!losesTo(assignee, creature)) {
                return false;
            }
        }
        return takeOver(creature);
    }

    /**
     * Whether an assigned worker gives way to one that is nearer to the task
     *
     * @param assignee the worker assigned to the task
     * @param creature the worker that wants the task
     * @return true if the assigned one loses it
     */
    protected boolean losesTo(ICreatureController assignee, ICreatureController creature) {
        Vector2f target = WorldUtils.pointToVector2f(getTaskLocation());
        return assignee.getPosition() == null || (!assignee.isAtAssignedTaskTarget()
                && getDistanceSquared(creature, target) < getDistanceSquared(assignee, target));
    }

    private static float getDistanceSquared(ICreatureController creature, Vector2f target) {
        Vector3f position = creature.getPosition();
        return target.distanceSquared(position.x, position.z);
    }

    @Override
    public boolean isFull() {
        return getAssigneeCount() >= getMaxAllowedNumberOfAsignees();
    }

    @Override
    public boolean canAssign(ICreatureController creature) {
        return (!isFull() && isValid(creature) && isReachable(creature));
    }

    @Override
    public int getPriority() {
        return 100;
    }

    public int compareTo(AbstractTask t) {
        return getTaskCreated().compareTo(t.getTaskCreated());
    }

    @Override
    public boolean isReachable(ICreatureController creature) {
        Vector2f target = getTarget(creature);
        if (target != null) {
            return isReachable(creature, target);
        }
        return false;
    }

    /**
     * Is the task reachable by the given creature. Ask this last if determining
     * validity etc. As the method might be heavy
     *
     * @param creature the creature trying to reach this
     * @param target the target location
     * @return is the task reachable
     */
    protected boolean isReachable(ICreatureController creature, Vector2f target) {
        Point targetTile = WorldUtils.vectorToPoint(target);
        boolean hasAccessibleNeighbour = false;
        for (Point p : WorldUtils.getSurroundingTiles(mapController.getMapData(), targetTile, false)) {
            if (navigationService.isAccessible(mapController.getMapData().getTile(p), mapController.getMapData().getTile(targetTile), creature)) {
                hasAccessibleNeighbour = true;
                break; // At least one accessible point
            }
        }
        if (!hasAccessibleNeighbour) {
            return false;
        }

        // Path find
        return navigationService.isReachable(WorldUtils.vectorToPoint(creature.getPosition()), targetTile, creature);
    }

    /**
     * Whether the task can be done from the given tile next to it. Any tile
     * the creature can stand on will do, unless the task says otherwise
     *
     * @param p the tile next to the task location
     * @return true if the task can be done from there
     */
    protected boolean isWorkSpot(Point p) {
        return true;
    }

    /**
     * Tries to find a accessible target, a tile next to a tile where the task
     * is supposed to happen
     *
     * @param creature the creature trying to reach this
     * @return task location next to the wanted tile
     */
    protected Vector2f getAccessibleTargetNextToLocation(ICreatureController creature) {
        // The same spot comes up from several sides, each one costs a path search below (#671)
        Set<Point> accessibleSpots = new LinkedHashSet<>();
        for (Point taskPerformLocation : WorldUtils.getSurroundingTiles(mapController.getMapData(), getTaskLocation(), false)) {
            for (Point p : WorldUtils.getSurroundingTiles(mapController.getMapData(), getTaskLocation(), false)) {
                if (p.equals(getTaskLocation())) {
                    continue;
                }

                if (!navigationService.isAccessible(mapController.getMapData().getTile(p), mapController.getMapData().getTile(taskPerformLocation), creature)
                        || !isWorkSpot(p)) {
                    continue;
                }

                accessibleSpots.add(p);
            }
        }

        List<Point> accessibleTiles = new ArrayList<>(accessibleSpots);
        if (accessibleTiles.isEmpty()) {
            return null;
        }

        // Sort by manhattan distance to the creature and get the first reachable one
        Point startingPoint = WorldUtils.vectorToPoint(creature.getPosition());
        accessibleTiles.sort((o1, o2) -> {
            return Integer.compare(WorldUtils.calculateDistance(startingPoint, o1), WorldUtils.calculateDistance(startingPoint, o2));
        });
        for (Point p : accessibleTiles) {
            Vector2f target = new Vector2f(p.x, p.y);
            if (isReachable(creature, target)) {
                return target;
            }
        }

        return null;
    }

    @Override
    public boolean isFaceTarget() {
        return false;
    }

    @Override
    public boolean isRemovable() {
        return !isValid(null);
    }

    @Override
    public EntityId getTaskTarget() {
        return null;
    }

    @Override
    public boolean canExecute(ICreatureController creature) {
        return true;
    }

}
