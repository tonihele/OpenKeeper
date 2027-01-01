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
package toniarts.openkeeper.game.logic;

import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntitySet;
import com.simsilica.es.Filters;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Throws the sparks off a Workshop anvil a creature is working at. As in the
 * original (DKII.EXE 0x470860) the anvil gives off its own effect, "Sparks for
 * Forge" in the object data, on every fourth second the creature has worked at
 * it. The sparks go by the time worked, not by the hammer strikes of the
 * animation.
 */
public final class WorkshopSparkSystem implements IGameLogicUpdatable {

    /**
     * The Anvil, the original has it hard coded
     */
    private static final short ANVIL_OBJECT_ID = 15;
    private static final int SPARK_INTERVAL_SECONDS = 4;

    private final IKwdFile kwdFile;
    private final GameEventService gameEventService;
    private final EntitySet workers;
    private final EntitySet anvils;

    public WorkshopSparkSystem(EntityData entityData, IKwdFile kwdFile, GameEventService gameEventService) {
        this.kwdFile = kwdFile;
        this.gameEventService = gameEventService;
        workers = entityData.getEntities(TaskComponent.class, CreatureAi.class);
        anvils = entityData.getEntities(Filters.fieldEquals(ObjectComponent.class, "objectId", ANVIL_OBJECT_ID),
                ObjectComponent.class, Position.class);
    }

    @Override
    public void processTick(float tpf) {
        workers.applyChanges();
        anvils.applyChanges();

        int ticksPerSecond = kwdFile.getGameLevel().getTicksPerSec();
        for (Entity worker : workers) {
            TaskComponent task = worker.get(TaskComponent.class);
            if (task.taskType != TaskType.MANUFACTURE || !task.taskStarted || task.targetLocation == null
                    || worker.get(CreatureAi.class).getCreatureState() != CreatureState.WORK) {
                continue;
            }

            // The original counts the game ticks at the furniture, the first tick is 1
            int ticks = Math.round(task.taskDuration * ticksPerSecond);
            if (ticks == 0 || ticks % (SPARK_INTERVAL_SECONDS * ticksPerSecond) != 0) {
                continue;
            }
            for (Entity anvil : anvils) {
                Position position = anvil.get(Position.class);
                if (task.targetLocation.equals(WorldUtils.vectorToPoint(position.position))) {
                    int effectId = kwdFile.getObject(ANVIL_OBJECT_ID).getMiscEffectId();
                    if (effectId != 0) {
                        gameEventService.emitEffect(effectId, position.position.clone(), 0);
                    }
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
        anvils.release();
    }

}
