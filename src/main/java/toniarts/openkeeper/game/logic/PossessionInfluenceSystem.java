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

import com.jme3.math.Vector3f;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.filter.FieldFilter;
import java.util.HashSet;
import java.util.Set;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.PossessionInfluence;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.entity.EntityController;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.GameTimeCounter;

/**
 * Speeds up the creatures that see a creature their keeper possesses
 */
public final class PossessionInfluenceSystem extends GameTimeCounter {

    /**
     * The game ticks between two looks at who sees the possessed creature
     * (0x488930)
     */
    private static final int INFLUENCE_INTERVAL_TICKS = 21;

    private final EntityData entityData;
    private final IKwdFile kwdFile;
    private final IGameTimer gameTimer;
    private final IEntityPositionLookup positionLookup;
    private final EntitySet possessedEntities;

    public PossessionInfluenceSystem(EntityData entityData, IKwdFile kwdFile, IGameTimer gameTimer, IEntityPositionLookup positionLookup) {
        this.entityData = entityData;
        this.kwdFile = kwdFile;
        this.gameTimer = gameTimer;
        this.positionLookup = positionLookup;

        possessedEntities = entityData.getEntities(Possessed.class, Owner.class);
    }

    @Override
    public void processTick(float tpf) {
        super.processTick(tpf);

        possessedEntities.applyChanges();
        if (!possessedEntities.getAddedEntities().isEmpty() || !possessedEntities.getRemovedEntities().isEmpty() || isInfluenceTick()) {
            updateInfluence();
        }
    }

    private boolean isInfluenceTick() {
        return Math.round(gameTimer.getGameTime() * kwdFile.getGameLevel().getTicksPerSec()) % INFLUENCE_INTERVAL_TICKS == 0;
    }

    /**
     * All the keeper's creatures in line of sight of the possessed creature
     * are influenced, however far they are (0x4BFD00)
     */
    private void updateInfluence() {
        Set<EntityId> influenced = new HashSet<>();
        for (Entity possessed : possessedEntities) {
            Vector3f position = EntityController.getPosition(entityData, possessed.getId());
            if (position == null) {
                continue;
            }
            for (EntityId creature : entityData.findEntities(new FieldFilter<>(Owner.class, "ownerId", possessed.get(Owner.class).ownerId),
                    Owner.class, CreatureComponent.class, Mobile.class)) {
                Vector3f creaturePosition = EntityController.getPosition(entityData, creature);
                if (!creature.equals(possessed.getId()) && creaturePosition != null && positionLookup.hasLineOfSight(position, creaturePosition)) {
                    influenced.add(creature);
                }
            }
        }

        for (EntityId creature : entityData.findEntities(null, PossessionInfluence.class, Mobile.class)) {
            if (!influenced.remove(creature)) {
                changeSpeed(creature, 1 / entityData.getComponent(creature, PossessionInfluence.class).speedFactor);
                entityData.removeComponent(creature, PossessionInfluence.class);
            }
        }

        // The influenced creatures get half of the possessed one's percentage (0x488930)
        for (EntityId creature : influenced) {
            float speedFactor = (100 + kwdFile.getCreatureFirstPersonStats().get(Variable.CreatureStats.StatType.SPEED_TILES_PER_SECOND).getValue()) / 200f;
            changeSpeed(creature, speedFactor);
            entityData.setComponent(creature, new PossessionInfluence(speedFactor));
        }
    }

    private void changeSpeed(EntityId creature, float factor) {
        Mobile mobile = entityData.getComponent(creature, Mobile.class);
        entityData.setComponent(creature, new Mobile(mobile.canFly, mobile.canWalkOnWater, mobile.canWalkOnLava,
                mobile.maxSpeed * factor, mobile.running));
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        possessedEntities.release();
    }

}
