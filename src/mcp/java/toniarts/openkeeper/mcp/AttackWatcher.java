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

import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.EventLog;

/**
 * Logs the {@code attack} events of level_events: something of the watched player is attacked, or was destroyed while it was
 * attacked. It polls the attack targets, so the owner of the source calls {@link #poll} often: the headless world after every
 * tick, the running game with every read (so also with every tick of a level_wait).
 * <p>
 * Debounced: a target gets at most one event per {@link #DEBOUNCE_SECONDS} of game time, however many attackers it has and
 * however often they change. A destroyed target is reported at once, once. Only attacks by other players count.
 * <p>
 * It also logs the {@code knockout} events: a creature of the watched player is found lying unconscious that was not at
 * the poll before, so there is one event for each time it falls.
 */
public final class AttackWatcher {

    /** The game seconds between two attack events about the same target */
    public static final double DEBOUNCE_SECONDS = 5;

    private final WorldSource source;
    private final EventLog log;
    private final short watched;
    /** When the last attack event of a target was logged, in game time */
    private final Map<EntityId, Double> logged = new HashMap<>();
    /** The targets that were attacked at the last poll, with what the event of them says */
    private final Map<EntityId, Map<String, Object>> attacked = new HashMap<>();
    /** The creatures that lay unconscious at the last poll */
    private Set<EntityId> knockedOut = new HashSet<>();
    private double polled;

    /**
     * @param source the game, read by {@link #poll}, which must run inside {@link WorldSource#read} or on the thread that owns it
     * @param log the log to write the events to
     * @param watched the player whose things are watched, the keeper
     */
    public AttackWatcher(WorldSource source, EventLog log, short watched) {
        this.source = source;
        this.log = log;
        this.watched = watched;
    }

    /** Looks at the attacks and logs what is new */
    public void poll() {
        double now = source.time();
        Map<EntityId, List<EntityId>> byTarget = new TreeMap<>(java.util.Comparator.comparingLong(EntityId::getId));
        for (Attacks.Pair pair : Attacks.current(source)) {
            short owner = source.ownerOf(pair.target());
            if (owner == watched && source.ownerOf(pair.attacker()) != owner) {
                byTarget.computeIfAbsent(pair.target(), t -> new ArrayList<>()).add(pair.attacker());
            }
        }
        // Before 'attacked' is brought up to date: who was on it just before it fell
        knockOuts(byTarget, now);
        polled = now;
        // A target that was attacked and has no health any more is gone
        for (Map.Entry<EntityId, Map<String, Object>> was : new ArrayList<>(attacked.entrySet())) {
            EntityId target = was.getKey();
            if (!byTarget.containsKey(target)) {
                attacked.remove(target);
                if (source.entityData().getComponent(target, Health.class) == null) {
                    logged.remove(target);
                    log(was.getValue(), true);
                }
            }
        }
        for (Map.Entry<EntityId, List<EntityId>> entry : byTarget.entrySet()) {
            EntityId target = entry.getKey();
            Map<String, Object> info = new LinkedHashMap<>(Attacks.describe(source, target));
            info.put("attackers", entry.getValue().stream().map(a -> Attacks.describe(source, a)).toList());
            attacked.put(target, info);
            Double last = logged.get(target);
            if (last == null || now - last >= DEBOUNCE_SECONDS) {
                logged.put(target, now);
                log(info, false);
            }
        }
    }

    private void knockOuts(Map<EntityId, List<EntityId>> byTarget, double now) {
        Set<EntityId> lying = new HashSet<>();
        for (EntityId id : source.entityData().findEntities(null, Unconscious.class, CreatureComponent.class, Owner.class)) {
            if (source.ownerOf(id) == watched) {
                lying.add(id);
            }
        }
        lying.stream().filter(id -> !knockedOut.contains(id)).sorted(java.util.Comparator.comparingLong(EntityId::getId))
                .forEach(id -> knockOut(id, byTarget.get(id), now));
        knockedOut = lying;
    }

    /**
     * @param attackers the enemies that have it as their target now, {@code null} if none: then those of a poll that was
     * no longer ago than {@link #DEBOUNCE_SECONDS}, older ones say nothing about this fall
     */
    private void knockOut(EntityId id, List<EntityId> attackers, double now) {
        Map<String, Object> target = new LinkedHashMap<>(Attacks.describe(source, id));
        CreatureExperience experience = source.entityData().getComponent(id, CreatureExperience.class);
        if (experience != null) {
            target.put("level", experience.level);
        }
        Object by = null;
        if (attackers != null) {
            by = attackers.stream().map(a -> Attacks.describe(source, a)).toList();
        } else if (attacked.containsKey(id) && now - polled <= DEBOUNCE_SECONDS) {
            by = attacked.get(id).get("attackers");
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("tick", source.ticks());
        fields.put("target", target);
        String text = target.get("kind") + " " + target.get("type") + " of player " + target.get("owner") + " at "
                + target.get("tile") + " knocked out";
        if (by != null) {
            fields.put("attackers", by);
            text += ", attacked by " + names((List<?>) by);
        }
        log.log("knockout", text, fields);
    }

    private static String names(List<?> attackers) {
        StringBuilder names = new StringBuilder();
        for (Object each : attackers) {
            Map<?, ?> attacker = (Map<?, ?>) each;
            names.append(names.length() == 0 ? "" : ", ").append(attacker.get("type")).append(" of player ").append(attacker.get("owner"));
        }
        return names.toString();
    }

    @SuppressWarnings("unchecked")
    private void log(Map<String, Object> info, boolean destroyed) {
        // The target's own map holds the attackers once, in the field of the event
        Map<String, Object> target = new LinkedHashMap<>(info);
        target.remove("attackers");
        if (destroyed && target.containsKey("health")) {
            target.put("health", 0);
        }
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("tick", source.ticks());
        fields.put("heart", Boolean.TRUE.equals(info.get("heart")));
        fields.put("destroyed", destroyed);
        fields.put("target", target);
        fields.put("attackers", info.get("attackers"));
        List<Map<String, Object>> attackers = (List<Map<String, Object>>) info.get("attackers");
        String by = names(attackers);
        String what = Boolean.TRUE.equals(info.get("heart")) ? "Dungeon Heart" : info.get("kind") + " " + info.get("type");
        String text = (destroyed ? what + " of player " + info.get("owner") + " at " + info.get("tile") + " destroyed" + " (was attacked by " + by + ")"
                : what + " of player " + info.get("owner") + " at " + info.get("tile") + " under attack by " + by
                + ", health " + info.get("health") + "/" + info.get("maxHealth"));
        log.log("attack", text, fields);
    }
}
