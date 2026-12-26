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
package toniarts.openkeeper.view.map;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Casino;
import toniarts.openkeeper.game.component.DungeonHeart;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.PrisonStatus;
import toniarts.openkeeper.game.component.RoomComponent;
import toniarts.openkeeper.game.controller.room.FiveByFiveRotatedController;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.ClientEntityData;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapRoomContainerTest {

    private final List<Point> redrawn = new ArrayList<>();
    private EntityData entityData;
    private MapRoomContainer container;

    @BeforeEach
    void setUp() {
        entityData = new DefaultEntityData();
        // As in the game, the view reads through the client entity data, which refuses lookups
        container = new MapRoomContainer(new ClientEntityData(entityData), null, points -> redrawn.addAll(List.of(points)));
    }

    @AfterEach
    void tearDown() {
        container.stop();
        entityData.close();
    }

    @Test
    void isDungeonHeartFollowsTheDungeonHeartComponent() {
        EntityId heart = createRoom((short) 1);
        entityData.setComponent(heart, new DungeonHeart());
        EntityId other = createRoom((short) 2);

        container.start();

        assertTrue(container.getRoomInformation(heart).isDungeonHeart());
        assertFalse(container.getRoomInformation(other).isDungeonHeart());

        entityData.setComponent(other, new DungeonHeart());
        container.update();
        assertTrue(container.getRoomInformation(other).isDungeonHeart());

        entityData.removeComponent(other, DungeonHeart.class);
        container.update();
        assertFalse(container.getRoomInformation(other).isDungeonHeart());
    }

    @Test
    void dungeonHeartHealthIsTheHeartObjectsHealth() {
        EntityId heart = createRoom((short) 5);
        entityData.setComponent(heart, new DungeonHeart());
        EntityId other = createRoom((short) 1);
        entityData.setComponent(other, new Health(50, 100));
        EntityId heartObject = entityData.createEntity();
        entityData.setComponents(heartObject,
                new ObjectComponent(FiveByFiveRotatedController.OBJECT_HEART_ID, null),
                new Position(0, WorldUtils.pointToVector3f(new Point(0, 0))),
                new Health(87550, 100000));

        container.start();

        assertEquals(87, container.getRoomInformation(heart).getHealthPercent());
        assertEquals(50, container.getRoomInformation(other).getHealthPercent());

        entityData.setComponent(heartObject, new Health(40000, 100000));
        container.update();
        assertEquals(40, container.getRoomInformation(heart).getHealthPercent());
    }

    @Test
    void casinoPayOutIsReadFromTheRoomEntity() {
        EntityId casino = createRoom((short) 15);
        entityData.setComponent(casino, new Casino(Casino.PayOut.SMILES));
        EntityId other = createRoom((short) 2);

        container.start();

        assertEquals(Casino.PayOut.SMILES, container.getRoomInformation(casino).getCasinoPayOut());
        assertNull(container.getRoomInformation(other).getCasinoPayOut());

        // The keeper pulls the lever
        entityData.setComponent(casino, new Casino(Casino.PayOut.MONEY));
        container.update();
        assertEquals(Casino.PayOut.MONEY, container.getRoomInformation(casino).getCasinoPayOut());
    }

    @Test
    void prisonStatusIsReadFromTheRoomEntity() {
        EntityId prison = createRoom((short) 11);
        entityData.setComponent(prison, new PrisonStatus(true));
        EntityId casino = createRoom((short) 15);

        container.start();

        assertTrue(container.getRoomInformation(prison).isPrisonOpen());
        assertFalse(container.getRoomInformation(casino).isPrisonOpen());

        entityData.setComponent(prison, new PrisonStatus(false));
        container.update();
        assertFalse(container.getRoomInformation(prison).isPrisonOpen());
    }

    @Test
    void asksForARedrawWhenARoomIsDestroyed() {
        EntityId gate = createRoom((short) 20);

        container.start();
        entityData.setComponent(gate, new Owner((short) 1, (short) 1));
        container.update();
        assertEquals(List.of(), redrawn);

        entityData.setComponent(gate, new RoomComponent((short) 20, true, new Point(45, 14)));
        container.update();
        assertEquals(List.of(new Point(45, 14)), redrawn);
    }

    @Test
    void asksForARedrawForARoomThatWasDestroyedBeforeTheClientJoined() {
        container.start();

        // Over the network the rooms can arrive after the map has been drawn
        entityData.setComponent(createRoom((short) 20), new RoomComponent((short) 20, true, new Point(45, 14)));
        container.update();

        assertEquals(List.of(new Point(45, 14)), redrawn);
    }

    private EntityId createRoom(short roomId) {
        EntityId id = entityData.createEntity();
        entityData.setComponents(id,
                new RoomComponent(roomId, false, new Point(0, 0)),
                new Owner((short) 3, (short) 3),
                new Health(100, 100));
        return id;
    }
}
