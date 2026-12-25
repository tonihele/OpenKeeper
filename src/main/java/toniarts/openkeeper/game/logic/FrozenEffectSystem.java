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
import toniarts.openkeeper.game.component.Frozen;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.event.GameEventService;

/**
 * A frozen creature gives off its frozen effect every 16th tick, counted down
 * to the end of the freeze (0x48E160)
 */
public final class FrozenEffectSystem implements IGameLogicUpdatable {

    /**
     * Frozen Subject Effect
     */
    private static final int FROZEN_EFFECT_ID = 114;
    private static final int FROZEN_EFFECT_TICKS = 16;

    private final IGameTimer gameTimer;
    private final int ticksPerSecond;
    private final GameEventService gameEventService;
    private final EntitySet frozenEntities;

    /**
     * Shows the frozen effect
     *
     * @param entityData the entity data
     * @param gameTimer the game time
     * @param ticksPerSecond the ticks per second of the level
     * @param gameEventService gets the effect
     */
    public FrozenEffectSystem(EntityData entityData, IGameTimer gameTimer, int ticksPerSecond, GameEventService gameEventService) {
        this.gameTimer = gameTimer;
        this.ticksPerSecond = ticksPerSecond;
        this.gameEventService = gameEventService;
        frozenEntities = entityData.getEntities(Frozen.class, Position.class);
    }

    @Override
    public void processTick(float tpf) {
        frozenEntities.applyChanges();
        double gameTime = gameTimer.getGameTime();
        for (Entity entity : frozenEntities) {
            Frozen frozen = entity.get(Frozen.class);
            long ticksLeft = Math.round((frozen.startTime + frozen.duration - gameTime) * ticksPerSecond);
            if (gameTime > frozen.startTime && ticksLeft >= 0 && ticksLeft % FROZEN_EFFECT_TICKS == 0) {
                Position position = entity.get(Position.class);
                gameEventService.emitEffect(FROZEN_EFFECT_ID, position.position, position.rotation);
            }
        }
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        frozenEntities.release();
    }

}
