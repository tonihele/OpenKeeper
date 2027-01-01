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
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.task.AbstractTask;
import toniarts.openkeeper.game.task.Task;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.utils.Point;

/**
 * The tool level_tasks: the open tasks of a player, who works on them, which idle workers could reach them. It
 * works on a {@link WorldSource}, so the headless world and the running game share it.
 * <p>
 * Whether a task can be reached is not a property of the task, the game asks it again for every worker each time
 * a worker looks for work. This asks the game's own check, {@link Task#isReachable} (the dig task looks for a
 * spot to dig from), for each idle worker, and it does path finding. That is why the tool only does it when it is
 * called, and for at most {@code limit} tasks.
 */
final class LevelTaskTools {

    /** The tasks of an answer when {@code limit} is not given */
    static final int DEFAULT_LIMIT = 50;
    static final int MAX_LIMIT = 500;

    /** Not full, and at least one idle worker can reach it: the worker is the one that is missing */
    static final String REACHABLE_BY_IDLE = "reachableByIdle";
    /** Not full, and no idle worker can reach it */
    static final String REACHABLE_BY_NONE = "reachableByNone";
    /** Not full, and there is no idle worker to ask */
    static final String NO_IDLE_WORKER = "noIdleWorker";
    /** All the workers it takes are assigned */
    static final String FULL = "full";

    private final Supplier<WorldSource> source;

    LevelTaskTools(Supplier<WorldSource> source) {
        this.source = source;
    }

    static void register(ToolRegistry r) {
        r.tool("level_tasks", "The open tasks of a player (default: the keeper) and whether the idle workers can reach them. "
                + "Returns player, idleWorkers [{id, tile, state}] (workers that have no task and are not in the hand), count (all tasks of the "
                + "player, or of the 'kind'), tasks [{id, kind, tile [x, y], ageSeconds (wall clock since the task was made), workers (ids), "
                + "maxWorkers, full, flag, reachableBy (ids of the idle workers the game's own Task.isReachable lets get there)}]. "
                + "flag is 'reachableByIdle' (an idle worker could take it, but has not: look at the imp), 'reachableByNone' (no idle worker can "
                + "get there: the map or the tagging, or for an object to be carried (not gold) no room with a free spot for it; not an imp bug), 'noIdleWorker' or 'full'. The reach is asked of idle workers only, "
                + "and only on this call, it does path finding: use 'limit' and 'kind' on a level with many tasks",
                Map.of("player", Map.of("type", "integer", "description", "The player whose tasks to list, default the keeper (3)"),
                        "kind", Map.of("type", "string", "description", "Only tasks of this kind, such as DIG_TILE, CLAIM_TILE or CARRY_GOLD_TO_TREASURY, case does not matter"),
                        "limit", Map.of("type", "integer", "minimum", 1, "maximum", MAX_LIMIT, "description", "The most tasks to list, the oldest first, default " + DEFAULT_LIMIT)),
                List.of(), ToolRegistry.LEVEL_READ, env -> new LevelTaskTools(env.source())::tasks);
    }

    private Object tasks(ToolArgs args) {
        WorldSource w = source.get();
        short player = (short) args.integer("player", Short.MIN_VALUE, Short.MAX_VALUE, LevelWorld.KEEPER);
        TaskType kind = null;
        if (args.has("kind")) {
            String wanted = args.string("kind").toUpperCase(Locale.ROOT);
            try {
                kind = TaskType.valueOf(wanted);
            } catch (IllegalArgumentException e) {
                throw new ToolException("unknown task kind '" + args.string("kind") + "', the kinds are "
                        + String.join(", ", java.util.Arrays.stream(TaskType.values()).map(Enum::name).toList()));
            }
        }
        int limit = (int) args.integer("limit", 1, MAX_LIMIT, DEFAULT_LIMIT);
        TaskType wantedKind = kind;
        return w.read(() -> {
            List<ICreatureController> idle = idleWorkers(w, player);
            List<Object> idleInfo = new ArrayList<>();
            for (ICreatureController worker : idle) {
                Point tile = w.tileOf(worker.getEntityId());
                CreatureAi ai = w.entityData().getComponent(worker.getEntityId(), CreatureAi.class);
                Map<String, Object> info = new LinkedHashMap<>();
                info.put("id", worker.getEntityId().getId());
                info.put("tile", tile == null ? null : List.of(tile.x, tile.y));
                info.put("state", ai == null ? null : String.valueOf(ai.getCreatureState()));
                idleInfo.add(info);
            }
            List<Task> all = w.taskManager().getTasks(player).stream()
                    .filter(task -> wantedKind == null || task.getTaskType() == wantedKind).toList();
            List<Object> shown = new ArrayList<>();
            Instant now = Instant.now();
            for (Task task : all.subList(0, Math.min(limit, all.size()))) {
                shown.add(describe(task, idle, now));
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("player", player);
            result.put("idleWorkers", idleInfo);
            result.put("count", all.size());
            result.put("tasks", shown);
            return result;
        });
    }

    /**
     * The open tasks of a player that none of its idle workers can get to, 0 without an idle worker (nothing to ask)
     *
     * @param limit the most tasks to ask, the oldest first
     */
    static int unreachable(WorldSource w, short player, int limit) {
        List<ICreatureController> idle = idleWorkers(w, player);
        if (idle.isEmpty()) {
            return 0;
        }
        return (int) w.taskManager().getTasks(player).stream().limit(limit)
                .filter(task -> !(task.isFull() && task.getMaxAllowedNumberOfAsignees() > 0))
                .filter(task -> idle.stream().noneMatch(task::isReachable)).count();
    }

    /** The workers of the player that have no task, are not in the hand and are not down */
    private static List<ICreatureController> idleWorkers(WorldSource w, short player) {
        List<ICreatureController> result = new ArrayList<>();
        for (EntityId id : w.creatures()) {
            CreatureComponent creature = w.entityData().getComponent(id, CreatureComponent.class);
            if (!creature.worker || w.ownerOf(id) != player || w.inHand(id) || w.tileOf(id) == null) {
                continue;
            }
            ICreatureController controller = w.creatureController(id);
            if (controller.getAssignedTask() == null && !controller.isDead() && !controller.isUnconscious()) {
                result.add(controller);
            }
        }
        return result;
    }

    private static Map<String, Object> describe(Task task, List<ICreatureController> idle, Instant now) {
        Point at = task.getTaskLocation();
        List<Object> workers = new ArrayList<>();
        if (task instanceof AbstractTask abstractTask) {
            for (ICreatureController assignee : abstractTask.getAssignees()) {
                workers.add(assignee.getEntityId().getId());
            }
        }
        // A dig task of a tile with no open side takes no worker at all: that is not "full", nobody can get there
        boolean full = task.isFull() && task.getMaxAllowedNumberOfAsignees() > 0;
        List<Object> reachableBy = new ArrayList<>();
        if (!full) {
            for (ICreatureController worker : idle) {
                if (task.isReachable(worker)) {
                    reachableBy.add(worker.getEntityId().getId());
                }
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", task.getId());
        result.put("kind", String.valueOf(task.getTaskType()));
        result.put("tile", at == null ? null : List.of(at.x, at.y));
        result.put("ageSeconds", task.getTaskCreated() == null ? null : Duration.between(task.getTaskCreated(), now).toMillis() / 1000.0);
        result.put("workers", workers);
        result.put("maxWorkers", task.getMaxAllowedNumberOfAsignees());
        result.put("full", full);
        result.put("flag", full ? FULL : idle.isEmpty() ? NO_IDLE_WORKER : reachableBy.isEmpty() ? REACHABLE_BY_NONE : REACHABLE_BY_IDLE);
        result.put("reachableBy", reachableBy);
        return result;
    }
}
