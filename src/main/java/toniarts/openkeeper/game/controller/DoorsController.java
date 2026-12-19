/*
 * Copyright (C) 2014-2017 OpenKeeper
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

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.Entity;
import com.simsilica.es.EntitySet;
import com.simsilica.es.filter.FieldFilter;
import com.simsilica.es.EntityId;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.DoorPicked;
import toniarts.openkeeper.game.component.DoorViewState;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.HealthGain;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.component.Trigger;
import toniarts.openkeeper.game.controller.door.DoorController;
import toniarts.openkeeper.game.controller.door.IDoorController;
import toniarts.openkeeper.game.listener.MapListener;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Thing;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * This is a controller that controls all the doors in the world TODO:
 * Hmm, should this be more a factory/loader maybe, or if this offers the
 * ability to load / save, then it is fine
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class DoorsController implements IDoorsController {

    private static final Logger logger = System.getLogger(DoorsController.class.getName());

    private IKwdFile kwdFile;
    private EntityData entityData;
    private Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings;
    private IMapController mapController;
    private IGameController gameController;
    private ILevelInfo levelInfo;

    public DoorsController() {
        // For serialization
    }

    /**
     * Load doors from a KWD file straight (new game)
     *
     * @param kwdFile the KWD file
     * @param entityData the entity controller
     * @param gameSettings the game settings
     * @param mapController the map controller
     * @param gameController
     * @param levelInfo
     */
    public DoorsController(IKwdFile kwdFile, EntityData entityData, Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings,
            IMapController mapController, IGameController gameController, ILevelInfo levelInfo) {
        this.kwdFile = kwdFile;
        this.entityData = entityData;
        this.gameSettings = gameSettings;
        this.mapController = mapController;
        this.gameController = gameController;
        this.levelInfo = levelInfo;

        // Load doors
        loadDoors();

        // The doors fall when the terrain around them changes
        mapController.addListener(new DoorFallListener());
    }

    @Override
    public int getDoorCount(short playerId, short doorId, DoorCountMode mode) {
        // Blueprints have no Health until built; ownership and DoorComponent define the roster.
        EntitySet entities = entityData.getEntities(new FieldFilter<>(Owner.class, "ownerId", playerId),
                Owner.class, DoorComponent.class);
        try {
            int count = 0;
            for (Entity entity : entities) {
                DoorComponent door = entity.get(DoorComponent.class);
                if (doorId != 0 && door.doorId != doorId) {
                    continue;
                }
                if ((mode == DoorCountMode.BLUEPRINTS && !door.blueprint)
                        || (mode == DoorCountMode.BUILT && door.blueprint)) {
                    continue;
                }
                count++;
            }
            return count;
        } finally {
            entities.release();
        }
    }

    private void loadDoors() {
        for (Thing.Door door : kwdFile.getThings(Thing.Door.class)) {
            try {
                if (levelInfo.getPlayer(door.getPlayerId()) == null) {
                    continue;
                }
                EntityId entity = loadDoor(door);

                // A door the level puts where it can't stand falls right away
                if (!isStanding(entity)) {
                    entityData.removeEntity(entity);
                }
            } catch (Exception ex) {
                logger.log(Level.WARNING, "Could not load Thing.", ex);
            }
        }
    }

    private EntityId loadDoor(Thing.Door door) {
        return loadDoor(door.getPosX(), door.getPosY(), door.getDoorId(), door.getPlayerId(), door.getTriggerId() != 0 ? door.getTriggerId() : null, door.getFlag() == Thing.Door.DoorFlag.LOCKED, door.getFlag() == Thing.Door.DoorFlag.BLUEPRINT);
    }

    private EntityId loadDoor(int x, int y, short doorId, short ownerId, Integer triggerId, boolean locked, boolean blueprint) {
        EntityId entity = entityData.createEntity();
        entityData.setComponent(entity, new DoorComponent(doorId, locked, blueprint));
        entityData.setComponent(entity, new Owner(ownerId, ownerId));

        // Move to the center of the tile
        Vector3f pos = WorldUtils.pointToVector3f(x, y);
        pos.y = WorldUtils.FLOOR_HEIGHT;
        float rotation = 0;
        if (!DoorPlacementValidator.isBetweenWallsEastAndWest(mapController, x, y)
                && DoorPlacementValidator.isBetweenWallsNorthAndSouth(mapController, x, y)) {
            rotation = -FastMath.HALF_PI;
        }
        entityData.setComponent(entity, new Position(rotation, pos));

        // Add additional components
        Door door = kwdFile.getDoorById(doorId);
        if (door.getTrapTypeId() > 0) {
            entityData.setComponent(entity, new TrapComponent(door.getTrapTypeId()));
        }

        // Health
        if (!blueprint) {
            setBuilt(entity, door);
        }

        // Trigger
        if (triggerId != null) {
            entityData.setComponent(entity, new Trigger(triggerId));
        }

        // Add some interaction properties
        entityData.setComponent(entity, new Interaction(true, false, false, false, false));

        // The visual state
        entityData.setComponent(entity, new DoorViewState(doorId, locked, blueprint, false));

        return entity;
    }

    private void setBuilt(EntityId entity, Door door) {
        entityData.setComponent(entity, new Health(door.getHealth(), door.getHealth()));

        // The door gains its health gain back once a second. DK II starts the timer of every door at
        // zero, not at the time it is placed (CDoor_init 0x4A5070), so a door placed later gains it on
        // every tick until the timer catches up with the game time (door tick 0x4A55F0)
        if (door.getHealthGain() > 0) {
            entityData.setComponent(entity, new HealthGain(door.getHealthGain(), 0.0));
        }
    }

    @Override
    public EntityId addDoor(short doorId, Point tile, short ownerId) {
        EntityId entity = loadDoor(tile.x, tile.y, doorId, ownerId, null, false, false);

        // A door the script puts where it can't stand falls right away
        if (!isStanding(entity)) {
            entityData.removeEntity(entity);
        }
        return entity;
    }

    @Override
    public EntityId addDoorBlueprint(short doorId, Point tile, short ownerId) {
        return loadDoor(tile.x, tile.y, doorId, ownerId, null, false, true);
    }

    @Override
    public void buildDoor(EntityId blueprint) {
        DoorComponent doorComponent = entityData.getComponent(blueprint, DoorComponent.class);
        if (doorComponent == null || !doorComponent.blueprint) {
            return;
        }

        setBuilt(blueprint, kwdFile.getDoorById(doorComponent.doorId));
        entityData.setComponent(blueprint, new DoorComponent(doorComponent.doorId, doorComponent.locked, false));
        DoorViewState viewState = entityData.getComponent(blueprint, DoorViewState.class);
        if (viewState != null) {
            entityData.setComponent(blueprint, new DoorViewState(viewState.doorId, viewState.locked, false, viewState.open));
        }
    }

    @Override
    public void pickDoor(EntityId door) {
        DoorComponent doorComponent = entityData.getComponent(door, DoorComponent.class);
        if (doorComponent != null && !doorComponent.blueprint) {
            entityData.setComponent(door, new DoorPicked(gameSettings.get(Variable.MiscVariable.MiscType.DOOR_PICKED_TIME_SECONDS).getValue()));
        }
    }

    /**
     * A door, built or a blueprint, stands only on a tile of its keeper. A
     * door that is not a barricade also needs the two walls it was turned to
     * stand between, any solid tile does (DKII.EXE door tick 0x4A55F0)
     */
    private boolean isStanding(EntityId entity) {
        Position position = entityData.getComponent(entity, Position.class);
        Point tile = WorldUtils.vectorToPoint(position.position);
        IMapTileInformation mapTile = mapController.getMapData().getTile(tile);
        if (mapTile == null || mapTile.getOwnerId() != entityData.getComponent(entity, Owner.class).ownerId) {
            return false;
        }

        Door door = kwdFile.getDoorById(entityData.getComponent(entity, DoorComponent.class).doorId);
        if (door.getFlags().contains(Door.DoorFlag.IS_BARRICADE)) {
            return true;
        }

        // The door is turned to stand between walls north and south, otherwise it stands between east and west
        if (position.rotation != 0) {
            return DoorPlacementValidator.isBetweenWallsNorthAndSouth(mapController, tile.x, tile.y);
        }
        return DoorPlacementValidator.isBetweenWallsEastAndWest(mapController, tile.x, tile.y);
    }

    @Override
    public OptionalInt sellDoor(Collection<EntityId> entitiesOnTile, short playerId) {
        for (EntityId entity : entitiesOnTile) {
            DoorComponent doorComponent = entityData.getComponent(entity, DoorComponent.class);
            Owner owner = entityData.getComponent(entity, Owner.class);
            if (doorComponent == null || owner == null || owner.ownerId != playerId) {
                continue;
            }

            // A blueprint returns the same as a built door. The share is the one of the rooms, the original doesn't
            // use DOOR_SELL_VALUE_PERCENTAGE_OF_COST
            Door door = kwdFile.getDoorById(doorComponent.doorId);
            int sellValuePercentage = (int) gameSettings.get(Variable.MiscVariable.MiscType.ROOM_SELL_VALUE_PERCENTAGE_OF_COST).getValue();
            entityData.removeEntity(entity);

            return OptionalInt.of(door.getGoldCost() * sellValuePercentage / 100);
        }

        return OptionalInt.empty();
    }

    @Override
    public IDoorController createController(EntityId entityId) {
        DoorComponent doorComponent = entityData.getComponent(entityId, DoorComponent.class);
        if (doorComponent == null) {
            throw new RuntimeException("Entity " + entityId + " doesn't represent a door!");
        }
        return new DoorController(entityId, entityData, kwdFile.getDoorById(doorComponent.doorId), gameController.getGameWorldController().getObjectsController(), gameController.getGameWorldController().getMapController()
        );
    }

    @Override
    public boolean isValidEntity(EntityId entityId) {
        return entityData.getComponent(entityId, DoorComponent.class) != null;
    }

    /**
     * Lets the doors fall that lost their tile or their walls. A door depends
     * only on its own tile and the tiles next to it, so only the doors on and
     * next to the changed tiles are checked
     */
    private final class DoorFallListener implements MapListener {

        @Override
        public void onTilesChange(List<Point> updatedTiles) {
            Set<Point> tiles = new HashSet<>();
            for (Point updatedTile : updatedTiles) {
                tiles.addAll(Arrays.asList(WorldUtils.getSurroundingTiles(mapController.getMapData(), updatedTile, false)));
            }

            IEntityPositionLookup entityPositionLookup = gameController.getEntityLookupService();
            for (Point tile : tiles) {
                for (EntityId entity : entityPositionLookup.getEntitiesInLocation(tile)) {

                    // Nothing is left of a fallen door, no crate and no gold
                    if (isValidEntity(entity) && !isStanding(entity)) {
                        entityData.removeEntity(entity);
                    }
                }
            }
        }

        @Override
        public void onTileFlash(List<Point> points, boolean enabled, short keeperId) {
            // Not interested
        }

        @Override
        public void onTilesReveal(List<Point> points, boolean explore, short keeperId) {
            // Not interested
        }

        @Override
        public void onFogOfWarDisabled(short keeperId) {
            // Not interested
        }

        @Override
        public void onFogOfWarReset(short keeperId) {
            // Not interested
        }

        @Override
        public void onSightOfEvil(Point centre, int radius, int durationTicks, short keeperId) {
            // Not interested
        }

    }

}
