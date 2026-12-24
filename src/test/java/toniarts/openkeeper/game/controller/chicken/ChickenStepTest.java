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
package toniarts.openkeeper.game.controller.chicken;

import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.Damage;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.KeeperDefeated;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.StayThere;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.CombatPitController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.tools.convert.map.CombatPitFixtures;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A chicken moves one tile at a time: a Hatchery chicken to a tile beside it
 * in its Hatchery (DKII.EXE 0x4A1F30), a free-range chicken to a tile beside it
 * on its keeper's land, without a door or trap and only into a room as the
 * last choice (0x4A26D0). A Hatchery chicken off a Hatchery (0x4A2705), and a
 * free-range chicken of a beaten keeper (0x4A2734) or on ground that does
 * damage (0x4A275D), dies instead. A chicken picked to eat stays there and
 * pecks until its time runs out (0x49CEA0, 0x4A24A0)
 */
class ChickenStepTest {

    private static final short KEEPER = 3;

    private final EntityData entityData = new DefaultEntityData();
    private final EntityId chickenId = entityData.createEntity();
    private final FakeMapData mapData = new FakeMapData(9, 9);
    private final Map<Point, IRoomController> rooms = new HashMap<>();
    private final Map<Point, List<EntityId>> things = new HashMap<>();
    private int terrainDamage = 0;
    private double gameTime = 0;
    private final ChickenController chicken = chicken();

    @Test
    void aFreeRangeChickenStepsOntoItsKeepersLandBesideIt() {
        placeChicken(4, 4);
        own(4, 5);

        chicken.navigateToRandomPoint();

        assertEquals(new Point(4, 5), entityData.getComponent(chickenId, Navigation.class).target);
    }

    @Test
    void aFreeRangeChickenKeepsOffDoorsAndTraps() {
        placeChicken(4, 4);
        own(4, 5);
        EntityId door = entityData.createEntity();
        entityData.setComponent(door, new DoorComponent());
        things.put(new Point(4, 5), List.of(door));

        chicken.navigateToRandomPoint();

        assertNull(entityData.getComponent(chickenId, Navigation.class));
    }

    @Test
    void aFreeRangeChickenWalksIntoARoomOnlyAsItsLastChoice() {
        placeChicken(4, 4);
        own(4, 5);
        rooms.put(new Point(4, 5), room(entityData.createEntity()));

        // Whichever tile it starts from, the room tile is refused unless it is the fourth one tried
        int intoTheRoom = 0;
        for (int i = 0; i < 200; i++) {
            entityData.removeComponent(chickenId, Navigation.class);
            chicken.navigateToRandomPoint();
            if (entityData.getComponent(chickenId, Navigation.class) != null) {
                intoTheRoom++;
            }
        }
        assertTrue(intoTheRoom > 20 && intoTheRoom < 90, "about one try in four, was " + intoTheRoom);
    }

    @Test
    void aFreeRangeChickenDoesNotStepOverTheEdgeOfACombatPit() {

        // The room is 1..5, the pit itself 2..4, and one of the tiles north of it is the door
        RoomInstance roomInstance = new RoomInstance(CombatPitFixtures.pitRoom());
        roomInstance.setOwnerId(KEEPER);
        CombatPitController pit = new CombatPitController(entityData.createEntity(), entityData, null, roomInstance,
                proxy(IObjectsController.class, (method, args) -> "loadObject".equals(method) ? entityData.createEntity() : null), null);
        for (int x = 1; x <= 5; x++) {
            for (int y = 1; y <= 5; y++) {
                roomInstance.addCoordinate(new Point(x, y));
                rooms.put(new Point(x, y), pit);
            }
        }
        pit.construct();

        for (int x = 2; x <= 4; x++) {
            assertFalse(steps(new Point(x, 1), new Point(x, 2)));
            assertFalse(steps(new Point(x, 2), new Point(x, 1)));
        }
        assertTrue(steps(new Point(2, 1), new Point(3, 1)));
        assertTrue(steps(new Point(2, 2), new Point(3, 2)));
    }

    @Test
    void aFreeRangeChickenOnGroundThatDoesAnyDamageDiesInsteadOfStepping() {
        placeChicken(4, 4);
        own(4, 5);
        entityData.setComponent(chickenId, new Health(1000, 1000));

        // Lava, and the Hero Lair whose damage is negative (-67, read unsigned)
        for (int damage : new int[]{100, 65469}) {
            terrainDamage = damage;
            entityData.removeComponent(chickenId, Damage.class);

            chicken.navigateToRandomPoint();

            assertEquals(1000, entityData.getComponent(chickenId, Damage.class).damage);
            assertNull(entityData.getComponent(chickenId, Navigation.class));
        }
    }

    @Test
    void aFreeRangeChickenOfABeatenKeeperDiesInsteadOfStepping() {
        placeChicken(4, 4);
        own(4, 5);
        entityData.setComponent(chickenId, new Health(1000, 1000));
        entityData.setComponent(entityData.createEntity(), new KeeperDefeated(KEEPER, 0, false));

        chicken.navigateToRandomPoint();

        assertEquals(1000, entityData.getComponent(chickenId, Damage.class).damage);
        assertNull(entityData.getComponent(chickenId, Navigation.class));
    }

    @Test
    void aChickenPickedToEatStaysThereUntilItsTimeRunsOut() {
        placeChicken(4, 4);
        own(4, 5);
        entityData.setComponents(chickenId, new Health(1000, 1000), new StayThere(10));
        terrainDamage = 100;

        // No step and no damage, even on lava
        chicken.navigateToRandomPoint();

        assertNull(entityData.getComponent(chickenId, Navigation.class));
        assertNull(entityData.getComponent(chickenId, Damage.class));

        // It pecks until the time runs out, then it is free to go
        chicken.getStateMachine().changeState(ChickenState.PECKING);
        gameTime = 9.9;
        assertFalse(chicken.isStateTimeExceeded());
        gameTime = 10;
        assertTrue(chicken.isStateTimeExceeded());
        assertNull(entityData.getComponent(chickenId, StayThere.class));
    }

    @Test
    void aHatcheryChickenStepsOnlyWithinItsHatchery() {
        placeChicken(4, 4);
        EntityId hatchery = entityData.createEntity();
        entityData.setComponent(chickenId, new Stored(hatchery, ObjectType.FOOD));
        rooms.put(new Point(4, 4), room(hatchery));
        rooms.put(new Point(3, 4), room(hatchery));
        rooms.put(new Point(5, 4), room(entityData.createEntity()));
        own(4, 3);

        chicken.navigateToRandomPoint();

        assertEquals(new Point(3, 4), entityData.getComponent(chickenId, Navigation.class).target);
    }

    @Test
    void aHatcheryChickenOffAHatcheryDiesInsteadOfStepping() {
        placeChicken(4, 4);
        EntityId hatchery = entityData.createEntity();
        entityData.setComponents(chickenId, new Health(1000, 1000), new Stored(hatchery, ObjectType.FOOD));
        rooms.put(new Point(3, 4), room(hatchery));

        // On a tile without a room, then on a room that is not a Hatchery
        for (IRoomController lair : Arrays.asList(null, proxy(IRoomController.class, (method, args) -> false))) {
            rooms.put(new Point(4, 4), lair);
            entityData.removeComponent(chickenId, Damage.class);

            chicken.navigateToRandomPoint();

            assertEquals(1000, entityData.getComponent(chickenId, Damage.class).damage);
            assertNull(entityData.getComponent(chickenId, Navigation.class));
        }
    }

    private void placeChicken(int x, int y) {
        entityData.setComponents(chickenId, new Position(0, WorldUtils.pointToVector3f(x, y)), new Mobile(false, false, false, 1),
                new Owner(KEEPER, KEEPER));
    }

    /**
     * Does a chicken ever step to the tile beside it, the only one its keeper
     * owns
     */
    private boolean steps(Point from, Point to) {
        placeChicken(from.x, from.y);
        own(to.x, to.y);
        entityData.removeComponent(chickenId, Navigation.class);
        for (int i = 0; i < 100; i++) {
            chicken.navigateToRandomPoint();
        }
        mapData.getTile(to.x, to.y).ownerId = Player.NEUTRAL_PLAYER_ID;

        return entityData.getComponent(chickenId, Navigation.class) != null;
    }

    private void own(int x, int y) {
        mapData.getTile(x, y).ownerId = KEEPER;
    }

    private static IRoomController room(EntityId id) {
        return proxy(IRoomController.class, (method, args) -> switch (method) {
            case "getEntityId" -> id;
            case "isTileAccessible" -> true;
            case "hasObjectControl" -> args[0] == ObjectType.FOOD;
            default -> null;
        });
    }

    private ChickenController chicken() {
        IMapController mapController = proxy(IMapController.class, (method, args) -> switch (method) {
            case "getMapData" -> mapData;
            case "isSolid" -> false;
            case "getTerrain" -> TerrainFixtures.withDamage(TerrainFixtures.terrain((short) 1, TerrainFixtures.flags(), 0, 1, 1, (short) 1), terrainDamage);
            case "getRoomControllerByCoordinates" -> rooms.get((Point) args[0]);
            default -> throw new UnsupportedOperationException(method);
        });
        IEntityPositionLookup lookup = proxy(IEntityPositionLookup.class, (method, args) -> switch (method) {
            case "getEntitiesInLocation" -> things.getOrDefault((Point) args[0], List.of());
            default -> throw new UnsupportedOperationException(method);
        });
        INavigationService navigation = proxy(INavigationService.class, (method, args) -> "findPath".equals(method) ? new DefaultGraphPath<>() : null);

        return new ChickenController(chickenId, entityData, null, null, navigation, () -> gameTime, null, mapController, lookup);
    }

    private interface Answer {

        Object get(String method, Object[] args);
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Answer answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> answer.get(method.getName(), args));
    }

}
