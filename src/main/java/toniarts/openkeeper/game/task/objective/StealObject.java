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
package toniarts.openkeeper.game.task.objective;

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import toniarts.openkeeper.game.component.HauledBy;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.storage.IRoomObjectControl;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Steal spells and steal manufacture crates objectives for the heroes, as in
 * DK II (DKII.EXE 0x482700 and 0x482AD0). The thief goes to a spell book in
 * the target keeper's Library, or to a crate in his Workshop, and picks it up.
 * Out of its room it is no longer the keeper's. The thief carries it back to
 * where he set out from, and there he is gone and his loot with him. A thief
 * that has put his loot down, in a fight for one, goes for something to steal
 * again.
 */
public final class StealObject extends AbstractObjectiveTask {

    private final EntityData entityData;
    private final Thing.HeroParty.Objective objective;
    private final short targetPlayerId;
    private final IRoomController room;
    private final EntityId loot;
    private final Point lootTile;
    private final Consumer<ICreatureController> escapeListener;
    private boolean executed = false;

    private StealObject(final INavigationService navigationService, final IMapController mapController,
            final EntityData entityData, ICreatureController thief, IRoomController room, EntityId loot, Point lootTile,
            Consumer<ICreatureController> escapeListener) {
        super(navigationService, mapController, thief.getCreatureCoordinates(), thief.getOwnerId());

        this.entityData = entityData;
        this.objective = thief.getObjective();
        this.targetPlayerId = thief.getObjectiveTargetPlayerId();
        this.room = room;
        this.loot = loot;
        this.lootTile = lootTile;
        this.escapeListener = escapeListener;
    }

    /**
     * Creates the task for a hero told to steal the spells or the manufacture
     * crates of a keeper. Like DK II, he looks in the keeper's nearest Library
     * or Workshop first (0x4C6A00), and goes for the first book or crate in it
     * that he can get to (0x482760, 0x482B30)
     *
     * @param navigationService the navigation
     * @param mapController the map
     * @param entityData the entities, the loot is one of them
     * @param thief the thief
     * @param escapeListener told when the thief gets away, to take him out of
     * the level
     * @return the task, or {@code null} if there is nothing the thief can
     * steal
     */
    public static StealObject create(final INavigationService navigationService, final IMapController mapController,
            final EntityData entityData, ICreatureController thief, Consumer<ICreatureController> escapeListener) {
        short targetPlayerId = thief.getObjectiveTargetPlayerId();
        if (targetPlayerId == thief.getOwnerId()) {
            return null;
        }
        ObjectType objectType = getObjectType(thief.getObjective());
        Point thiefLocation = thief.getCreatureCoordinates();
        List<IRoomController> rooms = new ArrayList<>(mapController.getRoomsByFunction(objectType, targetPlayerId));
        rooms.sort(Comparator.comparingDouble(room -> room.getRoomInstance().getReferenceTile().distance(thiefLocation)));

        for (IRoomController room : rooms) {
            IRoomObjectControl<?> storage = room.getObjectControl(objectType);
            for (Point tile : room.getRoomInstance().getCoordinates()) {
                Collection<EntityId> items = storage.getItems(tile);
                if (items != null && !items.isEmpty()
                        && navigationService.isReachable(thiefLocation, tile, thief.getParty() != null ? thief.getParty() : thief)) {
                    return new StealObject(navigationService, mapController, entityData, thief, room,
                            items.iterator().next(), tile, escapeListener);
                }
            }
        }

        return null;
    }

    private static ObjectType getObjectType(Thing.HeroParty.Objective objective) {
        return objective == Thing.HeroParty.Objective.STEAL_SPELLS ? ObjectType.SPELL_BOOK : ObjectType.CRATE;
    }

    private boolean isCarriedBy(ICreatureController thief) {
        HauledBy hauledBy = entityData.getComponent(loot, HauledBy.class);
        return hauledBy != null && thief != null && hauledBy.entityId.equals(thief.getEntityId());
    }

    @Override
    public boolean isValid(ICreatureController creature) {
        if (executed) {
            return false;
        }
        if (creature == null) {
            return true;
        }

        // Check that the objective is still the same, with the loot in his hands the keeper no longer matters
        return objective.equals(creature.getObjective()) && (isCarriedBy(creature)
                || (targetPlayerId == creature.getObjectiveTargetPlayerId() && entityData.getComponent(loot, Stored.class) != null));
    }

    @Override
    public Vector2f getTarget(ICreatureController creature) {
        return WorldUtils.pointToVector2f(isCarriedBy(creature) ? getTaskLocation() : lootTile);
    }

    /**
     * At the loot the thief picks it up, which takes it from the keeper
     * (0x482880, 0x482C50). Back where he set out from he is gone, and the
     * loot with him (0x482DB0)
     */
    @Override
    public void executeTask(ICreatureController creature, float executionDuration) {
        if (isCarriedBy(creature)) {
            executed = true;
            entityData.removeEntity(loot);
            escapeListener.accept(creature);
            return;
        }

        room.getObjectControl(getObjectType(objective)).removeItem(loot);
        entityData.setComponent(loot, new HauledBy(creature.getEntityId()));
    }

    @Override
    public TaskType getTaskType() {
        return TaskType.GO_TO_LOCATION;
    }

}
