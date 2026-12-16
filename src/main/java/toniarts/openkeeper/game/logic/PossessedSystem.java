/*
 * Copyright (C) 2014-2024 OpenKeeper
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
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import toniarts.openkeeper.game.component.Frozen;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.SpeedBlur;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.player.PlayerManaControl;
import toniarts.openkeeper.utils.GameTimeCounter;

/**
 * Maintains possessed state, sees when we need to stop possessing. Also swings
 * the attacks the keepers give to their possessed creatures, so that they hit
 * on the game logic thread.
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class PossessedSystem extends GameTimeCounter {

    private final EntitySet possessedEntities;
    private final Map<Short, PlayerManaControl> manaControls;
    private final Map<EntityId, Short> possessorsByEntity = new HashMap<>();
    private final EntityData entityData;
    private final IGameController gameController;
    private final ICreaturesController creaturesController;

    public PossessedSystem(Collection<IPlayerController> playerControllers, EntityData entityData, IGameController gameController,
            ICreaturesController creaturesController) {
        this.gameController = gameController;
        this.creaturesController = creaturesController;
        this.entityData = entityData;
        manaControls = HashMap.newHashMap(playerControllers.size());
        for (IPlayerController playerController : playerControllers) {
            PlayerManaControl manaControl = playerController.getManaControl();
            if (manaControl != null) {
                manaControls.put(playerController.getKeeper().getId(), manaControl);
            }
        }

        // Listen for posessed entities
        possessedEntities = entityData.getEntities(Possessed.class, Owner.class);
        processAddedEntities(possessedEntities);
    }

    @Override
    public void processTick(float tpf) {
        super.processTick(tpf);

        if (possessedEntities.applyChanges()) {
            processAddedEntities(possessedEntities.getAddedEntities());
            processDeletedEntities(possessedEntities.getRemovedEntities());
        }

        for (Entity entity : possessedEntities) {

            // The creature's AI ends its speed blur, and a possessed creature has no AI
            SpeedBlur speedBlur = entityData.getComponent(entity.getId(), SpeedBlur.class);
            if (speedBlur != null && speedBlur.endTime <= gameController.getGameTimer().getGameTime()) {
                entityData.removeComponent(entity.getId(), SpeedBlur.class);
            }

            // See if the player is running out of mana
            Possessed possessed = entity.get(Possessed.class);
            Owner owner = entity.get(Owner.class);
            if (timeElapsed - possessed.manaCheckTime < 1) {
                continue;
            }

            PlayerManaControl manaControl = manaControls.get(owner.ownerId);
            if (manaControl == null || !manaControl.hasEnoughMana(possessed.manaDrain)) {
                creaturesController.createController(entity.getId()).setPossession(false);
            } else {

                // Keep the attack that the session thread may have written meanwhile
                Possessed live = entityData.getComponent(entity.getId(), Possessed.class);
                if (live != null) {
                    entityData.setComponent(entity.getId(), new Possessed(possessed.manaDrain, timeElapsed, live.attackHeld, live.attackPressTime, live.attackSpell));
                }
            }
        }

        processAttacks();
    }

    private void processAttacks() {
        for (Entity entity : possessedEntities) {
            Possessed attack = entityData.getComponent(entity.getId(), Possessed.class);
            if (attack == null || !attack.isAttackPending()) {
                continue;
            }

            // A frozen creature can't act, and its attack input is dropped rather than kept for the thaw
            // A new press is needed after thawing, so no delayed swing or burst of repeated ones
            if (entityData.getComponent(entity.getId(), Frozen.class) != null) {
                if (entityData.getComponent(entity.getId(), Possessed.class) == attack) {
                    entityData.setComponent(entity.getId(), new Possessed(attack.manaDrain, attack.manaCheckTime, false, Double.NaN));
                }
                continue;
            }

            creaturesController.createController(entity.getId()).executePossessedAttack();

            // A released attack only had this one swing
            // The session thread may have written a new press meanwhile, so only remove the very same released press
            Possessed live = entityData.getComponent(entity.getId(), Possessed.class);
            if (!attack.attackHeld && live == attack) {
                entityData.setComponent(entity.getId(), new Possessed(attack.manaDrain, attack.manaCheckTime, false, Double.NaN));
            }
        }
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        possessedEntities.release();
    }

    private void processAddedEntities(Set<Entity> entities) {
        for (Entity entity : entities) {
            short ownerId = entity.get(Owner.class).ownerId;
            possessorsByEntity.put(entity.getId(), ownerId);
            gameController.setPossession(entity.getId(), ownerId);
        }
    }

    private void processDeletedEntities(Set<Entity> entities) {
        for (Entity entity : entities) {
            // A removed entity has lost its components (e.g. the creature died
            // while possessed), so the owner is remembered from when it was added
            Short ownerId = possessorsByEntity.remove(entity.getId());
            if (ownerId != null) {
                gameController.setPossession(null, ownerId);
            }
        }
    }
}
