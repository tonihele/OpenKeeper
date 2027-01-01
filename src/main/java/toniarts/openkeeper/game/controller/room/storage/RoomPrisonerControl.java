/*
 * Copyright (C) 2014-2016 OpenKeeper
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
package toniarts.openkeeper.game.controller.room.storage;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.function.Predicate;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.PrisonEscape;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.tools.convert.map.IKwdFile;

/**
 * Holds out the prisoners populating a room. When the room is lost (sold or
 * destroyed) the prisoners are set free. As in DKII (DKII.EXE
 * 0x4E39C0, the room clearing) they are taken out of the room, put to their
 * default state and keep their own owner. The prisoners still standing in a
 * Prison after a part of it was sold or it was joined with another one stay
 * prisoners (DKII.EXE 0x4E2B30, 0x473920), the game world hands them over.
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public abstract class RoomPrisonerControl extends AbstractRoomObjectControl<EntityId> {

    private final IGameTimer gameTimer;

    public RoomPrisonerControl(IKwdFile kwdFile, IRoomController parent, EntityData entityData, IGameTimer gameTimer) {
        super(kwdFile, parent, entityData, gameTimer, ObjectType.PRISONER);

        this.gameTimer = gameTimer;
    }

    @Override
    protected int getObjectsPerTile() {
        return 1;
    }


    @Override
    public EntityId addItem(EntityId creature, Point p) {
        objectsByCoordinate.computeIfAbsent(p, key -> new ArrayList<>(1)).add(creature);
        setRoomStorageToItem(creature, false);
        addCurrentCapacity(1);

        return creature;
    }

    @Override
    public void removeItem(EntityId object) {
        super.removeItem(object);

        addCurrentCapacity(-1);
    }

    @Override
    public void destroy() {
        releasePrisoners();
        super.destroy();
    }

    /**
     * Like in DK II, the new owner of the Prison holds the prisoners from now
     * on, only its own creatures break out (DKII.EXE 0x4E2C30, 0x4E2E70). A
     * jail break that was going on is over
     */
    @Override
    public void captured(short playerId) {
        for (EntityId prisoner : getItems()) {
            entityData.removeComponent(prisoner, PrisonEscape.class);
            changeEntityOwner(prisoner, playerId, false);
        }
        breakOut(prisoner -> entityData.getComponent(prisoner, Owner.class).ownerId == playerId);
    }

    /**
     * A jail break: the prisoners still imprisoned here that the filter
     * accepts set off for the door of the Prison (DKII.EXE 0x4E2E70). Each is
     * free once it is through the door
     *
     * @param filter tells which prisoners break out
     * @return true if a prisoner set off
     */
    public boolean breakOut(Predicate<EntityId> filter) {
        boolean brokeOut = false;
        for (EntityId prisoner : getItems()) {
            if (entityData.getComponent(prisoner, CreatureImprisoned.class) != null && filter.test(prisoner)) {
                brokeOut |= entityData.getComponent(prisoner, PrisonEscape.class) == null;
                entityData.setComponent(prisoner, new PrisonEscape());
            }
        }
        return brokeOut;
    }

    /**
     * Sets a prisoner held here free
     *
     * @param prisoner the prisoner
     */
    public void free(EntityId prisoner) {
        if (getItems().contains(prisoner)) {
            removeItem(prisoner);
            release(prisoner);
        }
    }

    /**
     * Sets all the prisoners held here free
     */
    public void releasePrisoners() {
        for (EntityId prisoner : getItems()) {
            removeItem(prisoner);
            release(prisoner);
        }
    }

    private void release(EntityId prisoner) {

        // The ones that have died or gone otherwise are not brought back
        CreatureAi ai = entityData.getComponent(prisoner, CreatureAi.class);
        if (ai == null || entityData.getComponent(prisoner, CreatureImprisoned.class) == null) {
            return;
        }
        entityData.removeComponent(prisoner, CreatureImprisoned.class);
        entityData.removeComponent(prisoner, PrisonEscape.class);

        // Back to the control of the real owner
        Owner owner = entityData.getComponent(prisoner, Owner.class);
        if (owner != null) {
            entityData.setComponent(prisoner, new Owner(owner.ownerId, owner.ownerId));
        }
        entityData.setComponent(prisoner, new CreatureAi(gameTimer.getGameTime(), CreatureState.IDLE, ai.creatureId));
    }

}
