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
import com.badlogic.gdx.math.Vector2;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.room.FiveByFiveRotatedController;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.tools.convert.map.CreatureFixtures;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How a creature sets off to a Call to Arms banner
 */
class CreatureCallToArmsTest {

    private final EntityData entityData = new DefaultEntityData();

    /**
     * A banner in the middle of a Dungeon Heart, where the computer player
     * puts it as DK II does, can't be stood on here. The creatures make for
     * the nearest tile of the heart instead
     */
    @Test
    void answersABannerInTheMiddleOfTheHeartAtTheNearestTileOfTheHeart() {
        RoomInstance room = new RoomInstance(new Room());
        for (int x = 10; x < 15; x++) {
            for (int y = 10; y < 15; y++) {
                room.addCoordinate(new Point(x, y));
            }
        }
        FiveByFiveRotatedController heart = new FiveByFiveRotatedController(entityData.createEntity(), entityData, null, room, null,
                Map.of(MiscType.MAX_GOLD_PER_DUNGEON_HEART_TILE, CreatureSleepFixtures.variable(MiscType.MAX_GOLD_PER_DUNGEON_HEART_TILE, 100)),
                null);
        IMapController mapController = (IMapController) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IMapController.class}, (proxy, method, args) -> {
                    if (!"getRoomControllerByCoordinates".equals(method.getName())) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    return room.hasCoordinate((Point) args[0]) ? heart : null;
                });

        // No way onto the heart's middle, a straight one anywhere else
        Navigation navigation = answer(new Point(11, 11), mapController,
                to -> room.hasCoordinate(to) && !heart.isTileAccessible(null, to) ? null : List.of(to));

        assertEquals(new Point(11, 10), navigation.target);
    }

    /**
     * DK II's paths have waypoints only where the way turns (0x4CF490). With
     * one on every tile a crowd that sets off together slows down for itself
     * on each of them (0x4D15E0) and hardly moves
     */
    @Test
    void walksToTheBannerWithoutStoppingOverOnEveryTile() {
        IMapController mapController = (IMapController) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IMapController.class}, (proxy, method, args) -> null);

        Navigation navigation = answer(new Point(6, 2), mapController,
                to -> List.of(new Point(3, 2), new Point(4, 2), new Point(5, 2), to));

        assertEquals(List.of(new Vector2(2, 2), new Vector2(6, 2)), navigation.navigationPath);
    }

    /**
     * A creature on the tile 2, 2 answers a banner
     *
     * @param bannerTile where the banner is
     * @param mapController the map
     * @param way the tiles after the creature's own on the way to a tile, null
     * if there is no way
     * @return the walk the creature sets off on
     */
    private Navigation answer(Point bannerTile, IMapController mapController, Function<Point, List<Point>> way) {
        INavigationService navigationService = (INavigationService) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{INavigationService.class}, (proxy, method, args) -> switch (method.getName()) {
            case "findPath" -> {
                List<Point> points = way.apply((Point) args[1]);
                if (points == null) {
                    yield null;
                }
                DefaultGraphPath<IMapTileInformation> path = new DefaultGraphPath<>();
                path.add(tile((Point) args[0]));
                points.forEach(p -> path.add(tile(p)));
                yield path;
            }
            case "smoothPath" -> List.of(((List<?>) args[0]).getFirst(), ((List<?>) args[0]).getLast());
            default -> throw new UnsupportedOperationException(method.getName());
        });
        IEntityPositionLookup noDoors = (IEntityPositionLookup) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IEntityPositionLookup.class}, (proxy, method, args) -> null);

        EntityId banner = entityData.createEntity();
        entityData.setComponent(banner, new Position(0, WorldUtils.pointToVector3f(bannerTile)));
        EntityId entityId = entityData.createEntity();
        entityData.setComponents(entityId, new Owner(Player.KEEPER1_ID, Player.KEEPER1_ID),
                new Position(0, WorldUtils.pointToVector3f(2, 2)));
        CreatureController creature = new CreatureController(entityId, entityData, CreatureFixtures.creatureWithWidth(0.5f), navigationService,
                null, null, Map.of(), null, noDoors, mapController, null, null, null, null);

        assertTrue(creature.answerCallToArms(banner));
        return entityData.getComponent(entityId, Navigation.class);
    }

    private IMapTileInformation tile(Point p) {
        return (IMapTileInformation) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IMapTileInformation.class}, (proxy, method, args) -> {
                    if (!"getLocation".equals(method.getName())) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    return p;
                });
    }

}
