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
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Throws the sparks off a Workshop anvil a creature is working at. As in the
 * original (DKII.EXE 0x470860) the anvil gives off its own effect, "Sparks for
 * Forge" in the object data, on every fourth second the creature has worked at
 * it. The sparks go by the time worked, not by the hammer strikes of the
 * animation. On the same seconds a Steel Bucket the creature works at spills
 * its own effect, the "Lava Spill", from a point of its model.
 */
public final class WorkshopSparkSystem implements IGameLogicUpdatable {

    /**
     * The Anvil and the Steel Bucket, the original has them hard coded
     */
    private static final short ANVIL_OBJECT_ID = 15;
    private static final short STEEL_BUCKET_OBJECT_ID = 16;
    private static final int SPARK_INTERVAL_SECONDS = 4;

    private final IKwdFile kwdFile;
    private final GameEventService gameEventService;
    private final EntitySet workers;
    private final EntitySet furniture;

    public WorkshopSparkSystem(EntityData entityData, IKwdFile kwdFile, GameEventService gameEventService) {
        this.kwdFile = kwdFile;
        this.gameEventService = gameEventService;
        workers = entityData.getEntities(TaskComponent.class, CreatureAi.class);
        furniture = entityData.getEntities(Filters.or(ObjectComponent.class,
                Filters.fieldEquals(ObjectComponent.class, "objectId", ANVIL_OBJECT_ID),
                Filters.fieldEquals(ObjectComponent.class, "objectId", STEEL_BUCKET_OBJECT_ID)),
                ObjectComponent.class, Position.class);
    }

    @Override
    public void processTick(float tpf) {
        workers.applyChanges();
        furniture.applyChanges();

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
            for (Entity piece : furniture) {
                Position position = piece.get(Position.class);
                if (task.targetLocation.equals(WorldUtils.vectorToPoint(position.position))) {
                    short objectId = piece.get(ObjectComponent.class).objectId;
                    int effectId = kwdFile.getObject(objectId).getMiscEffectId();
                    if (effectId != 0 && objectId == ANVIL_OBJECT_ID) {
                        gameEventService.emitEffect(effectId, position.position.clone(), 0);
                    } else if (effectId != 0) {

                        // The bucket's point is on its model (DKII.EXE 0x470860), the view knows where
                        gameEventService.emit(GameEventType.LAVA_SPILL, piece.getId());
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
        furniture.release();
    }

}
