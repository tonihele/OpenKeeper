/*
 * Copyright (C) 2014-2020 OpenKeeper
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
package toniarts.openkeeper.game.controller.room;

import com.simsilica.es.EntityComponent;
import com.simsilica.es.EntityId;
import toniarts.openkeeper.game.component.Casino;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.PrisonStatus;
import toniarts.openkeeper.game.component.RoomComponent;
import toniarts.openkeeper.game.map.IRoomInformation;
import toniarts.openkeeper.utils.Point;

import java.util.Objects;

/**
 * A presentation of a single room entity. Gets data from specified entity
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public abstract class AbstractRoomInformation implements IRoomInformation {

    protected final EntityId entityId;

    protected AbstractRoomInformation(EntityId entityId) {
        this.entityId = entityId;
    }

    protected abstract <T extends EntityComponent> T getEntityComponent(Class<T> type);

    @Override
    public short getOwnerId() {
        return getEntityComponent(Owner.class).ownerId;
    }

    @Override
    public int getHealth() {
        return getEntityComponent(Health.class).health;
    }

    @Override
    public int getMaxHealth() {
        return getEntityComponent(Health.class).maxHealth;
    }

    @Override
    public Integer getHealthPercent() {
        Health health = getEntityComponent(Health.class);
        return Math.round((float) health.health / health.maxHealth * 100);
    }

    /**
     * Is tile at full health
     *
     * @return true if full health
     */
    @Override
    public boolean isAtFullHealth() {
        Health health = getEntityComponent(Health.class);
        return (health.health == health.maxHealth);
    }

    @Override
    public EntityId getEntityId() {
        return entityId;
    }

    @Override
    public short getRoomId() {
        return getEntityComponent(RoomComponent.class).roomId;
    }

    @Override
    public Point getLocation() {
        return getEntityComponent(RoomComponent.class).location;
    }

    @Override
    public boolean isDestroyed() {
        return getEntityComponent(RoomComponent.class).destroyed;
    }

    @Override
    public AbstractRoomController.ObjectType getDefaultStorageType() {
        return getEntityComponent(RoomComponent.class).defaultStorageType;
    }

    @Override
    public Point getWallAlignment() {
        return getEntityComponent(RoomComponent.class).wallAlignment;
    }

    @Override
    public Casino.PayOut getCasinoPayOut() {
        Casino casino = getEntityComponent(Casino.class);
        return casino != null ? casino.payOut : null;
    }

    @Override
    public boolean isPrisonOpen() {
        PrisonStatus prisonStatus = getEntityComponent(PrisonStatus.class);
        return prisonStatus != null && prisonStatus.open;
    }

    @Override
    public int getMaxCapacity() {
        return getMaxCapacity(getDefaultStorageType());
    }

    @Override
    public int getUsedCapacity() {
        return getUsedCapacity(getDefaultStorageType());
    }

    @Override
    public boolean isRemoved() {
        return getEntityComponent(RoomComponent.class) == null;
    }

    @Override
    public final int hashCode() {
        int hash = 7;
        hash = 41 * hash + Objects.hashCode(this.entityId);
        return hash;
    }

    @Override
    public final boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }
        if (obj == null) {
            return false;
        }
        if (getClass() != obj.getClass()) {
            return false;
        }
        final AbstractRoomInformation other = (AbstractRoomInformation) obj;
        return Objects.equals(this.entityId, other.entityId);
    }
}
