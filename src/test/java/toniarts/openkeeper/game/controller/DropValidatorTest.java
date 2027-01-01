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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.game.map.FakeMapTile;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.HeroGateFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DropValidatorTest {

    private static final short PLAYER = Player.KEEPER1_ID;

    private static final short CLAIMED_PATH = 8;
    private static final short ROOM_TERRAIN = 14;

    private static final short PORTAL = 3;
    private static final short HEART = 5;
    private static final short TRAINING_ROOM = 7;
    private static final short PRISON = 11;
    private static final short COMBAT_PIT = 16;
    private static final short HERO_PORTAL = 25;

    private static final Set<Creature.CreatureFlag> IMP = Set.of(Creature.CreatureFlag.IS_WORKER, Creature.CreatureFlag.IS_EVIL);
    private static final Set<Creature.CreatureFlag> DWARF = Set.of(Creature.CreatureFlag.IS_WORKER);
    private static final Set<Creature.CreatureFlag> FIGHTER = Set.of(Creature.CreatureFlag.IS_EVIL);

    private short roomId = HEART;
    private final IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
            (proxy, method, args) -> method.getName().equals("getRoomByTerrain") && (short) args[0] == ROOM_TERRAIN
                    ? HeroGateFixtures.heroGateRoom(roomId, "Room", Room.TileConstruction.NORMAL) : null);

    private FakeMapData mapData;

    /**
     * The player's claimed land with a room, the Dungeon Heart at first, on the
     * tiles from 1, 1 to 5, 5
     */
    @BeforeEach
    void setUp() {
        mapData = new FakeMapData(7, 7);
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 7; y++) {
                FakeMapTile tile = mapData.getTile(x, y);
                tile.terrainId = x >= 1 && x <= 5 && y >= 1 && y <= 5 ? ROOM_TERRAIN : CLAIMED_PATH;
                tile.ownerId = PLAYER;
            }
        }
    }

    @Test
    void nothingIsDroppedOnADoor() {
        Point door = new Point(0, 3);

        assertTrue(DropValidator.isBlocked(kwdFile, mapData, Set.of(door), door, FIGHTER, false));
        assertTrue(DropValidator.isBlocked(kwdFile, mapData, Set.of(door), door, null, false));
        assertFalse(DropValidator.isBlocked(kwdFile, mapData, Set.of(door), new Point(0, 4), FIGHTER, false));
    }

    @Test
    void fighterIsNotDroppedOnTheMiddleOfTheHeart() {
        assertTrue(DropValidator.isBlocked(kwdFile, mapData, Set.of(), new Point(3, 3), FIGHTER, false));
        assertTrue(DropValidator.isBlocked(kwdFile, mapData, Set.of(), new Point(2, 2), FIGHTER, false));
        assertTrue(DropValidator.isBlocked(kwdFile, mapData, Set.of(), new Point(4, 3), FIGHTER, false));
    }

    @Test
    void fighterIsDroppedOnTheRingOfTheHeart() {
        assertFalse(DropValidator.isBlocked(kwdFile, mapData, Set.of(), new Point(1, 1), FIGHTER, false));
        assertFalse(DropValidator.isBlocked(kwdFile, mapData, Set.of(), new Point(3, 5), FIGHTER, false));
        assertFalse(DropValidator.isBlocked(kwdFile, mapData, Set.of(), new Point(0, 0), FIGHTER, false));
    }

    @Test
    void impsAndObjectsAreDroppedOnTheMiddleOfTheHeart() {
        assertFalse(DropValidator.isBlocked(kwdFile, mapData, Set.of(), new Point(3, 3), IMP, false));
        assertFalse(DropValidator.isBlocked(kwdFile, mapData, Set.of(), new Point(3, 3), null, false));
        assertTrue(DropValidator.isBlocked(kwdFile, mapData, Set.of(), new Point(3, 3), DWARF, false));
    }

    @Test
    void theMiddleOfARoomRefusesWhatDk2Refuses() {
        assertRefused(COMBAT_PIT, true, true, false, false);
        assertRefused(PRISON, true, false, false, false);
        assertRefused(PORTAL, true, false, false, true);
        assertRefused(HERO_PORTAL, true, false, false, false);
        assertRefused(TRAINING_ROOM, false, false, false, false);
    }

    private void assertRefused(short room, boolean imp, boolean dwarf, boolean fighter, boolean foreignFighter) {
        roomId = room;
        Point middle = new Point(3, 3);
        assertEquals(imp, DropValidator.isBlocked(kwdFile, mapData, Set.of(), middle, IMP, false));
        assertEquals(dwarf, DropValidator.isBlocked(kwdFile, mapData, Set.of(), middle, DWARF, false));
        assertEquals(fighter, DropValidator.isBlocked(kwdFile, mapData, Set.of(), middle, FIGHTER, false));
        assertEquals(foreignFighter, DropValidator.isBlocked(kwdFile, mapData, Set.of(), middle, FIGHTER, true));
        assertFalse(DropValidator.isBlocked(kwdFile, mapData, Set.of(), middle, null, true));

        // The edge takes everybody
        assertFalse(DropValidator.isBlocked(kwdFile, mapData, Set.of(), new Point(1, 3), IMP, true));
    }

    @Test
    void nobodysRoomTakesNoWorker() {
        roomId = TRAINING_ROOM;
        for (int x = 0; x < 7; x++) {
            for (int y = 0; y < 7; y++) {
                mapData.getTile(x, y).ownerId = Player.NEUTRAL_PLAYER_ID;
            }
        }

        assertTrue(DropValidator.isBlocked(kwdFile, mapData, Set.of(), new Point(1, 1), IMP, false));
        assertFalse(DropValidator.isBlocked(kwdFile, mapData, Set.of(), new Point(0, 0), IMP, false));
    }

}
