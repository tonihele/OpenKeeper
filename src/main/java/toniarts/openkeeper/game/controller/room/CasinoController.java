/*
 * Copyright (C) 2014-2015 OpenKeeper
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
package toniarts.openkeeper.game.controller.room;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.Casino;
import toniarts.openkeeper.game.component.Casino.PayOut;
import toniarts.openkeeper.game.component.CasinoDisco;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.ObjectViewState.GameObjectAnimState;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.room.storage.RoomGamblerControl;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * The casino
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class CasinoController extends NormalRoomController {

    private static final short OBJECT_PAY_OUT_ADJUSTER_ID = 95;

    private EntityId payOutAdjuster;
    public static final short ROULETTE_TABLE_OBJECT_ID = 87;
    public static final short ROULETTE_WHEEL_OBJECT_ID = 30;
    public static final short ALCOVE_BARRELS_OBJECT_ID = 68;
    /**
     * How far the roulette wheels are from the centre of their table, 2000 of
     * the 4096 units of a tile in the original
     */
    private static final float ROULETTE_WHEEL_OFFSET = 2000f / 4096;

    private final IGameTimer gameTimer;
    private final Set<EntityId> rouletteWheels = new HashSet<>();

    public CasinoController(EntityId entityId, EntityData entityData, IKwdFile kwdFile,
            RoomInstance roomInstance, IObjectsController objectsController, IGameTimer gameTimer) {
        super(entityId, entityData, kwdFile, roomInstance, objectsController, ObjectType.GAMBLER);

        this.gameTimer = gameTimer;

        if (getEntityComponent(Casino.class) == null) {
            setPayOut(PayOut.SMILES);
        }
    }

    @Override
    public void construct() {
        super.construct();

        addObjectControl(new RoomGamblerControl(kwdFile, this, entityData, gameTimer));
    }

    private void removeRouletteWheels() {
        for (EntityId wheel : rouletteWheels) {
            entityData.removeEntity(wheel);
        }
        rouletteWheels.clear();
    }

    @Override
    protected RoomObjectLayout getRoomObjectLayout() {
        return RoomObjectLayout.ALLOW_DIAGONAL_NEIGHBOUR_ONLY;
    }

    /**
     * Picks the Casino a creature goes to dance in while a disco is running
     * (DK II 0x4D75F0). Only Casinos in disco mode that are standing, reachable
     * and have room for one more gambler count. There is no fallback to a Casino
     * that is not in disco mode
     *
     * @param entityData the entity data
     * @param casinosOldestFirst the Casinos of the keeper, oldest first
     * @param reachable tells whether the creature can reach the Casino
     * @return the Casino, or {@code null} if none qualifies
     */
    public static IRoomController findDiscoCasino(EntityData entityData, Collection<IRoomController> casinosOldestFirst,
            Predicate<IRoomController> reachable) {
        for (IRoomController casino : casinosOldestFirst) {
            if (entityData.getComponent(casino.getEntityId(), CasinoDisco.class) != null && !casino.isDestroyed()
                    && reachable.test(casino)
                    && casino.getUsedCapacity(ObjectType.GAMBLER) + 1 <= casino.getMaxCapacity(ObjectType.GAMBLER)) {
                return casino;
            }
        }
        return null;
    }

    /**
     * Gets how the casino pays out
     *
     * @return the pay out setting
     */
    public PayOut getPayOut() {
        return getEntityComponent(Casino.class).payOut;
    }

    /**
     * Sets how the casino pays out
     *
     * @param payOut the pay out setting
     */
    public void setPayOut(PayOut payOut) {
        entityData.setComponent(entityId, new Casino(payOut));
        showPayOut();
    }

    /**
     * The pay out adjuster has no model of its own, it shows one of its two
     * indicators: the first one while the Casino pays out in smiles, the second
     * one when it takes money (DK II 0x4D6890)
     */
    private void showPayOut() {
        ObjectViewState viewState = payOutAdjuster != null ? entityData.getComponent(payOutAdjuster, ObjectViewState.class) : null;
        if (viewState != null) {
            entityData.setComponent(payOutAdjuster, new ObjectViewState(viewState.objectId, viewState.state,
                    getPayOut() == PayOut.SMILES ? GameObjectAnimState.ADDITIONAL_RESOURCE_1 : GameObjectAnimState.ADDITIONAL_RESOURCE_2,
                    viewState.visible));
        }
    }

    @Override
    public boolean switchFurniture(EntityId furniture) {
        ObjectComponent objectComponent = entityData.getComponent(furniture, ObjectComponent.class);
        if (objectComponent == null || objectComponent.objectId != OBJECT_PAY_OUT_ADJUSTER_ID) {
            return false;
        }

        // The pay out adjuster switches how the casino pays out, like in DK II. A controller built again on the
        // room's entities took the furniture over without placing it, so this is the adjuster to show it on
        payOutAdjuster = furniture;
        setPayOut(getPayOut() == PayOut.SMILES ? PayOut.MONEY : PayOut.SMILES);
        return true;
    }

    @Override
    protected void constructObjects() {
        removeRouletteWheels();
        removePayOutAdjuster();
        super.constructObjects();

        // Like in DK II, the pay out adjuster takes the place of the first piece of furniture that has no
        // furniture in the row above it (0x4D6ED0). It is placed before the roulette wheels, as DK II
        // puts no furniture on its tile (0x4EDFC0), so a table it replaces leaves no wheels behind
        Map<Point, EntityId> furnitureByTile = new HashMap<>();
        for (EntityId piece : floorFurniture) {
            Position position = entityData.getComponent(piece, Position.class);
            if (position != null) {
                furnitureByTile.put(WorldUtils.vectorToPoint(position.position), piece);
            }
        }
        for (Point p : roomInstance.getCoordinates()) {
            EntityId piece = furnitureByTile.get(p);
            if (piece != null && !furnitureByTile.containsKey(new Point(p.x - 1, p.y - 1))
                    && !furnitureByTile.containsKey(new Point(p.x, p.y - 1))
                    && !furnitureByTile.containsKey(new Point(p.x + 1, p.y - 1))) {
                floorFurniture.remove(piece);
                entityData.removeEntity(piece);
                payOutAdjuster = objectsController.loadObject(OBJECT_PAY_OUT_ADJUSTER_ID, roomInstance.getOwnerId(), p.x, p.y);
                showPayOut();
                break;
            }
        }

        // As in the original (0x4EDFC0), every roulette table gets two roulette wheels, one at each end.
        // The gamblers spin them.

        for (EntityId furniture : floorFurniture) {
            ObjectComponent object = entityData.getComponent(furniture, ObjectComponent.class);
            if (object != null && object.objectId == ROULETTE_TABLE_OBJECT_ID) {
                Vector3f table = entityData.getComponent(furniture, Position.class).position;
                rouletteWheels.add(objectsController.loadObject(ROULETTE_WHEEL_OBJECT_ID, (short) 0,
                        table.add(0, 0, ROULETTE_WHEEL_OFFSET), 0));
                rouletteWheels.add(objectsController.loadObject(ROULETTE_WHEEL_OBJECT_ID, (short) 0,
                        table.add(0, 0, -ROULETTE_WHEEL_OFFSET), 0));
            }
        }
    }

    @Override
    public void remove() {
        removeRouletteWheels();
        super.remove();

        removePayOutAdjuster();
    }

    private void removePayOutAdjuster() {
        if (payOutAdjuster != null) {
            entityData.removeEntity(payOutAdjuster);
            payOutAdjuster = null;
        }
    }

}
