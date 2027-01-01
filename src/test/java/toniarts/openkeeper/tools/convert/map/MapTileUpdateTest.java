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
package toniarts.openkeeper.tools.convert.map;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.asset.ModelKey;
import com.jme3.asset.TextureKey;
import com.jme3.math.Vector3f;
import com.jme3.scene.BatchNode;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.map.MapInformation;
import toniarts.openkeeper.utils.Color;
import toniarts.openkeeper.utils.PathUtils;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;
import toniarts.openkeeper.view.map.MapViewController;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which tiles of the map are built again when some of them are updated, and
 * when the ceiling is
 */
class MapTileUpdateTest {

    private static final short VIEWER = Player.KEEPER1_ID;
    private static final short ROCK_ID = 2;
    private static final short PATH_ID = 3;
    private static final short LAVA_ID = 4;
    private static final short CLAIMED_PATH_ID = 8;
    private static final short WALL_ID = 9;
    private static final short ROOM_ID = 10;
    private static final int MAP_SIZE = 32;
    private static final Point TILE = new Point(10, 10);

    // Warns with a stack trace for every tile, there are no converted models
    private static final Logger PATH_LOGGER = Logger.getLogger(PathUtils.class.getName());

    private final short[][] terrainIds = new short[MAP_SIZE][MAP_SIZE];
    private final Set<Point> tagged = new HashSet<>();
    private final Set<Point> hidden = new HashSet<>();
    private final Map<Point, Point> roomAlignments = new HashMap<>();
    private int health = 100;

    private Terrain wall;
    private Terrain roomTerrain;
    private MapViewController view;
    private Node map;

    @BeforeAll
    static void silenceMissingModels() {
        PATH_LOGGER.setLevel(Level.OFF);
    }

    @AfterAll
    static void restoreLogging() {
        PATH_LOGGER.setLevel(null);
    }

    @BeforeEach
    void setUp() {
        for (short[] column : terrainIds) {
            Arrays.fill(column, ROCK_ID);
        }
        terrainIds[5][5] = PATH_ID;

        Terrain rock = TerrainFixtures.terrain(ROCK_ID, TerrainFixtures.flags(Terrain.TerrainFlag.SOLID), 0, 0, 0, ROCK_ID);
        rock.setName("Rock");
        Terrain path = TerrainFixtures.terrain(PATH_ID, TerrainFixtures.flags(), 0, 0, 0, PATH_ID);
        Terrain lava = TerrainFixtures.terrain(LAVA_ID, TerrainFixtures.flags(Terrain.TerrainFlag.LAVA,
                Terrain.TerrainFlag.CONSTRUCTION_TYPE_WATER), 0, 0, 0, LAVA_ID);
        Terrain claimedPath = TerrainFixtures.terrain(CLAIMED_PATH_ID, TerrainFixtures.flags(), 0, 0, 0, CLAIMED_PATH_ID);
        claimedPath.setWibbleH((short) 100);
        wall = TerrainFixtures.terrain(WALL_ID, TerrainFixtures.flags(Terrain.TerrainFlag.SOLID,
                Terrain.TerrainFlag.ALLOW_ROOM_WALLS), 0, 0, 0, WALL_ID);
        roomTerrain = TerrainFixtures.terrain(ROOM_ID, TerrainFixtures.flags(Terrain.TerrainFlag.ROOM), 0, 0, 0, ROOM_ID);
        Room room = RoomFixtures.room("Treasury", ROOM_ID, ROOM_ID, Room.TileConstruction.QUAD, Room.RoomFlag.HAS_WALLS);
        for (Terrain terrain : List.of(rock, path, wall)) {
            terrain.setWibbleH((short) 255);
        }
        ArtResource model = new ArtResource("MapTileUpdateTest", ArtResource.ArtResourceType.MESH);
        room.setCompleteResource(new ArtResource("Room", ArtResource.ArtResourceType.MESH));
        room.setTorchColor(new Color(44, 44, 44));
        room.setTorchRadius(3);
        room.setTorchIntensity((short) 128);
        for (Terrain terrain : List.of(rock, path, lava, claimedPath, wall)) {
            terrain.setCompleteResource(model);
            terrain.setTopResource(model);
            terrain.setSideResource(model);
        }
        IKwdFile kwdFile = proxy(IKwdFile.class, (proxy, method, args) -> switch (method.getName()) {
            case "getTerrain" ->
                switch ((short) args[0]) {
                    case ROCK_ID ->
                        rock;
                    case LAVA_ID ->
                        lava;
                    case CLAIMED_PATH_ID ->
                        claimedPath;
                    case WALL_ID ->
                        wall;
                    case ROOM_ID ->
                        roomTerrain;
                    default ->
                        path;
                };
            case "getTerrainList" ->
                List.of(rock, path, lava);
            case "getRoomByTerrain" ->
                room;
            case "getDungeonHeart", "getEffect" ->
                null;
            case "getTerrainBridge" ->
                null;
            case "getThings" ->
                List.of();
            case "getGameLevel" ->
                CreatureSleepFixtures.level(4);
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
        DesktopAssetManager assetManager = new DesktopAssetManager(true) {
            @Override
            public Spatial loadModel(ModelKey key) {
                return new Node(key.getName());
            }

            @Override
            public Texture loadTexture(TextureKey key) {
                return new Texture2D();
            }
        };
        IFogOfWarInformation fog = new IFogOfWarInformation() {
            @Override
            public boolean isVisible(Point p) {
                return !hidden.contains(p);
            }

            @Override
            public boolean isExplored(Point p) {
                return isVisible(p);
            }

            @Override
            public boolean isPerceived(Point p) {
                return false;
            }

            @Override
            public boolean isHighlightable(Point p) {
                return true;
            }

            @Override
            public boolean isPendingTagged(Point p) {
                return false;
            }
        };
        view = new MapViewController(assetManager, kwdFile, new MapInformation<>(map(), kwdFile, List.of()), fog,
                new EffectManagerState(kwdFile, assetManager), VIEWER, true, true) {
            @Override
            protected void updateProgress(float progress) {
            }

            @Override
            protected Point getRoomWallAlignment(IMapTileInformation tile) {
                return roomAlignments.getOrDefault(tile.getLocation(), super.getRoomWallAlignment(tile));
            }
        };
        view.setCeilingVisible(false);
        map = (Node) view.load(assetManager, kwdFile);
    }

    @Test
    void aDigHitBuildsNothing() {
        health = 50;

        assertEquals(Set.of(), rebuilt(() -> view.updateTiles(TILE)));
    }

    @Test
    void aTagBuildsOnlyTheTile() {
        tagged.add(TILE);

        assertEquals(Set.of(TILE), rebuilt(() -> view.updateTiles(TILE)));
    }

    @Test
    void aDugOutTileBuildsItsNeighboursToo() {
        terrainIds[TILE.x][TILE.y] = PATH_ID;

        assertEquals(square(TILE.x - 1, TILE.y - 1, TILE.x + 1, TILE.y + 1), rebuilt(() -> view.updateTiles(TILE)));
    }

    @Test
    void aTileThatHasChangedBackSinceItsNeighbourWasBuiltIsBuiltAgain() {
        Point neighbour = new Point(TILE.x + 1, TILE.y);
        terrainIds[TILE.x][TILE.y] = PATH_ID;
        terrainIds[neighbour.x][neighbour.y] = PATH_ID;
        view.updateTiles(TILE);

        terrainIds[neighbour.x][neighbour.y] = ROCK_ID;

        assertTrue(rebuilt(() -> view.updateTiles(neighbour)).contains(neighbour));
    }

    @Test
    void aTileThatHasChangedBackSinceTheWallNextToItWasBuiltIsBuiltAgain() {
        Point further = new Point(TILE.x + 2, TILE.y);
        terrainIds[TILE.x][TILE.y] = PATH_ID;
        terrainIds[further.x][further.y] = PATH_ID;
        view.updateTiles(TILE);

        terrainIds[further.x][further.y] = ROCK_ID;

        assertTrue(rebuilt(() -> view.updateTiles(further)).contains(new Point(TILE.x + 1, TILE.y)));
    }

    @Test
    void aDoorStraightensTheWallsAroundIt() {
        assertEquals(square(TILE.x - 1, TILE.y - 1, TILE.x + 1, TILE.y + 1),
                rebuilt(() -> view.setDoor(TILE.x, TILE.y, true)));
    }

    @Test
    void aDoorPutsOutTheTorchOverItsTile() {
        wall.getFlags().add(Terrain.TerrainFlag.TORCH);
        wall.getFlags().add(Terrain.TerrainFlag.IMPENETRABLE);
        Point doorway = new Point(TILE.x + 1, TILE.y);
        terrainIds[doorway.x][doorway.y - 1] = WALL_ID;
        buildRoom();
        Vector3f place = new Vector3f(doorway.x, 1.5f, doorway.y);
        float lit = view.getLightRules().computeFlatLight(place).r;

        view.setDoor(doorway.x, doorway.y, true);
        assertTrue(view.getLightRules().computeFlatLight(place).r < lit);

        view.setDoor(doorway.x, doorway.y, false);
        assertEquals(lit, view.getLightRules().computeFlatLight(place).r);
    }

    @Test
    void manyQueuedTilesAreBuiltPageByPageFromTheViewer() {
        for (short[] column : terrainIds) {
            Arrays.fill(column, PATH_ID);
        }
        view.queueTiles(square(0, 0, MAP_SIZE - 1, MAP_SIZE - 1).toArray(Point[]::new));
        Vector3f viewer = new Vector3f(20, 5, 12);

        // The page the viewer is over, and its neighbours in the pages around
        assertEquals(square(15, 7, 24, 16), rebuilt(() -> view.updateQueuedTiles(viewer)));

        Set<Point> rest = new HashSet<>();
        for (int i = 1; i < 16; i++) {
            Set<Point> tiles = rebuilt(() -> view.updateQueuedTiles(viewer));
            assertTrue(tiles.size() <= 100, "More than a page: " + tiles.size());
            rest.addAll(tiles);
        }
        assertTrue(rest.containsAll(square(0, 0, 14, MAP_SIZE - 1)));
        assertEquals(Set.of(), rebuilt(() -> view.updateQueuedTiles(viewer)), "Nothing is left");
    }

    @Test
    void aFewQueuedTilesAreBuiltAtOnce() {
        Point far = new Point(30, 30);
        tagged.add(TILE);
        tagged.add(far);
        view.queueTiles(TILE, far);

        assertEquals(Set.of(TILE, far), rebuilt(() -> view.updateQueuedTiles(Vector3f.ZERO)));
    }

    @Test
    void theCeilingIsBuiltOnlyWhileItIsShown() {
        assertNull(ceiling());
        terrainIds[TILE.x][TILE.y] = PATH_ID;
        view.updateTiles(TILE);
        assertNull(ceiling());

        view.setCeilingVisible(true);
        assertNotNull(ceiling());

        view.setCeilingVisible(false);
        assertNull(ceiling());
    }

    @Test
    void theShownCeilingIsBuiltAgainOnlyWhenTheTerrainChanges() {
        view.setCeilingVisible(true);
        Spatial ceiling = ceiling();

        tagged.add(TILE);
        view.updateTiles(TILE);
        assertSame(ceiling, ceiling());

        terrainIds[TILE.x][TILE.y] = PATH_ID;
        view.updateTiles(TILE);
        assertNotSame(ceiling, ceiling());
    }

    @Test
    void theShownCeilingWaitsForTheLastOfTheQueuedTiles() {
        view.setCeilingVisible(true);
        Spatial ceiling = ceiling();
        for (int y = 0; y < MAP_SIZE; y++) {
            terrainIds[1][y] = PATH_ID;
            terrainIds[9][y] = PATH_ID;
            terrainIds[17][y] = PATH_ID;
        }
        view.queueTiles(square(0, 0, MAP_SIZE - 1, MAP_SIZE - 1).toArray(Point[]::new));

        view.updateQueuedTiles(Vector3f.ZERO);
        assertSame(ceiling, ceiling());

        for (int i = 0; i < 12; i++) {
            view.updateQueuedTiles(Vector3f.ZERO);
        }
        assertNotSame(ceiling, ceiling());
    }

    @Test
    void aRevealedLakeDoesNotWaitForItsSurface() {
        for (short[] column : terrainIds) {
            Arrays.fill(column, PATH_ID);
        }
        terrainIds[4][4] = LAVA_ID;
        view.queueTiles(square(0, 0, MAP_SIZE - 1, MAP_SIZE - 1).toArray(Point[]::new));

        view.updateQueuedTiles(Vector3f.ZERO);

        assertNotNull(map.getChild("Lava"));
    }

    @Test
    void aClaimedTileLeavesTheRoomNextToItAlone() {
        List<Spatial> rooms = buildRoom();

        terrainIds[TILE.x][TILE.y] = CLAIMED_PATH_ID;
        assertTrue(rebuilt(() -> view.updateTiles(TILE)).contains(TILE));

        assertEquals(rooms, rooms());
    }

    @Test
    void aReinforcedWallGetsTheWallsOfTheRoomNextToIt() {
        List<Spatial> rooms = buildRoom();
        Point wall = new Point(TILE.x + 2, TILE.y - 1);

        terrainIds[wall.x][wall.y] = WALL_ID;
        view.updateTiles(wall);

        assertEquals(rooms, rooms());
        assertEquals(List.of("Room4", "Room5"), wallPieces(wall));
    }

    @Test
    void aGrowingWallKeepsThePiecesItHas() {
        buildRoom(TILE.x, 8);

        // Reinforced tile by tile from the right, the first inner tile (16) lines up the others
        for (int x = TILE.x + 7; x >= TILE.x; x--) {
            terrainIds[x][TILE.y - 1] = WALL_ID;
            view.updateTiles(new Point(x, TILE.y - 1));
        }
        assertEquals(List.of("Room7", "Room8", "Room7", "Room8", "Room7", "Room8"), northWall(TILE.x + 1, TILE.x + 6));

        // The wall starts one tile later now, the pieces stay where they are
        terrainIds[TILE.x][TILE.y - 1] = PATH_ID;
        view.updateTiles(new Point(TILE.x, TILE.y - 1));
        assertEquals(List.of("Room8", "Room7", "Room8", "Room7", "Room8"), northWall(TILE.x + 2, TILE.x + 6));
    }

    @Test
    void aRoomThatJoinsAnotherOneIsLinedUpWithIt() {
        for (int x = TILE.x; x < TILE.x + 9; x++) {
            terrainIds[x][TILE.y - 1] = WALL_ID;
        }
        buildRoom(TILE.x, 4);
        buildRoom(TILE.x + 5, 4);
        assertEquals(List.of("Room8", "Room7"), northWall(TILE.x + 1, TILE.x + 2));
        assertEquals(List.of("Room8", "Room7"), northWall(TILE.x + 6, TILE.x + 7));

        // The server may tell about it later than the tiles between them come
        buildRoom(TILE.x + 4, 1);
        Set<Point> tiles = square(TILE.x, TILE.y, TILE.x + 8, TILE.y + 2);
        tiles.forEach(p -> roomAlignments.put(p, new Point(1, -1)));
        view.queueTiles(tiles.toArray(Point[]::new));
        view.updateQueuedTiles(Vector3f.ZERO);

        assertEquals(1, rooms().size());
        assertEquals(List.of("Room8", "Room7", "Room8", "Room7", "Room8", "Room7", "Room8"), northWall(TILE.x + 1, TILE.x + 7));
        assertEquals(Set.of(), rebuilt(() -> view.updateTiles(tiles.toArray(Point[]::new))));
    }

    @Test
    void aRoomIsLinedUpTheWayTheServerSays() {
        Set<Point> tiles = square(TILE.x, TILE.y, TILE.x + 4, TILE.y + 2);
        tiles.forEach(p -> roomAlignments.put(p, new Point(0, -1)));
        for (int x = TILE.x; x < TILE.x + 5; x++) {
            terrainIds[x][TILE.y - 1] = WALL_ID;
        }
        buildRoom(TILE.x, 5);

        assertEquals(List.of("Room7", "Room8", "Room7"), northWall(TILE.x + 1, TILE.x + 3));

        // A new room on the same tiles, as when one of them is sold, isn't lined up yet
        tiles.forEach(p -> roomAlignments.put(p, RoomInstance.UNALIGNED));
        view.updateTiles(TILE);
        assertEquals(List.of("Room8", "Room7", "Room8"), northWall(TILE.x + 1, TILE.x + 3));
    }

    @Test
    void aRoomIsBuiltAgainWhenATileJoinsIt() {
        List<Spatial> rooms = buildRoom();

        terrainIds[TILE.x][TILE.y] = ROOM_ID;
        view.updateTiles(TILE);

        assertEquals(1, rooms().size());
        assertNotSame(rooms.getFirst(), rooms().getFirst());
    }

    @Test
    void aRoomIsBuiltAgainWhenItsEdgeBendsDifferently() {
        roomTerrain.setWibbleH((short) 200);
        List<Spatial> rooms = buildRoom();

        terrainIds[TILE.x][TILE.y] = CLAIMED_PATH_ID; // Wibbles less than the room
        view.updateTiles(TILE);

        assertEquals(1, rooms().size());
        assertNotSame(rooms.getFirst(), rooms().getFirst());
    }

    @Test
    void aRoomStaysWhenATileNextToItsUnexploredPartIsExplored() {
        roomTerrain.setWibbleH((short) 200);
        hidden.addAll(square(TILE.x, TILE.y, TILE.x + 2, TILE.y + 2));
        List<Spatial> rooms = buildRoom();

        hidden.remove(TILE); // Bends the edge of the room, so the room is built again
        view.updateTiles(TILE);

        assertEquals(1, rooms().size());
        assertNotSame(rooms.getFirst(), rooms().getFirst());
    }

    /**
     * A 3x3 room to the right of the tile, which becomes Dirt Path
     */
    private List<Spatial> buildRoom() {
        terrainIds[TILE.x][TILE.y] = PATH_ID;
        Set<Point> tiles = square(TILE.x + 1, TILE.y, TILE.x + 3, TILE.y + 2);
        tiles.forEach(p -> terrainIds[p.x][p.y] = ROOM_ID);
        tiles.add(TILE);
        view.updateTiles(tiles.toArray(Point[]::new));
        assertEquals(1, rooms().size());
        return rooms();
    }

    /**
     * A room of three rows from the row of the tile on
     */
    private void buildRoom(int x, int width) {
        Set<Point> tiles = square(x, TILE.y, x + width - 1, TILE.y + 2);
        tiles.forEach(p -> terrainIds[p.x][p.y] = ROOM_ID);
        view.updateTiles(tiles.toArray(Point[]::new));
    }

    private List<String> northWall(int fromX, int toX) {
        List<String> pieces = new ArrayList<>();
        for (int x = fromX; x <= toX; x++) {
            pieces.addAll(wallPieces(new Point(x, TILE.y - 1)));
        }
        return pieces;
    }

    /**
     * The models of the room in the wall on the tile
     */
    private List<String> wallPieces(Point tile) {
        List<String> pieces = new ArrayList<>();
        for (Spatial model : models().get(tile)) {
            model.depthFirstTraversal(spatial -> {
                if (String.valueOf(spatial.getName()).contains("Room")) {
                    pieces.add(spatial.getName().replaceAll(".*(Room\\d).*", "$1"));
                }
            });
        }
        Collections.sort(pieces);
        return pieces;
    }

    private List<Spatial> rooms() {
        return List.copyOf(((Node) map.getChild("Rooms")).getChildren());
    }

    private Spatial ceiling() {
        return map.getChild("Ceiling");
    }

    private static Set<Point> square(int fromX, int fromY, int toX, int toY) {
        Set<Point> tiles = new HashSet<>();
        for (int x = fromX; x <= toX; x++) {
            for (int y = fromY; y <= toY; y++) {
                tiles.add(new Point(x, y));
            }
        }
        return tiles;
    }

    /**
     * The tiles whose models are other ones after the action
     */
    private Set<Point> rebuilt(Runnable action) {
        Map<Point, List<Spatial>> before = models();
        action.run();
        Map<Point, List<Spatial>> after = models();
        Set<Point> tiles = new HashSet<>();
        after.forEach((tile, models) -> {
            if (!models.equals(before.get(tile))) {
                tiles.add(tile);
            }
        });
        return tiles;
    }

    private Map<Point, List<Spatial>> models() {
        Map<Point, List<Spatial>> models = new HashMap<>();
        for (Spatial page : ((Node) map.getChild("Terrain")).getChildren()) {
            for (Spatial batch : ((Node) page).getChildren()) {
                if (!(batch instanceof BatchNode batchNode)) {
                    continue;
                }
                for (Spatial tile : batchNode.getChildren()) {
                    String[] coordinates = tile.getName().split("_");
                    models.computeIfAbsent(new Point(Integer.parseInt(coordinates[0]), Integer.parseInt(coordinates[1])),
                            p -> new ArrayList<>()).addAll(((Node) tile).getChildren());
                }
            }
        }
        return models;
    }

    @SuppressWarnings("unchecked")
    private IMapDataInformation<IMapTileInformation> map() {
        IMapTileInformation[][] tiles = new IMapTileInformation[MAP_SIZE][MAP_SIZE];
        for (int x = 0; x < MAP_SIZE; x++) {
            for (int y = 0; y < MAP_SIZE; y++) {
                Point location = new Point(x, y);
                tiles[x][y] = proxy(IMapTileInformation.class, (proxy, method, args) -> switch (method.getName()) {
                    case "getTerrainId" ->
                        terrainIds[location.x][location.y];
                    case "getOwnerId" ->
                        Player.NEUTRAL_PLAYER_ID;
                    case "getLocation" ->
                        location;
                    case "getX" ->
                        location.x;
                    case "getY" ->
                        location.y;
                    case "getIndex" ->
                        location.y * MAP_SIZE + location.x;
                    case "getHealth", "getHealthPercent" ->
                        health;
                    case "isSelected" ->
                        tagged.contains(location);
                    case "getBridgeTerrainType" ->
                        null;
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
