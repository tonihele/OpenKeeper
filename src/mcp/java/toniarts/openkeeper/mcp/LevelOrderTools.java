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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.utils.Point;

/**
 * The tools of the standing orders ({@link KeeperOrder}): level_heal_fighters, level_thunderbolt,
 * level_lightning_guard and level_orders.
 * At most one order of each kind runs, a second one is refused. The orders are kept with the game
 * ({@link StandingOrders}), by player and kind: every connection sees them, another level or a loaded game starts
 * without them.
 */
final class LevelOrderTools {

    static final int DEFAULT_BELOW = 60;
    static final int DEFAULT_HEAL_MANA = 50_000;
    static final int DEFAULT_HEAL_WAIT = 15;
    static final int DEFAULT_GUARD_BELOW = 50;
    static final int MAX_GUARD_SECONDS = 1800;
    static final int DEFAULT_BOLT_MANA = 100_000;
    static final int DEFAULT_BOLTS = 20;
    static final int DEFAULT_BOLT_SECONDS = 60;
    static final int MAX_WAIT_SECONDS = 60;
    /** How long a waiting call gives a running game to tick */
    private static final long WAIT_TIMEOUT_MILLIS = 120_000;

    private static final String HEAL = "heal";
    private static final String THUNDERBOLT = "thunderbolt";
    private static final String LIGHTNING_GUARD = "lightning_guard";
    /** The most tiles and rectangles a lightning guard watches */
    private static final int MAX_AREAS = 50;

    private final Supplier<WorldSource> source;

    LevelOrderTools(Supplier<WorldSource> source) {
        this.source = source;
    }

    private static Map<String, Object> integer(int min, int max, String description) {
        return Map.of("type", "integer", "minimum", min, "maximum", max, "description", description);
    }

    static void register(ToolRegistry r) {
        r.tool("level_heal_fighters", "Heals the keeper's hurt fighters (not imps) with the Heal spell, as the player would: the one that lost "
                + "the most health first, one cast per logic tick when recharged, within the mana limits. Mana limits: maxMana (the most to spend, the order ends there) "
                + "and reserve (mana that stays untouched, a guard only waits there and goes on when mana is back) are independent, whichever "
                + "is hit first counts; with only one given the other does not limit; with neither at most " + DEFAULT_HEAL_MANA + " is spent. Who can't be healed for "
                + "lack of the spell, mana or budget is carried to its bed in the Lair by the hand (lair: true), where it sleeps and heals "
                + "for free; fighting, fleeing and bedless creatures stay. Unconscious creatures are only listed, the spell does not work on "
                + "them. With guardSeconds it guards: for that many game seconds it looks every tick, heals whoever is hurt then, and "
                + "waits while nobody is or the mana is short; it ends after guardSeconds, when maxMana is spent or by level_orders "
                + "cancel (with the reserve reached it waits for mana), and its defaults are below " + DEFAULT_GUARD_BELOW + ", lair false, waitSeconds 0. Start it before a big fight. Give a long guard a reserve: with no mana limit the default "
                + "maxMana (" + DEFAULT_HEAL_MANA + ", 10 heals) ends it early. Starts an order that works while time runs and waits up to waitSeconds for it. Returns state (done or running, "
                + "then see level_orders), stopped, casts, manaSpent, mana, healed [{id, type, healthBefore, healthAfter, maxHealth}], "
                + "sentToLair [{id, type, health, maxHealth, healSeconds}], unconscious [ids], remaining [{id, type, health, maxHealth, why}], "
                + "and for a guard guarding and secondsLeft",
                Map.of("below", integer(1, 100, "Fighters with less than this percent of their health count as hurt, default " + DEFAULT_BELOW + ", with guardSeconds " + DEFAULT_GUARD_BELOW),
                        "maxMana", integer(0, Integer.MAX_VALUE, "The most mana to spend, default " + DEFAULT_HEAL_MANA + "; no limit if only reserve is given"),
                        "reserve", integer(0, Integer.MAX_VALUE, "Never cast if less than this mana would be left, default 0"),
                        "lair", Map.of("type", "boolean", "description", "Carry who can't be healed to the Lair, default true, with guardSeconds false"),
                        "waitSeconds", integer(0, MAX_WAIT_SECONDS, "Game seconds to wait for the order before answering, default " + DEFAULT_HEAL_WAIT + ", with guardSeconds 0, 0 does not wait"),
                        "guardSeconds", integer(1, MAX_GUARD_SECONDS, "Guard for this many game seconds: heal every tick whoever is hurt then")),
                List.of(), ToolRegistry.LEVEL, env -> env.orders()::heal);
        r.tool("level_thunderbolt", "Casts Thunderbolt again and again on enemy creatures, as the player would, while time runs. Give 'id' or "
                + "'ids' (one after the other, the next when one is dead, unconscious, gone or immune). mode 'spam' (default): a bolt each "
                + "logic tick the game allows, for the most damage. mode 'stun': keep the target down with as little mana as possible, a new "
                + "bolt only when it is about to get up (hits of our fighters make it lie longer). Ends at maxBolts, maxMana or maxSeconds; a "
                + "target off the keeper's land or too little mana is waited for, never cast against the rules. Returns at once (or after "
                + "waitSeconds): state, stopped or waiting, bolts, manaSpent, mana, seconds, targets [{id, type, healthBefore, healthNow, "
                + "maxHealth, bolts, outcome}]. See and cancel it with level_orders",
                Map.of("id", integer(0, Integer.MAX_VALUE, "The enemy creature"),
                        "ids", Map.of("type", "array", "items", Map.of("type", "integer"), "description", "Enemy creatures in the order to strike"),
                        "mode", Map.of("type", "string", "enum", List.of("spam", "stun"), "description", "Default spam"),
                        "maxMana", integer(0, Integer.MAX_VALUE, "The most mana to spend, default " + DEFAULT_BOLT_MANA),
                        "maxBolts", integer(1, 1000, "The most bolts, default " + DEFAULT_BOLTS),
                        "maxSeconds", integer(1, 600, "Game seconds after which the order ends, default " + DEFAULT_BOLT_SECONDS),
                        "waitSeconds", integer(0, MAX_WAIT_SECONDS, "Game seconds to wait for the order before answering, default 0")),
                List.of(), ToolRegistry.LEVEL, env -> env.orders()::thunderbolt);
        r.tool("level_lightning_guard", "A lightning guard with a tripwire: for guardSeconds it watches the area (tiles and rectangles). An enemy "
                + "the keeper sees entering it (or in it at the start) is marked and from then on struck with Thunderbolt anywhere on the "
                + "keeper's own land, in whatever direction it walks. Bolts only work on own land: off it the mark rests and the next marked "
                + "one gets the bolts, after " + LightningGuardOrder.FORGET_SECONDS + " game seconds off it is dropped (the enemy can trip the wire again). Those on their "
                + "feet are struck before those knocked down; dead, unconscious, captive, gone and immune ones are left alone. Constant bolts "
                + "are EXPENSIVE: in mode spam (default) about 24000 mana a game second (6000 a bolt, 4 a second); stun only strikes as the "
                + "target gets up and costs far less. Give a reserve to keep mana for Heal (both guards can run at once). Mana limits: maxMana (the most to spend) and "
                + "reserve are independent, whichever is hit first counts; with only one given the other does not limit; with neither at most "
                + DEFAULT_BOLT_MANA + " is spent and the mana may run empty. With the reserve reached it waits and goes on when mana is back; it ends "
                + "after guardSeconds, when maxMana is reached or by level_orders {\"cancel\":\"lightning_guard\"}. Give a long guard a reserve: with no mana limit the default maxMana (" + DEFAULT_BOLT_MANA
                + ", 16 bolts) ends it early. A new mark is an event of type tripwire: "
                + "level_wait {\"seconds\":60,\"untilEvent\":\"tripwire\"}. Returns state, stopped or waiting, bolts, manaSpent, mana, seconds, "
                + "guarding, secondsLeft, tripped, targets [{id, type, marked, status, bolts, health, maxHealth}] and ignored (immune) "
                + "[{id, why}]; see it with level_orders",
                Map.of("area", Map.of("type", "array", "minItems", 1, "maxItems", MAX_AREAS, "items", Map.of("type", "array", "items", Map.of("type", "integer")),
                        "description", "Tiles [x,y] and rectangles [x1,y1,x2,y2], mixed, e.g. [[20,31],[24,30,26,33]]"),
                        "guardSeconds", integer(1, MAX_GUARD_SECONDS, "Game seconds to guard"),
                        "mode", Map.of("type", "string", "enum", List.of("spam", "stun"), "description", "Default spam"),
                        "maxMana", integer(0, Integer.MAX_VALUE, "The most mana to spend, default " + DEFAULT_BOLT_MANA + "; no limit if only reserve is given"),
                        "reserve", integer(0, Integer.MAX_VALUE, "Never cast if less than this mana would be left, default 0"),
                        "onlyInside", Map.of("type", "boolean", "description", "Strike a marked enemy only while it is inside the area, default false"),
                        "workers", Map.of("type", "boolean", "description", "Also mark enemy imps, default false (fighters only)"),
                        "waitSeconds", integer(0, MAX_WAIT_SECONDS, "Game seconds to wait before answering, default 0")),
                List.of("area", "guardSeconds"), ToolRegistry.LEVEL, env -> env.orders()::lightningGuard);
        r.tool("level_orders", "The orders of level_heal_fighters, level_thunderbolt and level_lightning_guard: their progress (the same fields as their answers), "
                + "also after they ended, until a new one of the kind is given. cancel stops a running one (or all), what it did stays. "
                + "Orders belong to the running game, not to the connection, and end with the level or a loaded game",
                Map.of("cancel", Map.of("type", "string", "enum", List.of(HEAL, THUNDERBOLT, LIGHTNING_GUARD, "all"), "description", "The order to stop")),
                List.of(), ToolRegistry.LEVEL, env -> env.orders()::orders);
    }

    private Object heal(ToolArgs args) {
        WorldSource w = acting();
        int guard = args.has("guardSeconds") ? (int) args.integer("guardSeconds", 1, MAX_GUARD_SECONDS, 0) : 0;
        int below = (int) args.integer("below", 1, 100, guard > 0 ? DEFAULT_GUARD_BELOW : DEFAULT_BELOW);
        int reserve = (int) args.integer("reserve", 0, Integer.MAX_VALUE, 0);
        int maxMana = maxMana(args, DEFAULT_HEAL_MANA);
        boolean lair = args.has("lair") ? args.bool("lair") : guard == 0;
        int wait = (int) args.integer("waitSeconds", 0, MAX_WAIT_SECONDS, guard > 0 ? 0 : DEFAULT_HEAL_WAIT);
        return start(w, HEAL, () -> new HealOrder(w, below, maxMana, reserve, lair, guard), wait);
    }

    /** maxMana as given; without it the default, or no limit if a reserve limits the spending */
    private static int maxMana(ToolArgs args, int defaultValue) {
        return (int) args.integer("maxMana", 0, Integer.MAX_VALUE, args.has("reserve") ? Integer.MAX_VALUE : defaultValue);
    }

    private static BoltOrder.Mode mode(ToolArgs args) {
        String mode = args.has("mode") ? args.string("mode") : "spam";
        if (!mode.equals("spam") && !mode.equals("stun")) {
            throw new ToolException("'mode' must be spam or stun, was '" + mode + "'");
        }
        return BoltOrder.Mode.valueOf(mode.toUpperCase(java.util.Locale.ROOT));
    }

    /** Why the keeper can't cast Thunderbolt, {@code null} if it can */
    private static String noThunderbolt(WorldSource w) {
        var spell = w.level().getKeeperSpellById(BoltOrder.THUNDERBOLT_ID);
        return spell == null || !w.game().getPlayerController(LevelWorld.KEEPER).getSpellControl().isAvailable(spell)
                ? "Thunderbolt is not available to the keeper yet (it is not researched)" : null;
    }

    private Object lightningGuard(ToolArgs args) {
        WorldSource w = acting();
        if (!args.has("area") || !(args.value("area") instanceof List<?> list) || list.isEmpty() || list.size() > MAX_AREAS) {
            throw new ToolException("'area' must be 1 to " + MAX_AREAS + " tiles [x,y] or rectangles [x1,y1,x2,y2]");
        }
        List<LightningGuardOrder.Area> areas = list.stream().map(entry -> area(w, entry)).toList();
        int guard = (int) args.integer("guardSeconds", 1, MAX_GUARD_SECONDS);
        BoltOrder.Mode mode = mode(args);
        int reserve = (int) args.integer("reserve", 0, Integer.MAX_VALUE, 0);
        int maxMana = maxMana(args, DEFAULT_BOLT_MANA);
        boolean onlyInside = args.has("onlyInside") && args.bool("onlyInside");
        boolean workers = args.has("workers") && args.bool("workers");
        int wait = (int) args.integer("waitSeconds", 0, MAX_WAIT_SECONDS, 0);
        String problem = w.read(() -> noThunderbolt(w));
        if (problem != null) {
            throw new ToolException(problem);
        }
        return start(w, LIGHTNING_GUARD,
                () -> new LightningGuardOrder(w, areas, mode, maxMana, reserve, guard, onlyInside, workers), wait);
    }

    private static LightningGuardOrder.Area area(WorldSource w, Object entry) {
        if (!(entry instanceof List<?> numbers) || numbers.size() != 2 && numbers.size() != 4
                || !numbers.stream().allMatch(n -> n instanceof Integer || n instanceof Long)) {
            throw new ToolException("every entry of 'area' is a tile [x,y] or a rectangle [x1,y1,x2,y2], was " + entry);
        }
        long[] c = numbers.stream().mapToLong(n -> ((Number) n).longValue()).toArray();
        for (int i = 0; i < c.length; i++) {
            if (c[i] < 0 || c[i] >= (i % 2 == 0 ? w.width() : w.height())) {
                throw new ToolException("'area' entry " + entry + " is outside the map of " + w.width() + "x" + w.height() + " tiles");
            }
        }
        int other = c.length - 2;
        return new LightningGuardOrder.Area((int) Math.min(c[0], c[other]), (int) Math.min(c[1], c[other + 1]),
                (int) Math.max(c[0], c[other]), (int) Math.max(c[1], c[other + 1]));
    }

    private Object thunderbolt(ToolArgs args) {
        WorldSource w = acting();
        if (args.has("id") == args.has("ids")) {
            throw new ToolException("give the target: 'id', or 'ids' for several in order");
        }
        List<Long> numbers = args.has("id") ? List.of(args.integer("id", 0, Long.MAX_VALUE)) : args.integers("ids");
        BoltOrder.Mode chosen = mode(args);
        int maxMana = (int) args.integer("maxMana", 0, Integer.MAX_VALUE, DEFAULT_BOLT_MANA);
        int maxBolts = (int) args.integer("maxBolts", 1, 1000, DEFAULT_BOLTS);
        int maxSeconds = (int) args.integer("maxSeconds", 1, 600, DEFAULT_BOLT_SECONDS);
        int wait = (int) args.integer("waitSeconds", 0, MAX_WAIT_SECONDS, 0);
        List<EntityId> ids = new ArrayList<>();
        String problem = w.read(() -> {
            String missing = noThunderbolt(w);
            if (missing != null) {
                return missing;
            }
            var keeper = w.game().getLevelInfo().getPlayer(LevelWorld.KEEPER);
            for (long number : numbers) {
                EntityId id = new EntityId(number);
                if (w.entityData().getComponent(id, CreatureComponent.class) == null) {
                    return "no creature with id " + number + ", see level_creatures";
                }
                if (!keeper.isEnemy(w.ownerOf(id))) {
                    return "creature " + number + " is no enemy of the keeper";
                }
                String immune = BoltOrder.immunity(w, id, chosen);
                if (immune != null && numbers.size() == 1) {
                    return "creature " + number + ": " + immune;
                }
                ids.add(id);
            }
            return null;
        });
        if (problem != null) {
            throw new ToolException(problem);
        }
        Object answer = start(w, THUNDERBOLT, () -> new BoltOrder(w, ids, chosen, maxMana, maxBolts, maxSeconds), wait);
        Point at = w.read(() -> w.tileOf(ids.get(0)));
        CameraControl camera = w.camera();
        if (at != null && camera != null && camera.auto()) {
            camera.show(at);
        }
        return answer;
    }

    /** Gives an order and waits for it, up to the game seconds */
    private Object start(WorldSource w, String kind, Supplier<KeeperOrder> create, int waitSeconds) {
        KeeperOrder order = w.read(() -> {
            KeeperOrder running = w.standingOrders().get(LevelWorld.KEEPER, kind);
            if (running != null && !running.done()) {
                String what = running instanceof HealOrder heal && heal.guard()
                        ? "a heal order runs already, a guard with " + heal.secondsLeft() + " game seconds left"
                        : running instanceof LightningGuardOrder bolts
                        ? "a lightning guard runs already with " + bolts.secondsLeft() + " game seconds left"
                        : "a " + kind + " order runs already";
                throw new ToolException(what + ": see it or stop it with level_orders {\"cancel\":\"" + kind + "\"}");
            }
            KeeperOrder next = create.get();
            w.standingOrders().put(LevelWorld.KEEPER, kind, next);
            return next;
        });
        w.eachTick(order::tick);
        if (waitSeconds > 0) {
            w.advance(Math.round(waitSeconds * (double) w.ticksPerSecond()), order::done, WAIT_TIMEOUT_MILLIS);
        }
        return w.read(order::report);
    }

    private Object orders(ToolArgs args) {
        WorldSource w = source.get();
        String cancel = args.has("cancel") ? args.string("cancel") : null;
        if (cancel != null && !List.of(HEAL, THUNDERBOLT, LIGHTNING_GUARD, "all").contains(cancel)) {
            throw new ToolException("'cancel' must be heal, thunderbolt, lightning_guard or all, was '" + cancel + "'");
        }
        return w.read(() -> {
            Map<String, KeeperOrder> orders = w.standingOrders().of(LevelWorld.KEEPER);
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<String, KeeperOrder> entry : orders.entrySet()) {
                if (entry.getKey().equals(cancel) || "all".equals(cancel)) {
                    entry.getValue().finish("cancelled");
                }
                result.put(entry.getKey(), entry.getValue().report());
            }
            if (cancel != null && !"all".equals(cancel) && !orders.containsKey(cancel)) {
                throw new ToolException("no " + cancel + " order was given");
            }
            return result;
        });
    }

    private WorldSource acting() {
        WorldSource w = source.get();
        String refusal = w.refusal();
        if (refusal != null) {
            throw new ToolException(refusal);
        }
        return w;
    }
}
