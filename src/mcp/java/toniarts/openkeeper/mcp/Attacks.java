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
package toniarts.openkeeper.mcp;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.controller.creature.DungeonHeartTarget;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.utils.Point;

/**
 * Reads who attacks whom and how much health things have, from the {@link AttackTarget} component that the creature AI sets
 * and the {@link Health} component. Shared by level_attacks, level_status, level_tile and the attack events
 * ({@link AttackWatcher}), so the headless world and the running game answer the same. Read inside {@link WorldSource#read}.
 */
final class Attacks {

    private Attacks() {
    }

    /**
     * One attacker and the thing it attacks
     *
     * @param attacker the attacking creature
     * @param target the thing attacked: a creature, a door, a trap or an object such as a Dungeon Heart
     */
    record Pair(EntityId attacker, EntityId target) {

    }

    /**
     * The current attacks: every entity with an attack target whose target is still there (has health), ordered by
     * attacker id. A creature that is walking to its target counts, the component is set when it chooses it
     */
    static List<Pair> current(WorldSource w) {
        EntityData data = w.entityData();
        List<Pair> result = new ArrayList<>();
        for (EntityId attacker : data.findEntities(null, AttackTarget.class)) {
            AttackTarget target = data.getComponent(attacker, AttackTarget.class);
            if (target != null && target.entityId != null && data.getComponent(target.entityId, Health.class) != null) {
                result.add(new Pair(attacker, target.entityId));
            }
        }
        result.sort(Comparator.comparingLong((Pair p) -> p.attacker().getId()));
        return result;
    }

    /** Whether the entity is a Dungeon Heart object */
    static boolean isHeart(WorldSource w, EntityId entity) {
        return DungeonHeartTarget.isDungeonHeart(w.entityData(), entity);
    }

    /**
     * The Dungeon Heart object of a player
     *
     * @return the heart, {@code null} if the player has none (it was destroyed or never had one)
     */
    static EntityId heartOf(WorldSource w, short owner) {
        List<EntityId> hearts = new ArrayList<>();
        for (EntityId object : w.entityData().findEntities(null, ObjectComponent.class)) {
            if (isHeart(w, object) && w.ownerOf(object) == owner) {
                hearts.add(object);
            }
        }
        hearts.sort(Comparator.comparingLong(EntityId::getId));
        return hearts.isEmpty() ? null : hearts.get(0);
    }

    /** What kind of thing an entity is and its type: {@code kind} and {@code type} of the entity descriptions */
    static void kindAndType(WorldSource w, EntityId entity, Map<String, Object> into) {
        EntityData data = w.entityData();
        CreatureComponent creature = data.getComponent(entity, CreatureComponent.class);
        ObjectComponent object = data.getComponent(entity, ObjectComponent.class);
        DoorComponent door = data.getComponent(entity, DoorComponent.class);
        TrapComponent trap = data.getComponent(entity, TrapComponent.class);
        if (creature != null) {
            Creature type = w.level().getCreature(creature.creatureId);
            into.put("kind", "creature");
            into.put("type", type == null ? String.valueOf(creature.creatureId) : type.getName());
        } else if (object != null) {
            into.put("kind", "object");
            into.put("type", object.objectType == null ? String.valueOf(object.objectId) : object.objectType.name().toLowerCase());
        } else if (door != null) {
            into.put("kind", "door");
            into.put("type", String.valueOf(door.doorId));
        } else if (trap != null) {
            into.put("kind", "trap");
            into.put("type", String.valueOf(trap.trapId));
        } else {
            into.put("kind", "other");
        }
    }

    /** Adds {@code health} and {@code maxHealth} if the entity has a health component */
    static void health(WorldSource w, EntityId entity, Map<String, Object> into) {
        Health health = w.entityData().getComponent(entity, Health.class);
        if (health != null) {
            into.put("health", health.health);
            into.put("maxHealth", health.maxHealth);
        }
    }

    /** An entity of an attack: id, kind, type, owner, tile, and for the target the health, {@code heart: true} for a Dungeon Heart */
    static Map<String, Object> describe(WorldSource w, EntityId entity) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", entity.getId());
        kindAndType(w, entity, result);
        if (isHeart(w, entity)) {
            result.put("heart", true);
        }
        result.put("owner", w.ownerOf(entity));
        Point tile = w.tileOf(entity);
        result.put("tile", tile == null ? null : List.of(tile.x, tile.y));
        health(w, entity, result);
        return result;
    }
}
