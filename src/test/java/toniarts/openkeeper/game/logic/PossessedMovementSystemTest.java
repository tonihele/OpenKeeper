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

import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.tools.convert.map.HeroGateFixtures;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * DKII.EXE 0x40F6B0 refuses a possessed creature the tiles of a Hero Gate
 */
class PossessedMovementSystemTest {

    private static final Point ROOM_TILE = new Point(6, 5);

    /**
     * Walks a creature from the middle of tile 5,5 for a second, with the
     * given room on tile 6,5, and returns where it ends up
     */
    private static Vector3f walk(Room room, Vector2f direction) {
        DoorMovementFixtures fixture = new DoorMovementFixtures();
        fixture.adjacentTile = ROOM_TILE;
        fixture.adjacentRoom = new RoomInstance(room);
        EntityId creature = fixture.possessed(5, 5, 1, direction, 1);
        for (int i = 0; i < 60; i++) {
            fixture.tick(1 / 60f);
        }
        return fixture.position(creature);
    }

    /**
     * Each of the Hero Gate variants stops a possessed creature at the edge,
     * while a Treasury next to it does not. The slide along the gate is kept.
     */
    @Test
    void heroGateTilesAreRefusedButOtherRoomsAreNot() {
        for (Room.TileConstruction type : List.of(Room.TileConstruction.HERO_GATE,
                Room.TileConstruction.HERO_GATE_2_BY_2, Room.TileConstruction.HERO_GATE_3_BY_1)) {
            Room gate = HeroGateFixtures.heroGateRoom((short) 18, "Hero Gate", type);
            assertTrue(walk(gate, new Vector2f(1, 0)).x < 5.5f, "walked into " + type);
            Vector3f slide = walk(gate, new Vector2f(1, 0.4f));
            assertTrue(slide.x < 5.5f && slide.z > 5.39f, "slide along " + type + " " + slide);
        }
        assertEquals(6f, walk(RoomFixtures.room("Treasury", Room.TileConstruction.NORMAL), new Vector2f(1, 0)).x, 0.01f);
    }
}
