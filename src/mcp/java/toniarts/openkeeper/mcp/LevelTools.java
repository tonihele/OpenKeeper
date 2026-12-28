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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.tools.convert.map.Room;

/**
 * The tools that play a real campaign level, loaded from the user's Dungeon Keeper II files, as the keeper
 * (player id {@value LevelWorld#KEEPER}). They are separate from the tools of the synthetic world, which keeps
 * running next to it. A tool that needs a level says so when none is loaded.
 */
final class LevelTools {

    private final Supplier<LevelConfig> config;
    private LevelWorld level;

    LevelTools(Supplier<LevelConfig> config) {
        this.config = config;
    }

    /** Registers load_level and level_step, the tools of the headless server that make and run the level */
    static void register(ToolRegistry r) {
        r.tool("load_level", "Loads a real campaign level, with its map, scripts and triggers, from your Dungeon Keeper II "
                + "files, and makes it the current level (the synthetic world stays as it is). You play the keeper, player id "
                + LevelWorld.KEEPER + ". Needs the DK2 folder (system property " + LevelConfig.DK2_PROPERTY + ", environment "
                + LevelConfig.DK2_ENVIRONMENT + " or the game's openkeeper.properties) and the converted assets ("
                + LevelConfig.ASSETS_PROPERTY + " or " + LevelConfig.ASSETS_ENVIRONMENT + ", default " + LevelConfig.DEFAULT_ASSETS
                + "); says what is missing if they are not there. Returns the level, the map size, the keepers and the room types",
                Map.of("level", Map.of("type", "string", "description", "A level number such as 1 or 6a, or the name of a map file such as level1"),
                        "seed", Map.of("type", "integer", "description", "Seed of the game's shared random (FastMath.rand), default "
                                + WorldTools.DEFAULT_SEED + ". The run is NOT deterministic with it: several game systems use their own "
                                + "unseeded randoms and the game's timer is global"),
                        "substeps", Map.of("type", "integer", "minimum", 1, "maximum", 8, "description",
                                "EXPERIMENTAL. Runs the whole logic manager this many times per logic tick, with a smaller time step each, "
                                + "default 1. The real game steps the movement more finely than its logic, imps start to dig reliably from 4. "
                                + "Systems that count their calls (wall deterioration, triggers, AI) also run that many times faster, so "
                                + "what you see with more than 1 may be an artifact of this harness")),
                List.of("level"), ToolRegistry.HEADLESS_ONLY, env -> env.level()::load);
        r.tool("level_step", "Lets the game time of the loaded level run, and with it the level's scripts. Give ticks or seconds, at most "
                + WorldTools.MAX_STEP_TICKS + " ticks a call, more is capped. Returns the game time, the new events (messages, speech, "
                + "flag changes, the end of the game; the first " + LevelReadTools.MAX_STEP_EVENTS + ", see level_events for all) and the errors of the game logic",
                Map.of("ticks", Map.of("type", "integer", "minimum", 1, "description", "Logic ticks to run"),
                        "seconds", Map.of("type", "number", "exclusiveMinimum", 0, "description", "Game seconds to run")),
                List.of(), ToolRegistry.HEADLESS_ONLY, env -> env.level()::step);
    }

    /** Stops the loaded level, if any */
    void close() {
        if (level != null) {
            level.close();
            level = null;
        }
    }

    /** The loaded level, the game of the level tools of the headless server */
    LevelWorld level() {
        if (level == null) {
            throw new ToolException("no level is loaded, call load_level first");
        }
        return level;
    }

    // ---------------------------------------------------------------- the tools
    private Object load(ToolArgs args) {
        String name = args.string("level");
        long seed = args.integer("seed", Long.MIN_VALUE, Long.MAX_VALUE, WorldTools.DEFAULT_SEED);
        int substeps = (int) args.integer("substeps", 1, 8, 1);
        LevelConfig.Source source = config.get().resolve(name);
        close();
        try {
            level = new LevelWorld(source.dk2(), source.mapFile(), source.name(), source.textsFolder(), source.textsName(), seed, substeps);
        } catch (LevelWorld.LevelException e) {
            throw new ToolException(e.getMessage());
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("level", level.name());
        result.put("seed", seed);
        result.put("substeps", substeps);
        result.put("map", Map.of("width", level.width(), "height", level.height()));
        result.put("ticksPerSecond", level.ticksPerSecond());
        result.put("keeper", LevelWorld.KEEPER);
        result.put("players", LevelReadTools.players(level));
        result.put("roomTypes", level.buildableRooms().stream().map(Room::getName).toList());
        return result;
    }

    private Object step(ToolArgs args) {
        if (args.has("ticks") && args.has("seconds")) {
            throw new ToolException("give either 'ticks' or 'seconds', not both");
        }
        LevelWorld w = level();
        long ticks;
        if (args.has("seconds")) {
            ticks = Math.max(1, Math.round(args.number("seconds", 0, Double.MAX_VALUE) * w.ticksPerSecond()));
        } else {
            ticks = args.integer("ticks", 1, Long.MAX_VALUE, 1);
        }
        boolean capped = ticks > WorldTools.MAX_STEP_TICKS;
        ticks = Math.min(ticks, WorldTools.MAX_STEP_TICKS);
        Map<String, String> errorsBefore = new LinkedHashMap<>(w.errors());
        long lastEvent = w.lastEvent();
        w.step((int) ticks);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ticks", ticks);
        if (capped) {
            result.put("capped", true);
        }
        result.put("elapsed", ticks / (double) w.ticksPerSecond());
        result.put("time", w.time());
        List<LevelWorld.Event> events = w.events(lastEvent);
        result.put("newEvents", events.size());
        result.put("events", events.stream().limit(LevelReadTools.MAX_STEP_EVENTS).map(LevelReadTools::describe).toList());
        Map<String, String> errors = new LinkedHashMap<>(w.errors());
        errors.keySet().removeAll(errorsBefore.keySet());
        if (!errors.isEmpty()) {
            result.put("errors", errors);
        }
        return result;
    }
}
