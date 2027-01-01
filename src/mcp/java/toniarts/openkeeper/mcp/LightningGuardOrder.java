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
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.utils.Point;

/**
 * A guard with Thunderbolt and a tripwire: an enemy that enters the area is marked, and from then on it is struck
 * anywhere on the keeper's own land, wherever it walks. Off the keeper's land the mark rests; after
 * {@value #FORGET_SECONDS} game seconds there it is dropped. Every tick at most one bolt is cast, on the first marked
 * target that can be struck now: those on their feet before those knocked down. A target that can't be struck never
 * holds up another one.
 */
final class LightningGuardOrder extends KeeperOrder {

    /** The game seconds off the keeper's land after which a mark is dropped */
    static final int FORGET_SECONDS = 60;
    /** The event a new mark is logged as */
    static final String EVENT = "tripwire";

    /** A rectangle of tiles, both corners included */
    record Area(int x1, int y1, int x2, int y2) {

        boolean contains(Point p) {
            return p.x >= x1 && p.x <= x2 && p.y >= y1 && p.y <= y2;
        }
    }

    private static final class Target {

        final EntityId id;
        final String type;
        boolean marked;
        /** The game time it was first seen off the keeper's land, NaN while it is on it */
        double offSince = Double.NaN;
        long lastBolt = Long.MIN_VALUE / 2;
        int bolts;
        /** What it is doing for the guard, or why the guard is done with it */
        String status = "marked";

        Target(EntityId id, String type) {
            this.id = id;
            this.type = type;
        }
    }

    private final List<Area> areas;
    private final BoltOrder.Mode mode;
    private final int maxMana;
    private final int reserve;
    private final int guardSeconds;
    private final boolean onlyInside;
    private final boolean workers;
    /** All that were ever marked, in the order they were first marked */
    private final Map<EntityId, Target> targets = new LinkedHashMap<>();
    /** Enemies that entered the area but that no bolt is any use on, with why */
    private final Map<EntityId, String> ignored = new LinkedHashMap<>();
    private Map<String, Object> result;

    LightningGuardOrder(WorldSource world, List<Area> areas, BoltOrder.Mode mode, int maxMana, int reserve, int guardSeconds,
            boolean onlyInside, boolean workers) {
        super(world);
        this.areas = List.copyOf(areas);
        this.mode = mode;
        this.maxMana = maxMana;
        this.reserve = reserve;
        this.guardSeconds = guardSeconds;
        this.onlyInside = onlyInside;
        this.workers = workers;
    }

    /** The game seconds the guard has left, rounded up */
    long secondsLeft() {
        return done() ? 0 : (long) Math.ceil(guardSeconds - seconds());
    }

    @Override
    protected void step() {
        if (seconds() >= guardSeconds) {
            finish("guardSeconds " + guardSeconds + " are over");
            return;
        }
        KeeperSpell spell = availableSpell(BoltOrder.THUNDERBOLT_ID);
        if (spell == null) {
            finish("the keeper has no Thunderbolt spell");
            return;
        }
        watchArea();
        updateMarks();
        int cost = cost(spell);
        if (cost > maxMana - manaSpent()) {
            finish("maxMana " + maxMana + " reached, a bolt costs " + cost);
            return;
        }
        waiting = null;
        if (cost > freeMana()) {
            waiting = "not enough mana, a bolt costs " + cost;
        } else if (belowReserve(cost, reserve)) {
            waiting = "reserve reached: a bolt costs " + cost + " and would leave less than " + reserve + " mana";
        } else if (!recharged(spell)) {
            waiting = "Thunderbolt is recharging";
        } else {
            strike(spell);
        }
    }

    /** Marks every enemy the keeper sees in the area */
    private void watchArea() {
        var keeper = world.game().getLevelInfo().getPlayer(LevelWorld.KEEPER);
        for (EntityId id : world.creatures()) {
            Point tile = world.tileOf(id);
            if (tile == null || !inArea(tile) || !keeper.isEnemy(world.ownerOf(id)) || world.inHand(id) || !sees(tile)
                    || !workers && !Vigil.fighter(world, id)) {
                continue;
            }
            Target target = targets.get(id);
            if (target != null && target.marked) {
                continue;
            }
            String why = BoltOrder.finished(world, id, mode);
            if (why != null) {
                if (BoltOrder.immunity(world, id, mode) != null) {
                    ignored.put(id, why);
                }
                continue;
            }
            if (target == null) {
                target = new Target(id, typeName(id));
                targets.put(id, target);
            }
            target.marked = true;
            target.offSince = Double.NaN;
            world.logEvent(EVENT, "lightning guard: enemy " + target.type + " " + id.getId() + " entered the area at "
                    + tile.x + "," + tile.y, Map.of("entity", id.getId(), "tile", List.of(tile.x, tile.y)));
        }
    }

    /** Drops the marks that are done with and counts the time off the keeper's land */
    private void updateMarks() {
        var keeper = world.game().getLevelInfo().getPlayer(LevelWorld.KEEPER);
        for (Target target : targets.values()) {
            if (!target.marked) {
                continue;
            }
            String why = BoltOrder.finished(world, target.id, mode);
            if (why == null && !keeper.isEnemy(world.ownerOf(target.id))) {
                why = "no enemy any more";
            }
            if (why != null) {
                unmark(target, why);
            } else if (onOwnLand(target.id)) {
                target.offSince = Double.NaN;
            } else if (Double.isNaN(target.offSince)) {
                target.offSince = world.time();
            } else if (world.time() - target.offSince >= FORGET_SECONDS) {
                unmark(target, "mark dropped after " + FORGET_SECONDS + " game seconds off our land");
            }
            if (target.marked) {
                String not = whyNot(target);
                target.status = not == null ? "target" : not;
            }
        }
    }

    private static void unmark(Target target, String why) {
        target.marked = false;
        target.status = why;
    }

    /** Casts on the first marked target that can be struck now, else says why none can */
    private void strike(KeeperSpell spell) {
        List<Target> marked = targets.values().stream().filter(t -> t.marked)
                // Stable: in the order they were marked, those on their feet first
                .sorted(Comparator.comparing((Target t) -> BoltOrder.down(world, t.id))).toList();
        String why = null;
        for (Target target : marked) {
            String not = whyNot(target);
            if (not == null) {
                not = cast(spell, target.id);
                if (not == null) {
                    target.lastBolt = ticks();
                    target.bolts++;
                    return;
                }
                target.status = not;
            }
            if (why == null) {
                why = not;
            }
        }
        waiting = marked.isEmpty() ? "nobody has tripped the wire" : why;
    }

    /** Why a marked target gets no bolt on this tick, {@code null} if it can have one */
    private String whyNot(Target target) {
        Point tile = world.tileOf(target.id);
        if (world.inHand(target.id) || tile == null) {
            return "it is not on the map";
        }
        if (!onOwnLand(target.id)) {
            return "off our land, the mark rests";
        }
        if (onlyInside && !inArea(tile)) {
            return "outside the area (onlyInside)";
        }
        if (mode == BoltOrder.Mode.STUN && (ticks() - target.lastBolt < BoltOrder.LEAD_TICKS || BoltOrder.heldDown(world, target.id))) {
            return "it is down, the next bolt falls as it gets up";
        }
        return null;
    }

    private boolean inArea(Point tile) {
        return areas.stream().anyMatch(a -> a.contains(tile));
    }

    private boolean onOwnLand(EntityId id) {
        Point tile = world.tileOf(id);
        return tile != null && world.map().getMapData().getTile(tile).getOwnerId() == LevelWorld.KEEPER;
    }

    private boolean sees(Point tile) {
        return !(world instanceof Vigil.Watched watched) || watched.vigil().sees(tile);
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
        answer.put("bolts", answer.remove("casts"));
        answer.put("guarding", !done());
        answer.put("secondsLeft", secondsLeft());
        answer.put("mode", mode.name().toLowerCase(Locale.ROOT));
        answer.put("area", areas.stream().map(a -> List.of(a.x1(), a.y1(), a.x2(), a.y2())).toList());
        if (maxMana < Integer.MAX_VALUE) {
            answer.put("maxMana", maxMana);
        }
        answer.put("reserve", reserve);
        answer.put("onlyInside", onlyInside);
        answer.put("tripped", !targets.isEmpty());
        List<Object> entries = new ArrayList<>();
        for (Target target : targets.values()) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id", target.id.getId());
            entry.put("type", target.type);
            entry.put("marked", target.marked);
            entry.put("status", target.status);
            entry.put("bolts", target.bolts);
            // What the fog of war hides is not told
            Point tile = world.tileOf(target.id);
            Health health = health(target.id);
            if (health != null && tile != null && sees(tile)) {
                entry.put("health", health.health);
                entry.put("maxHealth", health.maxHealth);
            }
            entries.add(entry);
        }
        answer.put("targets", entries);
        if (!ignored.isEmpty()) {
            answer.put("ignored", ignored.entrySet().stream()
                    .map(e -> Map.of("id", e.getKey().getId(), "why", e.getValue())).toList());
        }
        return answer;
    }
}
