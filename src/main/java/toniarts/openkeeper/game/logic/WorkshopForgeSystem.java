/*
 * Copyright (C) 2026 OpenKeeper
 *
 * OpenKeeper is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * OpenKeeper is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with OpenKeeper. If not, see <http://www.gnu.org/licenses/>.
 */
package toniarts.openkeeper.game.logic;

import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;

/** Requests the anvil's forge hit while a creature manufactures at it. */
public final class WorkshopForgeSystem implements IGameLogicUpdatable {

    private static final short ANVIL_OBJECT_ID = 15;

    private final EntityData entityData;
    private final IKwdFile level;
    private final IEntityPositionLookup positions;
    private final GameEventService events;
    private final EntitySet workers;
    private final int ticksPerSecond;

    public WorkshopForgeSystem(EntityData entityData, IKwdFile level, IEntityPositionLookup positions,
            GameEventService events) {
        this.entityData = entityData;
        this.level = level;
        this.positions = positions;
        this.events = events;
        ticksPerSecond = level.getGameLevel().getTicksPerSec();
        workers = entityData.getEntities(TaskComponent.class, CreatureAi.class);
    }

    @Override
    public void processTick(float tpf) {
        workers.applyChanges();
        for (Entity worker : workers) {
            TaskComponent task = worker.get(TaskComponent.class);
            CreatureAi ai = worker.get(CreatureAi.class);
            if (task.taskType != TaskType.MANUFACTURE || !task.taskStarted || task.targetLocation == null
                    || ai.getCreatureState() != CreatureState.WORK
                    || entityData.getComponent(worker.getId(), Navigation.class) != null
                    || entityData.getComponent(worker.getId(), InHand.class) != null
                    || entityData.getComponent(worker.getId(), Death.class) != null) {
                continue;
            }

            // DK II's manufacture callback (0x498D20) waits once from the action's start, using shotDelay
            // truncated to whole game ticks. It then requests every tick, independently of animation loops.
            Creature creature = level.getCreature(ai.creatureId);
            float delay = (int) (creature.getShotDelay() * ticksPerSecond) / (float) ticksPerSecond;
            if (task.taskDuration < delay) {
                continue;
            }

            for (EntityId target : positions.getEntitiesInLocation(task.targetLocation)) {
                ObjectComponent object = entityData.getComponent(target, ObjectComponent.class);
                if (object != null && object.objectId == ANVIL_OBJECT_ID) {
                    // The forge owns the voice, rather than the worker. Clients keep its finite clip playing
                    // across repeated requests; leaving the task simply stops requesting another clip.
                    events.emit(GameEventType.WORKSHOP_FORGE, target);
                    break;
                }
            }
        }
    }

    @Override
    public void start() {
    }

    @Override
    public void stop() {
        workers.release();
    }
}
