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
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.util.Objects;
import toniarts.openkeeper.game.component.KeeperAiPrisoner;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.AbstractTileTask;
import toniarts.openkeeper.game.task.ITaskManager;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * A task for creatures to capture a fallen enemy
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class CaptureEnemyCreatureTask extends AbstractTileTask {

    private final EntityData entityData;
    private final ICreatureController creature;
    private final ITaskManager taskManager;

    public CaptureEnemyCreatureTask(final INavigationService navigationService, final IMapController mapController, EntityData entityData, ICreatureController creature, short playerId, ITaskManager taskManager) {
        super(navigationService, mapController, WorldUtils.vectorToPoint(creature.getPosition()), playerId);
        this.entityData = entityData;
        this.creature = creature;
        this.taskManager = taskManager;
    }

    @Override
    public Vector2f getTarget(ICreatureController creature) {
        return WorldUtils.pointToVector2f(getTaskLocation()); // FIXME 0.5f not needed?
    }

    /**
     * Where the creature lies now, the worker that carried it may have
     * dropped it on the way (DKII.EXE 0x48B500)
     */
    @Override
    public Point getTaskLocation() {
        Vector3f position = creature.getPosition();
        return position != null ? WorldUtils.vectorToPoint(position) : super.getTaskLocation();
    }

    /**
     * Like in DK II, a worker only captures a knocked out enemy that lies on
     * the keeper's own land (DKII.EXE 0x46D810)
     */
    @Override
    public boolean isValid(ICreatureController creature) {
        return this.creature.isUnconscious() && !isPrisonCapacityFull() && !this.creature.isDragged()
                && mapController.getMapData().getTile(getTaskLocation()).getOwnerId() == playerId;
    }

    /**
     * Of the knocked out creatures on a tile, the enemies a computer player has
     * picked for its Prison go first, then the keeper's own creatures and then
     * the other enemies (DKII.EXE 0x46D810)
     */
    @Override
    public int getPriority() {
        KeeperAiPrisoner prisoner = entityData.getComponent(creature.getEntityId(), KeeperAiPrisoner.class);
        boolean picked = prisoner != null && (prisoner.players & 1 << playerId) != 0;
        return super.getPriority() + (picked ? -1 : 1);
    }

    @Override
    public boolean isRemovable() {
        return !this.creature.isUnconscious();
    }

    @Override
    public String toString() {
        return "Capturing a creature at " + getTaskLocation();
    }

    @Override
    public void executeTask(ICreatureController creature, float executionDuration) {

        // Assign carry to prison
        if (taskManager.assignClosestRoomTask(creature, ObjectType.PRISONER, this.creature.getEntityId())) {
            this.creature.setHaulable(creature);
        }
    }

    private boolean isPrisonCapacityFull() {
        for (IRoomController room : mapController.getRoomsByFunction(ObjectType.PRISONER, playerId)) {
            if (!room.isFullCapacity()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public TaskType getTaskType() {
        return TaskType.CAPTURE_ENEMY_CREATURE;
    }

    @Override
    public EntityId getTaskTarget() {
        return creature.getEntityId();
    }

    @Override
    public int hashCode() {
        int hash = 5;
        hash = 83 * hash + Objects.hashCode(this.creature);
        return hash;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj == null) {
            return false;
        }
        if (getClass() != obj.getClass()) {
            return false;
        }
        final CaptureEnemyCreatureTask other = (CaptureEnemyCreatureTask) obj;
        if (!Objects.equals(this.creature, other.creature)) {
            return false;
        }
        return true;
    }

}
