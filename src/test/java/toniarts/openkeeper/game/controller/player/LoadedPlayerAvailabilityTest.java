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
package toniarts.openkeeper.game.controller.player;

import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.ResearchableEntity;
import toniarts.openkeeper.game.data.ResearchableType;
import toniarts.openkeeper.tools.convert.map.OwnedRoomFixtures;
import toniarts.openkeeper.tools.convert.map.Room;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A loaded player has his availabilities already, the controls take them over
 * instead of making new ones
 */
class LoadedPlayerAvailabilityTest {

    @Test
    void controlTakesOverTheAvailabilitiesOfTheKeeper() {
        Room lair = OwnedRoomFixtures.buildableRoom((short) 5, (short) 1);
        Room library = OwnedRoomFixtures.buildableRoom((short) 9, (short) 2);
        Room bridge = OwnedRoomFixtures.buildableRoom((short) 17, (short) 3);
        Keeper keeper = new Keeper(false, (short) 3);
        ResearchableEntity lairAvailable = new ResearchableEntity(lair.getRoomId(), true, ResearchableType.ROOM);
        ResearchableEntity libraryAvailable = new ResearchableEntity(library.getRoomId(), false, ResearchableType.ROOM);
        libraryAvailable.setResearch(250);
        keeper.getAvailableRooms().addAll(List.of(lairAvailable, libraryAvailable));

        PlayerRoomControl rooms = new PlayerRoomControl(keeper, List.of(lair, library, bridge));

        assertEquals(List.of(lair, library), rooms.getTypesAvailable());
        assertEquals(2, rooms.getTypes().size());
        assertSame(lairAvailable, rooms.getTypes().get(lair));
        assertSame(libraryAvailable, rooms.getTypes().get(library));
        assertEquals(250, rooms.getTypes().get(library).getResearch());
        assertTrue(rooms.getTypes().get(lair).isDiscovered());
    }

}
