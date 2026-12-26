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
package toniarts.openkeeper.game.logic;

import com.jme3.math.Vector3f;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import java.util.Map;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TrapViewState;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.tools.convert.map.Trap;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * A Guard Post reports enemies. On eight game ticks of every sixteen it looks
 * for an enemy creature it can see within the level's guard post reporting
 * distance, 7 tiles in the original levels. It then weighs the threat of that
 * enemy's side within 5 tiles of the enemy against its own keeper's there, and
 * while the enemy has more than three quarters of the keeper's it sends the
 * creatures on guard in the keeper's nearest Guard Room to the enemy, one
 * after another until their threat makes up the difference. It sends nobody
 * while a creature that was called is already on its way to a spot within 5
 * tiles of the enemy, and a keeper without a Guard Room has nobody to send
 * (DKII.EXE 0x4A84E0, 0x4C61C0, 0x4FAC40, 0x4754D0).
 */
public final class GuardPostSystem implements IGameLogicUpdatable {

    private final EntityData entityData;
    private final ILevelInfo levelInfo;
    private final IEntityPositionLookup entityPositionLookup;
    private final IGameTimer gameTimer;
    private final int reportingDistance;
    private final EntitySet posts;
    private final GuardDispatcher guardDispatcher;

    /**
     * The Guard Posts' reports
     *
     * @param entityData the entity data
     * @param gameSettings the level variables, for the reporting distance
     * @param levelInfo the level, for the traps, the ticks and who is whose
     * enemy
     * @param mapController the map, for the Guard Rooms
     * @param entityPositionLookup finds the creatures around a spot and tells
     * what the post sees
     * @param creaturesController the creatures that are sent
     * @param gameTimer the game time
     */
    public GuardPostSystem(EntityData entityData, Map<MiscType, Variable.MiscVariable> gameSettings, ILevelInfo levelInfo,
            IMapController mapController, IEntityPositionLookup entityPositionLookup, ICreaturesController creaturesController,
            IGameTimer gameTimer) {
        this.entityData = entityData;
        this.levelInfo = levelInfo;
        this.entityPositionLookup = entityPositionLookup;
        this.gameTimer = gameTimer;
        reportingDistance = (int) gameSettings.get(MiscType.GUARD_POST_REPORTING_DISTANCE_TILES).getValue();

        posts = entityData.getEntities(TrapViewState.class, Owner.class, Position.class);
        guardDispatcher = new GuardDispatcher(entityData, mapController, entityPositionLookup, creaturesController);
    }

    @Override
    public void processTick(float tpf) {
        posts.applyChanges();

        // The posts take turns by their id, eight ticks on and eight off
        long tick = Math.round(gameTimer.getGameTime() * levelInfo.getLevelData().getGameLevel().getTicksPerSec());
        for (Entity post : posts) {
            TrapViewState trap = post.get(TrapViewState.class);
            if (!trap.blueprint && ((tick + post.getId().getId()) & 8) != 0
                    && levelInfo.getLevelData().getTrapById(trap.trapId).getFlags().contains(Trap.TrapFlag.GUARD_POST)) {
                report(post.get(Position.class).position, post.get(Owner.class).ownerId);
            }
        }
    }

    private void report(Vector3f postPosition, short ownerId) {
        Keeper keeper = levelInfo.getPlayer(ownerId);
        IRoomController guardRoom = guardDispatcher.getNearestGuardRoom(WorldUtils.vectorToPoint(postPosition), ownerId);
        EntityId enemy = keeper != null && guardRoom != null ? findEnemy(postPosition, keeper) : null;
        if (enemy == null) {
            return;
        }

        Vector3f enemyPosition = entityData.getComponent(enemy, Position.class).position;
        Point enemyTile = WorldUtils.vectorToPoint(enemyPosition);
        int threatToMeet = guardDispatcher.getThreat(entityData.getComponent(enemy, Owner.class).ownerId, enemyPosition)
                - guardDispatcher.getThreat(ownerId, enemyPosition) * 3 / 4;
        if (threatToMeet <= 0 || guardDispatcher.isSomebodyOnTheWay(ownerId, enemyTile)) {
            return;
        }

        guardDispatcher.send(guardRoom, ownerId, enemyTile, threatToMeet);
    }

    private EntityId findEnemy(Vector3f postPosition, Keeper keeper) {
        Point postTile = WorldUtils.vectorToPoint(postPosition);
        for (int x = postTile.x - reportingDistance; x <= postTile.x + reportingDistance; x++) {
            for (int y = postTile.y - reportingDistance; y <= postTile.y + reportingDistance; y++) {
                for (EntityId entityId : entityPositionLookup.getEntitiesInLocation(x, y)) {
                    Owner owner = entityData.getComponent(entityId, Owner.class);

                    // A captive can't be attacked, so it isn't reported (0x45A8B0)
                    if (owner != null && keeper.isEnemy(owner.ownerId) && guardDispatcher.isStanding(entityId)
                            && entityData.getComponent(entityId, CreatureImprisoned.class) == null
                            && entityData.getComponent(entityId, CreatureTortured.class) == null
                            && guardDispatcher.isWithin(entityId, postPosition, reportingDistance)
                            && entityPositionLookup.hasLineOfSight(postPosition, entityData.getComponent(entityId, Position.class).position)) {
                        return entityId;
                    }
                }
            }
        }

        return null;
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        posts.release();
    }

}
