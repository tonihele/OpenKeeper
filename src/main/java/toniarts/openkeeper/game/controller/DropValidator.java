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
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.utils.Point;

/**
 * Shared drop rules for the keeper hand, used by both client and server
 */
public final class DropValidator {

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
        return landRefusal(interaction, tool, tile, terrain, playerId) == LandRefusal.NONE;
    }

    /** Why the land of a tile does not take a thing from the hand, see {@link #landRefusal} */
    public enum LandRefusal {
        /** The land takes the thing */
        NONE,
        /** The thing has no interaction, or the tile no terrain */
        UNKNOWN,
        /** Solid terrain (rock, wall) */
        SOLID,
        /** Water or lava */
        LIQUID,
        /** Land that is owned by another keeper */
        OTHER_OWNER,
        /** Claimable land that nobody has claimed, only a worker is dropped there */
        UNCLAIMED,
        /** Ground that can't be owned (like the Dirt Path), only a worker is dropped there */
        NOT_OWNABLE
    }

    /**
     * Why a thing can't be dropped on the land of a tile, the rule of {@link #canDrop}
     *
     * @return the reason, {@link LandRefusal#NONE} if the land takes the thing
     */
    public static LandRefusal landRefusal(Interaction interaction, boolean tool, IMapTileInformation tile, Terrain terrain, short playerId) {
        if (interaction == null || tile == null || terrain == null) {
            return LandRefusal.UNKNOWN;
        }
        Set<Terrain.TerrainFlag> flags = terrain.getFlags();
        if (flags.contains(Terrain.TerrainFlag.SOLID)) {
            return LandRefusal.SOLID;
        }
        if (tool && terrain.getTerrainId() == CreaturesController.HERO_LAIR_TERRAIN_ID) {
            return LandRefusal.NONE;
        }

        // Normal rule: own claimed land
        boolean ownable = flags.contains(Terrain.TerrainFlag.OWNABLE);
        if (tile.getOwnerId() == playerId && ownable) {
            return LandRefusal.NONE;
        }

        // Workers: also unclaimed floor (Dirt Path) and neutral land, but not water/lava
        boolean liquid = flags.contains(Terrain.TerrainFlag.WATER) || flags.contains(Terrain.TerrainFlag.LAVA);
        if (liquid) {
            return LandRefusal.LIQUID;
        }
        boolean neutral = !ownable || tile.getOwnerId() == Player.NEUTRAL_PLAYER_ID;
        if (interaction.canBeDroppedOnAnyLand && neutral) {
            return LandRefusal.NONE;
        }
        if (!ownable) {
            return LandRefusal.NOT_OWNABLE;
        }
        return tile.getOwnerId() == Player.NEUTRAL_PLAYER_ID ? LandRefusal.UNCLAIMED : LandRefusal.OTHER_OWNER;
    }

    /**
     * Whether something on the tile keeps the keeper from dropping a thing
     * there, whoever owns the land. Like in DK II, nothing is dropped on a
     * door, and a creature that is not a worker is not dropped on the middle
     * 3x3 of a Dungeon Heart.
     *
     * @param kwdFile the level data
     * @param mapData the map
     * @param doorTiles tiles that have a door
     * @param p the tile to drop on
     * @param fighter whether the dropped thing is a creature that is not a
     * worker
     * @return whether the thing can't be dropped there
     */
    public static boolean isBlocked(IKwdFile kwdFile, IMapDataInformation<? extends IMapTileInformation> mapData,
            Set<Point> doorTiles, Point p, boolean fighter) {
        return blockRefusal(kwdFile, mapData, doorTiles, p, fighter) != BlockRefusal.NONE;
    }

    /** What stands on a tile and keeps a thing from being dropped there, see {@link #blockRefusal} */
    public enum BlockRefusal {
        /** Nothing blocks the drop */
        NONE,
        /** A door stands on the tile */
        DOOR,
        /** The middle 3x3 of a Dungeon Heart, a creature that is not a worker is not dropped there */
        HEART_MIDDLE
    }

    /**
     * What blocks a drop on a tile, the rule of {@link #isBlocked}
     *
     * @return the blocker, {@link BlockRefusal#NONE} if nothing blocks
     */
    public static BlockRefusal blockRefusal(IKwdFile kwdFile, IMapDataInformation<? extends IMapTileInformation> mapData,
            Set<Point> doorTiles, Point p, boolean fighter) {
        if (doorTiles.contains(p)) {
            return BlockRefusal.DOOR;
        }
        IMapTileInformation tile = mapData.getTile(p);
        if (!fighter || tile == null) {
            return BlockRefusal.NONE;
        }
        Room room = kwdFile.getRoomByTerrain(tile.getTerrainId());
        if (room == null || room.getTileConstruction() != Room.TileConstruction._5_BY_5_ROTATED) {
            return BlockRefusal.NONE;
        }

        // The middle tiles have the heart all around them
        return isInsideRoom(mapData, tile) ? BlockRefusal.HEART_MIDDLE : BlockRefusal.NONE;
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
