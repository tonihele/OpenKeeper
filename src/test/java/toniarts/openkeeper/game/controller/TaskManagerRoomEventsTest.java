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
package toniarts.openkeeper.game.controller;

import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.jme3.math.Vector2f;
import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.TaskManager;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.BRIDGE_ROOM;
import static toniarts.openkeeper.game.controller.WorldHarness.BRIDGE_TERRAIN;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.WATER;

/**
 * The task manager reacts to what happens to the rooms and the land: bridges open new land, room changes
 * send the idle creatures back to choose
 */
class TaskManagerRoomEventsTest {

    private WorldHarness w;
    private GameWorldController world;
    private TaskManager taskManager;

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.addRoom(WorldFixtures.room(BRIDGE_ROOM, "Bridge", BRIDGE_TERRAIN, 50, 50, Room.TileConstruction.QUAD,
                Room.RoomFlag.BUILDABLE, Room.RoomFlag.PLACEABLE_ON_WATER));
        w.addCreature((short) 22);
        w.keepers.get(KEEPER).setGold(1000);
        w.fill(3, 4, 5, 4, WATER, WorldHarness.NEUTRAL);
        world = w.start();
        INavigationService navigation = WorldHarness.proxy(INavigationService.class, (method, args) -> switch (method.getName()) {
            case "isReachable", "isAccessible" -> true;
            case "findPath" -> new DefaultGraphPath<IMapTileInformation>();
            default -> WorldHarness.NOTHING;
        });
        taskManager = new TaskManager(w.entityData, world, world.getMapController(), world.getObjectsController(),
                world.getCreaturesController(), navigation, w.playerControllers.values(), w.levelInfo, w.positions(), w.settings);
    }

    @Test
    void buildingAndSellingABridgeLetsTheTaskManagerScanTheLandAroundIt() {
        w.build(3, 4, 5, 4, KEEPER, BRIDGE_ROOM);
        w.sell(3, 4, 5, 4, KEEPER);

        EntityId imp = world.getCreaturesController().spawnCreature((short) 1, KEEPER, 1, new Vector2f(4, 5),
                ICreaturesController.SpawnType.ENTRANCE);
        List<Boolean> results = new ArrayList<>();
        taskManager.addToUnemployedWorkerQueue(world.getCreaturesController().createController(imp), results::add);
        taskManager.processUnemployedWorkerQueue();
        assertEquals(List.of(true), results);
    }

    @Test
    void capturedBridgeIsScannedToo() {
        w.build(3, 4, 5, 4, KEEPER, BRIDGE_ROOM);

        world.getMapController().transferRoom(w.roomAt(4, 4), WorldHarness.RIVAL);
        world.getMapController().transferRoom(w.roomAt(4, 4), KEEPER);

        assertEquals(KEEPER, w.tile(4, 4).getOwnerId());
    }

    @Test
    void finishingARoomSelectionSendsIdleCreaturesBackToChoose() {
        EntityId knight = world.getCreaturesController().spawnCreature((short) 22, KEEPER, 1, new Vector2f(4, 5),
                ICreaturesController.SpawnType.ENTRANCE);
        ICreatureController creature = world.getCreaturesController().createController(knight);
        creature.getStateMachine().changeState(CreatureState.IDLE);

        w.build(2, 2, 2, 2, KEEPER, WorldHarness.TREASURY_ROOM);

        assertNotNull(creature.getStateMachine().getCurrentState());
        assertTrue(creature.isStopped());
    }
}
