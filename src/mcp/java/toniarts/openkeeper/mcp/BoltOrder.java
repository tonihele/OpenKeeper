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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Frozen;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.creature.CreatureController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;

/**
 * Casts Thunderbolt on enemy creatures, one after the other. In spam mode a bolt is cast every tick the game allows
 * it, in stun mode only when the target is about to get up again: a bolt knocks a creature down for its stun time,
 * a new one while it is down or getting up starts that time again, so the times are read from the target's state.
 */
final class BoltOrder extends KeeperOrder {

    /** The keeper spell Thunderbolt, in every level */
    static final short THUNDERBOLT_ID = 6;
    /** In stun mode the next bolt falls when the target gets up in this many ticks or less */
    static final int LEAD_TICKS = 2;

    enum Mode {
        SPAM, STUN
    }

    private final class Target {

        final EntityId id;
        final Map<String, Object> entry = new LinkedHashMap<>();
        String outcome;

        Target(EntityId id) {
            this.id = id;
            entry.put("id", id.getId());
            entry.put("type", typeName(id));
            Health health = health(id);
            entry.put("healthBefore", health == null ? 0 : health.health);
            entry.put("maxHealth", health == null ? 0 : health.maxHealth);
            entry.put("healthNow", health == null ? 0 : health.health);
            entry.put("bolts", 0);
        }
    }

    private final Mode mode;
    private final int maxMana;
    private final int maxBolts;
    private final int maxSeconds;
    private final List<Target> targets = new ArrayList<>();
    private int current;
    private long lastBolt = Long.MIN_VALUE / 2;

    BoltOrder(WorldSource world, List<EntityId> ids, Mode mode, int maxMana, int maxBolts, int maxSeconds) {
        super(world);
        this.mode = mode;
        this.maxMana = maxMana;
        this.maxBolts = maxBolts;
        this.maxSeconds = maxSeconds;
        ids.forEach(id -> targets.add(new Target(id)));
    }

    @Override
    protected void step() {
        Target target = next();
        if (target == null) {
            finish("no target left");
            return;
        }
        if (seconds() >= maxSeconds) {
            finish("time limit of " + maxSeconds + " game seconds");
            return;
        }
        if (casts() >= maxBolts) {
            finish("maxBolts " + maxBolts + " reached");
            return;
        }
        KeeperSpell spell = availableSpell(THUNDERBOLT_ID);
        if (spell == null) {
            finish("the keeper has no Thunderbolt spell");
            return;
        }
        int cost = cost(spell);
        if (cost > maxMana - manaSpent()) {
            finish("maxMana " + maxMana + " reached, a bolt costs " + cost);
            return;
        }
        if (cost > freeMana()) {
            waiting = "not enough mana, a bolt costs " + cost;
            return;
        }
        if (!recharged(spell)) {
            waiting = "Thunderbolt is recharging";
            return;
        }
        if (mode == Mode.STUN && ticks() - lastBolt < LEAD_TICKS) {
            return;
        }
        if (mode == Mode.STUN && heldDown(world, target.id)) {
            waiting = "the target is down, the next bolt falls as it gets up";
            return;
        }
        String refusal = cast(spell, target.id);
        if (refusal != null) {
            waiting = refusal;
            return;
        }
        lastBolt = ticks();
        target.entry.put("bolts", (int) target.entry.get("bolts") + 1);
    }

    /** The target to work on, those that are finished get their outcome */
    private Target next() {
        for (; current < targets.size(); current++) {
            Target target = targets.get(current);
            Health health = health(target.id);
            target.entry.put("healthNow", health == null ? 0 : health.health);
            target.outcome = finished(world, target.id, mode);
            if (target.outcome == null) {
                return target;
            }
        }
        return null;
    }

    /** Why a target needs no more bolts, {@code null} if it does */
    static String finished(WorldSource world, EntityId id, Mode mode) {
        EntityData data = world.entityData();
        Health health = data.getComponent(id, Health.class);
        if (health == null) {
            return "gone";
        }
        if (data.getComponent(id, Death.class) != null) {
            return "dead";
        }
        if (data.getComponent(id, Unconscious.class) != null) {
            return "unconscious";
        }
        if (data.getComponent(id, CreatureImprisoned.class) != null || data.getComponent(id, CreatureTortured.class) != null) {
            return "captive";
        }
        return immunity(world, id, mode);
    }

    /** Why a bolt is no use on a creature in a mode, {@code null} if it is */
    static String immunity(WorldSource world, EntityId id, Mode mode) {
        var component = world.entityData().getComponent(id, toniarts.openkeeper.game.component.CreatureComponent.class);
        Creature type = component == null ? null : world.level().getCreature(component.creatureId);
        if (type == null) {
            return null;
        }
        if (type.getFlags3().contains(Creature.CreatureFlag3.IS_IMMUNE_TO_LIGHTNING)) {
            return "immune to lightning, a bolt neither hurts nor stuns it";
        }
        if (mode == Mode.STUN && (type.getFlags().contains(Creature.CreatureFlag.IS_HORNY)
                || world.entityData().getComponent(id, Possessed.class) != null)) {
            return "it is never knocked down, use mode spam";
        }
        return null;
    }

    /** Whether the creature is knocked down: lying, stunned or getting up */
    static boolean down(WorldSource world, EntityId id) {
        CreatureAi ai = world.entityData().getComponent(id, CreatureAi.class);
        CreatureState state = ai == null ? null : ai.getCreatureState();
        return state == CreatureState.FALLEN || state == CreatureState.STUNNED || state == CreatureState.GETTING_UP;
    }

    /** Whether the target lies or gets up with more time left than the next bolt needs */
    static boolean heldDown(WorldSource world, EntityId id) {
        CreatureAi ai = world.entityData().getComponent(id, CreatureAi.class);
        if (ai == null) {
            return false;
        }
        CreatureState state = ai.getCreatureState();
        if (state == CreatureState.FALLEN) {
            return true;
        }
        if (state == CreatureState.STUNNED && world.entityData().getComponent(id, Frozen.class) != null) {
            return true;
        }
        double length;
        if (state == CreatureState.STUNNED) {
            var component = world.entityData().getComponent(id, toniarts.openkeeper.game.component.CreatureComponent.class);
            length = component.stunDuration;
        } else if (state == CreatureState.GETTING_UP) {
            var component = world.entityData().getComponent(id, toniarts.openkeeper.game.component.CreatureComponent.class);
            length = CreatureController.getAnimationTime(world.level().getCreature(component.creatureId), Creature.AnimationType.GET_UP);
        } else {
            return false;
        }
        double left = ai.stateStartTime + length - world.game().getGameTimer().getGameTime();
        return left > LEAD_TICKS / (double) world.ticksPerSecond();
    }

    @Override
    Map<String, Object> report() {
        Map<String, Object> answer = progress();
        answer.put("mode", mode.name().toLowerCase(java.util.Locale.ROOT));
        answer.put("bolts", answer.remove("casts"));
        List<Object> entries = new ArrayList<>();
        for (int i = 0; i < targets.size(); i++) {
            Target target = targets.get(i);
            Health health = health(target.id);
            if (!done()) {
                target.entry.put("healthNow", health == null ? 0 : health.health);
            }
            Map<String, Object> entry = new LinkedHashMap<>(target.entry);
            String outcome = target.outcome != null ? target.outcome : i == current ? "current" : "waiting";
            entry.put("outcome", outcome);
            entries.add(entry);
        }
        answer.put("targets", entries);
        return answer;
    }

    @Override
    void finish(String why) {
        if (!done()) {
            // The health and the outcome of the current target as they are at the end
            if (current < targets.size()) {
                Target target = targets.get(current);
                Health health = health(target.id);
                target.entry.put("healthNow", health == null ? 0 : health.health);
                target.outcome = finished(world, target.id, mode);
            }
            super.finish(why);
        }
    }
}
