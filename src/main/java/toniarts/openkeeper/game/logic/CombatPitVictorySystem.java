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
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.filter.FieldFilter;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.CombatPitFighter;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.creature.CreatureState;

/**
 * Lets the winner of a Combat Pit fight cheer. DK II has the victory state
 * (state 0x8C, DKII.EXE 0x457CF0) but never enters it, so this only runs with
 * the unfinished extras on
 */
public final class CombatPitVictorySystem implements IGameLogicUpdatable {

    private final EntityData entityData;
    private final ICreaturesController creaturesController;
    private final IGameTimer gameTimer;
    private final EntitySet fighters;

    public CombatPitVictorySystem(EntityData entityData, ICreaturesController creaturesController, IGameTimer gameTimer) {
        this.entityData = entityData;
        this.creaturesController = creaturesController;
        this.gameTimer = gameTimer;

        fighters = entityData.getEntities(CombatPitFighter.class);
    }

    @Override
    public void processTick(float tpf) {
        if (!fighters.applyChanges()) {
            return;
        }

        // A knocked out fighter is no fighter anymore. One that left on its feet, in the hand for example, isn't beaten
        for (Entity loser : fighters.getRemovedEntities()) {
            if (entityData.getComponent(loser.getId(), Unconscious.class) != null) {
                celebrate(loser.getId());
            }
        }
    }

    private void celebrate(EntityId loser) {

        // A possessed winner has no AI and doesn't cheer
        for (EntityId winner : entityData.findEntities(new FieldFilter<>(AttackTarget.class, "entityId", loser),
                AttackTarget.class, CombatPitFighter.class, CreatureAi.class)) {
            creaturesController.createController(winner).getStateMachine().changeState(CreatureState.COMBAT_PIT_VICTORY);

            // The cheer is timed from now, not from the start of the fight
            entityData.setComponent(winner, new CreatureAi(gameTimer.getGameTime(), CreatureState.COMBAT_PIT_VICTORY,
                    entityData.getComponent(winner, CreatureAi.class).creatureId));
        }
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        fighters.release();
    }

}
