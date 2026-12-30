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
package toniarts.openkeeper.game.controller.creature;

import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CallToArms;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureMeleeAttack;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.Fearless;
import toniarts.openkeeper.game.component.FollowTarget;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.DoorFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Creatures at a Call to Arms banner step from tile to tile within 2 tiles of
 * it (DK II 0x455F30). Here the banner stands in a room next to the wall of
 * another one, with the doorway 2 tiles further on, like next to the Dungeon
 * Heart of level 12
 */
class CreatureCallToArmsMillTest {

    private static final String[] MAP = {
        "#########",
        "#....#..#",
        "#.......#",
        "#....#..#",
        "#...B#..#",
        "#....#..#",
        "#########"
    };
    private static final Point BANNER = new Point(4, 4);
    private static final Point DOORWAY = new Point(5, 2);
    private static final Point BY_THE_DOOR = new Point(4, 2);
    private static final Point NEXT_ROOM = new Point(6, 2);

    private final EntityData entityData = new DefaultEntityData();
    private final Map<Point, IMapTileInformation> tiles = new HashMap<>();
    private final Set<Point> blocked = new HashSet<>();
    private final EntityId entityId = entityData.createEntity();
    private final EntityId banner = entityData.createEntity();
    private final CreatureController creature = creature();
    private EntityId door;

    @Test
    void goesRoundTheEndOfAWallNextToTheBanner() {
        stand(BANNER);

        Set<Point> visited = new HashSet<>();
        Point tile = BANNER;
        for (int i = 0; i < 2000; i++) {
            assertTrue(creature.heedCallToArms());
            Point next = entityData.getComponent(entityId, Navigation.class).target;
            assertEquals(1, Math.abs(next.x - tile.x) + Math.abs(next.y - tile.y), "A step from " + tile + " to " + next);
            assertTrue(Math.max(Math.abs(next.x - BANNER.x), Math.abs(next.y - BANNER.y)) <= 2, "Too far from the banner: " + next);
            assertTrue(isFloor(next), "Into a wall: " + next);
            visited.add(next);
            tile = next;
            stand(tile);
        }

        assertTrue(visited.contains(DOORWAY), "Never came to the doorway");
        assertTrue(visited.contains(NEXT_ROOM), "Never came to the next room");
    }

    @Test
    void walksToTheBannerFromTheOtherSideOfTheWall() {
        blocked.add(DOORWAY);
        stand(new Point(6, 4));

        assertTrue(creature.heedCallToArms());

        assertEquals(BANNER, entityData.getComponent(entityId, Navigation.class).target);
    }

    @Test
    void dropsTheCallWithNoTileToStepTo() {
        blocked.addAll(Set.of(new Point(4, 3), new Point(3, 4), new Point(4, 5)));
        stand(BANNER);

        assertFalse(creature.heedCallToArms());
    }

    @Test
    void breaksADoorNextToItInsteadOfWalkingOn() {
        door = door();

        for (int i = 0; i < 50; i++) {
            stand(BY_THE_DOOR);
            assertTrue(creature.heedCallToArms());
            assertStaysByTheDoor();
        }
    }

    @Test
    void isNotCalledAwayFromADoorItBreaks() {
        stand(BY_THE_DOOR);
        door = door();
        creature.getStateMachine().setInitialState(CreatureState.IDLE);

        assertFalse(creature.answerCallToArms(banner));
        assertStaysByTheDoor();

        entityData.removeEntity(door);
        door = null;
        stand(BY_THE_DOOR);
        assertTrue(creature.answerCallToArms(banner));
        assertEquals(BANNER, entityData.getComponent(entityId, Navigation.class).target);
    }

    private void assertStaysByTheDoor() {
        Navigation navigation = entityData.getComponent(entityId, Navigation.class);
        assertTrue(navigation == null || BY_THE_DOOR.equals(navigation.target), "Left the door");
    }

    private EntityId door() {
        EntityId id = entityData.createEntity();
        entityData.setComponents(id, new DoorComponent((short) 1, false, false), new Owner(Player.KEEPER2_ID, Player.KEEPER2_ID),
                new Health(100, 100), new Position(0, WorldUtils.pointToVector3f(DOORWAY)));
        return id;
    }

    private void stand(Point tile) {
        entityData.removeComponent(entityId, Navigation.class);
        entityData.setComponent(entityId, new Position(0, WorldUtils.pointToVector3f(tile)));
    }

    private boolean isFloor(Point tile) {
        return MAP[tile.y].charAt(tile.x) != '#' && !blocked.contains(tile);
    }

    private CreatureController creature() {
        entityData.setComponents(banner, new CallToArms(0, 0, 0, 0, CallToArms.UP), new Position(0, WorldUtils.pointToVector3f(BANNER)));
        entityData.setComponents(entityId, new Owner(Player.KEEPER1_ID, Player.KEEPER1_ID), new FollowTarget(banner),
                new CreatureComponent(), new Health(100, 100), new Fearless(),
                new CreatureMeleeAttack(new CreatureMeleeAttack(0, 1, 10, 1), 0));

        IMapDataInformation<?> mapData = (IMapDataInformation<?>) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IMapDataInformation.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getTile" -> tile((Point) args[0]);
            default -> throw new UnsupportedOperationException(method.getName());
        });
        IMapController mapController = (IMapController) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IMapController.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getMapData" -> mapData;
            case "getRoomControllerByCoordinates" -> null;
            default -> throw new UnsupportedOperationException(method.getName());
        });
        INavigationService navigationService = (INavigationService) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{INavigationService.class}, (proxy, method, args) -> switch (method.getName()) {
            case "isAccessible" -> isFloor(((IMapTileInformation) args[1]).getLocation());
            case "findPath" -> {
                DefaultGraphPath<IMapTileInformation> path = new DefaultGraphPath<>();
                path.add(tile((Point) args[0]));
                path.add(tile((Point) args[1]));
                yield path;
            }
            default -> throw new UnsupportedOperationException(method.getName());
        });
        IEntityPositionLookup positionLookup = (IEntityPositionLookup) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IEntityPositionLookup.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getSensedEntities" -> Set.of();
            case "getEntitiesInLocation" -> List.of();
            case "hasLineOfSight" -> true;
            case "getBlockingDoor" -> new Point((int) args[0], (int) args[1]).equals(DOORWAY) ? door : null;
            default -> throw new UnsupportedOperationException(method.getName());
        });
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getDoorById" -> DoorFixtures.door(((Integer) args[0]).shortValue(), 0);
            default -> throw new UnsupportedOperationException(method.getName());
        });
        ILevelInfo levelInfo = (ILevelInfo) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{ILevelInfo.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getLevelData" -> kwdFile;
            case "getPlayer" -> new Keeper(false, (short) args[0]);
            default -> throw new UnsupportedOperationException(method.getName());
        });
        return new CreatureController(entityId, entityData, CreatureSleepFixtures.sleeper(9), navigationService, null, () -> 0, Map.of(),
                null, positionLookup, mapController, levelInfo, null, null, null);
    }

    private IMapTileInformation tile(Point point) {
        return tiles.computeIfAbsent(point, p -> (IMapTileInformation) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IMapTileInformation.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getLocation" -> p;
            default -> throw new UnsupportedOperationException(method.getName());
        }));
    }

}
