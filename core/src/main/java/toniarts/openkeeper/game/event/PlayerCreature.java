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
package toniarts.openkeeper.game.event;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.event.EventBus;
import com.simsilica.event.EventType;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;

/**
 * A living creature of a player: an entity with {@link CreatureComponent},
 * {@link Health} and {@link Owner}. Published with
 * {@link ServerEvents#PLAYER_CREATURE_ADDED} when a player gets one and with
 * {@link ServerEvents#PLAYER_CREATURE_REMOVED} when a player loses one, so a
 * change of owner is a removal from the old owner and an addition to the new
 *
 * @param entityId the creature
 * @param creatureId the creature type
 * @param playerId the owner
 */
public record PlayerCreature(EntityId entityId, short creatureId, short playerId) {

    /**
     * Reads the creature from its components
     *
     * @param entityData the entity data
     * @param entityId the entity
     * @return the creature, {@code null} if the entity is not a living
     * creature with an owner
     */
    public static PlayerCreature of(EntityData entityData, EntityId entityId) {
        CreatureComponent creature = entityData.getComponent(entityId, CreatureComponent.class);
        Owner owner = entityData.getComponent(entityId, Owner.class);
        if (creature == null || owner == null || entityData.getComponent(entityId, Health.class) == null) {
            return null;
        }
        return new PlayerCreature(entityId, creature.creatureId, owner.ownerId);
    }

    /**
     * Publishes the event if the entity is a living creature with an owner
     * right now. Call it after the components that make it one are set, or
     * before they are taken away. Only from the game logic thread, the
     * listeners are run right away on the calling thread
     *
     * @param type added or removed
     * @param entityData the entity data
     * @param entityId the entity
     */
    public static void publish(EventType<PlayerCreature> type, EntityData entityData, EntityId entityId) {
        PlayerCreature creature = of(entityData, entityId);
        if (creature != null) {
            EventBus.publish(type, creature);
        }
    }
}
