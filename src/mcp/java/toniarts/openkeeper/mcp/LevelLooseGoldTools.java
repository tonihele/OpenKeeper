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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.object.IObjectController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.task.worker.FetchObjectTask;
import toniarts.openkeeper.utils.Point;

/**
 * level_loose_gold: the gold that lies on the floor, a tile at a time. Gold in a treasury or the heart and the gold
 * a creature carries are not loose. Whether the keeper's workers get there is asked of the game's own fetch task,
 * and whether they fetch it by themselves of the object's own rule. It only reads.
 * <p>
 * The fog of war is the one of level_map: off unless the game was started with it.
 */
final class LevelLooseGoldTools {

    static final Set<String> ARGUMENTS = Set.of("x1", "y1", "x2", "y2", "owner", "near", "radius", "limit", "countOnly");

    private final Supplier<WorldSource> source;
    private final boolean fog;
    /** What the keeper sees, asked only with the fog */
    private final Function<WorldSource, Predicate<Point>> sight;

    LevelLooseGoldTools(Supplier<WorldSource> source, boolean fog, Function<WorldSource, Predicate<Point>> sight) {
        this.source = source;
        this.fog = fog;
        this.sight = sight;
    }

    static Predicate<Point> sight(WorldSource w) {
        Vigil vigil = w instanceof Vigil.Watched watched ? watched.vigil() : new Vigil(w);
        return vigil::sees;
    }

    static void register(ToolRegistry r) {
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("x1", number("Left column of the rectangle, with y1, x2, y2; default the whole map"));
        properties.put("y1", number("Top row of the rectangle"));
        properties.put("x2", number("Right column of the rectangle"));
        properties.put("y2", number("Bottom row of the rectangle"));
        properties.put("owner", Map.of("type", "string", "enum", LevelMapTools.OWNERS,
                "description", "Filter: gold on floor of the keeper (me), of an enemy or on neutral floor"));
        properties.put("near", Map.of("type", "array", "items", Map.of("type", "integer"), "minItems", 2, "maxItems", 2,
                "description", "Tile [x, y]: sorted by distance from it (steps, diagonals count 1) instead of by amount"));
        properties.put("radius", number("With near: only tiles this close"));
        properties.put("limit", Map.of("type", "integer", "minimum", 1,
                "description", "The most tiles listed, default " + LevelMapTools.DEFAULT_LIMIT));
        properties.put("countOnly", Map.of("type", "boolean", "description", "Only the totals"));
        r.tool("level_loose_gold", "Where loose gold lies on the floor, how much, and whether the workers get to it: one call, "
                + "never scan tiles for it. Not the gold of seams (level_map has: \"gold\"), treasuries or creatures. Returns fog, "
                + "workers (ours that can work now), count (tiles with loose gold), gold (all of it), fetchableGold (where reachable "
                + "and workersFetch hold) and piles, one a tile, the largest first: {tile [x, y], gold, ids (the gold objects), "
                + "owner (of the floor), distance (with near), reachable (a worker has a way there), workersFetch (our imps fetch "
                + "it by themselves: our floor or water; a full imp leaves it)}. Fog as level_map. It changes nothing",
                properties, List.of(), ToolRegistry.LEVEL_READ,
                env -> new LevelLooseGoldTools(env.source(),
                        LevelMapTools.fogFromStart(System.getProperty(LevelMapTools.FOG_PROPERTY)),
                        LevelLooseGoldTools::sight)::looseGold);
    }

    private static Map<String, Object> number(String description) {
        return Map.of("type", "integer", "minimum", 0, "description", description);
    }

    /** The loose gold of one tile */
    private record Pile(Point tile, int gold, List<EntityId> ids, int distance) {
    }

    Object looseGold(ToolArgs args) {
        WorldSource w = source.get();
        boolean area = args.has("x1") || args.has("y1") || args.has("x2") || args.has("y2");
        Point a = area ? LevelReadTools.tile(w, args, "x1", "y1") : new Point(0, 0);
        Point b = area ? LevelReadTools.tile(w, args, "x2", "y2") : new Point(w.width() - 1, w.height() - 1);
        Point from = new Point(Math.min(a.x, b.x), Math.min(a.y, b.y));
        Point to = new Point(Math.max(a.x, b.x), Math.max(a.y, b.y));
        String owner = args.has("owner") ? LevelMapTools.oneOf("owner", args.string("owner"), LevelMapTools.OWNERS) : null;
        Point near = LevelMapTools.near(w, args);
        int radius = LevelMapTools.radius(args, near);
        int limit = (int) args.integer("limit", 1, Integer.MAX_VALUE, LevelMapTools.DEFAULT_LIMIT);
        boolean countOnly = args.has("countOnly") && args.bool("countOnly");
        Predicate<Point> seen = fog ? sight.apply(w) : p -> true;
        return w.read(() -> {
            Predicate<Point> wanted = p -> p.x >= from.x && p.x <= to.x && p.y >= from.y && p.y <= to.y
                    && (radius < 0 || Vigil.distance(near, p) <= radius)
                    && (owner == null || owner.equals(LevelMapTools.ownerClass(w.map(), w.map().getMapData().getTile(p))))
                    && seen.test(p);
            List<Pile> piles = piles(w, wanted, near);
            Comparator<Pile> order = Comparator.<Pile>comparingInt(Pile::distance)
                    .thenComparing(Comparator.comparingInt(Pile::gold).reversed())
                    .thenComparingInt(p -> p.tile().y).thenComparingInt(p -> p.tile().x);
            piles.sort(order);

            List<ICreatureController> workers = LevelAdviceTools.workers(w);
            List<Map<String, Object>> described = new ArrayList<>();
            int gold = 0;
            int fetchable = 0;
            for (Pile pile : piles) {
                Map<String, Object> entry = describe(w, pile, workers, near != null);
                gold += pile.gold();
                if ((boolean) entry.get("reachable") && (boolean) entry.get("workersFetch")) {
                    fetchable += pile.gold();
                }
                described.add(entry);
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("fog", fog ? "on" : "off");
            result.put("workers", workers.size());
            result.put("count", piles.size());
            result.put("gold", gold);
            result.put("fetchableGold", fetchable);
            if (countOnly) {
                return result;
            }
            result.put("piles", described.stream().limit(limit).toList());
            if (described.size() > limit) {
                result.put("cut", (described.size() - limit) + " more tiles not listed (limit " + limit + ")");
            }
            return result;
        });
    }

    /** The loose gold objects of the wanted tiles, joined by tile. Without near every distance is 0 */
    private static List<Pile> piles(WorldSource w, Predicate<Point> wanted, Point near) {
        EntityData data = w.entityData();
        List<EntityId> objects = new ArrayList<>(data.findEntities(null, Gold.class, ObjectComponent.class, Position.class));
        objects.sort(Comparator.comparingLong(EntityId::getId));
        Map<Point, List<EntityId>> tiles = new LinkedHashMap<>();
        for (EntityId id : objects) {
            // As GameWorldController.findLooseGoldPile tells loose gold from the rest
            if (data.getComponent(id, ObjectComponent.class).objectType != ObjectType.GOLD
                    || data.getComponent(id, Stored.class) != null) {
                continue;
            }
            Point tile = w.tileOf(id);
            if (wanted.test(tile)) {
                tiles.computeIfAbsent(tile, t -> new ArrayList<>()).add(id);
            }
        }
        List<Pile> result = new ArrayList<>();
        tiles.forEach((tile, ids) -> result.add(new Pile(tile,
                ids.stream().mapToInt(id -> data.getComponent(id, Gold.class).gold).sum(), ids,
                near == null ? 0 : Vigil.distance(near, tile))));
        return result;
    }

    private static Map<String, Object> describe(WorldSource w, Pile pile, List<ICreatureController> workers, boolean distance) {
        IMapTileInformation tile = w.map().getMapData().getTile(pile.tile());
        IObjectsController objects = w.game().getGameWorldController().getObjectsController();
        IObjectController object = objects.createController(pile.ids().get(0));
        // The task the game itself makes for such a pile, its reach is the game's own
        FetchObjectTask fetch = new FetchObjectTask(null, w.game().getNavigationService(), w.map(), object, LevelWorld.KEEPER);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("tile", List.of(pile.tile().x, pile.tile().y));
        result.put("gold", pile.gold());
        result.put("ids", pile.ids().stream().map(EntityId::getId).toList());
        if (LevelMapTools.ownerClass(w.map(), tile) != null) {
            result.put("owner", tile.getOwnerId());
        }
        if (distance) {
            result.put("distance", pile.distance());
        }
        result.put("reachable", workers.stream().anyMatch(fetch::isReachable));
        result.put("workersFetch", object.isPickableByPlayerCreature(LevelWorld.KEEPER));
        return result;
    }
}
