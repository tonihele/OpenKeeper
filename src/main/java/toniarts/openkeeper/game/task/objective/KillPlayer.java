/*
 * Copyright (C) 2014-2017 OpenKeeper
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
package toniarts.openkeeper.game.task.objective;

import com.jme3.math.FastMath;
import com.jme3.math.Vector2f;
import java.util.List;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.Task;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.utils.Point;

/**
 * Kill player objective for those goodly heroes. Can create a complex set of
 * tasks
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class KillPlayer extends AbstractTunnelTask {

    private final short targetPlayerId;
    private final ILevelInfo levelInfo;
    private final Point target;
    private final boolean wayFound;

    public KillPlayer(final INavigationService navigationService, final IMapController mapController, final ILevelInfo levelInfo, short targetPlayerId, ICreatureController creature) {
        super(navigationService, mapController, levelInfo.getPlayer(targetPlayerId).getDungeonHeartLocation(), creature);

        this.targetPlayerId = targetPlayerId;
        this.levelInfo = levelInfo;
        Point tunnelTarget = pickTunnelTarget();
        this.target = getStandingTile(tunnelTarget);
        this.wayFound = findWay(target, tunnelTarget);
    }

    @Override
    public boolean isValid(ICreatureController creature) {
        if (isPlayerDestroyed()) {
            return false;
        }
        if (creature == null) {
            return true;
        }

        // Check that the objectives are still the same
        if (!Thing.HeroParty.Objective.KILL_PLAYER.equals(creature.getObjective()) || !Short.valueOf(targetPlayerId).equals(creature.getObjectiveTargetPlayerId())) {
            return false;
        }

        // With no steps left the creature walks straight to the heart. If it
        // stops short of it, a new plan is needed
        return !getTaskQueue().isEmpty() || !creature.isStopped() || creature.isAtAssignedTaskTarget();
    }

    @Override
    public Vector2f getTarget(ICreatureController creature) {
        return new Vector2f(target.x, target.y);
    }

    @Override
    public void executeTask(ICreatureController creature, float executionDuration) {

    }

    @Override
    public Task getCurrentTask() {
        return wayFound ? super.getCurrentTask() : null;
    }

    /**
     * Tells whether the target keeper takes part in the level and has a
     * Dungeon Heart to go for. Maps can give heroes a keeper to kill whose slot
     * is left empty, or a side, such as the heroes' own, that has no heart. A
     * defeated keeper has lost his heart, so there is nothing left to go for
     *
     * @param levelInfo the level
     * @param targetPlayerId the keeper to kill
     * @return true if there is such a keeper to go after
     */
    public static boolean isTargetPresent(ILevelInfo levelInfo, short targetPlayerId) {
        Keeper keeper = levelInfo.getPlayer(targetPlayerId);
        return keeper != null && !keeper.isDestroyed() && keeper.getDungeonHeartLocation() != null;
    }

    private boolean isPlayerDestroyed() {
        Keeper keeper = levelInfo.getPlayer(targetPlayerId);
        return keeper == null || keeper.isDestroyed();
    }

    /**
     * The heart tile to tunnel for. Like DK II (0x462490 with CRoom_4E4D90),
     * any tile of the heart room, the centre too: DK II skips none of a
     * heart's tiles (sub_454110)
     */
    private Point pickTunnelTarget() {
        List<Point> points = mapController.getRoomControllerByCoordinates(getTaskLocation()).getRoomInstance().getCoordinates();
        return points.get(FastMath.rand.nextInt(points.size()));
    }

    /**
     * The tile to walk to, the given heart tile or the next one of the room
     * after it that can be stood on
     */
    private Point getStandingTile(Point tile) {
        IRoomController heart = mapController.getRoomControllerByCoordinates(getTaskLocation());
        List<Point> points = heart.getRoomInstance().getCoordinates();
        int first = points.indexOf(tile);
        for (int i = 0; i < points.size(); i++) {
            Point point = points.get((first + i) % points.size());
            if (heart.isTileAccessible(null, point)) {
                return point;
            }
        }
        return points.get(first);
    }

    @Override
    public TaskType getTaskType() {
        return TaskType.KILL_PLAYER;
    }

}
