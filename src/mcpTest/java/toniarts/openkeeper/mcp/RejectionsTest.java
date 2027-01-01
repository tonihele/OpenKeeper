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
package toniarts.openkeeper.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.RoomPlacementValidator.Failure;
import toniarts.openkeeper.tools.convert.map.Room;

/**
 * The words for what the game's validators say, see {@link Rejections}. The checks themselves are the game's and are
 * tested on a real game in the contracts ({@code ActionToolsContract}, {@code CallToArmsContract}), where a
 * message is compared with what the validator says about the same tile.
 */
class RejectionsTest {

    private static Room room(int cost) {
        try {
            java.lang.reflect.Constructor<Room> constructor = Room.class.getDeclaredConstructor();
            constructor.setAccessible(true);
            Room room = constructor.newInstance();
            java.lang.reflect.Method setCost = Room.class.getDeclaredMethod("setCost", int.class);
            setCost.setAccessible(true);
            setCost.invoke(room, cost);
            return room;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void aValidPlacementHasNoReason() {
        assertNull(Rejections.roomPlacement(Failure.NONE, room(100), 5000));
        Rejections.requireRoomPlacement(Failure.NONE, room(100), 5000);
    }

    @Test
    void everyFailureOfTheValidatorHasAReasonThatSaysWhatIsWrong() {
        assertEquals("can't build there: every tile must be the keeper's own claimed floor without a room",
                Rejections.roomPlacement(Failure.INVALID_TERRAIN, room(100), 5000));
        assertEquals("can't build there: a door, trap or obstacle stands on the rectangle",
                Rejections.roomPlacement(Failure.BLOCKED_BY_ENTITY, room(100), 5000));
        assertEquals("not enough gold: 100 a tile, the keeper has 30", Rejections.roomPlacement(Failure.NOT_ENOUGH_GOLD, room(100), 30));
        for (Failure failure : Failure.values()) {
            if (failure != Failure.NONE) {
                String reason = Rejections.roomPlacement(failure, room(100), 5000);
                assertNotNull(reason, failure::name);
                assertTrue(reason.startsWith("can't build there") || reason.startsWith("not enough gold"), reason);
            }
        }
    }

    @Test
    void aFailureThatHasNoSpecialWordsIsNamedAfterTheValidator() {
        assertEquals("can't build there: INVALID_ROOM", Rejections.roomPlacement(Failure.INVALID_ROOM, room(100), 5000));
    }

    @Test
    void theToolErrorCarriesTheReason() {
        ToolException e = assertThrows(ToolException.class, () -> Rejections.requireRoomPlacement(Failure.NOT_ENOUGH_GOLD, room(50), 10));
        assertEquals("not enough gold: 50 a tile, the keeper has 10", e.getMessage());
    }

    @Test
    void everyDropRefusalNamesItsReason() {
        for (toniarts.openkeeper.game.controller.DropValidator.LandRefusal land : toniarts.openkeeper.game.controller.DropValidator.LandRefusal.values()) {
            String reason = Rejections.dropLand(land);
            if (land == toniarts.openkeeper.game.controller.DropValidator.LandRefusal.NONE) {
                assertNull(reason);
            } else {
                assertTrue(reason.startsWith("the keeper can't drop there: "), reason);
            }
        }
        assertTrue(Rejections.dropLand(toniarts.openkeeper.game.controller.DropValidator.LandRefusal.SOLID).contains("solid"));
        assertTrue(Rejections.dropLand(toniarts.openkeeper.game.controller.DropValidator.LandRefusal.LIQUID).contains("water or lava"));
        assertTrue(Rejections.dropLand(toniarts.openkeeper.game.controller.DropValidator.LandRefusal.OTHER_OWNER).contains("another keeper"));
        assertTrue(Rejections.dropLand(toniarts.openkeeper.game.controller.DropValidator.LandRefusal.UNCLAIMED).contains("not claimed"));
        assertTrue(Rejections.dropLand(toniarts.openkeeper.game.controller.DropValidator.LandRefusal.NOT_OWNABLE).contains("can't be claimed"));
        assertNull(Rejections.dropBlocker(toniarts.openkeeper.game.controller.DropValidator.BlockRefusal.NONE));
        assertTrue(Rejections.dropBlocker(toniarts.openkeeper.game.controller.DropValidator.BlockRefusal.DOOR).contains("a door stands on it"));
        assertTrue(Rejections.dropBlocker(toniarts.openkeeper.game.controller.DropValidator.BlockRefusal.HEART_MIDDLE).contains("middle 3x3 of the Dungeon Heart"));
    }

    @Test
    void aDropOfACreatureThatIsNotOnTopNamesTheTopAndAnEmptyHandSaysPickUpFirst() {
        assertEquals("the creature is not in the hand, pick it up first", Rejections.dropNotOnTop(null));
        String reason = Rejections.dropNotOnTop(42L);
        assertTrue(reason.contains("not on top of the hand") && reason.contains("creature 42"), reason);
    }

    @Test
    void aRefusalNamesTheNearestTileThatWorks() {
        assertEquals("because. Nearest tile where it works: x 3, y 4", Rejections.withNearby("because", 3, 4));
    }


    @Test
    void theNearestTileIsReadBackFromARefusal() {
        assertEquals(java.util.List.of(3, 4), java.util.Arrays.stream(Rejections.nearestTile(Rejections.withNearby("no", 3, 4))).boxed().toList());
        assertNull(Rejections.nearestTile("the tile is solid"));
    }
}
