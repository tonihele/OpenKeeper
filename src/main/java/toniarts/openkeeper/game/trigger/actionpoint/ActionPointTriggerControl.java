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
package toniarts.openkeeper.game.trigger.actionpoint;


import com.simsilica.es.EntityId;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.object.IObjectController;
import toniarts.openkeeper.game.data.ActionPoint;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.game.trigger.TriggerControl;
import toniarts.openkeeper.game.trigger.TriggerGenericData;
import toniarts.openkeeper.tools.convert.map.Terrain;

/**
 *
 * @author ArchDemon
 */
public final class ActionPointTriggerControl extends TriggerControl {

    private static final Logger logger = System.getLogger(ActionPointTriggerControl.class.getName());

    private final ActionPoint ap;
    private final IEntityPositionLookup entityPositionLookup;
    private final boolean actionPointWithinMap;
    private final Set<Integer> warnedTriggers = new HashSet<>();

    public ActionPointTriggerControl(final IGameController gameController, final ILevelInfo levelInfo, final IGameTimer gameTimer,
            final IMapController mapController, final ICreaturesController creaturesController, int triggerId, ActionPoint ap,
            final PlayerService playerService, final IEntityPositionLookup entityPositionLookup) {
        super(gameController, levelInfo, gameTimer, mapController, creaturesController, playerService, triggerId);
        this.ap = ap;
        this.entityPositionLookup = entityPositionLookup;
        this.actionPointWithinMap = isActionPointWithinMap(ap, mapController);
    }

    @Override
    protected boolean isActive(TriggerGenericData trigger) {
        switch (trigger.getType()) {
            case AP_CONGREGATE_IN:
                return isCongregateActive(trigger);

            case AP_POSESSED_CREATURE_ENTERS:
                return isPossessedCreatureInActionPointActive(trigger);

            case AP_CLAIM_PART_OF: {
                short playerId = trigger.getUserData("playerId", short.class);
                return compare(trigger, countTiles(claimFilter(playerId, (short) 0)),
                        trigger.getUserData("value", int.class));
            }

            case AP_CLAIM_ALL_OF: {
                // DK II ignores the comparison and the value, the count has to equal the area (DKII.EXE 0x4B0D70)
                short playerId = trigger.getUserData("playerId", short.class);
                return countTiles(claimFilter(playerId, (short) 0)) == countTiles(claimFilter((short) 0, (short) 0));
            }

            case AP_SLAB_TYPES: {
                short playerId = trigger.getUserData("playerId", short.class);
                short terrainId = trigger.getUserData("terrainId", short.class);
                return compare(trigger, countTiles(claimFilter(playerId, terrainId)),
                        trigger.getUserData("value", int.class));
            }

            case AP_TAG_PART_OF: {
                short playerId = trigger.getUserData("playerId", short.class);
                // TODO check who tagged tile
                return compare(trigger, countTiles(tile -> tile.isSelected(playerId)),
                        trigger.getUserData("value", int.class));
            }

            case AP_TAG_ALL_OF:
                return isTagAllOfActive(trigger);

            default:
                return super.isActive(trigger);
        }
    }

    private boolean isCongregateActive(TriggerGenericData trigger) {
        if (!actionPointWithinMap) {
            warnOnce(trigger, "invalid action point rectangle");
            return false;
        }

        Short playerId = trigger.getUserData("playerId", short.class);
        Short targetId = trigger.getUserData("targetId", short.class);
        Short type = trigger.getUserData("targetType", short.class);
        Integer value = trigger.getUserData("value", int.class);
        if (playerId == null || targetId == null || type == null || value == null) {
            warnOnce(trigger, "missing required parameters");
            return false;
        }

        // DK II counts objects for target type six and creatures for every other
        // value (DKII.EXE 0x4B0D70). Stock maps use zero and three for creatures.
        // A targetId of zero means any type.
        int target = type == 6 ? countObjects(playerId, targetId) : countCreatures(playerId, targetId);
        return compare(trigger, target, value);
    }

    private boolean isTagAllOfActive(TriggerGenericData trigger) {
        if (!actionPointWithinMap) {
            warnOnce(trigger, "invalid action point rectangle");
            return false;
        }

        Short playerId = trigger.getUserData("playerId", short.class);
        if (playerId == null) {
            warnOnce(trigger, "missing player id");
            return false;
        }

        IMapDataInformation map = mapController.getMapData();
        int playerTaskCount = 0;
        int taggableTileCount = 0;
        for (int x = (int) ap.getStart().x; x <= (int) ap.getEnd().x; x++) {
            for (int y = (int) ap.getStart().y; y <= (int) ap.getEnd().y; y++) {
                IMapTileInformation tile = map.getTile(x, y);
                if (tile == null) {
                    warnOnce(trigger, "missing map tile at " + x + "," + y);
                    return false;
                }

                // Reverse engineering shows that type 69 counts this player's
                // excavation tasks independently from the current taggable
                // terrain count; the two counts are not matched by tile identity.
                if (tile.isSelected(playerId)) {
                    playerTaskCount++;
                }

                Terrain terrain = mapController.getTerrain(tile);
                if (terrain == null || terrain.getFlags() == null) {
                    warnOnce(trigger, "terrain is unavailable for tile " + x + "," + y);
                    return false;
                }
                if (terrain.getFlags().contains(Terrain.TerrainFlag.TAGGABLE)) {
                    taggableTileCount++;
                }
            }
        }

        // Reverse-engineered type 69 ignores comparison/value and uses a literal >=.
        // Therefore an area with no taggable tiles evaluates as 0 >= 0.
        return playerTaskCount >= taggableTileCount;
    }

    private boolean isPossessedCreatureInActionPointActive(TriggerGenericData trigger) {
        if (!actionPointWithinMap) {
            warnOnce(trigger, "invalid action point rectangle");
            return false;
        }

        Short playerId = trigger.getUserData("playerId", short.class);
        Short targetId = trigger.getUserData("targetId", short.class);
        Short type = trigger.getUserData("targetType", short.class);
        if (playerId == null || targetId == null || type == null) {
            warnOnce(trigger, "missing required parameters");
            return false;
        }

        if (type == 6) {
            // Do not equate OpenKeeper's InHand state with DK2's object Possessed flag without evidence.
            logStub(trigger, "possessed-object selector is unsupported");
            return false;
        }

        if (creaturesController == null) {
            warnOnce(trigger, "creature service is unavailable");
            return false;
        }

        if (playerId == 0) {
            var players = levelInfo == null ? null : levelInfo.getPlayers();
            if (players == null) {
                warnOnce(trigger, "player list is unavailable for an any-player selector");
                return false;
            }
            for (short ownerId : players.keySet()) {
                if (isPossessedCreatureInActionPoint(ownerId, targetId)) {
                    return true;
                }
            }
            return false;
        }
        return isPossessedCreatureInActionPoint(playerId, targetId);
    }

    private boolean isPossessedCreatureInActionPoint(short playerId, short targetId) {
        // DK2 type 70 is an existence condition over the action-point rectangle, not an edge counter.
        EntityId entityId = creaturesController.getPossessedCreature(playerId);
        if (entityId == null || !creaturesController.isValidEntity(entityId)) {
            return false;
        }

        ICreatureController creature = creaturesController.createController(entityId);
        if (creature == null || creature.getCreature() == null
                || (targetId != 0 && creature.getCreature().getCreatureId() != targetId)) {
            return false;
        }

        // Read the creature's current tile directly. The position-system tile cache is refreshed
        // after action-point triggers in GameController.processTick().
        IMapTileInformation tile = creature.getTile();
        return tile != null && tile.getX() >= ap.getStart().x && tile.getX() <= ap.getEnd().x
                && tile.getY() >= ap.getStart().y && tile.getY() <= ap.getEnd().y;
    }

    private void warnOnce(TriggerGenericData trigger, String reason) {
        if (warnedTriggers.add(trigger.getId())) {
            logger.log(Level.WARNING, "{0} trigger {1}: {2}", new Object[]{trigger.getType(), trigger.getId(), reason});
        }
    }

    private int countCreatures(short playerId, short targetId) {
        int count = 0;
        for (int x = (int) ap.getStart().x; x <= (int) ap.getEnd().x; x++) {
            for (int y = (int) ap.getStart().y; y <= (int) ap.getEnd().y; y++) {
                for (ICreatureController creature : entityPositionLookup.getEntityTypesInLocation(x, y, ICreatureController.class)) {
                    if ((playerId == 0 || creature.getOwnerId() == playerId)
                            && (targetId == 0 || creature.getCreature().getCreatureId() == targetId)) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    private int countObjects(short playerId, short targetId) {
        int count = 0;
        for (int x = (int) ap.getStart().x; x <= (int) ap.getEnd().x; x++) {
            for (int y = (int) ap.getStart().y; y <= (int) ap.getEnd().y; y++) {
                for (IObjectController object : entityPositionLookup.getEntityTypesInLocation(x, y, IObjectController.class)) {
                    if ((playerId == 0 || object.getOwnerId() == playerId)
                            && (targetId == 0 || object.getObjectId() == targetId)) {
                        count++;
                    }
                }
            }
        }
        return count;
    }

    /**
     * The tiles that count for the claim and slab type conditions, the way DK
     * II counts them (DKII.EXE 0x4B07E0). With a terrain the tile has to be of
     * that terrain. Without one, a player's tiles only count on ownable
     * terrain. With neither, every tile counts.
     *
     * @param playerId the tile owner, 0 for any
     * @param terrainId the terrain, 0 for none
     * @return the filter for the tiles
     */
    private Predicate<IMapTileInformation> claimFilter(short playerId, short terrainId) {
        return tile -> (playerId == 0 || playerId == tile.getOwnerId())
                && (terrainId != 0 ? terrainId == tile.getTerrainId()
                        : playerId == 0 || mapController.getTerrain(tile).getFlags().contains(Terrain.TerrainFlag.OWNABLE));
    }

    private int countTiles(Predicate<IMapTileInformation> filter) {
        IMapDataInformation map = mapController.getMapData();
        int count = 0;
        for (int x = (int) ap.getStart().x; x <= (int) ap.getEnd().x; x++) {
            for (int y = (int) ap.getStart().y; y <= (int) ap.getEnd().y; y++) {
                if (filter.test(map.getTile(x, y))) {
                    count++;
                }
            }
        }
        return count;
    }

    private static boolean isActionPointWithinMap(ActionPoint ap, IMapController mapController) {
        if (ap == null || mapController == null) {
            return false;
        }

        IMapDataInformation map = mapController.getMapData();
        if (map == null) {
            return false;
        }
        return ap.getStart().x >= 0 && ap.getStart().y >= 0
                && ap.getEnd().x >= ap.getStart().x && ap.getEnd().y >= ap.getStart().y
                && ap.getEnd().x < map.getWidth() && ap.getEnd().y < map.getHeight();
    }
}
