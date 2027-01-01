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
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureSleep;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Heals the keeper's hurt fighters with the Heal spell, the one that has lost the most health first (a heal costs
 * the same for everybody and fills far more than a creature has), one cast a tick and each only when the spell is
 * recharged. What can't be healed for lack of the spell, mana or the budget is carried to its bed in the Lair, where
 * a sleeping creature heals for free.
 * <p>
 * As a guard (guardSeconds over 0) the order does not end when nobody is hurt or a heal can't be paid now: it waits
 * and looks again every tick, until its time is over or maxMana is spent.
 */
final class HealOrder extends KeeperOrder {

    /** The keeper spell Heal, in every level */
    static final short HEAL_ID = 10;
    /** Ticks until the health of a cast or the place of a drop is looked at */
    private static final int EFFECT_TICKS = 2;
    /** An order that can't finish gives up after this many game seconds, say a spell that never recharges */
    static final int MAX_SECONDS = 120;

    private final int below;
    private final int maxMana;
    /** No cast leaves less mana than this */
    private final int reserve;
    private final boolean lair;
    /** The game seconds the order guards, 0 for a plain order */
    private final int guardSeconds;

    /** A cast whose effect has not been looked at yet */
    private record Pending(Map<String, Object> entry, EntityId id, long due) {
    }

    private final List<Map<String, Object>> healed = new ArrayList<>();
    private final List<Pending> pending = new ArrayList<>();
    private final List<Map<String, Object>> sentToLair = new ArrayList<>();
    private final Set<EntityId> moved = new HashSet<>();
    /** Why a creature was not healed or moved */
    private final Map<EntityId, String> refused = new HashMap<>();
    /** Why no more heals are cast, {@code null} while they are */
    private String noHeal;
    private Map<String, Object> result;

    HealOrder(WorldSource world, int below, int maxMana, int reserve, boolean lair, int guardSeconds) {
        super(world);
        this.below = below;
        this.maxMana = maxMana;
        this.reserve = reserve;
        this.lair = lair;
        this.guardSeconds = guardSeconds;
    }

    boolean guard() {
        return guardSeconds > 0;
    }

    /** The game seconds a guard has left, rounded up */
    long secondsLeft() {
        return done() ? 0 : (long) Math.ceil(guardSeconds - seconds());
    }

    @Override
    protected void step() {
        for (var it = pending.iterator(); it.hasNext();) {
            Pending p = it.next();
            if (ticks() >= p.due()) {
                Health health = health(p.id());
                p.entry().put("healthAfter", health == null ? 0 : health.health);
                it.remove();
            }
        }
        if (guard()) {
            keepGuard();
            return;
        }
        if (seconds() >= MAX_SECONDS) {
            finish("time limit of " + MAX_SECONDS + " game seconds");
            return;
        }
        if (noHeal == null && heal()) {
            return;
        }
        if (!pending.isEmpty()) {
            return;
        }
        if (lair && sendOneToLair()) {
            return;
        }
        finish(noHeal != null ? noHeal : "nothing more to do");
    }

    /** One tick of a guard: heals as a plain order does, but waits where that one gives up */
    private void keepGuard() {
        if (seconds() >= guardSeconds) {
            finish("guardSeconds " + guardSeconds + " are over");
            return;
        }
        // Whatever kept it from healing on the last tick may be gone now
        noHeal = null;
        waiting = null;
        if (heal() || !pending.isEmpty() || lair && sendOneToLair()) {
            return;
        }
        KeeperSpell spell = availableSpell(HEAL_ID);
        if (spell != null && cost(spell) > maxMana - manaSpent()) {
            finish("maxMana " + maxMana + " reached, a heal costs " + cost(spell));
            return;
        }
        waiting = noHeal != null ? noHeal : hurt().isEmpty() ? "nobody is hurt" : "the hurt can't be healed now, see remaining";
    }

    /** Casts the next heal, {@code false} if there is nothing more to heal */
    private boolean heal() {
        Set<EntityId> onTheWay = new HashSet<>(pending.stream().map(Pending::id).toList());
        List<EntityId> hurt = hurt().stream().filter(id -> !onTheWay.contains(id) && excluded(id) == null).toList();
        if (hurt.isEmpty()) {
            return !onTheWay.isEmpty();
        }
        KeeperSpell spell = availableSpell(HEAL_ID);
        if (spell == null) {
            noHeal = "the keeper has no Heal spell";
            return false;
        }
        int cost = cost(spell);
        if (cost > maxMana - manaSpent()) {
            noHeal = "maxMana " + maxMana + " reached, a heal costs " + cost;
            return false;
        }
        if (cost > freeMana()) {
            noHeal = "not enough mana, a heal costs " + cost;
            return false;
        }
        if (belowReserve(cost, reserve)) {
            noHeal = "reserve reached: a heal costs " + cost + " and would leave less than " + reserve + " mana";
            return false;
        }
        if (!recharged(spell)) {
            waiting = "Heal is recharging, next cast in " + rechargeLeft(spell) + " game seconds";
            return true;
        }
        for (EntityId id : hurt) {
            Map<String, Object> entry = creature(id);
            String refusal = cast(spell, id);
            if (refusal == null) {
                refused.remove(id);
                entry.put("healthBefore", entry.remove("health"));
                healed.add(entry);
                pending.add(new Pending(entry, id, ticks() + EFFECT_TICKS));
                return true;
            }
            refused.put(id, refusal);
        }
        return !pending.isEmpty();
    }

    private double rechargeLeft(KeeperSpell spell) {
        EntityId last = toniarts.openkeeper.game.controller.KeeperSpellCastValidator.findLastCast(world.entityData(), LevelWorld.KEEPER, spell.getId());
        double since = world.game().getGameTimer().getGameTime()
                - world.entityData().getComponent(last, toniarts.openkeeper.game.component.KeeperSpellCast.class).castTime;
        return Math.round((spell.getRechargeTime() - since) * 10) / 10.0;
    }

    /** The keeper's living fighters below the limit, the most health lost first */
    private List<EntityId> hurt() {
        EntityData data = world.entityData();
        return fighters().filter(id -> {
            Health health = health(id);
            return health.health * 100L < (long) health.maxHealth * below;
        }).sorted(Comparator.comparingInt((EntityId id) -> health(id).maxHealth - health(id).health).reversed()
                .thenComparingLong(EntityId::getId)).toList();
    }

    private java.util.stream.Stream<EntityId> fighters() {
        EntityData data = world.entityData();
        return world.creatures().stream().filter(id -> world.ownerOf(id) == LevelWorld.KEEPER && health(id) != null
                && data.getComponent(id, Death.class) == null && Vigil.fighter(world, id));
    }

    /** Why a creature is out of reach of both the spell and the hand, {@code null} if it is not */
    private String excluded(EntityId id) {
        EntityData data = world.entityData();
        if (data.getComponent(id, Unconscious.class) != null) {
            return "unconscious";
        }
        if (data.getComponent(id, CreatureImprisoned.class) != null || data.getComponent(id, CreatureTortured.class) != null) {
            return "captive";
        }
        return world.inHand(id) ? "in the hand" : null;
    }

    /** Why a creature stays where it is, {@code null} if it can be carried to its bed */
    private String stays(EntityId id) {
        String why = excluded(id);
        if (why != null) {
            return why;
        }
        EntityData data = world.entityData();
        CreatureAi ai = data.getComponent(id, CreatureAi.class);
        CreatureState state = ai == null ? null : ai.getCreatureState();
        if (state == CreatureState.FIGHT || state == CreatureState.MELEE_ATTACK || state == CreatureState.CAST_SPELL
                || state == CreatureState.FLEE) {
            return "fighting or fleeing";
        }
        if (state == CreatureState.SLEEPING || state == CreatureState.RECUPERATING || state == CreatureState.GO_TO_SLEEP) {
            return "resting already";
        }
        Creature type = type(id);
        if (type.getAttributes().getTimeSleep() <= 0) {
            return "it never sleeps";
        }
        return bed(id) == null ? "no bed in a Lair (no Lair, or it is full)" : null;
    }

    /** The tile of the creature's bed in the keeper's own Lair, {@code null} without one */
    private Point bed(EntityId id) {
        CreatureSleep sleep = world.entityData().getComponent(id, CreatureSleep.class);
        if (sleep == null || sleep.lairObjectId == null) {
            return null;
        }
        Position position = world.entityData().getComponent(sleep.lairObjectId, Position.class);
        if (position == null) {
            return null;
        }
        Point tile = WorldUtils.vectorToPoint(position.position);
        IMapTileInformation mapTile = world.map().getMapData().getTile(tile);
        return mapTile != null && mapTile.getOwnerId() == LevelWorld.KEEPER ? tile : null;
    }

    /** Carries the next creature to its bed, by the hand's own pick up and drop */
    private boolean sendOneToLair() {
        for (EntityId id : hurt()) {
            if (moved.contains(id) || stays(id) != null) {
                continue;
            }
            moved.add(id);
            Point from = world.tileOf(id);
            Point bed = bed(id);
            controller().pickUp(id, LevelWorld.KEEPER);
            if (!world.inHand(id)) {
                refused.put(id, "the hand can't pick it up now");
                return true;
            }
            if (drop(id, bed) || drop(id, new Point(bed.x + 1, bed.y)) || drop(id, new Point(bed.x - 1, bed.y))
                    || drop(id, new Point(bed.x, bed.y + 1)) || drop(id, new Point(bed.x, bed.y - 1))) {
                Map<String, Object> entry = creature(id);
                Health health = health(id);
                entry.put("healSeconds", (int) Math.ceil((health.maxHealth - health.health) / lairHealthPerSecond()));
                sentToLair.add(entry);
                refused.remove(id);
            } else {
                refused.put(id, drop(id, from) ? "it could not be dropped at its bed, it is back where it was"
                        : "it could not be dropped, it is still in the hand: level_drop it");
            }
            return true;
        }
        return false;
    }

    private boolean drop(EntityId id, Point tile) {
        // Never where the creature would be gone for good
        if (tile == null || toniarts.openkeeper.game.controller.KeeperActions.loss(world, id, tile) != null) {
            return false;
        }
        controller().drop(id, tile, WorldUtils.pointToVector2f(tile), null, LevelWorld.KEEPER);
        return !world.inHand(id);
    }

    private double lairHealthPerSecond() {
        return Math.max(1, world.level().getVariables().get(Variable.MiscVariable.MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND).getValue());
    }

    @Override
    void finish(String why) {
        if (!done()) {
            super.finish(why);
            result = answer();
        }
    }

    @Override
    Map<String, Object> report() {
        return result != null ? result : answer();
    }

    private Map<String, Object> answer() {
        Map<String, Object> answer = progress();
        if (guard()) {
            answer.put("guarding", !done());
            answer.put("secondsLeft", secondsLeft());
        }
        answer.put("healed", new ArrayList<>(healed.stream().map(LinkedHashMap::new).toList()));
        answer.put("sentToLair", new ArrayList<>(sentToLair));
        answer.put("unconscious", fighters().filter(id -> world.entityData().getComponent(id, Unconscious.class) != null)
                .map(EntityId::getId).toList());
        List<Object> remaining = new ArrayList<>();
        for (EntityId id : hurt()) {
            if (world.entityData().getComponent(id, Unconscious.class) != null || sentToLair.stream().anyMatch(e -> e.get("id").equals(id.getId()))
                    || pending.stream().anyMatch(p -> p.id().equals(id))) {
                continue;
            }
            Map<String, Object> entry = creature(id);
            String why = refused.get(id);
            if (why == null) {
                why = lair ? stays(id) : excluded(id);
            }
            if (why == null) {
                why = noHeal != null ? noHeal : done() ? "not healed" : "next in turn";
            }
            entry.put("why", why);
            remaining.add(entry);
        }
        answer.put("remaining", remaining);
        return answer;
    }
}
