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
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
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
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.worker.ClaimTileTask;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Every change to a tile makes the task manager look at the tile and the
 * tiles next to it again, and each look offers the work the tile still has.
 * Work that is already in the queue is the normal case there, not something
 * to warn about
 */
class TaskManagerRescanTest {

    private static final short PLAYER_ID = 3;
    private static final Point TILE = new Point(1, 1);

    @Test
    void offeringWorkThatIsAlreadyQueuedIsNotAWarning() {
        IMapDataInformation<?> mapData = stub(IMapDataInformation.class, (proxy, method, args) -> defaultValue(method));
        IMapController mapController = stub(IMapController.class, (proxy, method, args) -> method.getName().equals("getMapData") ? mapData : defaultValue(method));
        Keeper keeper = new Keeper(false, PLAYER_ID);
        IPlayerController player = stub(IPlayerController.class, (proxy, method, args) -> method.getName().equals("getKeeper") ? keeper : defaultValue(method));
        INavigationService navigationService = stub(INavigationService.class, (proxy, method, args) -> defaultValue(method));
        TaskManager taskManager = new TaskManager(new DefaultEntityData(), stub(IGameWorldController.class, (proxy, method, args) -> defaultValue(method)),
                mapController, stub(IObjectsController.class, (proxy, method, args) -> defaultValue(method)),
                stub(ICreaturesController.class, (proxy, method, args) -> defaultValue(method)), navigationService, List.of(player),
                stub(ILevelInfo.class, (proxy, method, args) -> defaultValue(method)), stub(IEntityPositionLookup.class, (proxy, method, args) -> defaultValue(method)), Map.of());
        List<LogRecord> warnings = new ArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record.getLevel().intValue() >= Level.WARNING.intValue()) {
                    warnings.add(record);
                }
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        Logger logger = Logger.getLogger(TaskManager.class.getName());
        logger.addHandler(handler);
        try {
            taskManager.addTask(PLAYER_ID, new ClaimTileTask(navigationService, mapController, TILE, PLAYER_ID, 4));
            taskManager.addTask(PLAYER_ID, new ClaimTileTask(navigationService, mapController, TILE, PLAYER_ID, 4));

            assertEquals(List.of(), warnings);
        } finally {
            logger.removeHandler(handler);
        }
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
