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
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Frozen;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.PossessedMovement;
import toniarts.openkeeper.game.component.RemotePossession;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.tools.convert.map.CreatureSpell.CreatureSpellFlag;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.utils.Point;

/**
 * The tools that possess a creature of the keeper and steer it: level_possess, level_release, level_possessed and
 * the commands level_possessed_walk, _attack and _cast. The work is done on the game thread by a
 * {@link Possession}. Two limits can only be loosened when the server or game starts, by the system properties
 * {@value #FREE_PROPERTY} and {@value #MANY_PROPERTY}; no tool changes them.
 */
final class LevelPossessionTools {

    /** Possession costs no mana: neither the cast nor the drain */
    static final String FREE_PROPERTY = "mcpWorld.possessionFree";
    /** More than one creature can be possessed at once */
    static final String MANY_PROPERTY = "mcpWorld.possessionMany";

    static final int DEFAULT_POSSESS_WAIT = 5;
    static final int DEFAULT_WAIT = 10;
    static final int MAX_WAIT_SECONDS = 60;
    static final int DEFAULT_ATTACK_SECONDS = 60;
    private static final int MAX_PATH = 200;
    private static final long WAIT_TIMEOUT_MILLIS = 120_000;

    private final Supplier<WorldSource> source;
    private final boolean free;
    private final boolean many;

    LevelPossessionTools(Supplier<WorldSource> source) {
        this.source = source;
        this.free = Boolean.getBoolean(FREE_PROPERTY);
        this.many = Boolean.getBoolean(MANY_PROPERTY);
    }

    private static Map<String, Object> integer(int min, int max, String description) {
        return Map.of("type", "integer", "minimum", min, "maximum", max, "description", description);
    }

    private static Map<String, Object> withLimits(Object... more) {
        Map<String, Object> properties = new LinkedHashMap<>();
        for (int i = 0; i < more.length; i += 2) {
            properties.put((String) more[i], more[i + 1]);
        }
        properties.put("minHealth", integer(0, 100, "Release the creature when its health falls below this percent, default "
                + Possession.DEFAULT_MIN_HEALTH + ", stays until given again"));
        properties.put("idleSeconds", integer(1, 3600, "Release it after this many game seconds without a command, default "
                + Possession.DEFAULT_IDLE_SECONDS + ", stays until given again"));
        properties.putIfAbsent("waitSeconds", integer(0, MAX_WAIT_SECONDS, "Game seconds to wait for the end before answering, "
                + "default " + DEFAULT_WAIT + ", 0 does not wait"));
        return properties;
    }

    private static final Map<String, Object> ID = integer(0, Integer.MAX_VALUE,
            "The possessed creature, only needed when several are possessed");

    static void register(ToolRegistry r) {
        r.tool("level_possess", "Takes over one of your creatures with the game's Possession spell (it must be researched; the cast "
                + "and then mana every second are paid as in the game). Its own AI is off until released. Then steer it with "
                + "level_possessed_walk, _attack and _cast, which run on their own while time runs. It is released by itself (and then "
                + "fights or flees again) when its health falls below minHealth, when it is attacked without a command, after "
                + "idleSeconds without one, without mana, or when it dies. One creature at a time. Returns id, type, state "
                + "(possessed, casting, released with reason), health, tile, mana, manaPerSecond, castCost, spells "
                + "[{n, name, aims (self, own, enemy), range, ready}]",
                withLimits("id", integer(0, Integer.MAX_VALUE, "Your creature"), "waitSeconds", integer(0, MAX_WAIT_SECONDS,
                        "Game seconds to wait for the spell to take hold, default " + DEFAULT_POSSESS_WAIT)),
                List.of("id"), ToolRegistry.LEVEL, env -> env.possessions()::possess);
        r.tool("level_possessed", "The possessed creatures and the released ones, with the fields of level_possess, the running "
                + "command and lastCommand {kind, result}. waitSeconds lets time run until the command ends",
                Map.of("id", ID, "waitSeconds", integer(0, MAX_WAIT_SECONDS, "Game seconds to wait for the command to end, default 0")),
                List.of(), ToolRegistry.LEVEL, env -> env.possessions()::status);
        r.tool("level_release", "Gives the possessed creature back to its own AI. Without id all of them",
                Map.of("id", ID), List.of(), ToolRegistry.LEVEL, env -> env.possessions()::release);
        r.tool("level_possessed_walk", "Walks the possessed creature. Give x, y for a way of the game's path finding, or path "
                + "[[x,y], ...] to walk exactly these tiles, each next to the one before (no diagonals), the first one next to the "
                + "creature or its own. A blocked tile of the path ends the command with 'blocked at', without a way round. "
                + "Ends with arrived, blocked at, or why it was released",
                withLimits("id", ID, "x", integer(0, 4096, "Goal column"), "y", integer(0, 4096, "Goal row"),
                        "path", Map.of("type", "array", "items", Map.of("type", "array"), "description", "Tiles [x,y] in order"),
                        "speed", Map.of("type", "string", "enum", List.of("run", "walk", "creep"), "description", "Default run")),
                List.of(), ToolRegistry.LEVEL, env -> env.possessions()::walk);
        r.tool("level_possessed_attack", "The possessed creature follows an enemy creature and hits it in melee until it is dead or "
                + "knocked out. Ends with defeated, unreachable, blocked at, time limit, or why it was released",
                withLimits("id", ID, "target", integer(0, Integer.MAX_VALUE, "The creature to attack"),
                        "maxSeconds", integer(1, 600, "Give up after these game seconds, default " + DEFAULT_ATTACK_SECONDS)),
                List.of("target"), ToolRegistry.LEVEL, env -> env.possessions()::attack);
        r.tool("level_possessed_cast", "The possessed creature turns to the target and casts one of its own spells once (see "
                + "spells of level_possess; its spells cost no mana, they recharge). target is a creature (own or enemy as the "
                + "spell aims), or x, y is a tile: the spell then flies that way. Spells that aim at self need neither, like the Imp's teleport "
                + "to your Dungeon Heart. It does "
                + "not walk into range. Refused when recharging, out of range or out of sight",
                withLimits("id", ID, "spell", Map.of("type", List.of("string", "integer"), "description", "Name or number (1 to 3)"),
                        "target", integer(0, Integer.MAX_VALUE, "The creature"),
                        "x", integer(0, 4096, "Tile column"), "y", integer(0, 4096, "Tile row")),
                List.of("spell"), ToolRegistry.LEVEL, env -> env.possessions()::cast);
    }

    // ---------------------------------------------------------------- the tools
    private Object possess(ToolArgs args) {
        WorldSource w = acting();
        EntityId id = new EntityId(args.integer("id", 0, Integer.MAX_VALUE));
        int minHealth = (int) args.integer("minHealth", 0, 100, Possession.DEFAULT_MIN_HEALTH);
        int idle = (int) args.integer("idleSeconds", 1, 3600, Possession.DEFAULT_IDLE_SECONDS);
        int wait = (int) args.integer("waitSeconds", 0, MAX_WAIT_SECONDS, DEFAULT_POSSESS_WAIT);
        Possession[] made = new Possession[1];
        refuse(w.read(() -> {
            String refusal = canPossess(w, id, minHealth);
            if (refusal == null) {
                made[0] = new Possession(w, id, free, minHealth, idle);
                w.steering().creatures.put(id, made[0]);
            }
            return refusal;
        }));
        Possession possession = made[0];
        w.eachTick(possession::tick);
        wait(w, wait, () -> possession.done() || possession.held());
        Map<String, Object> answer = w.read(possession::report);
        if (possession.done()) {
            throw new ToolException("Refused: " + answer.get("reason"));
        }
        return answer;
    }

    private String canPossess(WorldSource w, EntityId id, int minHealth) {
        EntityData data = w.entityData();
        if (data.getComponent(id, CreatureComponent.class) == null) {
            return "no creature with id " + id.getId() + ", see level_creatures";
        }
        if (w.ownerOf(id) != LevelWorld.KEEPER) {
            return "creature " + id.getId() + " is not yours";
        }
        Health health = data.getComponent(id, Health.class);
        if (health == null || data.getComponent(id, Death.class) != null || data.getComponent(id, Unconscious.class) != null) {
            return "it is dead or knocked out";
        }
        if (data.getComponent(id, CreatureImprisoned.class) != null || data.getComponent(id, CreatureTortured.class) != null) {
            return "it is a prisoner";
        }
        if (w.inHand(id)) {
            return "it is in the hand, drop it first";
        }
        if (health.health * 100 < health.maxHealth * minHealth) {
            return "its health is " + health.health * 100 / health.maxHealth + " %, below minHealth " + minHealth
                    + " %: it would be released at once";
        }
        EntityId players = w.game().getGameWorldController().getCreaturesController().getPossessedCreature(LevelWorld.KEEPER);
        Possession same = w.steering().creatures.get(id);
        if (same != null && !same.done()) {
            return "creature " + id.getId() + " is possessed already";
        }
        if (players != null && data.getComponent(players, RemotePossession.class) == null) {
            return "the player possesses creature " + players.getId();
        }
        if (!many) {
            for (Possession other : w.steering().creatures.values()) {
                if (!other.done()) {
                    return "creature " + other.id.getId() + " is possessed, only one at a time: level_release first";
                }
            }
        }
        return null;
    }

    private Object status(ToolArgs args) {
        WorldSource w = source.get();
        int wait = (int) args.integer("waitSeconds", 0, MAX_WAIT_SECONDS, 0);
        List<Possession> chosen = w.read(() -> {
            if (args.has("id")) {
                return List.of(find(w, args.integer("id", 0, Integer.MAX_VALUE)));
            }
            return new ArrayList<>(w.steering().creatures.values());
        });
        if (wait > 0) {
            refuse(w.refusal());
            wait(w, wait, () -> chosen.stream().allMatch(p -> p.done() || p.report().get("command") == null));
        }
        return w.read(() -> Map.of("possessed", chosen.stream().map(Possession::report).toList()));
    }

    private Object release(ToolArgs args) {
        WorldSource w = acting();
        List<Possession> chosen = w.read(() -> {
            if (args.has("id")) {
                Possession one = find(w, args.integer("id", 0, Integer.MAX_VALUE));
                if (one.done()) {
                    throw new ToolException("Refused: creature " + one.id.getId() + " was released already ("
                            + one.report().get("reason") + ")");
                }
                return List.of(one);
            }
            List<Possession> all = w.steering().creatures.values().stream().filter(p -> !p.done()).toList();
            if (all.isEmpty()) {
                throw new ToolException("Refused: nothing is possessed");
            }
            return all;
        });

        // On the game thread, like every other change
        boolean[] released = new boolean[1];
        w.eachTick(() -> {
            chosen.forEach(p -> p.finish("released"));
            released[0] = true;
            return false;
        });
        w.advance(1, () -> released[0], WAIT_TIMEOUT_MILLIS);
        return w.read(() -> Map.of("released", chosen.stream().map(Possession::report).toList()));
    }

    private Object walk(ToolArgs args) {
        WorldSource w = acting();
        boolean chain = args.has("path");
        if (chain == (args.has("x") || args.has("y")) || args.has("x") != args.has("y")) {
            throw new ToolException("give the goal as x and y, or the tiles as path");
        }
        String speedName = args.has("speed") ? args.string("speed") : "run";
        byte speed = switch (speedName) {
            case "run" -> PossessedMovement.SPEED_RUN;
            case "walk" -> PossessedMovement.SPEED_WALK;
            case "creep" -> PossessedMovement.SPEED_CREEP;
            default -> throw new ToolException("'speed' must be run, walk or creep, was '" + speedName + "'");
        };
        List<Point> tiles = chain ? tiles(args.value("path")) : null;
        Point goal = chain ? null : new Point((int) args.integer("x", 0, 4096), (int) args.integer("y", 0, 4096));
        return order(w, args, possession -> {
            Point here = w.tileOf(possession.id);
            if (!chain) {
                if (goal.x >= w.width() || goal.y >= w.height()) {
                    throw new ToolException("Refused: the tile is outside the map");
                }
                List<Point> way = possession.findWay(goal);
                if (way == null) {
                    throw new ToolException("Refused: no way to [" + goal.x + ", " + goal.y + "]");
                }
                return possession.new Walk(way, speed, true);
            }
            List<Point> way = new ArrayList<>();
            way.add(here);
            for (Point tile : tiles) {
                Point before = way.getLast();
                int step = Math.abs(tile.x - before.x) + Math.abs(tile.y - before.y);
                if (step == 0 && way.size() == 1) {
                    continue;
                }
                if (step != 1) {
                    throw new ToolException("Refused: [" + tile.x + ", " + tile.y + "] is not next to [" + before.x + ", "
                            + before.y + "]" + (way.size() == 1 ? ", where the creature stands" : ""));
                }
                way.add(tile);
            }
            return possession.new Walk(way, speed, false);
        });
    }

    private static List<Point> tiles(Object value) {
        if (value instanceof List<?> list && !list.isEmpty() && list.size() <= MAX_PATH) {
            List<Point> result = new ArrayList<>();
            for (Object entry : list) {
                if (entry instanceof List<?> pair && pair.size() == 2 && pair.get(0) instanceof Number x
                        && pair.get(1) instanceof Number y) {
                    result.add(new Point(x.intValue(), y.intValue()));
                } else {
                    throw new ToolException("'path' must be a list of [x,y] tiles");
                }
            }
            return result;
        }
        throw new ToolException("'path' must be a list of 1 to " + MAX_PATH + " [x,y] tiles");
    }

    private Object attack(ToolArgs args) {
        WorldSource w = acting();
        EntityId target = new EntityId(args.integer("target", 0, Integer.MAX_VALUE));
        int seconds = (int) args.integer("maxSeconds", 1, 600, DEFAULT_ATTACK_SECONDS);
        return order(w, args, possession -> {
            EntityData data = w.entityData();
            if (data.getComponent(target, CreatureComponent.class) == null) {
                throw new ToolException("Refused: no creature with id " + target.getId());
            }
            if (w.ownerOf(target) == LevelWorld.KEEPER) {
                throw new ToolException("Refused: creature " + target.getId() + " is yours");
            }
            if (data.getComponent(target, Health.class) == null || data.getComponent(target, Death.class) != null
                    || data.getComponent(target, Unconscious.class) != null || w.tileOf(target) == null) {
                throw new ToolException("Refused: the target is dead, knocked out or gone");
            }
            return possession.new Fight(target, seconds);
        });
    }

    private Object cast(ToolArgs args) {
        WorldSource w = acting();
        String wanted = args.text("spell");
        if (args.has("x") != args.has("y") || args.has("target") && args.has("x")) {
            throw new ToolException("give the creature as target, or the tile as x and y");
        }
        EntityId target = args.has("target") ? new EntityId(args.integer("target", 0, Integer.MAX_VALUE)) : null;
        Point tile = args.has("x") ? new Point((int) args.integer("x", 0, 4096), (int) args.integer("y", 0, 4096)) : null;
        return order(w, args, possession -> {
            Map<String, Object> spell = possession.spells().stream()
                    .filter(s -> String.valueOf(s.get("n")).equals(wanted) || LevelActionTools.normalized((String) s.get("name")).equals(LevelActionTools.normalized(wanted)))
                    .findFirst().orElseThrow(() -> new ToolException("Refused: it has no spell '" + wanted + "', it has "
                    + possession.spells().stream().map(s -> s.get("n") + " " + s.get("name")).toList()));
            int n = (int) spell.get("n");
            String name = (String) spell.get("name");
            var entity = possession.spellEntity(n);
            var flags = w.level().getCreatureSpellById(entity.creatureSpellId).getFlags();
            if (flags.contains(CreatureSpellFlag.IMP_HASTE)) {
                throw new ToolException("Refused: " + name + " can't be cast in possession");
            }
            if (w.entityData().getComponent(possession.id, Frozen.class) != null) {
                throw new ToolException("Refused: the creature is frozen");
            }
            if (!(boolean) spell.get("ready")) {
                throw new ToolException("Refused: " + name + " is recharging");
            }
            if (flags.contains(CreatureSpellFlag.CAST_ON_SELF) || flags.contains(CreatureSpellFlag.IMP_TELEPORT)) {
                return possession.new Cast(n, name, possession.id, null);
            }
            if (target == null && tile == null) {
                throw new ToolException("Refused: " + name + " needs a target creature or a tile");
            }
            checkAim(w, possession, name, flags.contains(CreatureSpellFlag.CREATURE), entity.range, target, tile);
            return possession.new Cast(n, name, target, tile);
        });
    }

    /** What the game asks before it aims a possessed spell, and the range of the spell */
    private static void checkAim(WorldSource w, Possession possession, String name, boolean own, float range, EntityId target,
            Point tile) {
        EntityData data = w.entityData();
        Position here = data.getComponent(possession.id, Position.class);
        float x;
        float z;
        if (target != null) {
            Position there = data.getComponent(target, Position.class);
            if (there == null || data.getComponent(target, CreatureComponent.class) == null
                    || data.getComponent(target, Death.class) != null || data.getComponent(target, Unconscious.class) != null) {
                throw new ToolException("Refused: the target is no creature that can be aimed at");
            }
            if (target.equals(possession.id) || (w.ownerOf(target) == LevelWorld.KEEPER) != own) {
                throw new ToolException("Refused: " + name + " aims at " + (own ? "your other creatures" : "enemy creatures"));
            }
            x = there.position.x;
            z = there.position.z;
        } else {
            x = tile.x;
            z = tile.y;
        }
        float dx = x - here.position.x;
        float dz = z - here.position.z;
        float squared = dx * dx + dz * dz;
        if (squared > range * range || target != null && squared >= Possession.SPELL_REACH_SQUARED) {
            throw new ToolException("Refused: out of range, " + Math.round(Math.sqrt(squared)) + " tiles away");
        }
        if (target != null) {
            int steps = (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dz)) / 0.25f);
            Point from = w.tileOf(possession.id);
            Point to = w.tileOf(target);
            for (int i = 1; i < steps; i++) {
                Point between = toniarts.openkeeper.utils.WorldUtils.vectorToPoint(here.position.x + dx * i / steps,
                        here.position.z + dz * i / steps);
                if (!between.equals(from) && !between.equals(to) && w.map().isSolid(between)) {
                    throw new ToolException("Refused: out of sight, a wall is in the way");
                }
            }
        }
    }

    // ---------------------------------------------------------------- helpers
    /** Gives a command to a possessed creature and waits for it */
    private Object order(WorldSource w, ToolArgs args, java.util.function.Function<Possession, Possession.Command> make) {
        Integer minHealth = args.has("minHealth") ? (int) args.integer("minHealth", 0, 100) : null;
        Integer idle = args.has("idleSeconds") ? (int) args.integer("idleSeconds", 1, 3600) : null;
        int wait = (int) args.integer("waitSeconds", 0, MAX_WAIT_SECONDS, DEFAULT_WAIT);
        Possession[] chosen = new Possession[1];
        Possession.Command command = w.read(() -> {
            Possession possession = steered(w, args);
            Health health = w.entityData().getComponent(possession.id, Health.class);
            int limit = minHealth != null ? minHealth : possession.minHealth();
            if (health != null && health.health * 100 < health.maxHealth * limit) {
                throw new ToolException("Refused: its health is " + health.health * 100 / health.maxHealth
                        + " %, below minHealth " + limit + " %: give a lower minHealth");
            }
            Possession.Command next = make.apply(possession);
            possession.command(next, minHealth, idle);
            chosen[0] = possession;
            return next;
        });
        wait(w, wait, () -> !chosen[0].running(command));
        return w.read(chosen[0]::report);
    }

    /** The creature a command goes to */
    private Possession steered(WorldSource w, ToolArgs args) {
        Possession possession;
        if (args.has("id")) {
            possession = find(w, args.integer("id", 0, Integer.MAX_VALUE));
        } else {
            List<Possession> open = w.steering().creatures.values().stream().filter(p -> !p.done()).toList();
            if (open.size() > 1) {
                throw new ToolException("Refused: several creatures are possessed, give id");
            }
            if (open.isEmpty()) {
                String why = w.steering().creatures.values().stream().reduce((a, b) -> b)
                        .map(p -> " (creature " + p.id.getId() + " was released: " + p.report().get("reason") + ")").orElse("");
                throw new ToolException("Refused: nothing is possessed, level_possess first" + why);
            }
            possession = open.getFirst();
        }
        if (possession.done()) {
            throw new ToolException("Refused: creature " + possession.id.getId() + " was released: "
                    + possession.report().get("reason"));
        }
        if (!possession.held()) {
            throw new ToolException("Refused: the Possession spell is still on its way, wait with level_possessed");
        }
        return possession;
    }

    private static Possession find(WorldSource w, long number) {
        Possession possession = w.steering().creatures.get(new EntityId(number));
        if (possession == null) {
            throw new ToolException("Refused: creature " + number + " was not possessed with level_possess");
        }
        return possession;
    }

    private static void wait(WorldSource w, int seconds, BooleanSupplier until) {
        if (seconds > 0) {
            w.advance(Math.round(seconds * (double) w.ticksPerSecond()), until, WAIT_TIMEOUT_MILLIS);
        }
    }

    private static void refuse(String refusal) {
        if (refusal != null) {
            throw new ToolException("Refused: " + refusal);
        }
    }

    private WorldSource acting() {
        WorldSource w = source.get();
        refuse(w.refusal());
        return w;
    }
}
