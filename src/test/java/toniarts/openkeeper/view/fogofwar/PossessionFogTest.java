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
package toniarts.openkeeper.view.fogofwar;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A possession lifts the fog as far as the creature can see, and only the
 * tiles that look different because of that are redrawn.
 */
class PossessionFogTest {

    private static final short VIEWER = Player.KEEPER1_ID;
    private static final short OPPONENT = Player.KEEPER2_ID;
    private static final short FLOOR_ID = 1;
    private static final int MAP_SIZE = 90;
    private static final Point START = new Point(30, 45);
    private static final Point OWNED = new Point(30, 50);
    private static final float ASPECT = 4f / 3;

    private final Set<Point> dirtyTiles = new HashSet<>();

    private DefaultEntityData entityData;
    private FogOfWarController controller;
    private EntityId creature;

    @BeforeEach
    void setUp() {
        entityData = new DefaultEntityData();
        Terrain floor = TerrainFixtures.terrain(FLOOR_ID, TerrainFixtures.flags(), 0, 0, 0, FLOOR_ID);
        IKwdFile kwdFile = proxy(IKwdFile.class, (proxy, method, args) -> switch (method.getName()) {
            case "getTerrain" ->
                floor;
            case "getThings" ->
                List.of();
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
        controller = new FogOfWarController(entityData, kwdFile, floorMap(), VIEWER,
                points -> dirtyTiles.addAll(Arrays.asList(points)), entity -> {
                }, centre -> {
                });

        // Not our own, so that it explores nothing but the tile it stands on
        creature = entityData.createEntity();
        entityData.setComponents(creature, new Owner(OPPONENT, OPPONENT), new CreatureComponent());
        moveTo(START);
        controller.start();
        controller.seedLevelStart();
        dirtyTiles.clear();
    }

    @AfterEach
    void tearDown() {
        controller.stop();
        entityData.close();
    }

    @Test
    void liftsTheFogOnlyAsFarAsTheCreatureCanSee() {
        controller.setPossessedCreature(creature, ASPECT);

        // The corner of a 12 tile view is 19.2 tiles away on a 4:3 screen, and the creature moves 4 before the next lift
        assertTrue(controller.isVisible(new Point(START.x + 24, START.y)));
        assertFalse(controller.isVisible(new Point(START.x + 25, START.y)), "Past the 12 tiles of DK II, see PossessionCameraState");
        assertTrue(dirtyTiles.contains(new Point(START.x + 24, START.y)));
        assertFalse(dirtyTiles.contains(new Point(START.x + 40, START.y)));
    }

    @Test
    void liftsTheFogFurtherToTheSidesOfAWiderScreen() {
        controller.setPossessedCreature(creature, 3440f / 1440);

        // 26.2 tiles to the corner
        assertTrue(controller.isVisible(new Point(START.x + 31, START.y)));
        assertFalse(controller.isVisible(new Point(START.x + 32, START.y)));
    }

    @Test
    void redrawsOnlyTheTilesThatWereInTheFog() {
        assertTrue(controller.isVisible(OWNED));

        controller.setPossessedCreature(creature, ASPECT);
        assertFalse(dirtyTiles.contains(OWNED));

        dirtyTiles.clear();
        controller.setPossessedCreature(null, ASPECT);
        assertFalse(dirtyTiles.contains(OWNED));
    }

    @Test
    void liftsMoreOfTheFogWhenTheCreatureHasMoved() {
        controller.setPossessedCreature(creature, ASPECT);
        controller.update(0.2f);
        dirtyTiles.clear();

        moveTo(new Point(START.x + 1, START.y));
        controller.update(0.2f);
        assertEquals(Set.of(new Point(START.x + 1, START.y)), dirtyTiles, "Just the tile it explores");
        dirtyTiles.clear();

        moveTo(new Point(START.x + 10, START.y));
        controller.update(0.2f);
        assertTrue(controller.isVisible(new Point(START.x + 31, START.y)));
        assertTrue(dirtyTiles.contains(new Point(START.x + 31, START.y)));
        assertFalse(dirtyTiles.contains(new Point(START.x + 15, START.y)), "Was in view already");
    }

    @Test
    void theTilesOfATemporaryRevealStayInViewWhenItEnds() {
        Point ahead = new Point(START.x + 6, START.y);
        controller.revealActionPointTiles(List.of(ahead), true);
        dirtyTiles.clear();

        controller.setPossessedCreature(creature, ASPECT);
        assertFalse(dirtyTiles.contains(ahead), "Was in view already");

        controller.revealActionPointTiles(List.of(ahead), false);
        assertTrue(controller.isVisible(ahead));

        controller.setPossessedCreature(null, ASPECT);
        assertFalse(controller.isVisible(ahead));
        assertTrue(dirtyTiles.contains(ahead));
    }

    @Test
    void theFogStaysAwayWhenTheExplorationIsReset() {
        controller.disableFogOfWar();
        controller.setPossessedCreature(creature, ASPECT);

        controller.resetToLevelStart();

        assertTrue(controller.isVisible(new Point(START.x + 6, START.y)));
    }

    @Test
    void theFogComesBackExceptOverTheTilesExploredMeanwhile() {
        controller.setPossessedCreature(creature, ASPECT);
        moveTo(new Point(START.x + 10, START.y));
        controller.update(0.2f);
        Set<Point> lifted = new HashSet<>(dirtyTiles);
        dirtyTiles.clear();

        controller.setPossessedCreature(null, ASPECT);

        Point explored = new Point(START.x + 10, START.y);
        assertTrue(controller.isVisible(explored));
        assertTrue(lifted.remove(explored));
        assertTrue(lifted.remove(START));
        assertEquals(lifted, dirtyTiles);
        assertTrue(lifted.stream().noneMatch(controller::isVisible));
    }

    private void moveTo(Point tile) {
        entityData.setComponent(creature, new Position(0, new Vector3f(tile.x, 1, tile.y)));
    }

    @SuppressWarnings("unchecked")
    private static IMapDataInformation<IMapTileInformation> floorMap() {
        IMapTileInformation[][] tiles = new IMapTileInformation[MAP_SIZE][MAP_SIZE];
        for (int x = 0; x < MAP_SIZE; x++) {
            for (int y = 0; y < MAP_SIZE; y++) {
                short owner = OWNED.equals(new Point(x, y)) ? VIEWER : Player.NEUTRAL_PLAYER_ID;
                tiles[x][y] = proxy(IMapTileInformation.class, (proxy, method, args) -> switch (method.getName()) {
                    case "getTerrainId" ->
                        FLOOR_ID;
                    case "getOwnerId" ->
                        owner;
                    default ->
                        throw new UnsupportedOperationException(method.getName());
                });
            }
        }
        return proxy(IMapDataInformation.class, (proxy, method, args) -> {
            if (method.isDefault()) {
                return InvocationHandler.invokeDefault(proxy, method, args);
            }
            return switch (method.getName()) {
                case "getWidth", "getHeight" ->
                    MAP_SIZE;
                case "getTile" -> {
                    int x = (int) args[0];
                    int y = (int) args[1];
                    yield x >= 0 && y >= 0 && x < MAP_SIZE && y < MAP_SIZE ? tiles[x][y] : null;
                }
                default ->
                    throw new UnsupportedOperationException(method.getName());
            };
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }

}
