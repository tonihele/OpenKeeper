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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.CreatureTypePenalty;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.room.ICreatureEntrance;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.logic.CreatureAttraction;
import toniarts.openkeeper.game.logic.CreatureSpawnSystem;
import toniarts.openkeeper.game.logic.PortalCreatureChoice;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Creature.Attraction;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;

/**
 * level_portal_creatures: why the Portal brings no creature. It asks the checks of {@link CreatureSpawnSystem} and
 * {@link PortalCreatureChoice}, and only tells what concerns the keeper's own dungeon. The number left in the level's
 * creature pool is never told, a player does not see it.
 */
final class PortalAdvice {

    static final String YES = "yes";
    static final String MET = "requirements met";
    private static final int LAIR_ROOM_ID = 2;

    private final Supplier<WorldSource> source;

    private PortalAdvice(Supplier<WorldSource> source) {
        this.source = source;
    }

    static void register(ToolRegistry r) {
        r.tool("level_portal_creatures", "The Portal brings nothing, or what do I need for a creature? Returns portal (what holds back "
                + "every creature: no Portal claimed, Portals closed, creature limit reached, too little Lair space; else open, or "
                + "waiting for the next try) and creatures {name: answer} for each type this level could give you: 'yes' (can come "
                + "next, not at once), 'requirements met' (but see portal), 'no: <every unmet requirement>' or 'never through the "
                + "Portal, ...'. portals {yours, others [{name, owner (neutral or enemy), tile}]}, only if you have several or there "
                + "are others (each claimed one raises the creature limit). The level script can close the Portals and send "
                + "creatures through yours itself, those do not count in the limit. It asks the game's own checks, changes nothing", Map.of(), List.of(), ToolRegistry.LEVEL_READ,
                env -> args -> new PortalAdvice(env.source()).answer());
    }

    private Object answer() {
        WorldSource w = source.get();
        return w.read(() -> {
            IPlayerController player = w.game().getPlayerController(LevelWorld.KEEPER);
            List<String> blocked = blocked(w, player);
            boolean portal = !entrances(w, player).isEmpty();

            Map<String, Object> creatures = new LinkedHashMap<>();
            List<Creature> coming = new ArrayList<>();
            for (Creature creature : types(w, player)) {
                String answer = answer(w, player, creature, !blocked.isEmpty());
                creatures.put(creature.getName(), answer);
                if (YES.equals(answer)) {
                    coming.add(creature);
                }
            }

            Map<String, Object> result = new LinkedHashMap<>();
            if (pool(w.level()).isEmpty()) {
                result.put("portal", "this level has no creature pool for you: the Portals bring no creatures");
            } else if (!portal) {
                result.put("portal", "no Portal claimed: nothing comes. Below is what each creature needs besides it.");
            } else if (!blocked.isEmpty()) {
                result.put("portal", "nothing comes now: " + String.join("; ", blocked));
            } else if (coming.isEmpty()) {
                result.put("portal", "open, but no creature meets its requirements");
            } else if (isDue(w, player, coming)) {
                result.put("portal", "open");
            } else {
                result.put("portal", "waiting: the next try is not due yet, the pause grows with each arrival");
            }
            result.put("creatures", creatures);
            Map<String, Object> portals = portals(w, player);
            if (portals != null) {
                result.put("portals", portals);
            }
            return result;
        });
    }

    /**
     * How many Portals the keeper has and where the others are, as far as level_map shows them (its fog included).
     * {@code null} if there is nothing to add: at most the one Portal of the keeper.
     */
    private static Map<String, Object> portals(WorldSource w, IPlayerController player) {
        int yours = entrances(w, player).size();
        boolean fog = LevelMapTools.fogFromStart(System.getProperty(LevelMapTools.FOG_PROPERTY));
        Vigil vigil = !fog ? null : w instanceof Vigil.Watched watched ? watched.vigil() : new Vigil(w);
        List<Map<String, Object>> others = new ArrayList<>();
        Set<IRoomController> found = new HashSet<>();
        for (int y = 0; y < w.height(); y++) {
            for (int x = 0; x < w.width(); x++) {
                Point p = new Point(x, y);
                IRoomController room = w.map().getRoomControllerByCoordinates(p);
                if (room == null || room.getOwnerId() == LevelWorld.KEEPER || !isEntrance(w, room.getRoom())
                        || room.getRoomInstance().isDestroyed() || vigil != null && !vigil.sees(p) || !found.add(room)) {
                    continue;
                }
                Point at = room instanceof ICreatureEntrance entrance ? entrance.getEntranceCoordinate() : p;
                Map<String, Object> other = new LinkedHashMap<>();
                other.put("name", room.getRoom().getName());
                other.put("owner", room.getOwnerId() == Player.NEUTRAL_PLAYER_ID ? "neutral" : "enemy");
                other.put("tile", List.of(at.x, at.y));
                others.add(other);
            }
        }
        if (others.isEmpty() && yours < 2) {
            return null;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("yours", yours);
        if (!others.isEmpty()) {
            result.put("others", others);
        }
        return result;
    }

    /** A Portal or a Mercenary Portal */
    private static boolean isEntrance(WorldSource w, Room room) {
        return room.getRoomId() == w.level().getPortal().getRoomId() || room.getRoomId() == CreatureSpawnSystem.HERO_PORTAL_ROOM_ID;
    }

    /** What holds back every creature, empty if nothing does */
    private static List<String> blocked(WorldSource w, IPlayerController player) {
        List<String> blocked = new ArrayList<>();
        boolean portal = !entrances(w, player).isEmpty();
        if (!portal) {
            blocked.add("no Portal claimed");
        }
        if (!player.getRoomControl().isPortalsOpen()) {
            blocked.add("the Portals are closed");
        }
        Map<String, Object> limit = LevelReadTools.portal(w);
        // Without a Portal the capacity is 0, that is not a limit of its own
        if (portal && (Boolean) limit.get("full")) {
            blocked.add("creature limit reached (" + limit.get("attracted") + " of " + limit.get("capacity") + ")");
        }
        if (PortalCreatureChoice.getFreeLairSpace(player, w.game().getGameWorldController().getCreaturesController()) < 0) {
            blocked.add("not enough Lair space for your creatures, build more Lair");
        }
        return blocked;
    }

    /** The keeper's Portals, captured hero Portals included */
    private static List<IRoomController> entrances(WorldSource w, IPlayerController player) {
        List<IRoomController> result = new ArrayList<>();
        player.getRoomControl().getRoomControllers().forEach((room, controllers) -> {
            if (isEntrance(w, room)) {
                result.addAll(controllers);
            }
        });
        return result;
    }

    /** Each Portal has its own pause, and only its own creatures count: a due one that brings none of them opens nothing */
    private static boolean isDue(WorldSource w, IPlayerController player, List<Creature> coming) {
        int pause = (int) w.game().getLevelVariable(Variable.MiscVariable.MiscType.ENTRANCE_GENERATION_SPEED_SECONDS);
        return entrances(w, player).stream().anyMatch(r -> r instanceof ICreatureEntrance e
                && w.time() - e.getLastSpawnTime() >= CreatureSpawnSystem.getPortalCooldown(pause, e.getGeneratedCount())
                && coming.stream().anyMatch(c -> PortalCreatureChoice.isAvailableVia(c, r.getRoom())));
    }

    /** What the Portals can give the keeper, empty on a level that has no creature pool for it */
    private static Map<Integer, Variable.CreaturePool> pool(IKwdFile level) {
        Map<Integer, Variable.CreaturePool> pool = level.getCreaturePool(LevelWorld.KEEPER);
        return pool == null ? Map.of() : pool;
    }

    /**
     * The creature types this level could give the keeper: the ones the keeper may attract, the ones of the pool, and
     * the ones a room of the keeper creates (Prison, Graveyard). The imp and the unique creatures are left out.
     */
    private static List<Creature> types(WorldSource w, IPlayerController player) {
        IKwdFile level = w.level();
        Map<Short, Creature> result = new java.util.TreeMap<>();
        player.getCreatureControl().getTypesAvailable().forEach(c -> result.put(c.getCreatureId(), c));
        pool(level).keySet()
                .forEach(id -> result.put(id.shortValue(), level.getCreature(id.shortValue())));
        ownRooms(player).forEach(room -> {
            if (room.getCreatedCreatureId() != 0) {
                result.put(room.getCreatedCreatureId(), level.getCreature(room.getCreatedCreatureId()));
            }
        });
        return result.values().stream()
                .filter(c -> c != null && c.getCreatureId() != level.getImp().getCreatureId()
                        && !c.getFlags().contains(Creature.CreatureFlag.IS_UNIQUE))
                .sorted(Comparator.comparing(Creature::getCreatureId))
                .toList();
    }

    /** The room types the keeper has or may build */
    private static List<Room> ownRooms(IPlayerController player) {
        List<Room> rooms = new ArrayList<>(player.getRoomControl().getTypesAvailable());
        rooms.addAll(player.getRoomControl().getRoomControllers().keySet());
        return rooms;
    }

    private static String answer(WorldSource w, IPlayerController player, Creature creature, boolean blocked) {
        String elsewhere = elsewhere(w, player, creature);
        if (elsewhere != null) {
            return elsewhere;
        }
        List<String> unmet = new ArrayList<>(unmet(w, player, creature));
        List<IRoomController> own = entrances(w, player);
        // Only a Portal left to say: the other way round is told by elsewhere
        if (!own.isEmpty() && own.stream().noneMatch(r -> PortalCreatureChoice.isAvailableVia(creature, r.getRoom()))) {
            unmet.add(0, "comes only through a " + w.level().getPortal().getName() + ", you hold none");
        }
        if (!unmet.isEmpty()) {
            return "no: " + String.join("; ", unmet);
        }
        return blocked ? MET : YES;
    }

    /** Why the creature type does not come through any Portal the keeper has or could claim, {@code null} if it does */
    private static String elsewhere(WorldSource w, IPlayerController player, Creature creature) {
        Room portal = w.level().getPortal();
        List<IRoomController> own = entrances(w, player);
        boolean viaPortal = PortalCreatureChoice.isAvailableVia(creature, portal);
        Room heroPortal = w.level().getRoomById(CreatureSpawnSystem.HERO_PORTAL_ROOM_ID);
        boolean viaHero = heroPortal != null && PortalCreatureChoice.isAvailableVia(creature, heroPortal);
        if (viaPortal || viaHero && own.stream().anyMatch(r -> r.getRoom().getRoomId() == heroPortal.getRoomId())) {
            return null;
        }
        if (viaHero) {
            return "never through the Portal, comes only through a Mercenary Portal";
        }
        return ownRooms(player).stream().filter(r -> r.getCreatedCreatureId() == creature.getCreatureId()).findFirst()
                .map(r -> "never through the Portal, comes from the " + r.getName())
                .orElse("never through the Portal");
    }

    /**
     * Every requirement the keeper does not meet for a creature type that can use a Portal, empty if a Portal that
     * nothing holds back could bring it
     */
    static List<String> unmet(WorldSource w, IPlayerController player, Creature creature) {
        IKwdFile level = w.level();
        List<String> result = new ArrayList<>();
        if (!player.getCreatureControl().getTypesAvailable().contains(creature)) {
            result.add("not available to you in this level yet");
        }
        Map<Integer, Variable.CreaturePool> pool = pool(level);
        if (!CreatureSpawnSystem.isCreatureAvailableFromPool(w.entityData(), LevelWorld.KEEPER, creature, pool)) {
            result.add(pool.containsKey((int) creature.getCreatureId()) ? "none left" : "the Portals of this level have none");
        }

        Room missing = null;
        for (Attraction attraction : CreatureAttraction.getUnmet(creature, player, level)) {
            switch (attraction.getType()) {
                case ROOM -> {
                    Room room = level.getRoomById(attraction.getRoomId());
                    int tiles = CreatureAttraction.getTileCount(room, player);
                    result.add(tiles == 0
                            ? room.getName() + " required, " + attraction.getRoomSize() + " tiles"
                            : room.getName() + " too small, " + tiles + " of " + attraction.getRoomSize() + " tiles");
                    missing = room;
                }
                case GOLD -> result.add("not enough gold, " + player.getKeeper().getGold() + " of " + attraction.getAmount());
                case MANA -> result.add("not enough mana, " + player.getKeeper().getMana() + " of " + attraction.getAmount());
                default -> {
                    // Never unmet
                }
            }
        }

        String place = noPlace(w, player, creature, missing);
        if (place != null) {
            result.add(place);
        }
        if (isShunned(w, creature)) {
            result.add("one of them left your dungeon, not at the next try");
        }
        return result;
    }

    /**
     * The Portal weighs a creature by the free places of the room of its first attraction, without a place it does not
     * come. {@code null} if there is one, or if the room is already named as missing.
     */
    private static String noPlace(WorldSource w, IPlayerController player, Creature creature, Room named) {
        if (PortalCreatureChoice.getWeight(creature, player) > 0) {
            return null;
        }
        int roomId = PortalCreatureChoice.getFirstAttractionRoomId(creature);
        Room room = roomId == 0 || roomId == LAIR_ROOM_ID ? null : w.level().getRoomById((short) roomId);
        if (room == null) {
            return "no room of yours attracts it";
        }
        if (room.equals(named)) {
            return null;
        }
        int rooms = 0;
        int places = 0;
        for (IRoomController controller : player.getRoomControl().getRoomControllers().getOrDefault(room, Set.of())) {
            rooms++;
            places += PortalCreatureChoice.getAttractionCapacity(controller);
        }
        if (rooms == 0) {
            return room.getName() + " required";
        }
        return places == 0
                ? room.getName() + " has no place for it yet, make it bigger (3x3 or more, so that it gets furnished)"
                : room.getName() + " has no free place for another one, make it bigger";
    }

    private static boolean isShunned(WorldSource w, Creature creature) {
        for (EntityId entity : w.entityData().findEntities(null, CreatureTypePenalty.class)) {
            CreatureTypePenalty penalty = w.entityData().getComponent(entity, CreatureTypePenalty.class);
            if (penalty.playerId == LevelWorld.KEEPER && penalty.creatureId == creature.getCreatureId()
                    && penalty.penalty == PortalCreatureChoice.PENALTY_GENERATIONS) {
                return true;
            }
        }
        return false;
    }
}
