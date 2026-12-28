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
import java.util.logging.Level;
import java.util.logging.Logger;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.fogofwar.FogOfWarController;

/**
 * Watches a game for the keeper: what it sees through the fog of war, and whether it is attacked at home. level_wait
 * wakes on {@link #check}, level_summary reports {@link #current}, the automatic camera follows the fights. One per
 * game, both the headless world and the running game have one ({@link Watched}). Read inside
 * {@link WorldSource#read}.
 * <p>
 * The attacks at home are: an enemy that attacks the Dungeon Heart (or the heart loses health), a creature, door or
 * trap of the keeper; an enemy that damages or takes a room of the keeper; and enemy fighters on the keeper's land.
 * A creature of the keeper that is attacked on another keeper's land does not count: that is a fight the keeper took
 * there.
 * <p>
 * One fight wakes once. It wakes again when the heart is attacked for the first time in it or has lost another
 * quarter of its health, when something happens more than {@value #PLACE_RADIUS} tiles from where the fight is,
 * when a kind of attacker shows up that was not in it, or {@value #MORE_ATTACKERS} more attackers. It is over after
 * {@value #QUIET_SECONDS} game seconds without any attack; the next one is new.
 */
public final class Vigil {

    /** A source of a game that keeps a {@link Vigil} */
    public interface Watched {

        Vigil vigil();
    }

    static final int PLACE_RADIUS = 8;
    static final int MORE_ATTACKERS = 3;
    static final int QUIET_SECONDS = 30;
    /** How long an attack that was seen counts, so that a blow between two looks is not lost */
    static final double HOLD_SECONDS = 5;
    /** The vision update interval of the game's fog of war, one look updates the creature sight once */
    private static final float SIGHT_STEP = 0.15f;
    private static final Logger LOGGER = Logger.getLogger(Vigil.class.getName());

    /** What is attacked, the most urgent first */
    enum What {
        HEART, CREATURE, ROOM, DOOR, LAND
    }

    /**
     * An attack on the keeper
     *
     * @param what what is attacked
     * @param name the name of it for the answer, such as "creature Imp" or "room Lair"
     * @param target the thing attacked, {@code null} for a room or the land
     * @param tile where
     * @param attackers the enemies that do it
     * @param seen the game time it was last seen
     */
    record Threat(What what, String name, EntityId target, Point tile, List<EntityId> attackers, double seen) {
    }

    /** What the agent was told about the fight that goes on */
    private static final class Fight {

        final Set<EntityId> attackers = new HashSet<>();
        final Set<String> kinds = new HashSet<>();
        final List<Point> places = new ArrayList<>();
        /** The heart's health when it was last reported as attacked, -1 if it was not */
        int heart = -1;

        boolean near(Point p) {
            return places.stream().anyMatch(o -> distance(o, p) <= PLACE_RADIUS);
        }

        void add(Point p) {
            if (places.stream().noneMatch(o -> distance(o, p) <= 3)) {
                places.add(p);
                if (places.size() > 40) {
                    places.remove(0);
                }
            }
        }
    }

    private final WorldSource w;
    private FogOfWarController sight;
    private final Map<String, Threat> threats = new LinkedHashMap<>();
    private final Map<Point, Integer> roomHealth = new HashMap<>();
    private final Map<Point, String> roomNames = new HashMap<>();
    private int heartHealth = -1;
    private Fight fight;
    private double lastThreat;
    private boolean quietSeen;
    private long polled = -1;
    /** The last event level_summary has told */
    long summaryEvent;

    public Vigil(WorldSource w) {
        this.w = w;
    }

    static int distance(Point a, Point b) {
        return Math.max(Math.abs(a.x - b.x), Math.abs(a.y - b.y));
    }

    /** Looks once per logic tick, for the sources to call as time runs. Never throws: watching must not break a game */
    public void poll() {
        try {
            long tick = w.ticks();
            if (tick != polled) {
                polled = tick;
                observe();
            }
        } catch (RuntimeException e) {
            LOGGER.log(Level.WARNING, "Watching the game failed", e);
        }
    }

    /** Whether the keeper sees the tile: it is explored (or shows through the fog), as on the player's screen */
    boolean sees(Point p) {
        return p != null && p.x >= 0 && p.y >= 0 && p.x < w.width() && p.y < w.height() && sight().isVisible(p);
    }

    private FogOfWarController sight() {
        if (sight == null) {
            FogOfWarController controller = new FogOfWarController(w.entityData(), w.level(), w.map().getMapData(), LevelWorld.KEEPER,
                    tiles -> {
                    }, enemy -> {
                    }, centre -> {
                    });
            controller.start();
            controller.seedLevelStart();
            controller.update(SIGHT_STEP);
            sight = controller;
        }
        return sight;
    }

    /** An enemy of the keeper: another player's thing, neutral ones are nobody's enemy until they attack */
    static boolean enemy(short owner) {
        return owner != LevelWorld.KEEPER && owner > 0 && owner != Player.NEUTRAL_PLAYER_ID;
    }

    /** Whether the creature can fight: alive, not knocked out, not held captive and not in the hand */
    static boolean active(WorldSource w, EntityId id) {
        EntityData data = w.entityData();
        return data.getComponent(id, Health.class) != null && data.getComponent(id, Death.class) == null
                && data.getComponent(id, Unconscious.class) == null && data.getComponent(id, CreatureImprisoned.class) == null
                && data.getComponent(id, CreatureTortured.class) == null && !w.inHand(id);
    }

    /**
     * Whether the creature is a fighter: all but the imps. The Dwarf digs like a worker, but it is a hero and fights
     */
    static boolean fighter(WorldSource w, EntityId id) {
        CreatureComponent creature = w.entityData().getComponent(id, CreatureComponent.class);
        if (!creature.worker) {
            return true;
        }
        Creature type = w.level().getCreature(creature.creatureId);
        return type != null && type.getFlags().contains(Creature.CreatureFlag.IS_GOOD);
    }

    /** Updates the sight and the attacks that are going on */
    void observe() {
        sight().update(SIGHT_STEP);
        double now = w.time();
        List<Threat> found = new ArrayList<>();
        attacks(found, now);
        heartDamage(found, now);
        rooms(found, now);
        intruders(found, now);

        for (Threat t : found) {
            threats.put(t.what() + "/" + t.name() + "/" + (t.target() == null ? t.tile().x + "," + t.tile().y : t.target().getId())
                    + (t.what() == What.LAND ? "/" + t.attackers() : ""), t);
        }
        threats.values().removeIf(t -> now - t.seen() >= HOLD_SECONDS);

        if (threats.isEmpty()) {
            quietSeen = true;
            if (fight != null && now - lastThreat >= QUIET_SECONDS) {
                fight = null;
            }
            return;
        }
        // Without a look between, a long gap only makes a new fight when none of the attackers is known
        if (fight != null && now - lastThreat >= QUIET_SECONDS
                && (quietSeen || threats.values().stream().flatMap(t -> t.attackers().stream()).noneMatch(fight.attackers::contains))) {
            fight = null;
        }
        quietSeen = false;
        lastThreat = now;
        if (fight != null) {
            // The area of the fight moves with it
            for (Threat t : threats.values()) {
                if (fight.near(t.tile())) {
                    fight.add(t.tile());
                }
            }
        }
        CameraControl camera = w.camera();
        if (camera != null && !found.isEmpty()) {
            camera.fight(found.stream().min(Comparator.comparing(Threat::what)).orElseThrow().tile());
        }
    }

    private void attacks(List<Threat> found, double now) {
        Map<EntityId, List<EntityId>> byTarget = new LinkedHashMap<>();
        for (Attacks.Pair pair : Attacks.current(w)) {
            if (w.ownerOf(pair.target()) == LevelWorld.KEEPER && w.ownerOf(pair.attacker()) != LevelWorld.KEEPER) {
                byTarget.computeIfAbsent(pair.target(), t -> new ArrayList<>()).add(pair.attacker());
            }
        }
        for (Map.Entry<EntityId, List<EntityId>> e : byTarget.entrySet()) {
            EntityId target = e.getKey();
            Point tile = w.tileOf(target);
            if (tile == null) {
                continue;
            }
            EntityData data = w.entityData();
            if (Attacks.isHeart(w, target)) {
                found.add(new Threat(What.HEART, "heart", target, tile, e.getValue(), now));
            } else if (data.getComponent(target, CreatureComponent.class) != null) {
                if (atHome(tile)) {
                    Map<String, Object> type = new HashMap<>();
                    Attacks.kindAndType(w, target, type);
                    found.add(new Threat(What.CREATURE, "creature " + type.get("type"), target, tile, e.getValue(), now));
                }
            } else if (data.getComponent(target, DoorComponent.class) != null) {
                found.add(new Threat(What.DOOR, "door", target, tile, e.getValue(), now));
            } else if (data.getComponent(target, TrapComponent.class) != null) {
                found.add(new Threat(What.DOOR, "trap", target, tile, e.getValue(), now));
            }
        }
    }

    /** Whether the tile is not another keeper's land */
    private boolean atHome(Point tile) {
        return !enemy(w.map().getMapData().getTile(tile).getOwnerId());
    }

    private void heartDamage(List<Threat> found, double now) {
        EntityId heart = Attacks.heartOf(w, LevelWorld.KEEPER);
        Health health = heart == null ? null : w.entityData().getComponent(heart, Health.class);
        if (health == null) {
            return;
        }
        Point tile = w.tileOf(heart);
        if (heartHealth >= 0 && health.health < heartHealth && tile != null
                && found.stream().noneMatch(t -> t.what() == What.HEART)) {
            found.add(new Threat(What.HEART, "heart", heart, tile, enemiesAround(tile, 3), now));
        }
        heartHealth = health.health;
    }

    /** A room tile that lost health or was taken, with an enemy next to it */
    private void rooms(List<Threat> found, double now) {
        Map<Point, Integer> healthNow = new HashMap<>();
        for (IRoomController room : w.map().getRoomControllers()) {
            if (room.getRoomInstance().isDestroyed()) {
                continue;
            }
            for (Point p : room.getRoomInstance().getCoordinates()) {
                IMapTileInformation tile = w.map().getMapData().getTile(p);
                if (tile.getOwnerId() == LevelWorld.KEEPER) {
                    healthNow.put(p, tile.getHealth());
                    roomNames.put(p, "room " + room.getRoom().getName());
                }
            }
        }
        for (Map.Entry<Point, Integer> was : roomHealth.entrySet()) {
            Point p = was.getKey();
            IMapTileInformation tile = w.map().getMapData().getTile(p);
            boolean taken = enemy(tile.getOwnerId());
            Integer health = healthNow.get(p);
            if (taken || (health != null && health < was.getValue())) {
                List<EntityId> attackers = enemiesAround(p, 2);
                if (taken || !attackers.isEmpty()) {
                    found.add(new Threat(What.ROOM, roomNames.get(p), null, p, attackers, now));
                }
            }
        }
        roomHealth.clear();
        roomHealth.putAll(healthNow);
    }

    private List<EntityId> enemiesAround(Point p, int radius) {
        return w.creatures().stream().filter(c -> enemy(w.ownerOf(c)) && w.tileOf(c) != null
                && distance(w.tileOf(c), p) <= radius && active(w, c)).toList();
    }

    private void intruders(List<Threat> found, double now) {
        for (EntityId id : w.creatures()) {
            Point tile = w.tileOf(id);
            if (!enemy(w.ownerOf(id)) || tile == null || !active(w, id)
                    || !fighter(w, id)
                    || w.map().getMapData().getTile(tile).getOwnerId() != LevelWorld.KEEPER || !sees(tile)) {
                continue;
            }
            found.add(new Threat(What.LAND, "our land", null, tile, List.of(id), now));
        }
    }

    /** The attacks that go on now, the most urgent first */
    List<Threat> current() {
        observe();
        return threats.values().stream().sorted(Comparator.comparing(Threat::what)).toList();
    }

    /**
     * Whether the keeper has to be woken: there is an attack that was not told, see the class
     *
     * @return what to tell, {@code null} if there is nothing new. What is returned counts as told
     */
    Map<String, Object> check() {
        List<Threat> now = current();
        if (now.isEmpty()) {
            return null;
        }
        String why = why(now);
        if (why == null) {
            return null;
        }
        Map<String, Object> result = describe(now);
        result.put("why", why);
        acknowledge(now);
        return result;
    }

    private String why(List<Threat> now) {
        if (fight == null) {
            return "new fight";
        }
        EntityId heart = Attacks.heartOf(w, LevelWorld.KEEPER);
        Health health = heart == null ? null : w.entityData().getComponent(heart, Health.class);
        if (now.stream().anyMatch(t -> t.what() == What.HEART)) {
            if (fight.heart < 0) {
                return "the heart is attacked";
            }
            if (health != null && health.health <= fight.heart - health.maxHealth / 4) {
                return "the heart lost another quarter";
            }
        }
        for (Threat t : now) {
            // Intruders that are known only walk on
            boolean known = t.what() == What.LAND && fight.attackers.containsAll(t.attackers());
            if (!known && !fight.near(t.tile())) {
                return "new place";
            }
        }
        Set<EntityId> unknown = new HashSet<>();
        for (Threat t : now) {
            for (EntityId attacker : t.attackers()) {
                if (!fight.attackers.contains(attacker)) {
                    if (!fight.kinds.contains(kind(attacker))) {
                        return "new kind of attacker";
                    }
                    unknown.add(attacker);
                }
            }
        }
        return unknown.size() >= MORE_ATTACKERS ? "more attackers" : null;
    }

    /** Takes the attacks as told: they wake nobody any more */
    void acknowledge(List<Threat> told) {
        if (told.isEmpty()) {
            return;
        }
        if (fight == null) {
            fight = new Fight();
        }
        for (Threat t : told) {
            fight.add(t.tile());
            for (EntityId attacker : t.attackers()) {
                fight.attackers.add(attacker);
                fight.kinds.add(kind(attacker));
            }
            if (t.what() == What.HEART && t.target() != null) {
                Health health = w.entityData().getComponent(t.target(), Health.class);
                fight.heart = health == null ? 0 : health.health;
            }
        }
    }

    private String kind(EntityId id) {
        CreatureComponent creature = w.entityData().getComponent(id, CreatureComponent.class);
        if (creature == null) {
            return "? of player " + w.ownerOf(id);
        }
        Creature type = w.level().getCreature(creature.creatureId);
        return (type == null ? String.valueOf(creature.creatureId) : type.getName()) + " of player " + w.ownerOf(id);
    }

    /**
     * The essentials of the attacks: {@code where}, {@code attacked [{what, count, tile}]}, {@code attackers
     * [{type, owner, count}]} of the ones the keeper sees, {@code unseen} for the others, {@code heart}
     */
    Map<String, Object> describe(List<Threat> now) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("where", List.of(now.get(0).tile().x, now.get(0).tile().y));
        Map<String, List<Threat>> byName = new LinkedHashMap<>();
        now.forEach(t -> byName.computeIfAbsent(t.name(), n -> new ArrayList<>()).add(t));
        result.put("attacked", byName.entrySet().stream().limit(5).map(e -> {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("what", e.getKey());
            if (e.getValue().size() > 1) {
                entry.put("count", e.getValue().size());
            }
            entry.put("tile", List.of(e.getValue().get(0).tile().x, e.getValue().get(0).tile().y));
            return entry;
        }).toList());
        Map<List<Object>, Integer> attackers = new LinkedHashMap<>();
        int unseen = 0;
        for (EntityId id : now.stream().flatMap(t -> t.attackers().stream()).distinct().toList()) {
            if (sees(w.tileOf(id))) {
                Map<String, Object> type = new HashMap<>();
                Attacks.kindAndType(w, id, type);
                attackers.merge(List.of(String.valueOf(type.get("type")), w.ownerOf(id)), 1, Integer::sum);
            } else {
                unseen++;
            }
        }
        result.put("attackers", attackers.entrySet().stream().map(e -> Map.of("type", e.getKey().get(0),
                "owner", e.getKey().get(1), "count", e.getValue())).toList());
        if (unseen > 0) {
            result.put("unseen", unseen);
        }
        Map<String, Object> heart = new LinkedHashMap<>();
        LevelReadTools.heart(w, heart);
        result.put("heart", heart.get("heartHealth") == null ? "destroyed" : heart.get("heartHealth") + "/" + heart.get("heartMaxHealth"));
        return result;
    }
}
