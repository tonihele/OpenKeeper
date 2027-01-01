/*
 * Copyright (C) 2014-2019 OpenKeeper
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
package toniarts.openkeeper.game.controller.chicken;

import com.badlogic.gdx.ai.fsm.DefaultStateMachine;
import com.badlogic.gdx.ai.fsm.StateMachine;
import com.badlogic.gdx.ai.pfa.GraphPath;
import com.badlogic.gdx.math.Vector2;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.filter.FieldFilter;
import toniarts.openkeeper.utils.Point;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.List;
import java.util.Set;
import toniarts.openkeeper.game.component.ChickenAi;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.KeeperDefeated;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.StayThere;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.entity.EntityController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController;
import toniarts.openkeeper.game.controller.room.DoubleQuadController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.navigation.steering.SteeringUtils;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Controls an entity with {@link ChickenAi} component. Basically supports the
 * AI state machine.
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class ChickenController extends EntityController implements IChickenController {

    private static final Logger logger = System.getLogger(ChickenController.class.getName());

    /**
     * The tiles a free-range chicken looks at for creatures to run from, in
     * DK II's order: the eight around it from the north clockwise, then its
     * own (DKII.EXE table 0x6BC3B0)
     */
    private static final int[][] DODGE_TILES = {{0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, 0}};

    /**
     * The four tiles beside a chicken, which it steps to one at a time
     */
    private static final int[][] SIDE_TILES = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};

    private final INavigationService navigationService;
    private final IEntityPositionLookup entityPositionLookup;
    private final IGameTimer gameTimer;
    // TODO: All the data is not supposed to be on entities as they become too big, but I don't want these here either
    private final GameObject eggObject;
    private final GameObject chickenObject;
    private final StateMachine<IChickenController, ChickenState> stateMachine;
    private float motionless = 0;

    public ChickenController(EntityId entityId, EntityData entityData, GameObject eggObject, GameObject chickenObject,
            INavigationService navigationService, IGameTimer gameTimer, IObjectsController objectsController,
            IMapController mapController, IEntityPositionLookup entityPositionLookup) {
        super(entityId, entityData, objectsController, mapController);

        this.navigationService = navigationService;
        this.entityPositionLookup = entityPositionLookup;
        this.eggObject = eggObject;
        this.chickenObject = chickenObject;
        this.gameTimer = gameTimer;
        this.stateMachine = new DefaultStateMachine<>(this);
    }

    @Override
    public void navigateToRandomPoint() {
        final Position position = entityData.getComponent(entityId, Position.class);
        final Mobile mobile = entityData.getComponent(entityId, Mobile.class);
        final Owner owner = entityData.getComponent(entityId, Owner.class);
        final Stored roomStorage = entityData.getComponent(entityId, Stored.class);
        if (position != null && mobile != null && owner != null) {
            Point start = WorldUtils.vectorToPoint(position.position);

            // A Hatchery chicken that is off a Hatchery dies (DKII.EXE 0x4A2705)
            if (roomStorage != null) {
                IRoomController room = mapController.getRoomControllerByCoordinates(start);
                if (room == null || !room.hasObjectControl(AbstractRoomController.ObjectType.FOOD)) {
                    setDamage(getHealth());
                    return;
                }
            }

            // A chicken that a creature has picked to eat stays where it is (DKII.EXE 0x49CEA0)
            if (entityData.getComponent(entityId, StayThere.class) != null) {
                return;
            }

            // A free-range chicken dies before it steps when its keeper is beaten (DKII.EXE 0x4A2734) or when it is
            // on ground that does any damage, the healing Hero Lair too (0x4A275D)
            if (roomStorage == null && (entityData.findEntity(new FieldFilter<>(KeeperDefeated.class, "playerId", owner.ownerId), KeeperDefeated.class) != null
                    || mapController.getTerrain(mapController.getMapData().getTile(start)).getDamage() != 0)) {
                setDamage(getHealth());
                return;
            }
            Point destination = roomStorage != null ? getHatcheryStep(start, roomStorage) : getFreeRangeStep(start, owner.ownerId);
            if (destination != null) {
                createNavigation(start, destination, null);
            }
        }
    }

    /**
     * A chicken of the Hatchery steps to one of the four tiles beside it that
     * belong to its Hatchery, trying them in turn from a random one
     * (DKII.EXE 0x4A1F30)
     *
     * @param start where the chicken is
     * @param roomStorage the chicken's Hatchery
     * @return the tile to step to, {@code null} if there is none
     */
    private Point getHatcheryStep(Point start, Stored roomStorage) {
        int first = FastMath.nextRandomInt(0, SIDE_TILES.length - 1);
        for (int i = 0; i < SIDE_TILES.length; i++) {
            int[] offset = SIDE_TILES[(first + i) % SIDE_TILES.length];
            Point p = new Point(start.x + offset[0], start.y + offset[1]);
            IRoomController room = mapController.getRoomControllerByCoordinates(p);
            if (room != null && room.getEntityId().equals(roomStorage.room)) {
                return p;
            }
        }

        return null;
    }

    /**
     * A free-range chicken steps to one of the four tiles beside it on its
     * keeper's own land, trying them in turn from a random one. It keeps off
     * rock and the tiles with a door or a trap, stays on the same kind of
     * ground, and refuses a room tile unless it is the last one it tries
     * (DKII.EXE 0x4A26D0)
     *
     * @param start where the chicken is
     * @param ownerId the chicken's keeper
     * @return the tile to step to, {@code null} if there is none
     */
    private Point getFreeRangeStep(Point start, short ownerId) {
        int first = FastMath.nextRandomInt(0, SIDE_TILES.length - 1);
        for (int i = 0; i < SIDE_TILES.length; i++) {
            int[] offset = SIDE_TILES[(first + i) % SIDE_TILES.length];
            Point p = new Point(start.x + offset[0], start.y + offset[1]);
            IMapTileInformation tile = mapController.getMapData().getTile(p);
            if (tile == null || tile.getOwnerId() != ownerId || mapController.isSolid(p)
                    || (i < SIDE_TILES.length - 1 && mapController.getRoomControllerByCoordinates(p) != null)
                    || !isSameGround(start, p)
                    || entityPositionLookup.getEntitiesInLocation(p).stream().anyMatch(entity
                            -> entityData.getComponent(entity, DoorComponent.class) != null || entityData.getComponent(entity, TrapComponent.class) != null)) {
                continue;
            }
            return p;
        }

        return null;
    }

    /**
     * DK II marks the inside of a Combat Pit, a Prison and a Temple as ground
     * of its own, and a chicken doesn't step over that edge, not even at the
     * door (DKII.EXE 0x455000)
     *
     * @param start where the chicken is
     * @param p the tile beside it
     * @return true if the chicken can step from one to the other
     */
    private boolean isSameGround(Point start, Point p) {
        IRoomController room = mapController.getRoomControllerByCoordinates(p);
        if (room instanceof DoubleQuadController doubleQuad) {
            Set<Point> inside = doubleQuad.getInsideCoordinates();
            return inside.contains(start) == inside.contains(p);
        }

        return room == null || room.isTileAccessible(start, p);
    }

    @Override
    public boolean dodgeCreature() {
        Position position = entityData.getComponent(entityId, Position.class);
        if (position == null || entityData.getComponent(entityId, Stored.class) != null) {
            return false;
        }
        Point tile = WorldUtils.vectorToPoint(position.position);
        for (int[] offset : DODGE_TILES) {
            Point p = new Point(tile.x + offset[0], tile.y + offset[1]);
            if (mapController.getMapData().getTile(p) == null || mapController.isSolid(p)) {
                continue;
            }

            // DK II looks at the first creature of a tile only. One picked up or removed earlier in this tick has no
            // position but stays in the lookup until it updates, so it is not on the tile any more
            ICreatureController creature = entityPositionLookup.getEntityTypesInLocation(p, ICreatureController.class).stream()
                    .filter(c -> c.getPosition() != null).findFirst().orElse(null);
            if (creature == null || creature.canFly() || creature.isWorker()) {
                continue;
            }

            // Half a tile straight away from the creature, north when it stands right on the chicken
            Vector3f away = position.position.subtract(creature.getPosition()).setY(0);
            away = away.lengthSquared() == 0 ? new Vector3f(0, 0, -1) : away.normalizeLocal();
            Vector3f target = position.position.add(away.multLocal(WorldUtils.TILE_WIDTH / 2));
            Point targetTile = WorldUtils.vectorToPoint(target);
            if (mapController.getMapData().getTile(targetTile) != null && !mapController.isSolid(targetTile)) {
                entityData.setComponent(entityId, new Navigation(targetTile, null,
                        List.of(new Vector2(position.position.x, position.position.z), new Vector2(target.x, target.z))));
                return true;
            }
        }

        return false;
    }

    @Override
    public StateMachine<IChickenController, ChickenState> getStateMachine() {
        return stateMachine;
    }

    @Override
    public void growIntoChicken() {
        objectsController.transformToChicken(entityId);
    }

    @Override
    public boolean isStopped() {
        return entityData.getComponent(entityId, Navigation.class) == null;
    }

    private boolean createNavigation(Point currentLocation, Point destination, Point faceTarget) {
        GraphPath<IMapTileInformation> path = navigationService.findPath(currentLocation, destination, this);
        if (path == null) {
            logger.log(Level.WARNING, "No path from {0} to {1}", new Object[]{getChickenCoordinates(), destination});
            return true;
        }
        entityData.setComponent(entityId, new Navigation(destination, faceTarget, SteeringUtils.pathToList(path)));
        return false;
    }

    @Override
    public void stop() {
        // Note that this is the updatable stop, not the creature stop...
    }

    private void initState() {
        stateMachine.changeState(entityData.getComponent(entityId, ChickenAi.class).getChickenState());
    }

    @Override
    public boolean canFly() {
        Mobile mobile = entityData.getComponent(entityId, Mobile.class);
        return mobile.canFly;
    }

    @Override
    public boolean canWalkOnWater() {
        Mobile mobile = entityData.getComponent(entityId, Mobile.class);
        return mobile.canWalkOnWater;
    }

    @Override
    public boolean canWalkOnLava() {
        Mobile mobile = entityData.getComponent(entityId, Mobile.class);
        return mobile.canWalkOnLava;
    }

    @Override
    public boolean canMoveDiagonally() {
        return true;
    }

    @Override
    public void start() {

    }

    @Override
    public void processTick(float tpf) {

        /**
         * Hmm, I'm not sure how to do this, this is not ideal either, how to
         * control the state machine outside the controller. Should it be
         * allowed and should we just check that the current state matches the
         * state in the entity component
         */
        //CreatureAi creatureAi = entityData.getComponent(entityId, CreatureAi.class);
        if (stateMachine.getCurrentState() == null) {
            initState();
        }

        /**
         * The creatures have these time motionless stuff in different states,
         * they seem to equal to kind of re-evaluate what to do. We should
         * figure out a proper way to utilize these. We could also use the
         * delayed telegram stuff. The hard part is just to kind of figure out
         * the motionless part and not re-send messages always etc. We could
         * probably go with pretty much event driven AI.
         */
        if (isStopped()) {
            motionless += tpf;
        } else {
            motionless = 0;
        }

        stateMachine.update();

        // Also change our state component
        ChickenAi chickenAi = entityData.getComponent(entityId, ChickenAi.class);
        if (chickenAi == null || stateMachine.getCurrentState() != chickenAi.getChickenState()) {
            entityData.setComponent(entityId, new ChickenAi(gameTimer.getGameTime(), stateMachine.getCurrentState()));
        }
    }

    @Override
    public boolean isTimeToReEvaluate() {

        // See that we have been motionless for enough time, per state
        // TODO: now just 5 seconds, it is the default for imps
        return motionless >= 5f;
    }

    @Override
    public void resetReEvaluationTimer() {
        motionless = 0;
    }

    @Override
    public boolean isStateTimeExceeded() {

        // A chicken picked to eat pecks until its time runs out, then it may go again (DKII.EXE 0x4A24A0)
        StayThere stayThere = entityData.getComponent(entityId, StayThere.class);
        if (stayThere != null && stateMachine.getCurrentState() == ChickenState.PECKING) {
            if (gameTimer.getGameTime() < stayThere.endTime) {
                return false;
            }
            entityData.removeComponent(entityId, StayThere.class);
            return true;
        }
        double timeSpent = gameTimer.getGameTime() - entityData.getComponent(entityId, ChickenAi.class).stateStartTime;

        switch (stateMachine.getCurrentState()) {
            case HATCHING_START:
                return timeSpent >= getAnimationTime(eggObject, chickenObject, stateMachine.getCurrentState());
            case HATCHING_END:
                return timeSpent >= getAnimationTime(eggObject, chickenObject, stateMachine.getCurrentState());
            case PECKING:
                return timeSpent >= getAnimationTime(eggObject, chickenObject, stateMachine.getCurrentState()) * 2;
        }
        return false;
    }

    private static double getAnimationTime(GameObject eggObject, GameObject chickenObject, ChickenState state) {
        // TODO: we could cache and calculate these for all centrally, also include the starting and ending animation
        ArtResource animationResource = null;

        switch (state) {
            case HATCHING_START:
                animationResource = eggObject.getMeshResource();
                break;
            case HATCHING_END:
                animationResource = eggObject.getAdditionalResources().get(0);
                break;
            case PECKING:
                animationResource = chickenObject.getAdditionalResources().get(0);
                break;
        }

        int frames = animationResource.getData("frames");
        int fps = animationResource.getData("fps");
        return frames / (double) fps;
    }

    private Point getChickenCoordinates() {
        return WorldUtils.vectorToPoint(getPosition(entityData, entityId));
    }

}
