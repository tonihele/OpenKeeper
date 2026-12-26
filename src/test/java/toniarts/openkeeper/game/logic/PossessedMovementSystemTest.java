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
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.function.BiFunction;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.PossessedMovement;
import toniarts.openkeeper.game.component.SpeedChange;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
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

    private static final Point ROOM_TILE = new Point(11, 10);

    private static <T> T stub(Class<T> type, BiFunction<String, Object[], Object> answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), List.of(type).toArray(new Class<?>[0]),
                (proxy, method, args) -> answer.apply(method.getName(), args)));
    }

    /**
     * Walks a creature from the middle of tile 10,10 for a second, with the
     * given room on tile 11,10, and returns where it ends up
     */
    private static Vector3f walk(Room room, Vector2f direction) {
        EntityData entityData = new DefaultEntityData();
        RoomInstance instance = new RoomInstance(room);
        IRoomController roomController = stub(IRoomController.class, (name, args) -> "getRoomInstance".equals(name) ? instance : null);
        IMapTileInformation tile = stub(IMapTileInformation.class, (name, args) -> null);
        IMapDataInformation<?> mapData = stub(IMapDataInformation.class, (name, args) -> tile);
        IMapController map = stub(IMapController.class, (name, args) -> "getMapData".equals(name) ? mapData
                : "getRoomControllerByCoordinates".equals(name) && ROOM_TILE.equals(args[0]) ? roomController : null);
        ICreatureController navigable = stub(ICreatureController.class, (name, args) -> "getCost".equals(name) ? (Object) 1f : null);
        ICreaturesController creatures = stub(ICreaturesController.class, (name, args) -> navigable);

        EntityId creature = entityData.createEntity();
        entityData.setComponents(creature, new Possessed(0, 0, false, 0), new PossessedMovement(direction, 0, 0, 1));
        entityData.setComponent(creature, new Position(0, new Vector3f(10, 0, 10)));
        PossessedMovementSystem system = new PossessedMovementSystem(entityData, map, null, creatures);
        for (int i = 0; i < 60; i++) {
            system.processTick(1 / 60f);
        }
        return entityData.getComponent(creature, Position.class).position;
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
            assertTrue(walk(gate, new Vector2f(1, 0)).x < 10.5f, "walked into " + type);
            Vector3f slide = walk(gate, new Vector2f(1, 0.4f));
            assertTrue(slide.x < 10.5f && slide.z > 10.39f, "slide along " + type + " " + slide);
        }
        assertEquals(11f, walk(RoomFixtures.room("Treasury", Room.TileConstruction.NORMAL), new Vector2f(1, 0)).x, 0.01f);
    }

    /**
     * A haste, slow or slap changes a possessed creature's speed while it
     * runs (0x48CAD0), and the movement follows without new input
     */
    @Test
    void movesFasterWhileItsSpeedIsChanged() {
        EntityData entityData = new DefaultEntityData();
        IMapTileInformation tile = stub(IMapTileInformation.class, (name, args) -> null);
        IMapDataInformation<?> mapData = stub(IMapDataInformation.class, (name, args) -> tile);
        IMapController map = stub(IMapController.class, (name, args) -> "getMapData".equals(name) ? mapData : null);
        ICreatureController navigable = stub(ICreatureController.class, (name, args) -> "getCost".equals(name) ? (Object) 1f : null);
        ICreaturesController creatures = stub(ICreaturesController.class, (name, args) -> navigable);

        EntityId us = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.speed = 1;
        entityData.setComponents(us, creatureComponent, new Possessed(0, 0, false, 0), new Position(0, new Vector3f(10, 0, 10)),
                new PossessedMovement(new Vector2f(0, 1), 0, 0, 2), new Mobile(false, false, false, 1.5f), new SpeedChange(100));
        PossessedMovementSystem system = new PossessedMovementSystem(entityData, map, null, creatures);

        // Hasted to 150 %
        system.processTick(0.1f);
        assertEquals(10.3f, entityData.getComponent(us, Position.class).position.z, 0.0001f);

        // The haste has run out
        entityData.removeComponent(us, SpeedChange.class);
        entityData.setComponent(us, new Mobile(false, false, false, 1));
        system.processTick(0.1f);
        assertEquals(10.5f, entityData.getComponent(us, Position.class).position.z, 0.0001f);
    }
}
