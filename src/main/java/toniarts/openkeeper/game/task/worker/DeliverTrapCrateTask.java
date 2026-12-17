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
package toniarts.openkeeper.game.task.worker;

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import toniarts.openkeeper.game.component.HauledBy;
import toniarts.openkeeper.game.component.TrapViewState;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.ITrapsController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.object.IObjectController;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.AbstractTask;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * A worker carries the trap crate it fetched ({@link ArmTrapTask}) to the
 * blueprint. As soon as it gets there, the trap is armed. The worker walks to
 * the blueprint tile even if the blueprint was sold on the way, and then just
 * lets go of the crate there (DKII.EXE 0x4671B0, the fetch is 0x467040).
 */
public final class DeliverTrapCrateTask extends AbstractTask {

    private final EntityData entityData;
    private final ITrapsController trapsController;
    private final IObjectsController objectsController;
    private final EntityId blueprint;
    private final EntityId crate;
    private final Point blueprintTile;
    private boolean executed = false;

    public DeliverTrapCrateTask(final INavigationService navigationService, final IMapController mapController, EntityData entityData,
            ITrapsController trapsController, IObjectsController objectsController, EntityId blueprint, Point blueprintTile,
            EntityId crate) {
        super(navigationService, mapController);

        this.entityData = entityData;
        this.trapsController = trapsController;
        this.objectsController = objectsController;
        this.blueprint = blueprint;
        this.blueprintTile = blueprintTile;
        this.crate = crate;
    }

    @Override
    public Point getTaskLocation() {
        return blueprintTile;
    }

    @Override
    public Vector2f getTarget(ICreatureController creature) {
        return WorldUtils.pointToVector2f(getTaskLocation());
    }

    @Override
    public EntityId getTaskTarget() {
        return blueprint;
    }

    @Override
    public boolean isValid(ICreatureController creature) {
        if (executed) {
            return false;
        }

        // The worker must still carry the crate, a sold blueprint is only noticed on arrival (0x4671B0)
        HauledBy hauledBy = entityData.getComponent(crate, HauledBy.class);
        return hauledBy != null && (creature == null || hauledBy.entityId.equals(creature.getEntityId()));
    }

    @Override
    public void executeTask(ICreatureController creature, float executionDuration) {
        executed = true;

        // Let go of the crate first, so it isn't moved along anymore once it is gone
        IObjectController crateController = objectsController.createController(crate);
        crateController.setHaulable(null);

        // Without the blueprint the crate stays on the tile as a loose crate (0x4671B0)
        TrapViewState viewState = entityData.getComponent(blueprint, TrapViewState.class);
        if (viewState != null && viewState.blueprint) {
            trapsController.armTrap(blueprint);
            crateController.remove();

            // DK II (0x4671B0) plays the arming sound from the worker's bank, the trap itself makes none
            creature.fireEvent(GameEventType.CREATURE_ARM_TRAP, getTaskLocation());
        }
    }

    @Override
    public void unassign(ICreatureController creature) {
        super.unassign(creature);

        // The crate is dropped where the worker is, somebody can fetch it from there
        if (!executed) {
            executed = true;
            HauledBy hauledBy = entityData.getComponent(crate, HauledBy.class);
            if (hauledBy != null && hauledBy.entityId.equals(creature.getEntityId())) {
                objectsController.createController(crate).setHaulable(null);
            }
        }
    }

    @Override
    public TaskType getTaskType() {
        return TaskType.DELIVER_TRAP_CRATE;
    }

    @Override
    public String toString() {
        return "Delivering crate " + crate + " to the trap at " + blueprintTile;
    }

}
