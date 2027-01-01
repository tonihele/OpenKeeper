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

import com.badlogic.gdx.ai.pfa.GraphPath;
import com.jme3.math.FastMath;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.filter.FieldFilter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureSpell;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Frozen;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Mana;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.PossessedMovement;
import toniarts.openkeeper.game.component.RemotePossession;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.utils.Point;

/**
 * One creature that the MCP possesses, from the cast to the release, with the command it works on. It is a
 * {@link KeeperOrder}: it runs on the thread of the game logic, one step each tick, and steers the creature with the
 * same methods as the client of a player ({@code setPossessedMovement}, {@code setPossessedAttack}).
 * <p>
 * Nobody watches it between two calls of the agent, so it gives the creature back to its own AI (which fights or
 * flees) when its health falls below a limit, when it is attacked without a command, and when no command comes for
 * a while.
 */
final class Possession extends KeeperOrder {

    static final int DEFAULT_MIN_HEALTH = 30;
    static final int DEFAULT_IDLE_SECONDS = 60;
    /** Game seconds the Possession spell may take to reach its creature */
    private static final double CAST_SECONDS = 5;
    /** Game seconds without coming closer after which a way counts as blocked */
    private static final double STUCK_SECONDS = 2;
    /** A tile is reached when the creature is this close to its middle */
    private static final float REACHED = 0.1f;
    /** The melee of a possessed creature hits what is on the tiles around it */
    private static final float MELEE_DISTANCE = 1f;
    /** A possessed spell aims at creatures closer than this, as the game does (0x515520) */
    static final float SPELL_REACH_SQUARED = 91;

    /** What a command is asked to do each tick */
    abstract class Command {

        final String kind;
        /** Why it ended, {@code null} while it runs */
        String result;

        Command(String kind) {
            this.kind = kind;
        }

        /** One tick, returns why it has ended or {@code null} */
        abstract String run();

        void describe(Map<String, Object> entry) {
        }
    }

    final EntityId id;
    private final boolean free;
    private final String type;
    private int minHealth;
    private int idleSeconds;
    private boolean cast;
    private boolean held;
    private int drain;
    private int lastHealth;
    private double idleSince;
    private Command command;
    private Command last;

    Possession(WorldSource world, EntityId id, boolean free, int minHealth, int idleSeconds) {
        super(world);
        this.id = id;
        this.free = free;
        this.type = typeName(id);
        this.minHealth = minHealth;
        this.idleSeconds = idleSeconds;
    }

    boolean held() {
        return held && !done();
    }

    boolean running(Command which) {
        return !done() && command == which;
    }

    // ---------------------------------------------------------------- the ticks
    @Override
    protected void step() {
        if (!cast) {
            cast = true;
            String refusal = possess();
            if (refusal != null) {
                finish(refusal);
            }
            return;
        }
        EntityData data = world.entityData();
        Health health = health(id);
        if (health == null || data.getComponent(id, Death.class) != null) {
            finish("dead");
            return;
        }
        if (data.getComponent(id, Unconscious.class) != null) {
            finish("unconscious");
            return;
        }
        if (world.inHand(id)) {
            finish("taken into the hand");
            return;
        }
        Possessed possessed = data.getComponent(id, Possessed.class);
        if (!held) {
            if (possessed != null) {
                begin(possessed);
            } else if (seconds() > CAST_SECONDS) {
                finish("the Possession spell did not take hold");
            }
            return;
        }
        if (possessed == null) {
            finish(freeMana() < drain ? "no mana" : "released by the game");
            return;
        }
        if (health.health * 100 < health.maxHealth * minHealth) {
            finish("low health (" + health.health * 100 / health.maxHealth + " % of " + minHealth + " %)");
            return;
        }
        if (command == null) {
            if (health.health < lastHealth || isAttacked()) {
                finish("attacked while idle");
            } else if (world.time() - idleSince >= idleSeconds) {
                finish("no command for " + idleSeconds + " game seconds");
            }
        } else {
            String result = command.run();
            if (result != null) {
                end(result);
            }
        }
        lastHealth = health.health;
    }

    private void begin(Possessed possessed) {
        held = true;
        idleSince = world.time();
        lastHealth = health(id).health;
        drain = possessed.manaDrain;
        if (free && drain != 0) {

            // Give the creature its mana flow back and drain nothing
            EntityData data = world.entityData();
            Mana mana = data.getComponent(id, Mana.class);
            int generation = (mana != null ? mana.manaGeneration : 0) + drain;
            if (generation == 0) {
                data.removeComponent(id, Mana.class);
            } else {
                data.setComponent(id, new Mana(generation));
            }
            data.setComponent(id, new Possessed(0, possessed.manaCheckTime));
            drain = 0;
        }
    }

    /** Casts Possession, {@code null} if it was cast */
    private String possess() {
        KeeperSpell spell = possessionSpell(world);
        if (spell == null || availableSpell(spell.getKeeperSpellId()) == null) {
            return "the Possession spell is not available to the keeper (it is not researched)";
        }
        EntityData data = world.entityData();
        data.setComponent(id, new RemotePossession());
        if (!free) {
            return cast(spell, id);
        }
        Point tile = world.tileOf(id);
        Keeper keeper = world.game().getLevelInfo().getPlayer(LevelWorld.KEEPER);
        IMapTileInformation mapTile = tile == null ? null : world.map().getMapData().getTile(tile);
        if (mapTile == null || !controller().isCastValid(spell, id, mapTile, keeper, 0)) {
            return "the game's rules refuse Possession on this creature";
        }
        world.creatureController(id).setPossession(true);
        return null;
    }

    static KeeperSpell possessionSpell(WorldSource world) {
        return world.level().getKeeperSpells().stream()
                .filter(s -> s.getTargetRule() == KeeperSpell.TargetRule.POSESSION).findFirst().orElse(null);
    }

    /** An enemy has chosen the creature as its target */
    private boolean isAttacked() {
        Keeper keeper = world.game().getLevelInfo().getPlayer(LevelWorld.KEEPER);
        EntityData data = world.entityData();
        return data.findEntities(new FieldFilter<>(AttackTarget.class, "entityId", id), AttackTarget.class).stream()
                .anyMatch(a -> keeper.isEnemy(world.ownerOf(a)) && data.getComponent(a, Death.class) == null
                && data.getComponent(a, Unconscious.class) == null);
    }

    /** Ends the possession: the creature gets its own AI back */
    @Override
    void finish(String why) {
        if (done()) {
            return;
        }
        if (command != null) {
            end(why);
        }
        super.finish(why);
        EntityData data = world.entityData();
        if (data.getComponent(id, RemotePossession.class) == null) {
            return;
        }
        if (data.getComponent(id, Possessed.class) == null) {
            data.removeComponent(id, RemotePossession.class);
            return;
        }
        world.creatureController(id).setPossession(false);

        // The game wakes it up as if it were well, a creature that can't act must not get an idle AI
        if (data.getComponent(id, Unconscious.class) != null) {
            CreatureAi ai = data.getComponent(id, CreatureAi.class);
            if (ai != null) {
                data.setComponent(id, new CreatureAi(world.game().getGameTimer().getGameTime(), CreatureState.UNCONSCIOUS, ai.creatureId));
            }
        } else if (data.getComponent(id, Death.class) != null || world.inHand(id)) {
            data.removeComponent(id, CreatureAi.class);
        }
    }

    // ---------------------------------------------------------------- commands
    /** Sets the limits of a command and makes it the one that runs, the one before is replaced */
    void command(Command next, Integer minHealth, Integer idleSeconds) {
        if (minHealth != null) {
            this.minHealth = minHealth;
        }
        if (idleSeconds != null) {
            this.idleSeconds = idleSeconds;
        }
        if (command != null) {
            end("replaced");
        }
        stopCreature();
        command = next;
    }

    int minHealth() {
        return minHealth;
    }

    private void end(String result) {
        command.result = result;
        last = command;
        command = null;
        idleSince = world.time();
        if (world.entityData().getComponent(id, Possessed.class) != null) {
            stopCreature();
        }
    }

    private void stopCreature() {
        ICreatureController creature = world.creatureController(id);
        Position position = position(id);
        Possessed possessed = world.entityData().getComponent(id, Possessed.class);
        if (position == null || possessed == null) {
            return;
        }
        creature.setPossessedMovement(new Vector2f(), position.rotation, 0, PossessedMovement.SPEED_WALK);
        if (possessed.attackHeld) {
            creature.setPossessedAttack(false, possessed.attackSpell);
        }
    }

    private Position position(EntityId entity) {
        return world.entityData().getComponent(entity, Position.class);
    }

    private static float angle(float dx, float dz) {
        return FastMath.atan2(dx, dz);
    }

    /** Turns the creature to a spot and looks up or down to it */
    private void face(Vector3f target, boolean withPitch) {
        Position position = position(id);
        float dx = target.x - position.position.x;
        float dz = target.z - position.position.z;
        float flat = FastMath.sqrt(dx * dx + dz * dz);
        float rotation = flat == 0 ? position.rotation : angle(dx, dz);
        float pitch = withPitch ? FastMath.atan2(target.y - position.position.y, flat) : 0;
        world.creatureController(id).setPossessedMovement(new Vector2f(), rotation, pitch, PossessedMovement.SPEED_WALK);
    }

    /** Sets the movement towards a spot for this tick, never past it */
    private void drive(float x, float z, byte speed) {
        Position position = position(id);
        float dx = x - position.position.x;
        float dz = z - position.position.z;
        float distance = FastMath.sqrt(dx * dx + dz * dz);
        ICreatureController creature = world.creatureController(id);
        creature.setPossessedMovement(new Vector2f(dx, dz), angle(dx, dz), 0, speed);
        PossessedMovement movement = world.entityData().getComponent(id, PossessedMovement.class);
        float most = distance * world.ticksPerSecond();
        if (movement != null && movement.speed > most) {
            world.entityData().setComponent(id, new PossessedMovement(movement.direction, movement.rotation, movement.pitch, most));
        }
    }

    private float distanceTo(float x, float z) {
        Position position = position(id);
        float dx = x - position.position.x;
        float dz = z - position.position.z;
        return FastMath.sqrt(dx * dx + dz * dz);
    }

    private boolean passable(Point from, Point to) {
        var tiles = world.map().getMapData();
        return tiles.getTile(to) != null && world.creatureController(id).getCost(tiles.getTile(from),
                tiles.getTile(to), world.map(), world.game().getEntityLookupService()) != null;
    }

    /**
     * The way of the game's path finding from the creature's tile, {@code null} if there is none. Diagonal steps go
     * round the corner that can be walked, so that the body does not catch on it
     */
    List<Point> findWay(Point goal) {
        Point start = world.tileOf(id);
        GraphPath<IMapTileInformation> path = world.game().getNavigationService()
                .findPath(start, goal, world.creatureController(id));
        if (path == null) {
            return null;
        }
        List<Point> way = new ArrayList<>();
        way.add(start);
        for (IMapTileInformation tile : path) {
            Point next = tile.getLocation();
            Point before = way.getLast();
            if (next.equals(before)) {
                continue;
            }
            if (next.x != before.x && next.y != before.y) {
                Point corner = new Point(next.x, before.y);
                if (!passable(before, corner) || !passable(corner, next)) {
                    corner = new Point(before.x, next.y);
                }
                way.add(corner);
            }
            way.add(next);
        }
        return way.getLast().equals(goal) ? way : null;
    }

    /** Walks a list of tiles that touch each other, from the middle of one to the middle of the next */
    private final class Walker {

        private final List<Point> way;
        private final byte speed;
        private int next;
        private float best = Float.MAX_VALUE;
        private int stuck;

        Walker(List<Point> way, byte speed) {
            this.way = way;
            this.speed = speed;
        }

        int left() {
            return way.size() - next;
        }

        /** One tick, {@code null} while it walks, "arrived" or what is in the way */
        String run() {
            while (next < way.size() && distanceTo(way.get(next).x, way.get(next).y) <= REACHED) {
                next++;
                best = Float.MAX_VALUE;
                stuck = 0;
            }
            if (next >= way.size()) {
                return "arrived";
            }
            Point tile = way.get(next);
            Point from = next > 0 ? way.get(next - 1) : world.tileOf(id);
            if (!tile.equals(from) && !tile.equals(world.tileOf(id)) && !passable(from, tile)) {
                return blocked(tile);
            }
            float distance = distanceTo(tile.x, tile.y);
            if (distance < best - 0.02f || world.entityData().getComponent(id, Frozen.class) != null) {
                best = Math.min(best, distance);
                stuck = 0;
            } else if (++stuck > STUCK_SECONDS * world.ticksPerSecond()) {
                return blocked(tile);
            }
            drive(tile.x, tile.y, speed);
            return null;
        }

        private String blocked(Point tile) {
            return "blocked at [" + tile.x + ", " + tile.y + "]";
        }
    }

    /** Walks to a tile by the path finding (with a new search when something is in the way), or the given chain */
    final class Walk extends Command {

        private final Point goal;
        private final byte speed;
        private final boolean search;
        private Walker walker;
        private int searches;

        Walk(List<Point> way, byte speed, boolean search) {
            super("walk");
            this.goal = way.getLast();
            this.speed = speed;
            this.search = search;
            this.walker = new Walker(way, speed);
        }

        @Override
        String run() {
            String state = walker.run();
            if (state != null && search && !state.equals("arrived") && searches++ < 3) {
                List<Point> way = findWay(goal);
                if (way != null) {
                    walker = new Walker(way, speed);
                    return null;
                }
            }
            return state;
        }

        @Override
        void describe(Map<String, Object> entry) {
            entry.put("to", List.of(goal.x, goal.y));
            entry.put("tilesLeft", walker.left());
        }
    }

    /** Follows a creature and hits it with the melee attack until it is defeated */
    final class Fight extends Command {

        private final EntityId target;
        private final double until;
        private final int healthBefore;
        private Walker walker;
        private Point walkingTo;
        private int searches;

        Fight(EntityId target, int maxSeconds) {
            super("attack");
            this.target = target;
            this.until = world.time() + maxSeconds;
            this.healthBefore = health(target).health;
        }

        @Override
        String run() {
            EntityData data = world.entityData();
            Health health = health(target);
            if (health == null || data.getComponent(target, Death.class) != null) {
                return "defeated";
            }
            if (data.getComponent(target, Unconscious.class) != null) {
                return "defeated (knocked out)";
            }
            Position there = position(target);
            if (there == null || world.inHand(target)) {
                return "the target is gone";
            }
            if (world.time() >= until) {
                return "time limit";
            }
            ICreatureController creature = world.creatureController(id);
            Possessed possessed = data.getComponent(id, Possessed.class);
            if (distanceTo(there.position.x, there.position.z) <= MELEE_DISTANCE) {
                walker = null;
                searches = 0;
                face(there.position, false);
                if (!possessed.attackHeld) {
                    creature.setPossessedAttack(true, 0);
                }
                return null;
            }
            if (possessed.attackHeld) {
                creature.setPossessedAttack(false, 0);
            }
            Point tile = world.tileOf(target);
            if (walker == null || !tile.equals(walkingTo)) {
                List<Point> way = findWay(tile);
                if (way == null) {
                    return "unreachable";
                }
                walkingTo = tile;
                walker = new Walker(way, PossessedMovement.SPEED_RUN);
            }
            String state = walker.run();
            if (state == null) {
                return null;
            }
            if (state.equals("arrived")) {
                drive(there.position.x, there.position.z, PossessedMovement.SPEED_RUN);
                return null;
            }
            walker = null;
            return searches++ < 3 ? null : state;
        }

        @Override
        void describe(Map<String, Object> entry) {
            entry.put("target", target.getId());
            entry.put("targetHealthBefore", healthBefore);
            Health health = health(target);
            entry.put("targetHealth", health == null ? 0 : health.health);
        }
    }

    /** Turns to a creature or tile and casts a spell of the creature once */
    final class Cast extends Command {

        private final int spell;
        private final String name;
        private final EntityId target;
        private final Point tile;
        private int stage;
        private double pressed;

        Cast(int spell, String name, EntityId target, Point tile) {
            super("cast");
            this.spell = spell;
            this.name = name;
            this.target = target;
            this.tile = tile;
        }

        @Override
        String run() {
            ICreatureController creature = world.creatureController(id);
            if (stage < 2) {
                Vector3f at = null;
                if (target != null && !target.equals(id)) {
                    Position there = position(target);
                    if (there == null) {
                        return "the target is gone";
                    }
                    at = there.position;
                } else if (tile != null) {
                    at = new Vector3f(tile.x, position(id).position.y, tile.y);
                }
                if (stage == 0) {

                    // The turn takes effect with the movement of this tick, the cast comes on the next
                    if (at != null) {
                        face(at, target != null);
                    }
                    stage = 1;
                    return null;
                }
                pressed = world.game().getGameTimer().getGameTime();
                creature.setPossessedAttack(true, spell);
                stage = 2;
                return null;
            }
            CreatureSpell entity = spellEntity(spell);
            if (entity != null && entity.attactStartTime != null && entity.attactStartTime >= pressed) {
                return "cast";
            }
            return ++stage > 4 ? "the spell did not fire" : null;
        }

        @Override
        void describe(Map<String, Object> entry) {
            entry.put("spell", name);
        }
    }

    /** The creature's spell {@code n} (1 to 3) with its recharge, {@code null} if it has none */
    CreatureSpell spellEntity(int n) {
        var creature = type(id);
        var spells = world.entityData().getComponent(id, toniarts.openkeeper.game.component.CreatureSpells.class);
        if (creature == null || spells == null || n < 1 || n > creature.getSpells().size()) {
            return null;
        }
        short spellId = creature.getSpells().get(n - 1).getCreatureSpellId();
        return spells.creatureSpells.stream().map(e -> world.entityData().getComponent(e, CreatureSpell.class))
                .filter(s -> s != null && s.creatureSpellId == spellId).findFirst().orElse(null);
    }

    /** The spells the creature has at its level: n, name, whom it aims at, range and whether it is ready */
    List<Map<String, Object>> spells() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (int n = 1; n <= 3; n++) {
            CreatureSpell entity = spellEntity(n);
            if (entity == null) {
                continue;
            }
            var spell = world.level().getCreatureSpellById(entity.creatureSpellId);
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("n", n);
            entry.put("name", spell.getName());
            var flags = spell.getFlags();
            entry.put("aims", flags.contains(toniarts.openkeeper.tools.convert.map.CreatureSpell.CreatureSpellFlag.CAST_ON_SELF)
                    || flags.contains(toniarts.openkeeper.tools.convert.map.CreatureSpell.CreatureSpellFlag.IMP_TELEPORT) ? "self"
                    : flags.contains(toniarts.openkeeper.tools.convert.map.CreatureSpell.CreatureSpellFlag.CREATURE) ? "own" : "enemy");
            entry.put("range", entity.range);
            entry.put("ready", world.creatureController(id).isPossessedSpellReady(n));
            result.add(entry);
        }
        return result;
    }

    // ---------------------------------------------------------------- report
    @Override
    Map<String, Object> report() {
        Map<String, Object> answer = new LinkedHashMap<>();
        answer.put("id", id.getId());
        answer.put("type", type);
        answer.put("state", done() ? "released" : held ? "possessed" : "casting");
        if (done()) {
            answer.put("reason", progress().get("stopped"));
        }
        Health health = health(id);
        if (health != null) {
            answer.put("health", health.health);
            answer.put("maxHealth", health.maxHealth);
        }
        Point tile = world.tileOf(id);
        if (tile != null) {
            answer.put("tile", List.of(tile.x, tile.y));
        }
        if (command != null) {
            answer.put("command", describe(command));
        }
        if (last != null) {
            answer.put("lastCommand", describe(last));
        }
        answer.put("mana", freeMana());
        if (!done()) {
            answer.put("manaPerSecond", drain);
            answer.put("minHealth", minHealth);
            answer.put("idleSeconds", idleSeconds);
            if (held) {
                answer.put("spells", spells());
            }
        }
        answer.put("castCost", manaSpent());
        return answer;
    }

    private Map<String, Object> describe(Command which) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("kind", which.kind);
        if (which.result != null) {
            entry.put("result", which.result);
        }
        which.describe(entry);
        return entry;
    }
}
