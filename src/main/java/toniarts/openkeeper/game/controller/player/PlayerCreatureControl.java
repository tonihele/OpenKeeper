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
package toniarts.openkeeper.game.controller.player;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.filter.FieldFilter;
import com.simsilica.event.EventBus;
import com.simsilica.event.EventListener;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.PlayerCreature;
import toniarts.openkeeper.game.event.ServerEvents;
import toniarts.openkeeper.tools.convert.map.Creature;

import java.util.*;

/**
 * Holds a list of player creatures and functionality related to them.
 * <p>
 * The list is a record of what the entities say: the living creatures (
 * {@link CreatureComponent}, {@link Health}) whose {@link Owner} is this
 * player. It holds no game state of its own. {@link #seed(EntityData)} reads
 * it from the entities once, at the start of a game or after one is loaded,
 * and after that only the {@link ServerEvents#PLAYER_CREATURE_ADDED} and
 * {@link ServerEvents#PLAYER_CREATURE_REMOVED} events change it, the moment
 * they are published. The events are published and listened to on the game
 * logic thread, so read the list from there
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class PlayerCreatureControl extends AbstractPlayerControl<Creature, Set<EntityId>, Short> {

    private final Creature imp;
    private final Map<Short, Creature> creaturesById = new HashMap<>();
    private final EventListener<PlayerCreature> addedListener = (type, event) -> {
        if (event.playerId() == keeper.getId()) {
            onCreatureAdded(event.entityId(), creaturesById.get(event.creatureId()));
        }
    };
    private final EventListener<PlayerCreature> removedListener = (type, event) -> {
        if (event.playerId() == keeper.getId()) {
            onCreatureRemoved(event.entityId(), creaturesById.get(event.creatureId()));
        }
    };
    private int creatureCount = 0;

    public PlayerCreatureControl(Keeper keeper, Creature imp, Collection<Creature> creatures) {
        super(keeper, keeper.getAvailableCreatures(), creatures);
        this.imp = imp;
        for (Creature creature : creatures) {
            creaturesById.put(creature.getCreatureId(), creature);
        }
    }

    /**
     * Starts keeping the list: listens to the creature events and then reads
     * the creatures that already exist from the entities. In that order and
     * in one go on the game logic thread, so no creature is missed in
     * between, and a creature that is both read and announced is still
     * listed once
     *
     * @param entityData the entity data to read the existing creatures from
     */
    public void start(EntityData entityData) {
        stop();
        EventBus.addListener(ServerEvents.PLAYER_CREATURE_ADDED, addedListener);
        EventBus.addListener(ServerEvents.PLAYER_CREATURE_REMOVED, removedListener);
        seed(entityData);
    }

    /**
     * Stops listening to the creature events
     */
    public void stop() {
        EventBus.removeListener(ServerEvents.PLAYER_CREATURE_ADDED, addedListener);
        EventBus.removeListener(ServerEvents.PLAYER_CREATURE_REMOVED, removedListener);
    }

    /**
     * Throws the list away and reads it again from the entities. This is the
     * only time the entities are searched for the player's creatures, at the
     * start of a game and after a game is loaded: nothing of the list needs
     * to be saved
     *
     * @param entityData the entity data
     */
    public void seed(EntityData entityData) {
        types.clear();
        creatureCount = 0;
        for (EntityId entityId : entityData.findEntities(new FieldFilter<>(Owner.class, "ownerId", keeper.getId()),
                CreatureComponent.class, Health.class, Owner.class)) {
            onCreatureAdded(entityId, creaturesById.get(entityData.getComponent(entityId, CreatureComponent.class).creatureId));
        }
    }

    @Override
    protected short getDataTypeId(Short type) {
        return type;
    }

    @Override
    protected Short getDataType(Creature type) {
        return type.getCreatureId();
    }

    public void onCreatureAdded(EntityId entityId, Creature creature) {

        // Add to the list
        Set<EntityId> creatureSet = get(creature);
        if (creatureSet == null) {
            creatureSet = new LinkedHashSet<>();
            put(creature, creatureSet);
        }

        // Listeners
        if (creatureSet.add(entityId) && !isImp(creature)) {
            creatureCount++;
        }
    }

    public void onCreatureRemoved(EntityId entityId, Creature creature) {

        // Delete
        Set<EntityId> creatureSet = get(creature);

        // Listeners
        if (creatureSet != null && creatureSet.remove(entityId) && !isImp(creature)) {
            creatureCount--;
        }
    }

    /**
     * Get all creatures
     *
     * @return the creatures
     */
    public Map<Creature, Set<EntityId>> getAllCreatures() {
        return new LinkedHashMap<>(types);
    }

    /**
     * Get creatures, minus the imps
     *
     * @return the creatures
     */
    public Map<Creature, Set<EntityId>> getCreatures() {
        Map<Creature, Set<EntityId>> map = getAllCreatures();
        map.remove(imp);
        return map;
    }

    private boolean isImp(Creature creature) {
        return creature.equals(imp);
    }

    public Creature getImp() {
        return imp;
    }

    /**
     * Get player creature count. Excluding imps.
     *
     * @return the creature count
     */
    @Override
    public int getTypeCount() {
        return creatureCount;
    }

    /**
     * Get the imp count
     *
     * @return the number of imps
     */
    public int getImpCount() {
        if (imp == null) {
            return 0;
        }
        Set<EntityId> imps = get(imp);
        return (imps != null ? imps.size() : 0);
    }

}
