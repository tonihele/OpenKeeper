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
package toniarts.openkeeper.game.task.worker;

import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import java.util.Objects;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.object.IObjectController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.AbstractTileTask;
import toniarts.openkeeper.game.task.TaskManager;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * A task for creatures to get an object from the game world
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class FetchObjectTask extends AbstractTileTask {

    private final IObjectController gameObject;
    private final TaskManager taskManager;

    public FetchObjectTask(final TaskManager taskManager, final INavigationService navigationService, final IMapController mapController, final IObjectController objectController, short playerId) {
        super(navigationService, mapController, WorldUtils.vectorToPoint(objectController.getPosition()), playerId);

        this.taskManager = taskManager;
        this.gameObject = objectController;
    }

    @Override
    public Vector2f getTarget(ICreatureController creature) {
        return WorldUtils.pointToVector2f(getTaskLocation()); // FIXME 0.5f not needed?
    }

    /**
     * Where the object lies now, the worker that carried it may have
     * dropped it on the way (DKII.EXE 0x48B500)
     */
    @Override
    public Point getTaskLocation() {
        Vector3f position = gameObject.getPosition();
        return position != null ? WorldUtils.vectorToPoint(position) : super.getTaskLocation();
    }

    @Override
    public boolean isValid(ICreatureController creature) {
        return !isRemovable() && gameObject.isPickableByPlayerCreature(playerId) && !isPlayerCapacityFull() && !gameObject.isDragged()
                && !(gameObject.getType() == AbstractRoomController.ObjectType.GOLD && creature != null && creature.isTooMuchGold());
    }

    @Override
    public int getPriority() {
        return gameObject.getPickUpPriority();
    }

    /**
     * Whether the object to pick up is loose gold
     *
     * @return true for gold
     */
    public boolean isGold() {
        return gameObject.getType() == AbstractRoomController.ObjectType.GOLD;
    }

    @Override
    public String toString() {
        return "Collecting item at " + getTaskLocation();
    }

    @Override
    public void executeTask(ICreatureController creature, float executionDuration) {

        // Gold goes with the worker. Anything else is hauled to its rightful place, and only picked up once a spot there
        // is found (DKII.EXE 0x46E480)
        if (gameObject.isHaulable()
                && !taskManager.assignClosestRoomTask(creature, gameObject.getType(), gameObject.getEntityId())) {
            creature.unassingCurrentTask();
            return;
        }
        gameObject.creaturePicksUp(creature);
    }

    /**
     * Like in DK II, a worker only sets off for an object when it can also get
     * to a room with a free spot for it (DKII.EXE 0x46B9C0)
     */
    @Override
    public boolean isReachable(ICreatureController creature) {
        return super.isReachable(creature) && (!gameObject.isHaulable()
                || taskManager.assignClosestRoomTask(creature, gameObject.getType(), gameObject.getEntityId(), false));
    }

    private boolean isPlayerCapacityFull() {

        // Gold is picked up whatever room the treasuries have left, a worker that can't store it keeps it
        if (gameObject.getType() == AbstractRoomController.ObjectType.GOLD) {
            return false;
        }

        // The storage for this kind of object counts, a library keeps its researchers too
        for (IRoomController room : mapController.getRoomsByFunction(gameObject.getType(), playerId)) {
            if (!room.getObjectControl(gameObject.getType()).isFullCapacity()) {
                return false;
            }
        }
        return true;
    }

    /**
     * A worker nearer to the object than the one on its way to it takes the
     * job over, and the other looks for work again (DKII.EXE 0x46B9C0)
     */
    @Override
    public boolean makeRoomFor(ICreatureController creature) {
        return takeOverFromFartherWorker(creature);
    }

    @Override
    public boolean isRemovable() {

        // In the keeper's hand it has no position either
        return gameObject.getPosition() == null || gameObject.isStoredInRoom();
    }

    @Override
    public TaskType getTaskType() {
        return TaskType.FETCH_OBJECT;
    }

    @Override
    public int hashCode() {
        int hash = 7;
        hash = 97 * hash + Objects.hashCode(this.gameObject);
        return hash;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == null) {
            return false;
        }
        if (getClass() != obj.getClass()) {
            return false;
        }
        final FetchObjectTask other = (FetchObjectTask) obj;
        if (!Objects.equals(this.gameObject, other.gameObject)) {
            return false;
        }
        return true;
    }

}
