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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureMeleeAttack;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.PayDayClock;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.data.GameResult;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.utils.Point;

/**
 * The tool level_summary: the situation in one short answer. It tells what the keeper can see or read on the
 * screen: its own things, and only the enemies on explored tiles (see {@link Vigil#sees}). What is empty or zero is
 * left out, apart from gold, mana and the heart. It works on a {@link WorldSource}.
 */
final class LevelSummary {

    /** How many enemies on or next to the keeper's land count as near, in tiles */
    static final int NEAR = 6;
    static final int MAX_EVENTS = 5;
    static final int MAX_EVENT_TEXT = 80;
    /** The most open tasks whose reach is asked, it does path finding */
    static final int MAX_TASKS = 100;
    private static final Set<String> TOLD = Set.of("message", "speech", "attack", "end");

    private LevelSummary() {
    }

    static void register(ToolRegistry r) {
        r.tool("level_summary", "The situation in one short answer, use it for orientation instead of several reads. time (game seconds), "
                + "paused, gold, payDay {in (game seconds), cost}, mana, manaPerSecond {income, expense: added and taken each game second}, heart (health/max, or 'destroyed'), creatures: the keeper's "
                + "fighters by type {n, levels ('1x2 3x1': two of level 1, one of level 3), and how many are idle, working (every other "
                + "activity, also eating and sleeping), fighting, fleeing, unhappy, unconscious, captive, hand}, satisfaction of the "
                + "fighters {angry, unhappy, close: {n, and how many of them by reason: hunger, lair, work, pay, other, general}} "
                + "(close: not unhappy yet, but a reason is at " + Satisfaction.CLOSE_PERCENT + "% of the unhappy threshold or over; "
                + "angry ones leave or turn on you, see level_creatures), imps the same with "
                + "unreachableTasks (open tasks no idle imp can get to), rooms {type: [tiles of each]}, roomUse {type: [used/maximum of "
                + "each, in the order of rooms, '-' if it counts nothing]}: places, not tiles, decide what a room takes (lair: beds "
                + "taken, trainee, guard, worshipper, gambler: creatures at work, prisoner, torturee, corpse: bodies, food: chickens, "
                + "gold: gold stored, crate: crates stored; spell_book and special share one shelf, both count books and specials "
                + "together; for researcher and manufacturer the game counts nobody, used stays 0 and only the maximum tells "
                + "something), portal ('creatures/limit'), "
                + "enemies {near: by type and owner on or within " + NEAR + " tiles of our land, elsewhere: the number of the others}, "
                + "strength {ourFighters and knownEnemies: n, health (sum), meleeDamage (sum of one hit of each), levels (sum)}: sums "
                + "only, no prediction, attack (what is attacked at home now, as level_wait tells it), events since the last "
                + "level_summary (at most " + MAX_EVENTS + ", more: how many older ones are left out), result {won} when the level is "
                + "over. Enemies count only where the keeper sees them (explored tiles). What is empty or zero is left out",
                Map.of(), List.of(), ToolRegistry.LEVEL_READ, env -> args -> summary(env.source().get()));
    }

    /** What a creature does: idle, working, fighting, fleeing, unconscious, captive or hand */
    static String doing(WorldSource w, EntityId id) {
        EntityData data = w.entityData();
        if (w.inHand(id)) {
            return "hand";
        }
        if (data.getComponent(id, CreatureImprisoned.class) != null || data.getComponent(id, CreatureTortured.class) != null) {
            return "captive";
        }
        if (data.getComponent(id, Unconscious.class) != null) {
            return "unconscious";
        }
        CreatureAi ai = data.getComponent(id, CreatureAi.class);
        CreatureState state = ai == null ? null : ai.getCreatureState();
        if (state == null) {
            return "working";
        }
        return switch (state) {
            case UNCONSCIOUS, STUNNED -> "unconscious";
            case IMPRISONED, TORTURED -> "captive";
            case FIGHT, MELEE_ATTACK, CAST_SPELL -> "fighting";
            case FLEE -> "fleeing";
            case IDLE, WANDER -> data.getComponent(id, TaskComponent.class) == null ? "idle" : "working";
            default -> "working";
        };
    }

    static boolean unhappy(WorldSource w, EntityId id) {
        CreatureMood mood = w.entityData().getComponent(id, CreatureMood.class);
        CreatureComponent creature = w.entityData().getComponent(id, CreatureComponent.class);
        Creature type = w.level().getCreature(creature.creatureId);
        return !creature.worker && mood != null && type != null
                && mood.getState(CreatureMood.toRuntimeThreshold(type.getAttributes().getUnhappyThreshold())) > 0;
    }

    private static boolean alive(WorldSource w, EntityId id) {
        return w.entityData().getComponent(id, Death.class) == null && w.entityData().getComponent(id, Health.class) != null;
    }

    private static Object summary(WorldSource w) {
        Vigil vigil = w instanceof Vigil.Watched watched ? watched.vigil() : new Vigil(w);
        return w.read(() -> {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("time", Math.round(w.time()));
            if (w.paused()) {
                result.put("paused", true);
            }
            Keeper keeper = w.game().getLevelInfo().getPlayer(LevelWorld.KEEPER);
            result.put("gold", keeper.getGold());
            payDay(w, result);
            result.put("mana", keeper.getMana());
            manaPerSecond(keeper, result);
            Map<String, Object> heart = new LinkedHashMap<>();
            LevelReadTools.heart(w, heart);
            result.put("heart", heart.get("heartHealth") == null ? "destroyed" : heart.get("heartHealth") + "/" + heart.get("heartMaxHealth"));
            List<Vigil.Threat> threats = vigil.current();
            creatures(w, vigil, result);
            rooms(w, result);
            Map<String, Object> portal = LevelReadTools.portal(w);
            if ((Integer) portal.get("capacity") > 0 || (Integer) portal.get("attracted") > 0) {
                result.put("portal", portal.get("attracted") + "/" + portal.get("capacity"));
            }
            if (!threats.isEmpty()) {
                Map<String, Object> attack = vigil.describe(threats);
                attack.remove("heart");
                result.put("attack", attack);
                // Shown here, so it wakes no level_wait any more
                vigil.acknowledge(threats);
            }
            events(w, vigil, result);
            GameResult gameResult = w.game().getGameResult();
            Boolean won = gameResult == null ? null : gameResult.getData(GameResult.ResultType.LEVEL_WON);
            if (won != null) {
                result.put("result", Map.of("won", won));
                w.resultDelivered();
            }
            return result;
        });
    }

    /** What the game adds to the mana and takes from it each game second, as the HUD shows it */
    private static void manaPerSecond(Keeper keeper, Map<String, Object> into) {
        Map<String, Object> rate = new LinkedHashMap<>();
        if (keeper.getManaGain() != 0) {
            rate.put("income", keeper.getManaGain());
        }
        if (keeper.getManaLoose() != 0) {
            rate.put("expense", keeper.getManaLoose());
        }
        if (!rate.isEmpty()) {
            into.put("manaPerSecond", rate);
        }
    }

    private static void payDay(WorldSource w, Map<String, Object> into) {
        for (EntityId entity : w.entityData().findEntities(null, Owner.class, PayDayClock.class)) {
            PayDayClock clock = w.entityData().getComponent(entity, PayDayClock.class);
            if (w.ownerOf(entity) == LevelWorld.KEEPER && (clock.timeLeft > 0 || clock.cost > 0)) {
                Map<String, Object> payDay = new LinkedHashMap<>();
                if (clock.timeLeft > 0) {
                    payDay.put("in", clock.timeLeft);
                }
                payDay.put("cost", clock.cost);
                into.put("payDay", payDay);
                return;
            }
        }
    }

    /** The counts of one type of the keeper's creatures */
    private static final class Kind {

        int n;
        final Map<Integer, Integer> levels = new TreeMap<>();
        final Map<String, Integer> doing = new TreeMap<>();
    }

    /** The sums of one side */
    static final class Strength {

        int n;
        int health;
        int damage;
        int levels;

        void add(WorldSource w, EntityId id) {
            Health h = w.entityData().getComponent(id, Health.class);
            CreatureMeleeAttack attack = w.entityData().getComponent(id, CreatureMeleeAttack.class);
            CreatureExperience experience = w.entityData().getComponent(id, CreatureExperience.class);
            n++;
            health += h == null ? 0 : h.health;
            damage += attack == null ? 0 : attack.damage;
            levels += experience == null ? 1 : experience.level;
        }

        Map<String, Object> describe() {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("n", n);
            result.put("health", health);
            result.put("meleeDamage", damage);
            result.put("levels", levels);
            return result;
        }
    }

    private static void creatures(WorldSource w, Vigil vigil, Map<String, Object> result) {
        Map<String, Kind> fighters = new TreeMap<>();
        Map<String, Kind> imps = new TreeMap<>();
        Map<String, Integer> near = new TreeMap<>();
        int elsewhere = 0;
        Strength ours = new Strength();
        Strength enemies = new Strength();
        List<Point> land = ownLand(w);
        Map<String, Map<String, Integer>> moods = new LinkedHashMap<>();
        List.of("angry", "unhappy", "close").forEach(group -> moods.put(group, new LinkedHashMap<>()));
        for (EntityId id : w.creatures()) {
            CreatureComponent creature = w.entityData().getComponent(id, CreatureComponent.class);
            Creature type = w.level().getCreature(creature.creatureId);
            String name = type == null ? String.valueOf(creature.creatureId) : type.getName();
            short owner = w.ownerOf(id);
            if (!alive(w, id)) {
                continue;
            }
            if (owner == LevelWorld.KEEPER) {
                Kind kind = (creature.worker ? imps : fighters).computeIfAbsent(name, k -> new Kind());
                kind.n++;
                CreatureExperience experience = w.entityData().getComponent(id, CreatureExperience.class);
                kind.levels.merge(experience == null ? 1 : experience.level, 1, Integer::sum);
                String doing = doing(w, id);
                kind.doing.merge(doing, 1, Integer::sum);
                if (unhappy(w, id)) {
                    kind.doing.merge("unhappy", 1, Integer::sum);
                }
                count(Satisfaction.of(w, id), moods);
                if (Vigil.fighter(w, id) && !doing.equals("unconscious") && !doing.equals("captive")) {
                    ours.add(w, id);
                }
            } else if (Vigil.enemy(owner)) {
                Point tile = w.tileOf(id);
                if (tile == null || !vigil.sees(tile) || !Vigil.active(w, id)) {
                    continue;
                }
                if (land.stream().anyMatch(p -> Vigil.distance(p, tile) <= NEAR)) {
                    near.merge(name + " (p" + owner + ")", 1, Integer::sum);
                } else {
                    elsewhere++;
                }
                if (Vigil.fighter(w, id)) {
                    enemies.add(w, id);
                }
            }
        }
        putKinds(result, "creatures", fighters);
        moods.values().removeIf(Map::isEmpty);
        if (!moods.isEmpty()) {
            result.put("satisfaction", moods);
        }
        putKinds(result, "imps", imps);
        int unreachable = imps.isEmpty() ? 0 : LevelTaskTools.unreachable(w, LevelWorld.KEEPER, MAX_TASKS);
        if (unreachable > 0) {
            result.put("unreachableTasks", unreachable);
        }
        Map<String, Object> seen = new LinkedHashMap<>();
        if (!near.isEmpty()) {
            seen.put("near", near);
        }
        if (elsewhere > 0) {
            seen.put("elsewhere", elsewhere);
        }
        if (!seen.isEmpty()) {
            result.put("enemies", seen);
        }
        Map<String, Object> strength = new LinkedHashMap<>();
        if (ours.n > 0) {
            strength.put("ourFighters", ours.describe());
        }
        if (enemies.n > 0) {
            strength.put("knownEnemies", enemies.describe());
        }
        if (!strength.isEmpty()) {
            result.put("strength", strength);
        }
    }

    /** Counts a fighter that is not content, by its state and by each reason that put it there */
    private static void count(Satisfaction satisfaction, Map<String, Map<String, Integer>> into) {
        if (satisfaction == null || satisfaction.content()) {
            return;
        }
        Map<String, Integer> group = into.get(satisfaction.close() ? "close" : satisfaction.word());
        group.merge("n", 1, Integer::sum);
        int from = satisfaction.close() ? Satisfaction.CLOSE_PERCENT : 100;
        satisfaction.anger().forEach((reason, percent) -> {
            if (percent >= from) {
                group.merge(reason, 1, Integer::sum);
            }
        });
    }

    /**
     * The enemies the keeper sees within {@code distance} tiles of a place, as level_summary counts enemies, by type
     * and owner: {@code {type, owner, count, distance}} with the distance of the nearest. Read inside the source's read
     */
    static List<Map<String, Object>> enemiesWithin(WorldSource w, Vigil vigil, Point place, int distance) {
        Map<String, Map<String, Object>> found = new TreeMap<>();
        for (EntityId id : w.creatures()) {
            short owner = w.ownerOf(id);
            Point tile = w.tileOf(id);
            if (!Vigil.enemy(owner) || tile == null || Vigil.distance(tile, place) > distance || !vigil.sees(tile)
                    || !Vigil.active(w, id)) {
                continue;
            }
            Creature type = w.level().getCreature(w.entityData().getComponent(id, CreatureComponent.class).creatureId);
            String name = type == null ? "unknown" : type.getName();
            Map<String, Object> entry = found.computeIfAbsent(name + " " + owner, k -> {
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("type", name);
                result.put("owner", owner);
                result.put("count", 0);
                result.put("distance", Integer.MAX_VALUE);
                return result;
            });
            entry.put("count", (Integer) entry.get("count") + 1);
            entry.put("distance", Math.min((Integer) entry.get("distance"), Vigil.distance(tile, place)));
        }
        return List.copyOf(found.values());
    }

    private static void putKinds(Map<String, Object> result, String key, Map<String, Kind> kinds) {
        if (kinds.isEmpty()) {
            return;
        }
        Map<String, Object> all = new LinkedHashMap<>();
        kinds.forEach((name, kind) -> {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("n", kind.n);
            entry.put("levels", String.join(" ", kind.levels.entrySet().stream().map(e -> e.getKey() + "x" + e.getValue()).toList()));
            entry.putAll(kind.doing);
            all.put(name, entry);
        });
        result.put(key, all);
    }

    private static List<Point> ownLand(WorldSource w) {
        List<Point> result = new ArrayList<>();
        for (int y = 0; y < w.height(); y++) {
            for (int x = 0; x < w.width(); x++) {
                if (w.map().getMapData().getTile(x, y).getOwnerId() == LevelWorld.KEEPER) {
                    result.add(new Point(x, y));
                }
            }
        }
        return result;
    }

    private static void rooms(WorldSource w, Map<String, Object> result) {
        Map<String, List<Integer>> rooms = new TreeMap<>();
        Map<String, List<String>> roomUse = new TreeMap<>();
        Set<String> counted = new HashSet<>();
        List<IRoomController> all = new ArrayList<>(w.map().getRoomControllers());
        // Big rooms first, rooms of one size by id, so the two lists stay in step
        all.sort(Comparator.comparingInt((IRoomController room) -> room.getRoomInstance().getCoordinates().size()).reversed()
                .thenComparingLong(room -> room.getRoomInstance().getCoordinates().isEmpty() ? -1 : WorldTools.roomId(w.map(), room)));
        List<Map<String, Object>> prisons = new ArrayList<>();
        for (IRoomController room : all) {
            List<Point> tiles = List.copyOf(room.getRoomInstance().getCoordinates());
            if (!room.getRoomInstance().isDestroyed() && !tiles.isEmpty()
                    && w.map().getMapData().getTile(tiles.get(0)).getOwnerId() == LevelWorld.KEEPER) {
                rooms.computeIfAbsent(room.getRoom().getName(), k -> new ArrayList<>()).add(tiles.size());
                Map<String, Object> use = WorldTools.use(room);
                if (!use.isEmpty()) {
                    counted.add(room.getRoom().getName());
                }
                roomUse.computeIfAbsent(room.getRoom().getName(), k -> new ArrayList<>()).add(use.isEmpty() ? "-"
                        : String.join(", ", use.entrySet().stream().map(e -> e.getKey() + " " + e.getValue()).toList()));
                Map<String, Object> prison = WorldTools.map("id", WorldTools.roomId(w.map(), room), "tiles", tiles.size());
                WorldTools.putPrisonState(prison, room);
                if (prison.containsKey("open")) {
                    prisons.add(prison);
                }
            }
        }
        if (!rooms.isEmpty()) {
            result.put("rooms", rooms);
        }
        roomUse.keySet().retainAll(counted);
        if (!roomUse.isEmpty()) {
            result.put("roomUse", roomUse);
        }
        if (!prisons.isEmpty()) {
            prisons.sort(Comparator.comparingLong(prison -> (long) prison.get("id")));
            result.put("prisons", prisons);
        }
    }

    private static void events(WorldSource w, Vigil vigil, Map<String, Object> result) {
        List<LevelWorld.Event> events = w.events(vigil.summaryEvent, TOLD);
        vigil.summaryEvent = w.lastEvent();
        if (events.isEmpty()) {
            return;
        }
        int skipped = Math.max(0, events.size() - MAX_EVENTS);
        result.put("events", events.stream().skip(skipped).map(e -> {
            String text = e.text().length() > MAX_EVENT_TEXT ? e.text().substring(0, MAX_EVENT_TEXT - 1) + "…" : e.text();
            return text.startsWith(e.type()) ? text : e.type() + ": " + text;
        }).toList());
        if (skipped > 0) {
            result.put("more", skipped);
        }
    }
}
