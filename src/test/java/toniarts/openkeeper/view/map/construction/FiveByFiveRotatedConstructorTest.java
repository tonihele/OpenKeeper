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
package toniarts.openkeeper.view.map.construction;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.asset.ModelKey;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pieces of the Dungeon Heart room.
 */
class FiveByFiveRotatedConstructorTest {

    @Test
    void ruinOfADungeonHeartHasAPieceInItsMiddle() {
        RoomInstance room = new RoomInstance(RoomFixtures.room("Dungeon Heart", Room.TileConstruction._5_BY_5_ROTATED));
        for (int y = 0; y < 5; y++) {
            for (int x = 0; x < 5; x++) {
                room.addCoordinate(new Point(x, y));
            }
        }
        room.setDestroyed(true);
        var assets = new DesktopAssetManager() {
            @Override
            public Spatial loadModel(ModelKey key) {
                return new Node(key.getName());
            }
        };

        List<Spatial> pieces = new FiveByFiveRotatedConstructor(assets, room).constructFloor().getChildren();

        assertEquals(25, pieces.size());
        Spatial middle = pieces.stream().filter(piece -> piece.getName().contains("Dungeon_Destroyed4")).findFirst().orElseThrow();
        assertEquals(2, middle.getLocalTranslation().x);
        assertEquals(2, middle.getLocalTranslation().z);
        assertTrue(middle.getLocalRotation().isIdentity());
    }
}
