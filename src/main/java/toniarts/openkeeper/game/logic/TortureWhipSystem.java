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
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.Creature;

/**
 * Makes the lashes of a creature that whips a victim in the Torture Chamber
 * heard and seen. As in DK II (action 0x3F), it lets out its torture sound as
 * the lash starts, and the lash shows the physical hit effect on the victim on
 * the sixth turn (0x499C20). It does no damage and the victim doesn't cry out
 */
public final class TortureWhipSystem implements IGameLogicUpdatable {

    private static final int PHYSICAL_HIT_EFFECT_ID = 237;

    private static final int HIT_TURN = 6;

    private final EntityData entityData;
    private final int ticksPerSecond;
    private final IGameTimer gameTimer;
    private final GameEventService gameEventService;
    private final EntitySet torturers;

    public TortureWhipSystem(EntityData entityData, int ticksPerSecond, IGameTimer gameTimer,
            GameEventService gameEventService) {
        this.entityData = entityData;
        this.ticksPerSecond = ticksPerSecond;
        this.gameTimer = gameTimer;
        this.gameEventService = gameEventService;

        torturers = entityData.getEntities(TaskComponent.class, CreatureViewState.class);
    }

    @Override
    public void processTick(float tpf) {
        torturers.applyChanges();
        for (Entity torturer : torturers) {
            TaskComponent task = torturer.get(TaskComponent.class);
            CreatureViewState view = torturer.get(CreatureViewState.class);
            if (task.taskType != TaskType.TORTURE || view.state != Creature.AnimationType.SPECIAL_1
                    || task.targetEntity == null || entityData.getComponent(task.targetEntity, CreatureComponent.class) == null) {
                continue;
            }

            long turn = Math.round((gameTimer.getGameTime() - view.stateStartTime) * ticksPerSecond);
            if (turn == 0) {
                gameEventService.emit(GameEventType.TORTURE_WHIP, torturer.getId());
            } else if (turn == HIT_TURN) {
                Position victim = entityData.getComponent(task.targetEntity, Position.class);
                Position position = entityData.getComponent(torturer.getId(), Position.class);
                if (victim != null && position != null) {
                    gameEventService.emitEffect(PHYSICAL_HIT_EFFECT_ID, victim.position, position.rotation);
                }
            }
        }
    }

    @Override
    public void start() {
    }

    @Override
    public void stop() {
        torturers.release();
    }
}
