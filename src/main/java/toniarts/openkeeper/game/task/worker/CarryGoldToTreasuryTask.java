/*
 * Copyright (C) 2014-2016 OpenKeeper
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

import com.jme3.math.Vector2f;
import java.util.Map;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.game.controller.IGameWorldController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.task.AbstractRoomTask;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Carry gold to treasury
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class CarryGoldToTreasuryTask extends AbstractRoomTask {

    private static final int DUNGEON_HEART_TILES = 16;

    private final IGameWorldController gameWorldController;
    private final IObjectsController objectsController;
    private final Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings;
    private boolean executed = false;

    public CarryGoldToTreasuryTask(final INavigationService navigationService, final IMapController mapController,
            Point p, short playerId, final IRoomController room, final IGameWorldController gameWorldController,
            IObjectsController objectsController, Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings) {
        super(navigationService, mapController, p, playerId, room);
        this.gameWorldController = gameWorldController;
        this.objectsController = objectsController;
        this.gameSettings = gameSettings;
    }

    @Override
    public boolean isValid(ICreatureController creature) {

        // DK II looks for a room with space only when the trip starts (0x464400). The walk goes on when the room fills up
        // on the way (0x470C80), and the creature sees at the room how much still fits (0x466AC0)
        return !executed && !room.isRemoved() && room.getOwnerId() == playerId && !room.isDestroyed();
    }

    @Override
    public Vector2f getTarget(ICreatureController creature) {
        return WorldUtils.pointToVector2f(getTaskLocation()); // FIXME 0.5f not needed?
    }

    @Override
    protected ObjectType getRoomObjectType() {
        return ObjectType.GOLD;
    }

    @Override
    public void executeTask(ICreatureController creature, float executionDuration) {
        int gold = creature.getGold();
        int left = gameWorldController.addGold(playerId, getTaskLocation(), gold);
        if (left > 0 && room.isDungeonHeart()) {

            // DK II (0x466AC0) measures a Dungeon Heart's room with the Treasury's gold per tile, so the creature
            // hands over more than the heart can hold, and what doesn't fit lands as loose gold (0x4F3C60)
            int space = DUNGEON_HEART_TILES * (int) gameSettings.get(Variable.MiscVariable.MiscType.MAX_GOLD_PER_TREASURY_TILE).getValue()
                    - room.getObjectControl(ObjectType.GOLD).getCurrentCapacity();
            int loose = Math.min(left, space);
            if (loose > 0) {
                objectsController.addLooseGold(getTaskLocation().x, getTaskLocation().y, loose,
                        (int) gameSettings.get(Variable.MiscVariable.MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY).getValue());
                left -= loose;
            }
        }
        int stored = gold - left;
        creature.substractGold(stored);

        // Like DK II (0x466AC0), the coins only clink when there was room for some of the gold
        if (stored > 0) {
            creature.fireEvent(GameEventType.CREATURE_STORE_GOLD, getTaskLocation());
        }

        // This is a one timer
        executed = true;
    }

    @Override
    public TaskType getTaskType() {
        return TaskType.CARRY_GOLD_TO_TREASURY;
    }

}
