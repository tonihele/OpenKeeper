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
package toniarts.openkeeper.game.trigger;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IGameWorldController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.data.ActionPoint;
import toniarts.openkeeper.game.data.GameTimer;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Trigger;

/**
 * The surroundings of a level script: the level file with the script records, the level info with its flags
 * and timers, and recording stand-ins for the game, the map, the creatures and the player service. Only what
 * the scripts read or call is modelled, everything else answers zero, empty or null.
 */
public final class ScriptKit {

    public final Map<Integer, Trigger> records = new HashMap<>();
    public final Map<Integer, Integer> flags = new HashMap<>();
    public final Map<Integer, GameTimer> timers = new HashMap<>();
    public final Map<Short, Keeper> keepers = new HashMap<>();
    public final Map<Short, Player> players = new HashMap<>();
    public final Map<Integer, ActionPoint> actionPoints = new HashMap<>();
    public final Map<Short, IPlayerController> playerControllers = new HashMap<>();
    public final Map<Short, Creature> creatures = new HashMap<>();
    public final Map<Short, Room> rooms = new HashMap<>();
    public final Map<Short, KeeperSpell> spells = new HashMap<>();
    public final Map<Class<?>, List<?>> things = new HashMap<>();
    /** Calls to the game, map, creatures and player service, as "name [args]" */
    public final List<String> calls = new ArrayList<>();
    /** Answers to the recorded stand-ins by method name */
    public final Map<String, Function<Object[], Object>> answers = new HashMap<>();
    public int levelScore;
    public int levelPlayed;
    public Float timeLimit;
    public double gameTime;
    public Room portal;

    public final IKwdFile kwd;
    public final ILevelInfo level;
    public final IGameController game;
    public final IMapController map;
    public final IGameWorldController world;
    public final ICreaturesController creaturesController;
    public final PlayerService playerService;
    public final IGameTimer timer = () -> gameTime;

    public ScriptKit() {
        kwd = stub(IKwdFile.class, (m, a) -> switch (m.getName()) {
            case "getTriggers" -> records;
            case "getPlayers" -> players;
            case "getCreature" -> creatures.get(((Number) a[0]).shortValue());
            case "getRoomById" -> rooms.get(((Number) a[0]).shortValue());
            case "getKeeperSpellById" -> spells.get(((Number) a[0]).shortValue());
            case "getThings" -> things.getOrDefault(a[0], List.of());
            case "getPortal" -> portal;
            default -> NOTHING;
        });
        level = stub(ILevelInfo.class, (m, a) -> switch (m.getName()) {
            case "getLevelData" -> kwd;
            case "getPlayers" -> keepers;
            case "getPlayer" -> keepers.get((Short) a[0]);
            case "getFlag" -> flags.getOrDefault((Integer) a[0], 0);
            case "setFlag" -> {
                flags.put((Integer) a[0], (Integer) a[1]);
                yield NOTHING;
            }
            case "getLevelScore" -> levelScore;
            case "getLevelPlayed" -> levelPlayed;
            case "setLevelScore" -> {
                levelScore = (Integer) a[0];
                yield NOTHING;
            }
            case "getTimeLimit" -> timeLimit;
            case "setTimeLimit" -> {
                timeLimit = (Float) a[0];
                yield NOTHING;
            }
            case "getTimer" -> timers.computeIfAbsent((Integer) a[0], id -> new GameTimer());
            case "getActionPoint" -> actionPoints.get((Integer) a[0]);
            case "getActionPoints" -> new ArrayList<>(actionPoints.values());
            default -> NOTHING;
        });
        world = recorder(IGameWorldController.class, "world", (m, a) -> NOTHING);
        game = recorder(IGameController.class, "game", (m, a) -> switch (m.getName()) {
            case "getGameWorldController" -> world;
            case "getPlayerController" -> playerControllers.get((Short) a[0]);
            case "getPlayerControllers" -> playerControllers;
            case "getLevelInfo" -> level;
            default -> NOTHING;
        });
        map = recorder(IMapController.class, "map", (m, a) -> NOTHING);
        creaturesController = recorder(ICreaturesController.class, "creatures", (m, a) -> NOTHING);
        playerService = recorder(PlayerService.class, "player", (m, a) -> NOTHING);
    }

    /**
     * A keeper with an entry in the level and the level file
     *
     * @param id the player id
     * @param triggerId the player script root, 0 for none
     * @return the keeper
     */
    public Keeper keeper(short id, int triggerId) {
        Keeper keeper = new Keeper(false, id);
        keepers.put(id, keeper);
        Player player = toniarts.openkeeper.tools.convert.map.PlayerBreachFixtures.player(id, triggerId);
        players.put(id, player);
        return keeper;
    }

    public void add(Trigger... triggers) {
        for (Trigger trigger : triggers) {
            records.put(trigger.getId(), trigger);
        }
    }

    public int flag(int id) {
        return flags.getOrDefault(id, 0);
    }

    /** The recorded calls with the given method name */
    public List<String> calls(String name) {
        return calls.stream().filter(c -> c.startsWith(name + " ") || c.equals(name)).collect(Collectors.toList());
    }

    public boolean called(String name) {
        return !calls(name).isEmpty();
    }

    /** What a stand-in answers when the test didn't say */
    public static final Object NOTHING = new Object();

    @FunctionalInterface
    public interface Handler {

        Object handle(Method method, Object[] args) throws Exception;
    }

    /**
     * A stand-in that records each call under its method name and answers from {@link #answers}
     */
    public <T> T recorder(Class<T> type, String prefix, Handler handler) {
        return stub(type, (m, a) -> {
            calls.add(m.getName() + " " + (a == null ? "[]" : Arrays.deepToString(a)));
            Function<Object[], Object> answer = answers.get(m.getName());
            if (answer != null) {
                return answer.apply(a);
            }
            return handler.handle(m, a);
        });
    }

    @SuppressWarnings("unchecked")
    public static <T> T stub(Class<T> type, Handler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> type.getSimpleName() + " stub";
                };
            }
            Object result = handler.handle(method, args);
            return result == NOTHING ? defaultValue(method.getReturnType()) : result;
        });
    }

    public static Object defaultValue(Class<?> type) {
        if (type == boolean.class) {
            return false;
        } else if (type == int.class) {
            return 0;
        } else if (type == short.class) {
            return (short) 0;
        } else if (type == float.class) {
            return 0f;
        } else if (type == double.class) {
            return 0d;
        } else if (type == long.class) {
            return 0L;
        } else if (type == byte.class) {
            return (byte) 0;
        } else if (type == List.class || type == Collection.class) {
            return List.of();
        } else if (type == Set.class) {
            return Set.of();
        } else if (type == Map.class) {
            return Map.of();
        }
        return null;
    }
}
