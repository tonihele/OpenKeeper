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

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureFall;
import toniarts.openkeeper.game.component.CreatureSleep;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;
import static toniarts.openkeeper.game.controller.WorldHarness.RIVAL;

/**
 * What happens to a creature the keeper drops into the different rooms
 */
class GameWorldDropIntoRoomsTest {

    private static final short KNIGHT = 22;

    private WorldHarness w;
    private GameWorldController world;

    private void room(int roomId, String name, int terrainId, Room.TileConstruction construction, int x1, int y1, int x2, int y2, short owner) {
        w.terrains.put((short) terrainId, WorldFixtures.terrain((short) terrainId, WorldHarness.CLAIMED, 0,
                Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE));
        w.addRoom(WorldFixtures.room((short) roomId, name, (short) terrainId, 100, 50, construction,
                Room.RoomFlag.BUILDABLE, Room.RoomFlag.PLACEABLE_ON_LAND));
        w.fill(x1, y1, x2, y2, (short) terrainId, owner);
    }

    @BeforeEach
    void setUp() {
        w = new WorldHarness();
        w.addCreature(KNIGHT);
        // The pillars of the rooms
        for (int id = 70; id <= 141; id++) {
            w.addObject(id);
        }
        room(2, "Lair", 20, Room.TileConstruction.NORMAL, 1, 1, 3, 3, KEEPER);
        room(12, "Torture Chamber", 21, Room.TileConstruction.NORMAL, 5, 1, 7, 3, KEEPER);
        room(11, "Prison", 22, Room.TileConstruction.DOUBLE_QUAD, 1, 5, 3, 7, KEEPER);
        room(20, "Portal", 23, Room.TileConstruction._3_BY_3, 5, 5, 7, 7, KEEPER);
        world = w.start();
    }

    private EntityId held(short type, short owner) {
        EntityId entity = world.getCreaturesController().spawnCreature(type, owner, 1, new Vector2f(4, 4),
                ICreaturesController.SpawnType.ENTRANCE);
        w.positioned.add(entity);
        // The own creatures are picked, the enemy ones come to the hand some other way
        w.entityData.setComponent(entity, new Owner(owner, KEEPER));
        world.pickUp(entity, KEEPER);
        if (w.playerControllers.get(KEEPER).getHandControl().peek() != entity) {
            // Place it in the hand by hand
            w.playerControllers.get(KEEPER).getHandControl().push(entity, 0);
            w.entityData.removeComponent(entity, Position.class);
        }
        return entity;
    }

    @Test
    void creatureDroppedIntoItsOwnLairIsToldToGoToSleep() {
        EntityId knight = held(KNIGHT, KEEPER);
        w.entityData.setComponent(knight, new CreatureSleep(null, 0, 0, 0));

        world.drop(knight, new Point(2, 2), new Vector2f(2f, 2f), null, KEEPER);

        CreatureAi ai = w.entityData.getComponent(knight, CreatureAi.class);
        assertEquals(CreatureState.GO_TO_SLEEP, ai.getTargetState());
        assertNotNull(w.entityData.getComponent(knight, CreatureFall.class));
    }

    @Test
    void creatureDroppedIntoAnEmptyTortureChamberIsJustDropped() {
        EntityId knight = held(KNIGHT, KEEPER);

        world.drop(knight, new Point(6, 2), new Vector2f(6f, 2f), null, KEEPER);

        assertNotNull(w.entityData.getComponent(knight, CreatureFall.class), "No device to put the victim on");
        assertNotNull(w.entityData.getComponent(knight, Position.class));
    }

    @Test
    void creatureDroppedOutsideTheCageOfAPrisonIsJustDropped() {
        EntityId knight = held(KNIGHT, KEEPER);

        world.drop(knight, new Point(2, 6), new Vector2f(2f, 6f), null, KEEPER);

        assertNotNull(w.entityData.getComponent(knight, CreatureFall.class));
        assertEquals(KEEPER, w.entityData.getComponent(knight, Owner.class).controlId);
    }

    @Test
    void creatureDroppedOnTheMiddleOfItsPortalFallsThroughAndLeaves() {
        EntityId knight = held(KNIGHT, KEEPER);

        world.drop(knight, new Point(6, 6), new Vector2f(6f, 6f), null, KEEPER);

        assertEquals(CreatureFall.FallType.PORTAL_DROP, w.entityData.getComponent(knight, CreatureFall.class).fallType);
        assertEquals(Creature.AnimationType.IN_HAND, w.entityData.getComponent(knight, CreatureViewState.class).state);
    }

    @Test
    void impsAreNotTakenThroughThePortal() {
        EntityId imp = held((short) 1, KEEPER);

        world.drop(imp, new Point(6, 6), new Vector2f(6f, 6f), null, KEEPER);

        assertEquals(CreatureFall.FallType.DROPPED, w.entityData.getComponent(imp, CreatureFall.class).fallType);
    }
}
