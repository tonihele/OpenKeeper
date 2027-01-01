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

import java.lang.reflect.Proxy;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.controller.DropValidator.BlockRefusal;
import toniarts.openkeeper.game.controller.DropValidator.LandRefusal;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.game.map.FakeMapTile;
import toniarts.openkeeper.tools.convert.map.HeroGateFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The reason a drop from the hand is refused, one test per reason: the rules are those of {@link DropValidator}, the
 * reasons are what the MCP tools tell the caller
 */
class DropRefusalTest {

    private static final short PLAYER = Player.KEEPER1_ID;
    private static final short OTHER = Player.KEEPER2_ID;
    private static final short HEART_TERRAIN = 14;

    private static final Interaction WORKER = new Interaction(true, true, true, true, false);
    private static final Interaction FIGHTER = new Interaction(true, true, true, false, false);

    private static final Room HEART = HeroGateFixtures.heroGateRoom((short) 5, "Dungeon Heart", Room.TileConstruction._5_BY_5_ROTATED);
    private static final IKwdFile KWD_FILE = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
            (proxy, method, args) -> method.getName().equals("getRoomByTerrain") && (short) args[0] == HEART_TERRAIN ? HEART : null);

    private static Terrain terrain(Terrain.TerrainFlag... flags) {
        return TerrainFixtures.terrain((short) 13, TerrainFixtures.flags(flags), 0, 0, 0, (short) 13);
    }

    private static FakeMapTile tile(short owner) {
        FakeMapTile tile = new FakeMapTile(new Point(0, 0));
        tile.ownerId = owner;
        return tile;
    }

    @Test
    void ownClaimedLandTakesAnyone() {
        Terrain floor = terrain(Terrain.TerrainFlag.OWNABLE);
        assertEquals(LandRefusal.NONE, DropValidator.landRefusal(FIGHTER, false, tile(PLAYER), floor, PLAYER));
        assertEquals(LandRefusal.NONE, DropValidator.landRefusal(WORKER, false, tile(PLAYER), floor, PLAYER));
    }

    @Test
    void solidGroundTakesNoOne() {
        Terrain rock = terrain(Terrain.TerrainFlag.SOLID);
        assertEquals(LandRefusal.SOLID, DropValidator.landRefusal(WORKER, false, tile(PLAYER), rock, PLAYER));
        assertEquals(LandRefusal.SOLID, DropValidator.landRefusal(FIGHTER, false, tile(PLAYER), rock, PLAYER));
    }

    @Test
    void waterAndLavaTakeNoOne() {
        assertEquals(LandRefusal.LIQUID, DropValidator.landRefusal(WORKER, false, tile(Player.NEUTRAL_PLAYER_ID), terrain(Terrain.TerrainFlag.WATER), PLAYER));
        assertEquals(LandRefusal.LIQUID, DropValidator.landRefusal(FIGHTER, false, tile(Player.NEUTRAL_PLAYER_ID), terrain(Terrain.TerrainFlag.LAVA), PLAYER));
    }

    @Test
    void landOfAnotherKeeperTakesNoOne() {
        Terrain floor = terrain(Terrain.TerrainFlag.OWNABLE);
        assertEquals(LandRefusal.OTHER_OWNER, DropValidator.landRefusal(WORKER, false, tile(OTHER), floor, PLAYER));
        assertEquals(LandRefusal.OTHER_OWNER, DropValidator.landRefusal(FIGHTER, false, tile(OTHER), floor, PLAYER));
    }

    @Test
    void unclaimedLandTakesOnlyAWorker() {
        Terrain floor = terrain(Terrain.TerrainFlag.OWNABLE);
        assertEquals(LandRefusal.NONE, DropValidator.landRefusal(WORKER, false, tile(Player.NEUTRAL_PLAYER_ID), floor, PLAYER));
        assertEquals(LandRefusal.UNCLAIMED, DropValidator.landRefusal(FIGHTER, false, tile(Player.NEUTRAL_PLAYER_ID), floor, PLAYER));
    }

    @Test
    void groundThatCantBeOwnedTakesOnlyAWorker() {
        Terrain path = terrain();
        assertEquals(LandRefusal.NONE, DropValidator.landRefusal(WORKER, false, tile(Player.NEUTRAL_PLAYER_ID), path, PLAYER));
        assertEquals(LandRefusal.NOT_OWNABLE, DropValidator.landRefusal(FIGHTER, false, tile(Player.NEUTRAL_PLAYER_ID), path, PLAYER));
    }

    @Test
    void aMissingThingOrTileHasNoPlace() {
        assertEquals(LandRefusal.UNKNOWN, DropValidator.landRefusal(null, false, tile(PLAYER), terrain(Terrain.TerrainFlag.OWNABLE), PLAYER));
        assertEquals(LandRefusal.UNKNOWN, DropValidator.landRefusal(WORKER, false, null, terrain(), PLAYER));
    }

    private static FakeMapData heartMap() {
        FakeMapData mapData = new FakeMapData(7, 7);
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 7; y++) {
                FakeMapTile tile = mapData.getTile(x, y);
                tile.terrainId = x >= 1 && x <= 5 && y >= 1 && y <= 5 ? HEART_TERRAIN : 8;
                tile.ownerId = PLAYER;
            }
        }
        return mapData;
    }

    @Test
    void aDoorBlocksTheDropForEveryone() {
        Point door = new Point(0, 3);
        assertEquals(BlockRefusal.DOOR, DropValidator.blockRefusal(KWD_FILE, heartMap(), Set.of(door), door, false));
        assertEquals(BlockRefusal.DOOR, DropValidator.blockRefusal(KWD_FILE, heartMap(), Set.of(door), door, true));
    }

    @Test
    void theMiddleOfTheHeartBlocksAFighterOnly() {
        assertEquals(BlockRefusal.HEART_MIDDLE, DropValidator.blockRefusal(KWD_FILE, heartMap(), Set.of(), new Point(3, 3), true));
        assertEquals(BlockRefusal.NONE, DropValidator.blockRefusal(KWD_FILE, heartMap(), Set.of(), new Point(3, 3), false));
        assertEquals(BlockRefusal.NONE, DropValidator.blockRefusal(KWD_FILE, heartMap(), Set.of(), new Point(1, 1), true));
    }
}
