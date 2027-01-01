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

import com.jme3.asset.AssetManager;
import com.jme3.asset.ModelKey;
import com.jme3.scene.Node;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.map.WallSection;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;
import toniarts.openkeeper.view.map.MapViewController;
import toniarts.openkeeper.view.map.RoomFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A collapsed hero gate is drawn with its collapsed models
 */
class CollapsedHeroGateViewTest {

    private static final short GATE_TERRAIN_ID = 33;

    private final List<String> models = new ArrayList<>();
    private final AssetManager assetManager = (AssetManager) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{AssetManager.class}, (proxy, method, args) -> {
                if (!method.getName().equals("loadModel")) {
                    throw new UnsupportedOperationException(method.getName());
                }
                String name = ((ModelKey) args[0]).getName();
                models.add(name.substring(name.lastIndexOf('/') + 1, name.lastIndexOf('.')));
                return new Node();
            });

    @Test
    void theTwoByTwoGateHasACollapsedModelForEachTile() {
        RoomInstance gate = new RoomInstance(room(Room.TileConstruction.HERO_GATE_2_BY_2, "Hero_Gate"));
        gate.addCoordinates(List.of(new Point(1, 1), new Point(2, 1), new Point(1, 2), new Point(2, 2)));

        assertEquals(List.of("Hero_Gate0", "Hero_Gate1", "Hero_Gate2", "Hero_Gate3"), draw(gate));

        gate.setDestroyed(true);
        assertEquals(List.of("Hero_GateDestroyed0", "Hero_GateDestroyed1", "Hero_GateDestroyed2", "Hero_GateDestroyed3"), draw(gate));
    }

    @Test
    void theThreeByOneGateCollapsesOnTheFloorOnly() {
        Thing.Room thing = new Thing.Room();
        thing.setDirection(Thing.Room.Direction.SOUTH);
        RoomInstance gate = new RoomInstance(room(Room.TileConstruction.HERO_GATE_3_BY_1, "3Tile_Hero_Gate"), thing);
        List<Point> tiles = List.of(new Point(1, 1), new Point(2, 1), new Point(3, 1));
        gate.addCoordinates(tiles);
        gate.setWallSections(List.of(new WallSection(WallSection.WallDirection.SOUTH, tiles)));
        gate.setDestroyed(true);

        assertEquals(List.of("3Tile_Hero_Gate3_DESTROYED", "3Tile_Hero_Gate4_DESTROYED", "3Tile_Hero_Gate5_DESTROYED",
                "3Tile_Hero_Gate0", "3Tile_Hero_Gate1", "3Tile_Hero_Gate2"), draw(gate));
    }

    @Test
    void theMapRedrawsTheWholeGateOnceWhenItCollapses() {

        // The gate in the middle of a map of 4 x 4 tiles
        Terrain gateTerrain = new Terrain();
        gateTerrain.setFlags(EnumSet.of(Terrain.TerrainFlag.ROOM));
        Terrain path = new Terrain();
        path.setFlags(EnumSet.noneOf(Terrain.TerrainFlag.class));
        path.setCompleteResource(new ArtResource("synthetic path", ArtResource.ArtResourceType.TERRAIN_MESH));
        Room gate = room(Room.TileConstruction.HERO_GATE_2_BY_2, "Hero_Gate");
        GameLevel level = new GameLevel();
        level.setName("synthetic level");
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> switch (method.getName()) {
            case "getTerrain" ->
                (short) args[0] == GATE_TERRAIN_ID ? gateTerrain : path;
            case "getRoomByTerrain" ->
                gate;
            case "getThings" ->
                List.of();
            case "getGameLevel" ->
                level;
            case "getTerrainBridge", "getDungeonHeart" ->
                null;
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
        List<IMapTileInformation> tiles = IntStream.range(0, 16).mapToObj(CollapsedHeroGateViewTest::tile).toList();
        IMapDataInformation<?> mapData = (IMapDataInformation<?>) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IMapDataInformation.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getWidth", "getHeight" ->
                4;
            case "getSize" ->
                tiles.size();
            case "iterator" ->
                tiles.iterator();
            case "getTile" -> {
                Point p = args.length == 1 ? (Point) args[0] : new Point((int) args[0], (int) args[1]);
                yield p.x < 0 || p.y < 0 || p.x > 3 || p.y > 3 ? null : tiles.get(p.y * 4 + p.x);
            }
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
        IMapInformation<?> map = (IMapInformation<?>) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{IMapInformation.class}, (proxy, method, args) -> mapData);
        boolean[] collapsed = {false};
        MapViewController view = new MapViewController(assetManager, kwdFile, map, (short) 3, false, false) {

            @Override
            protected void updateProgress(float progress) {
            }

            @Override
            protected boolean isRoomDestroyed(IMapTileInformation tile) {
                return collapsed[0];
            }
        };
        view.load(assetManager, kwdFile);
        assertEquals(List.of("Hero_Gate0", "Hero_Gate1", "Hero_Gate2", "Hero_Gate3"), gateModels());

        models.clear();
        collapsed[0] = true;
        view.updateTiles(new Point(1, 1));
        assertEquals(List.of("Hero_GateDestroyed0", "Hero_GateDestroyed1", "Hero_GateDestroyed2", "Hero_GateDestroyed3"), gateModels());

        // Told again, there is nothing left to redraw
        models.clear();
        view.updateTiles(new Point(1, 1));
        assertEquals(List.of(), gateModels());
    }

    private List<String> gateModels() {
        return models.stream().filter(model -> model.startsWith("Hero_Gate")).toList();
    }

    private static IMapTileInformation tile(int index) {
        int x = index % 4;
        int y = index / 4;
        boolean isGate = x > 0 && x < 3 && y > 0 && y < 3;
        return (IMapTileInformation) Proxy.newProxyInstance(CollapsedHeroGateViewTest.class.getClassLoader(),
                new Class<?>[]{IMapTileInformation.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getLocation" ->
                new Point(x, y);
            case "getX" ->
                x;
            case "getY" ->
                y;
            case "getIndex" ->
                index;
            case "getTerrainId" ->
                isGate ? GATE_TERRAIN_ID : (short) 1;
            case "getOwnerId" ->
                (short) 1;
            case "isSelected", "isFlashed" ->
                false;
            case "getBridgeTerrainType" ->
                null;
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
    }

    private List<String> draw(RoomInstance gate) {
        models.clear();
        RoomFactory.constructRoom(gate, assetManager, null).construct(IFogOfWarInformation.ALWAYS_VISIBLE);
        return List.copyOf(models);
    }

    private static Room room(Room.TileConstruction tileConstruction, String model) {
        Room room = HeroGateFixtures.heroGateRoom((short) 20, "Hero Gate", tileConstruction);
        room.setFlags(EnumSet.noneOf(Room.RoomFlag.class));
        room.setCompleteResource(new ArtResource(model, ArtResource.ArtResourceType.TERRAIN_MESH));
        return room;
    }

}
