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
package toniarts.openkeeper.game.state;

import com.jme3.app.state.AppStateManager;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.map.FakeFogOfWarInformation;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.game.map.FakeMapInformation;
import toniarts.openkeeper.game.map.IMapInformation;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomViewFixtures;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.WorldFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.PlayerMapViewState;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;
import toniarts.openkeeper.view.map.MapViewController;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The background sounds of a level: the sounds of the explored terrain
 * around the camera, first person ones while possessing, and the nearest
 * torch, also in a room that has its torches or not
 */
class AmbienceStateTest {

    private static final short FLOOR = 1;
    private static final short WALL = 2;
    private static final short LAVA = 3;
    private static final short LAIR = 4;
    private static final short CASINO = 5;

    private HeadlessApp headless;
    private HeadlessSound sound;
    private AppStateManager stateManager;
    private final FakeMapData mapData = new FakeMapData(14, 14);
    private final FakeFogOfWarInformation fog = new FakeFogOfWarInformation();
    private final Map<Short, Terrain> terrains = new HashMap<>();
    private final List<Room> rooms = new java.util.ArrayList<>();
    private MapView mapView;
    private AmbienceState ambience;

    /** The map view, only made, with the map of the test */
    static final class MapView extends PlayerMapViewState {

        IMapInformation<?> information;
        IFogOfWarInformation fogOfWar;
        MapViewController loader;
        boolean loaded = true;

        private MapView() {
            super(null, null, null, null, null, (short) 0, false, null, null);
        }

        @Override
        protected void updateProgress(float progress) {
            // Not loaded
        }

        @Override
        public boolean isMapLoaded() {
            return loaded;
        }

        @Override
        @SuppressWarnings("unchecked")
        public IMapInformation getMapInformation() {
            return information;
        }

        @Override
        public IFogOfWarInformation getFogOfWarInformation() {
            return fogOfWar;
        }

        @Override
        public MapViewController getMapLoader() {
            return loader;
        }
    }

    /** The map loader, only made, without any rooms of its own */
    static final class Loader extends MapViewController {

        private Loader() {
            super(null, null, null, (short) 0, false, false);
        }

        @Override
        protected void updateProgress(float progress) {
            // Not loaded
        }

        @Override
        public RoomInstance getRoomInstance(Point p) {
            return null;
        }
    }

    private Terrain terrain(short id, String category, String firstPerson, Terrain.TerrainFlag... flags) throws ReflectiveOperationException {
        Terrain terrain = WorldFixtures.terrain(id, id, 0, flags);
        HeadlessApp.set(terrain, "soundCategory", category);
        HeadlessApp.set(terrain, "soundCategoryFirstPerson", firstPerson);
        terrains.put(id, terrain);
        return terrain;
    }

    @BeforeEach
    void setUp() throws Exception {
        headless = new HeadlessApp();
        stateManager = headless.app().getStateManager();
        sound = new HeadlessSound().category("FLOOR", 1, 2).category("LAVA", 1, 2).category("LAVA_NEAR", 1, 2)
                .category("WALL", 1, 2);
        terrain(FLOOR, "FLOOR", null);
        terrain(WALL, "WALL", "", Terrain.TerrainFlag.SOLID, Terrain.TerrainFlag.TORCH);
        terrain(LAVA, "LAVA", "LAVA_NEAR", Terrain.TerrainFlag.LAVA);
        terrain(LAIR, "FLOOR", null, Terrain.TerrainFlag.ROOM);
        terrain(CASINO, "FLOOR", null, Terrain.TerrainFlag.ROOM);
        Room lair = RoomViewFixtures.room("Lair", Room.TileConstruction.NORMAL, "Lair");
        HeadlessApp.set(lair, "terrainId", LAIR);
        HeadlessApp.set(lair, "torch", WorldFixtures.artResource("Torch", ArtResource.ArtResourceType.MESH, 0));
        rooms.add(lair);
        Room casino = RoomViewFixtures.room("Casino", Room.TileConstruction.NORMAL, "Casino");
        HeadlessApp.set(casino, "terrainId", CASINO);
        rooms.add(casino);

        // A floor with a wall across the middle, lava in the corner, all explored but the far side
        for (int x = 0; x < 14; x++) {
            for (int y = 0; y < 14; y++) {
                mapData.getTile(x, y).terrainId = y == 6 ? WALL : FLOOR;
                if (y < 12) {
                    fog.explored.add(new Point(x, y));
                }
            }
        }
        mapData.getTile(0, 0).terrainId = LAVA;
        IKwdFile kwd = HeadlessApp.proxy(IKwdFile.class, (method, args) -> switch (method.getName()) {
            case "getTerrain" -> terrains.get((Short) args[0]);
            case "getRoomByTerrain" -> rooms.stream().filter(r -> r.getTerrainId() == (Short) args[0]).findFirst().orElse(null);
            default -> HeadlessApp.defaultValue(method.getReturnType());
        });
        mapView = PlayerFixture.allocate(MapView.class);
        mapView.information = new FakeMapInformation(mapData, terrains);
        mapView.fogOfWar = fog;
        mapView.loader = PlayerFixture.allocate(Loader.class);
        mapView.loaded = true;
        ambience = new AmbienceState(kwd, mapView, () -> 1);
        stateManager.attach(ambience);
        stateManager.update(0);
    }

    @AfterEach
    void tearDown() throws Exception {
        sound.close();
        headless.close();
    }

    private String[] cells() throws ReflectiveOperationException {
        return (String[]) HeadlessApp.get(ambience, "cells");
    }

    private Point nearestTorch() throws ReflectiveOperationException {
        return (Point) HeadlessApp.get(ambience, "nearestTorch");
    }

    private void listenAt(int x, int y) {
        SoundManager.getEngine().setListener(new Point(x, y));
        ambience.update(0.1f);
    }

    @Test
    void theExploredTerrainAroundTheCameraIsHeard() throws ReflectiveOperationException {
        assertTrue(ambience.isPauseable());

        listenAt(3, 3);

        List<String> heard = Arrays.stream(cells()).filter(Objects::nonNull).distinct().toList();
        assertTrue(heard.containsAll(List.of("FLOOR", "LAVA", "WALL")), heard.toString());
        assertNull(cells()[0], "off the map");

        // The far side is not explored
        listenAt(10, 12);
        assertNull(cells()[cells().length - 1]);
    }

    @Test
    void whilePossessingTheTerrainHasItsFirstPersonSound() throws ReflectiveOperationException {
        ambience.setPossessing(true);

        listenAt(3, 3);

        List<String> heard = Arrays.asList(cells());
        assertTrue(heard.contains("LAVA_NEAR"));
        assertTrue(heard.contains("WALL"), "an empty first person sound is the plain one");
    }

    @Test
    void theNearestTorchIsHeardOnTheFloorBesideIt() throws ReflectiveOperationException {
        // Next to the wall, on a tile that carries a torch
        listenAt(1, 5);
        assertEquals(new Point(1, 5), nearestTorch());

        // Far from the wall
        listenAt(3, 2);
        assertNull(nearestTorch());

        // In a room with torches, and in one without
        mapData.getTile(1, 5).terrainId = LAIR;
        listenAt(1, 4);
        listenAt(1, 5);
        assertEquals(new Point(1, 5), nearestTorch());
        mapData.getTile(1, 5).terrainId = CASINO;
        listenAt(1, 4);
        listenAt(1, 5);
        assertNotEquals(new Point(1, 5), nearestTorch(), "the casino has no torches");
    }

    @Test
    void theSoundsStopWhenTheStateIsTurnedOffOrLeft() throws ReflectiveOperationException {
        listenAt(3, 3);
        assertNotNull(HeadlessApp.get(ambience, "driver"));

        ambience.setEnabled(false);
        assertNull(HeadlessApp.get(ambience, "driver"));
        ambience.update(0.1f);
        assertNull(HeadlessApp.get(ambience, "driver"), "nothing while off");

        ambience.setEnabled(true);
        mapView.loaded = false;
        ambience.update(0.1f);
        assertNull(HeadlessApp.get(ambience, "driver"), "nothing before the map is there");
        mapView.loaded = true;
        listenAt(3, 3);
        ambience.update(0.1f);

        stateManager.detach(ambience);
        stateManager.update(0);
        assertNull(HeadlessApp.get(ambience, "driver"));
    }
}
