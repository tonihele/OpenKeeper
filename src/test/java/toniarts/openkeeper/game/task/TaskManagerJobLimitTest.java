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
package toniarts.openkeeper.game.task;

import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameWorldController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileController;
import toniarts.openkeeper.game.listener.MapListener;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.tools.convert.map.VariableFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A keeper's Imps share one list of 500 jobs, 499 of them usable, and a new tag
 * is refused when fewer than 21 places are left (DKII.EXE 0x507AB0, 0x512D20)
 */
class TaskManagerJobLimitTest {

    private static final short KEEPER_ID = 3;
    private static final short OTHER_KEEPER_ID = 4;

    @Test
    void refusesNewTagWhenFewerThan21PlacesAreFree() throws Exception {
        INavigationService navigationService = stub(INavigationService.class, (proxy, method, args) -> defaultValue(method));
        // The neighbours of a tile are all this same tile, so a tag is one job
        IMapTileController tile = stub(IMapTileController.class, (proxy, method, args) -> switch (method.getName()) {
            case "isSelected" ->
                true;
            case "getLocation" ->
                new Point(0, 0);
            default ->
                defaultValue(method);
        });
        Terrain rock = TerrainFixtures.terrain((short) 1, TerrainFixtures.flags(Terrain.TerrainFlag.SOLID), 0, 0, 0, (short) 0);
        IMapDataInformation<?> mapData = stub(IMapDataInformation.class, (proxy, method, args) -> method.getName().equals("getTile") ? tile : defaultValue(method));
        AtomicReference<MapListener> listener = new AtomicReference<>();
        IMapController mapController = stub(IMapController.class, (proxy, method, args) -> {
            switch (method.getName()) {
                case "getMapData":
                    return mapData;
                case "isSelected":
                    return true;
                case "getTerrain":
                    return rock;
                case "addListener":
                    if (args[0] instanceof MapListener mapListener) {
                        listener.set(mapListener);
                    }
                    return null;
                default:
                    return defaultValue(method);
            }
        });
        TaskManager taskManager = new TaskManager(new DefaultEntityData(), stub(IGameWorldController.class, (proxy, method, args) -> defaultValue(method)),
                mapController, stub(IObjectsController.class, (proxy, method, args) -> defaultValue(method)),
                stub(ICreaturesController.class, (proxy, method, args) -> defaultValue(method)), navigationService,
                List.of(player(KEEPER_ID), player(OTHER_KEEPER_ID)), stub(ILevelInfo.class, (proxy, method, args) -> defaultValue(method)),
                stub(IEntityPositionLookup.class, (proxy, method, args) -> defaultValue(method)),
                Map.of(MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY, VariableFixtures.miscVariable(MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY, 2000)));

        // 478 jobs, so 21 places are still free
        for (int i = 1; i <= 478; i++) {
            taskManager.addTask(KEEPER_ID, job(i));
        }
        listener.get().onTilesChange(List.of(new Point(0, 0)));
        assertEquals(479, jobs(taskManager, KEEPER_ID), "A tag with 21 places free is accepted");

        // 20 places free now
        listener.get().onTilesChange(List.of(new Point(0, 1)));
        assertEquals(479, jobs(taskManager, KEEPER_ID), "A tag with 20 places free is refused");

        // The other keeper has a list of its own
        assertEquals(2, jobs(taskManager, OTHER_KEEPER_ID));
    }

    private static Task job(long id) {
        return stub(Task.class, (proxy, method, args) -> switch (method.getName()) {
            case "getId" ->
                id;
            case "hashCode" ->
                Long.hashCode(id);
            case "equals" ->
                proxy == args[0];
            case "toString" ->
                "job " + id;
            default ->
                defaultValue(method);
        });
    }

    private static IPlayerController player(short id) {
        Keeper keeper = new Keeper(false, id);
        return stub(IPlayerController.class, (proxy, method, args) -> method.getName().equals("getKeeper") ? keeper : defaultValue(method));
    }

    @SuppressWarnings("unchecked")
    private static int jobs(TaskManager taskManager, short playerId) throws Exception {
        Field field = TaskManager.class.getDeclaredField("taskQueues");
        field.setAccessible(true);
        return ((Map<Short, Set<Task>>) field.get(taskManager)).get(playerId).size();
    }

    private static Object defaultValue(Method method) {
        Class<?> type = method.getReturnType();
        if (type == boolean.class) {
            return false;
        } else if (type == int.class) {
            return 0;
        } else if (type == long.class) {
            return 0L;
        } else if (type == float.class) {
            return 0f;
        } else if (type == short.class) {
            return (short) 0;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }

}
