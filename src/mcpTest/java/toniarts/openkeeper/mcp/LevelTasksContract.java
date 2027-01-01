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

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.json.TypeRef;
import io.modelcontextprotocol.spec.McpSchema;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.utils.Point;

/**
 * level_tasks, the same for every source of a game: the headless world and the running game each run these tests (see
 * the subclasses). They play level 1 of the user's Dungeon Keeper II files: a tagged seam next to the dungeon that
 * idle imps can reach, and a tagged tile in solid rock that nobody can reach.
 */
abstract class LevelTasksContract {

    static final long KEEPER = 3;
    /** The first seam of the tutorial, as in {@link ActionToolsContract} */
    static final int SEAM_X = 14;
    static final int SEAM_Y = 24;

    final McpJsonMapper json = McpWorldServer.jsonMapper();

    abstract WorldTools tools();

    abstract WorldSource source();

    /** Lets the game run, without a tool: the headless world steps, the running game is ticked */
    abstract void run(int ticks);

    // ------------------------------------------------------------ helpers
    McpSchema.CallToolResult raw(String name, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return tools().call(name, arguments);
    }

    static String text(McpSchema.CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }

    Map<String, Object> ok(String name, Object... keysAndValues) {
        McpSchema.CallToolResult result = raw(name, keysAndValues);
        assertFalse(result.isError(), () -> name + " failed: " + text(result));
        try {
            return json.readValue(text(result), new TypeRef<Map<String, Object>>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    String error(String name, Object... keysAndValues) {
        McpSchema.CallToolResult result = raw(name, keysAndValues);
        assertTrue(result.isError(), () -> name + " should fail: " + text(result));
        return text(result);
    }

    @SuppressWarnings("unchecked")
    static <T> T get(Object map, String key) {
        return (T) ((Map<String, Object>) map).get(key);
    }

    /** Takes the task away from every worker of the keeper, as if they had just finished: the next call sees them idle */
    void makeWorkersIdle() {
        WorldSource w = source();
        w.read(() -> {
            EntityData data = w.entityData();
            for (EntityId id : w.creatures()) {
                if (w.ownerOf(id) == KEEPER && data.getComponent(id, CreatureComponent.class).worker && !w.inHand(id)) {
                    ICreatureController controller = w.creatureController(id);
                    controller.unassingCurrentTask();
                }
            }
            return null;
        });
    }

    Map<String, Object> taskAt(Map<String, Object> answer, int x, int y) {
        List<Map<String, Object>> tasks = get(answer, "tasks");
        return tasks.stream().filter(t -> List.of(x, y).equals(t.get("tile"))).findFirst()
                .orElseThrow(() -> new AssertionError("no task at " + x + "," + y + " in " + answer));
    }

    /** Tiles in solid rock whose 8 neighbours are rock too: no worker can stand next to them. The map is read, not scanned by tools */
    List<Point> sealedTiles() {
        WorldSource w = source();
        return w.read(() -> {
            var map = w.map();
            List<Point> result = new java.util.ArrayList<>();
            for (int y = 2; y < w.height() - 2; y++) {
                for (int x = 2; x < w.width() - 2; x++) {
                    boolean sealed = true;
                    for (int dy = -1; dy <= 1 && sealed; dy++) {
                        for (int dx = -1; dx <= 1 && sealed; dx++) {
                            sealed = map.isSolid(new Point(x + dx, y + dy));
                        }
                    }
                    if (sealed && !(x == SEAM_X && y == SEAM_Y)) {
                        result.add(new Point(x, y));
                    }
                }
            }
            return result;
        });
    }

    /** The first of those that the keeper can tag (the border rock can't be dug) */
    Point tagSealedTile() {
        for (Point p : sealedTiles()) {
            if (((Number) ok("level_tag_tiles", "x1", p.x, "y1", p.y, "x2", p.x, "y2", p.y).get("tagged")).intValue() == 1) {
                return p;
            }
        }
        throw new AssertionError("level 1 has no rock that is enclosed by rock and that can be tagged");
    }

    // ------------------------------------------------------------ the tool
    @Test
    void theToolIsThereAndChecksItsArguments() {
        assertTrue(tools().definitions().stream().anyMatch(t -> t.name().equals("level_tasks")));
        assertTrue(error("level_tasks", "kind", "NOT_A_KIND").contains("unknown task kind 'NOT_A_KIND'"));
        assertTrue(error("level_tasks", "limit", 0).contains("'limit' must be from 1"));
        assertTrue(error("level_tasks", "x", 1).contains("unknown argument 'x'"));
        Map<String, Object> nobody = ok("level_tasks", "player", 99);
        assertEquals(List.of(), nobody.get("tasks"));
        assertEquals(0, ((Number) nobody.get("count")).intValue());
    }

    @Test
    void aTaggedSeamIsAReachableTaskForIdleImpsAndNobodyHasTakenIt() {
        run(4);
        assertEquals(1, ((Number) ok("level_tag_tiles", "x1", SEAM_X, "y1", SEAM_Y, "x2", SEAM_X, "y2", SEAM_Y).get("tagged")).intValue());
        run(1);
        makeWorkersIdle();

        Map<String, Object> answer = ok("level_tasks", "kind", "dig_tile");
        assertEquals((int) KEEPER, ((Number) answer.get("player")).intValue());
        List<Map<String, Object>> idle = get(answer, "idleWorkers");
        assertFalse(idle.isEmpty(), () -> "the keeper's imps are idle: " + answer);
        Map<String, Object> seam = taskAt(answer, SEAM_X, SEAM_Y);
        assertEquals("DIG_TILE", seam.get("kind"));
        assertEquals(LevelTaskTools.REACHABLE_BY_IDLE, seam.get("flag"), seam::toString);
        assertEquals(List.of(), seam.get("workers"));
        assertEquals(false, seam.get("full"));
        assertTrue(((Number) seam.get("maxWorkers")).intValue() > 0);
        assertTrue(((Number) seam.get("ageSeconds")).doubleValue() >= 0);
        List<Number> reachableBy = get(seam, "reachableBy");
        assertFalse(reachableBy.isEmpty(), seam::toString);
        List<Long> idleIds = idle.stream().map(i -> ((Number) i.get("id")).longValue()).toList();
        assertTrue(reachableBy.stream().allMatch(id -> idleIds.contains(id.longValue())), seam::toString);
    }

    @Test
    void aTaggedTileInSolidRockIsReachableByNobody() {
        run(4);
        Point sealed = tagSealedTile();
        run(1);
        makeWorkersIdle();

        Map<String, Object> answer = ok("level_tasks", "kind", "DIG_TILE");
        assertFalse(((List<?>) answer.get("idleWorkers")).isEmpty(), answer::toString);
        Map<String, Object> task = taskAt(answer, sealed.x, sealed.y);
        assertEquals(LevelTaskTools.REACHABLE_BY_NONE, task.get("flag"), task::toString);
        assertEquals(List.of(), task.get("reachableBy"));
        assertEquals(false, task.get("full"), "no open side takes no worker, which is not 'full'");
        assertEquals(0, ((Number) task.get("maxWorkers")).intValue());
    }

    @Test
    void theKindAndTheLimitNarrowTheList() {
        run(4);
        ok("level_tag_tiles", "x1", 13, "y1", 23, "x2", 15, "y2", 25);
        run(1);
        Map<String, Object> all = ok("level_tasks", "kind", "DIG_TILE");
        int count = ((Number) all.get("count")).intValue();
        assertTrue(count >= 2, all::toString);
        assertEquals(count, ((List<?>) all.get("tasks")).size());

        Map<String, Object> one = ok("level_tasks", "kind", "DIG_TILE", "limit", 1);
        assertEquals(count, ((Number) one.get("count")).intValue(), "count is the whole number of tasks");
        assertEquals(1, ((List<?>) one.get("tasks")).size());
        // The oldest first
        List<Map<String, Object>> tasks = get(all, "tasks");
        assertEquals(tasks.get(0).get("id"), ((List<Map<String, Object>>) one.get("tasks")).get(0).get("id"));

        Map<String, Object> none = ok("level_tasks", "kind", "TRAIN");
        assertEquals(0, ((Number) none.get("count")).intValue());
        assertTrue(((Number) ok("level_tasks").get("count")).intValue() >= count);
    }

    @Test
    void aWorkerThatWorksIsNotIdleAndIsListedAsWorkerOfItsTask() {
        run(4);
        ok("level_tag_tiles", "x1", SEAM_X, "y1", SEAM_Y, "x2", SEAM_X, "y2", SEAM_Y);
        run(40);
        Map<String, Object> answer = ok("level_tasks", "kind", "DIG_TILE");
        List<Map<String, Object>> tasks = get(answer, "tasks");
        // Either an imp has taken the seam (it is a worker of the task and not idle), or it is already dug
        for (Map<String, Object> task : tasks) {
            List<Number> workers = get(task, "workers");
            List<Map<String, Object>> idle = get(answer, "idleWorkers");
            for (Number worker : workers) {
                assertTrue(idle.stream().noneMatch(i -> ((Number) i.get("id")).longValue() == worker.longValue()), task::toString);
            }
        }
    }
}
