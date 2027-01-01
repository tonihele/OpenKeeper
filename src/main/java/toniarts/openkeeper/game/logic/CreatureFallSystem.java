/*
 * Copyright (C) 2014-2018 OpenKeeper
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
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import java.util.concurrent.Executor;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureFall;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.SacrificeController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Handles creature falling (dropped from hand). In the future maybe all these would be handled by a physics
 * thingie?
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class CreatureFallSystem implements IGameLogicUpdatable {

    private static final float GRAVITY = 2.0f;

    private final EntityData entityData;
    private final IGameTimer gameTimer;
    private final GameEventService gameEventService;
    private final ICreaturesController creaturesController;
    private final SacrificeController sacrificeController;
    private final Executor logicThread;
    private final EntitySet fallEntities;

    public CreatureFallSystem(EntityData entityData, IGameTimer gameTimer, GameEventService gameEventService,
            ICreaturesController creaturesController, SacrificeController sacrificeController, Executor logicThread) {
        this.entityData = entityData;
        this.gameTimer = gameTimer;
        this.gameEventService = gameEventService;
        this.creaturesController = creaturesController;
        this.sacrificeController = sacrificeController;
        this.logicThread = logicThread;

        // Position is not in the set, a set gets every change of its components, and Position changes with every step of every creature
        fallEntities = entityData.getEntities(CreatureFall.class, CreatureComponent.class);
    }

    @Override
    public void processTick(float tpf) {
        // Add new & remove old
        fallEntities.applyChanges();

        // Process ticks
        for (Entity entity : fallEntities) {

            // Like in DK II, the floor in the middle of the portal and of a Temple's pool is a level lower, the
            // creature falls through
            CreatureFall.FallType fallType = entity.get(CreatureFall.class).fallType;
            boolean sinking = fallType == CreatureFall.FallType.POOL_DROP;
            float floorHeight = fallType == CreatureFall.FallType.PORTAL_DROP || sinking ? WorldUtils.UNDERFLOOR_HEIGHT : WorldUtils.FLOOR_HEIGHT;
            Position position = entityData.getComponent(entity.getId(), Position.class);
            if (position == null) {
                continue;
            }
            boolean wasAbove = position.position.y >= WorldUtils.FLOOR_HEIGHT;
            Position newPosition = new Position(position.rotation, position.position);
            newPosition.position.y = Math.max(newPosition.position.y - tpf * GRAVITY, floorHeight);
            entityData.setComponent(entity.getId(), newPosition);
            if (sinking && wasAbove && newPosition.position.y < WorldUtils.FLOOR_HEIGHT) {
                sacrificeController.sink(entity.getId());
            }
            if (newPosition.position.y == floorHeight) {

                // Like in DK II (0x472930), the creature is sacrificed when it reaches the bottom of the pool, it
                // makes no landing sound there (0x46EAB0). The sacrifice changes the game, the logic thread does it
                if (sinking) {
                    EntityId creature = entity.getId();
                    logicThread.execute(() -> sacrifice(creature));
                    continue;
                }

                // We'll just remove this and add the AI
                entityData.removeComponent(entity.getId(), CreatureFall.class);

                // The landing, on touchdown (hand drops and conjured creatures alike)
                gameEventService.emit(GameEventType.CREATURE_LAND, entity.getId(), newPosition.position);

                // A creature dropped on the middle of its keeper's portal doesn't get up, it leaves the dungeon
                if (fallType == CreatureFall.FallType.PORTAL_DROP) {
                    creaturesController.leaveDungeon(entity.getId());
                    continue;
                }

                // Preserve any requested AI target through landing and get-up.
                // The state, depending on the landing
                CreatureComponent creatureComponent = entity.get(CreatureComponent.class);
                boolean stunned = fallType == CreatureFall.FallType.DROPPED && creatureComponent.stunDuration > 0f;
                CreatureAi ai = entityData.getComponent(entity.getId(), CreatureAi.class);
                entityData.setComponent(entity.getId(), new CreatureAi(gameTimer.getGameTime(), stunned ? CreatureState.FALLEN : CreatureState.IDLE, creatureComponent.creatureId,
                        ai == null ? null : ai.getTargetState()));
            }
        }
    }

    private void sacrifice(EntityId creature) {

        // It lies on the bottom until the logic thread gets here, and is sent here on each frame of that time
        CreatureFall creatureFall = entityData.getComponent(creature, CreatureFall.class);
        if (creatureFall == null || creatureFall.fallType != CreatureFall.FallType.POOL_DROP
                || sacrificeController.sacrificeCreature(creature)) {
            return;
        }

        // The pool is gone, it lands on the floor
        Position position = entityData.getComponent(creature, Position.class);
        entityData.setComponents(creature, new CreatureFall(CreatureFall.FallType.DROPPED),
                new Position(position.rotation, position.position.clone().setY(WorldUtils.FLOOR_HEIGHT)));
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        fallEntities.release();
    }

}
