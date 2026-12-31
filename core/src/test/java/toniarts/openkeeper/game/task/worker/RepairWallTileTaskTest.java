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
package toniarts.openkeeper.game.task.worker;

import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * DK II offers a wall below half of its maximum health as a reinforce job
 * (0x453E90) and a less damaged one as a repair job (0x453E30).
 */
class RepairWallTileTaskTest {

    @Test
    void wallBelowHalfHealthIsReinforceJobAboveIsRepair() {
        assertEquals(TaskType.CLAIM_WALL, taskType(49, 100));
        assertEquals(TaskType.REPAIR_WALL, taskType(50, 100));
        assertEquals(TaskType.REPAIR_WALL, taskType(99, 100));
        assertEquals(TaskType.CLAIM_WALL, taskType(49, 101));
        assertEquals(TaskType.REPAIR_WALL, taskType(50, 101));
    }

    private static TaskType taskType(int health, int maxHealth) {
        IMapTileInformation tile = (IMapTileInformation) Proxy.newProxyInstance(IMapTileInformation.class.getClassLoader(),
                new Class<?>[]{IMapTileInformation.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getHealth" ->
                health;
            case "getMaxHealth" ->
                maxHealth;
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
        IMapDataInformation<?> mapData = (IMapDataInformation<?>) Proxy.newProxyInstance(IMapDataInformation.class.getClassLoader(),
                new Class<?>[]{IMapDataInformation.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getTile" ->
                tile;
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
        IMapController mapController = (IMapController) Proxy.newProxyInstance(IMapController.class.getClassLoader(),
                new Class<?>[]{IMapController.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getMapData" ->
                mapData;
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
        return new RepairWallTileTask(null, mapController, new Point(1, 1), (short) 3).getTaskType();
    }

}

