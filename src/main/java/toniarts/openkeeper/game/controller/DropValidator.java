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

import java.util.Set;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.utils.Point;

/**
 * Shared drop rules for the keeper hand, used by both client and server
 */
public final class DropValidator {

    private static final short ROOM_PORTAL = 3;
    private static final short ROOM_DUNGEON_HEART = 5;
    private static final short ROOM_PRISON = 11;
    private static final short ROOM_COMBAT_PIT = 16;
    private static final short ROOM_HERO_PORTAL = 25;

    private DropValidator() {
    }

    /**
     * Whether the keeper can drop a thing from the hand on a tile. Everything
     * can be dropped on the keeper's own land, workers also on unclaimed and
     * neutral land. A Hero Toolbox creature of My Pet Dungeon also goes back on
     * the Hero Lair (DKII.EXE 0x40D8F0). Never on solid terrain, water or lava.
     *
     * @param interaction the interaction of the dropped thing
     * @param tool whether the dropped thing is a Hero Toolbox creature
     * @param tile the tile to drop on
     * @param terrain the terrain of the tile
     * @param playerId the dropping keeper
     * @return whether the thing can be dropped there
     */
    public static boolean canDrop(Interaction interaction, boolean tool, IMapTileInformation tile, Terrain terrain, short playerId) {
        if (interaction == null || tile == null || terrain == null) {
            return false;
        }
        Set<Terrain.TerrainFlag> flags = terrain.getFlags();
        if (flags.contains(Terrain.TerrainFlag.SOLID)) {
            return false;
        }
        if (tool && terrain.getTerrainId() == CreaturesController.HERO_LAIR_TERRAIN_ID) {
            return true;
        }

        // Normal rule: own claimed land
        if (tile.getOwnerId() == playerId && flags.contains(Terrain.TerrainFlag.OWNABLE)) {
            return true;
        }

        // Workers: also unclaimed floor (Dirt Path) and neutral land, but not water/lava
        if (interaction.canBeDroppedOnAnyLand) {
            boolean unclaimed = !flags.contains(Terrain.TerrainFlag.OWNABLE)
                    || tile.getOwnerId() == Player.NEUTRAL_PLAYER_ID;
            return unclaimed
                    && !flags.contains(Terrain.TerrainFlag.WATER)
                    && !flags.contains(Terrain.TerrainFlag.LAVA);
        }
        return false;
    }

    /**
     * Whether something on the tile keeps the keeper from dropping a thing
     * there, whoever owns the land. Like in DK II (0x450910, 0x40D8F0), nothing
     * is dropped on a door, and in the middle of some rooms:
     * <ul>
     * <li>Dungeon Heart: only an Imp, a worker that is evil</li>
     * <li>Combat Pit: no worker</li>
     * <li>Prison: no Imp</li>
     * <li>Portal: no Imp and nobody else's creature</li>
     * <li>Hero Portal: no Imp</li>
     * </ul>
     * A worker, which can also be dropped on land that belongs to nobody, isn't
     * dropped on a room there.
     *
     * @param kwdFile the level data
     * @param mapData the map
     * @param doorTiles tiles that have a door
     * @param p the tile to drop on
     * @param creatureFlags the flags of the dropped creature, {@code null} if
     * the dropped thing is not a creature
     * @param foreign whether the dropped thing belongs to somebody else than
     * the dropping keeper
     * @return whether the thing can't be dropped there
     */
    public static boolean isBlocked(IKwdFile kwdFile, IMapDataInformation<? extends IMapTileInformation> mapData,
            Set<Point> doorTiles, Point p, Set<Creature.CreatureFlag> creatureFlags, boolean foreign) {
        if (doorTiles.contains(p)) {
            return true;
        }
        IMapTileInformation tile = mapData.getTile(p);
        if (creatureFlags == null || tile == null) {
            return false;
        }
        Room room = kwdFile.getRoomByTerrain(tile.getTerrainId());
        if (room == null) {
            return false;
        }
        if (tile.getOwnerId() == Player.NEUTRAL_PLAYER_ID) {
            return true;
        }

        // The middle tiles have the room all around them
        boolean worker = creatureFlags.contains(Creature.CreatureFlag.IS_WORKER);
        boolean imp = worker && creatureFlags.contains(Creature.CreatureFlag.IS_EVIL);
        boolean refused = switch (room.getRoomId()) {
            case ROOM_DUNGEON_HEART ->
                !imp;
            case ROOM_COMBAT_PIT ->
                worker;
            case ROOM_PORTAL ->
                imp || foreign;
            case ROOM_PRISON, ROOM_HERO_PORTAL ->
                imp;
            default ->
                false;
        };
        return refused && isInsideRoom(mapData, tile);
    }

    /**
     * Whether the room tile has its room all around it, its eight neighbours
     * have the same terrain and owner
     *
     * @param mapData the map
     * @param tile the tile
     * @return whether the tile is inside its room
     */
    public static boolean isInsideRoom(IMapDataInformation<? extends IMapTileInformation> mapData, IMapTileInformation tile) {
        for (int x = tile.getX() - 1; x <= tile.getX() + 1; x++) {
            for (int y = tile.getY() - 1; y <= tile.getY() + 1; y++) {
                IMapTileInformation neighbour = mapData.getTile(x, y);
                if (neighbour == null || neighbour.getTerrainId() != tile.getTerrainId()
                        || neighbour.getOwnerId() != tile.getOwnerId()) {
                    return false;
                }
            }
        }
        return true;
    }

}
