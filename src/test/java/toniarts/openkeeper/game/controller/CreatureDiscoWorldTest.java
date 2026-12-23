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

import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.jme3.math.Vector2f;
import com.simsilica.es.EntityId;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CasinoDisco;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.PathRetry;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static toniarts.openkeeper.game.controller.WorldHarness.KEEPER;

/**
 * Creatures dance in a Casino that has gone disco
 */
class CreatureDiscoWorldTest {

    private static final short KNIGHT = 22;

    private WorldHarness w;
    private GameWorldController world;

    private void start(boolean paths, boolean dances) {
        w = new WorldHarness();
        Creature knight = w.addCreature(KNIGHT);
        if (dances) {
            ArtResource dance = toniarts.openkeeper.tools.convert.map.CasinoVariableFixtures
                    .creatureWithAnimations(KNIGHT, Creature.AnimationType.DANCE).getAnimation(Creature.AnimationType.DANCE);
            toniarts.openkeeper.tools.convert.map.CasinoVariableFixtures.setAnimation(knight, Creature.AnimationType.DANCE, dance);
        }
        w.terrains.put((short) 24, WorldFixtures.terrain((short) 24, WorldHarness.CLAIMED, 0,
                Terrain.TerrainFlag.ROOM, Terrain.TerrainFlag.OWNABLE));
        w.addRoom(WorldFixtures.room((short) 9, "Casino", (short) 24, 100, 50, Room.TileConstruction.NORMAL,
                Room.RoomFlag.BUILDABLE, Room.RoomFlag.PLACEABLE_ON_LAND));
        w.fill(1, 1, 3, 3, (short) 24, KEEPER);
        w.navigation = WorldHarness.proxy(INavigationService.class, (method, args) -> switch (method.getName()) {
            case "isReachable", "isAccessible" -> true;
            case "findPath" -> paths ? new DefaultGraphPath<IMapTileInformation>() : null;
            default -> WorldHarness.NOTHING;
        });
        world = w.start();
    }

    private ICreatureController knight(Vector2f at) {
        EntityId id = world.getCreaturesController().spawnCreature(KNIGHT, KEEPER, 1, at, ICreaturesController.SpawnType.ENTRANCE);
        w.positioned.add(id);
        return world.getCreaturesController().createController(id);
    }

    private void goDisco() {
        IRoomController casino = world.getMapController().getRoomControllerByCoordinates(new Point(2, 2));
        w.entityData.setComponent(casino.getEntityId(), new CasinoDisco(0));

        // Since #1483 only a Casino with room for one more gambler counts (0x4D75F0). This Casino has no
        // furniture, give it the room one piece of furniture would
        for (com.simsilica.es.EntityId storage : w.entityData.findEntities(null, toniarts.openkeeper.game.component.Storage.class)) {
            toniarts.openkeeper.game.component.Storage s = w.entityData.getComponent(storage, toniarts.openkeeper.game.component.Storage.class);
            if (casino.getEntityId().equals(s.room) && s.objectType == toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType.GAMBLER) {
                w.entityData.setComponent(storage, new toniarts.openkeeper.game.component.Storage(s.room, s.objectType, s.currentCapacity, 2));
            }
        }
    }

    @Test
    void creatureWalksToTheDiscoAndDancesThereOnceInside() {
        start(true, true);
        goDisco();
        ICreatureController outside = knight(new Vector2f(6, 6));

        assertFalse(outside.isAtDisco());
        assertTrue(outside.goToDisco());
        assertNotNull(w.entityData.getComponent(outside.getEntityId(), Navigation.class));

        ICreatureController inside = knight(new Vector2f(2, 2));
        assertTrue(inside.isAtDisco());
        assertTrue(inside.goToDisco());
        assertNull(w.entityData.getComponent(inside.getEntityId(), Navigation.class));
    }

    @Test
    void casinoWithoutTheDiscoGetsNoDancers() {
        start(true, true);

        assertFalse(knight(new Vector2f(6, 6)).goToDisco());
    }

    @Test
    void creatureThatCantGetToTheDiscoWaitsBeforeTryingAgain() {
        start(false, true);
        goDisco();
        ICreatureController creature = knight(new Vector2f(6, 6));

        assertFalse(creature.goToDisco());

        assertNotNull(w.entityData.getComponent(creature.getEntityId(), PathRetry.class));
    }

    @Test
    void creatureThatCantDanceStaysAway() {
        start(true, false);
        goDisco();

        assertFalse(knight(new Vector2f(6, 6)).goToDisco());
    }
}
