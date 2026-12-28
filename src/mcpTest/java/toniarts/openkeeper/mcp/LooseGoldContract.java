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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.simsilica.es.EntityId;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.Point;

/**
 * level_loose_gold on a real game, the same for the headless world and the running game (see the subclasses), on
 * level 1 of the user's Dungeon Keeper II files. What it lists is compared with level_tile.
 */
abstract class LooseGoldContract {

    final McpJsonMapper json = McpWorldServer.jsonMapper();

    abstract WorldTools tools();

    abstract WorldSource source();

    @Test
    void goldDroppedOnOurFloorAndInTheDarkIsFoundAsTheTilesShowIt() throws IOException {
        Point home = ownFloor();
        Point dark = unseen();
        EntityId first = drop(home, 120);
        EntityId second = drop(home, 80);
        EntityId hidden = drop(dark, 50);
        // One tick: the entities are on their tiles for level_tile then
        source().advance(1, () -> false, 30_000);

        Map<String, Object> answer = call("limit", 1000);
        Map<String, Object> atHome = pileAt(answer, home);
        assertEquals(200, ((Number) atHome.get("gold")).intValue(), answer::toString);
        assertTrue(ids(atHome).containsAll(List.of(first.getId(), second.getId())), answer::toString);
        assertEquals(true, atHome.get("reachable"), answer::toString);
        assertEquals(true, atHome.get("workersFetch"), answer::toString);
        assertEquals(List.of(hidden.getId()), ids(pileAt(answer, dark)), answer::toString);
        assertEquals(false, pileAt(answer, dark).get("reachable"), answer::toString);
        for (Map<String, Object> pile : piles(answer)) {
            assertEquals(((Number) pile.get("gold")).intValue(), goldOnTile(tileOf(pile)), pile::toString);
        }

        // With the fog the pile the keeper can't see is gone, as in level_map
        LevelLooseGoldTools fogged = new LevelLooseGoldTools(this::source, true, LevelLooseGoldTools::sight);
        Map<String, Object> seen = json.readValue(json.writeValueAsString(
                fogged.looseGold(new ToolArgs(Map.of("limit", 1000), LevelLooseGoldTools.ARGUMENTS))),
                new TypeRef<Map<String, Object>>() {
        });
        assertEquals("on", seen.get("fog"));
        assertTrue(piles(seen).stream().noneMatch(p -> tileOf(p).equals(dark)), seen::toString);
        assertTrue(piles(seen).stream().anyMatch(p -> tileOf(p).equals(home)), seen::toString);
    }

    private EntityId drop(Point p, int amount) {
        return source().game().getGameWorldController().getObjectsController().addLooseGold(p.x, p.y, amount, 3000);
    }

    /** A tile of our floor far from every creature, so that no imp has picked the gold up one tick later */
    private Point ownFloor() {
        Point best = null;
        int distance = 1;
        for (int y = 0; y < source().height(); y++) {
            for (int x = 0; x < source().width(); x++) {
                Point p = new Point(x, y);
                if (source().map().getMapData().getTile(p).getOwnerId() != 3 || source().map().isSolid(p)
                        || source().map().getRoomControllerByCoordinates(p) != null) {
                    continue;
                }
                int nearest = source().creatures().stream().map(source()::tileOf).filter(t -> t != null)
                        .mapToInt(t -> Vigil.distance(p, t)).min().orElse(0);
                if (nearest > distance) {
                    best = p;
                    distance = nearest;
                }
            }
        }
        assertTrue(best != null, "no floor of ours away from the creatures");
        return best;
    }

    /** A tile far from the heart, the keeper has not seen it at the start of level 1 */
    private Point unseen() {
        Vigil vigil = new Vigil(source());
        for (int y = 1; y < source().height() - 1; y++) {
            for (int x = 1; x < source().width() - 1; x++) {
                Point p = new Point(x, y);
                if (!vigil.sees(p)) {
                    return p;
                }
            }
        }
        throw new AssertionError("the keeper sees the whole map");
    }

    private int goldOnTile(Point p) throws IOException {
        Map<String, Object> tile = parse(tools().call("level_tile", Map.of("x", p.x, "y", p.y)));
        int result = 0;
        for (Map<String, Object> entity : LevelMapContract.<List<Map<String, Object>>>get(tile, "entities")) {
            if ("gold".equals(entity.get("type"))) {
                result += ((Number) entity.get("gold")).intValue();
            }
        }
        return result;
    }

    private Map<String, Object> call(Object key, Object value) throws IOException {
        return parse(tools().call("level_loose_gold", Map.of((String) key, value)));
    }

    private Map<String, Object> parse(McpSchema.CallToolResult result) throws IOException {
        String text = ((McpSchema.TextContent) result.content().get(0)).text();
        assertFalse(result.isError(), text);
        return json.readValue(text, new TypeRef<Map<String, Object>>() {
        });
    }

    private static List<Map<String, Object>> piles(Map<String, Object> answer) {
        return LevelMapContract.get(answer, "piles");
    }

    private static Point tileOf(Map<String, Object> pile) {
        List<Number> tile = LevelMapContract.get(pile, "tile");
        return new Point(tile.get(0).intValue(), tile.get(1).intValue());
    }

    private static List<Long> ids(Map<String, Object> pile) {
        List<Long> result = new ArrayList<>();
        LevelMapContract.<List<Number>>get(pile, "ids").forEach(n -> result.add(n.longValue()));
        return result;
    }

    private static Map<String, Object> pileAt(Map<String, Object> answer, Point p) {
        return piles(answer).stream().filter(pile -> tileOf(pile).equals(p)).findFirst()
                .orElseThrow(() -> new AssertionError("no pile at " + p + " in " + answer));
    }
}
