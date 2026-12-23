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

import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import com.jme3.material.Material;
import com.jme3.material.MaterialDef;
import com.jme3.math.Vector3f;
import com.jme3.shader.VarType;
import com.jme3.texture.image.ColorSpace;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.DungeonHeart;
import toniarts.openkeeper.game.component.GameSpeed;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.RoomComponent;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.lighting.LightSource;
import toniarts.openkeeper.view.lighting.SceneLights;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.nio.FloatBuffer;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Like in DK II, the Dungeon Heart does not explore the terrain around it
 * after the start of the level, the creatures do that by perceiving it.
 */
class FogOfWarControllerTest {

    private static final short VIEWER = Player.KEEPER1_ID;
    private static final short FLOOR_ID = 1;
    private static final short GOLD_ID = 2;
    private static final int MAP_SIZE = 21;

    /**
     * Gold a few tiles from the heart, the rest of the map is floor
     */
    private static final Point GOLD_TILE = new Point(10, 18);

    /**
     * More than enough for the old heart reveal to have run
     */
    private static final int UPDATES = 100;

    private DefaultEntityData entityData;
    private FogOfWarController controller;
    private final List<Point> dirtyTiles = new ArrayList<>();
    private final Set<Point> ownedTiles = new HashSet<>();
    private int sightOfEvilClosingCount;
    private Point sightOfEvilClosingCentre;

    @BeforeEach
    void setUp() {
        entityData = new DefaultEntityData();
        Terrain floor = TerrainFixtures.terrain(FLOOR_ID, TerrainFixtures.flags(), 0, 0, 0, FLOOR_ID);
        Terrain gold = TerrainFixtures.terrain(GOLD_ID, TerrainFixtures.flags(Terrain.TerrainFlag.SOLID,
                Terrain.TerrainFlag.REVEAL_THROUGH_FOG_OF_WAR), 0, 0, 0, GOLD_ID);
        IKwdFile kwdFile = proxy(IKwdFile.class, (proxy, method, args) -> switch (method.getName()) {
            case "getTerrain" ->
                (short) args[0] == GOLD_ID ? gold : floor;
            case "getThings" ->
                List.of();
            case "getGameLevel" ->
                toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures.level(4);
            default ->
                throw new UnsupportedOperationException(method.getName());
        });
        controller = new FogOfWarController(entityData, kwdFile, neutralFloorMap(), VIEWER,
                points -> dirtyTiles.addAll(Arrays.asList(points)), entityId -> {
                }, centre -> {
                    sightOfEvilClosingCount++;
                    sightOfEvilClosingCentre = centre;
                });
    }

    @AfterEach
    void tearDown() {
        controller.stop();
        entityData.close();
    }

    @Test
    void sightOfEvilLightsRevealedTilesWithoutExploringAndRedrawsThemOnExpiry() {
        controller.start();
        controller.seedLevelStart();
        Point cast = new Point(10, 10);
        Point edge = new Point(14, 10);
        assertFalse(controller.isLightingRevealed(cast));
        controller.startSightOfEvil(cast, 7, 64);
        controller.update(.25f);
        assertTrue(controller.isVisible(cast));
        assertTrue(controller.isLightingRevealed(cast));
        assertFalse(controller.isExplored(cast));
        assertFalse(controller.isPerceived(cast));
        assertFalse(controller.isLightingRevealed(edge), "The bounding square must not light outside the growing disc");
        assertTrue(dirtyTiles.contains(cast));

        controller.update(7.75f);
        assertTrue(controller.isLightingRevealed(edge));
        dirtyTiles.clear();
        controller.update(8);
        assertFalse(controller.isVisible(cast));
        assertFalse(controller.isLightingRevealed(cast));
        assertFalse(controller.isLightingRevealed(edge));
        assertFalse(controller.isExplored(cast));
        assertFalse(controller.isPerceived(cast));
        assertTrue(dirtyTiles.contains(cast), "Expiry must rebuild geometry and its lighting mask");
        assertTrue(dirtyTiles.contains(edge));
    }

    @Test
    void recastRemovesOldLightingWhilePreviouslyExploredTilesStayLit() {
        controller.start();
        controller.seedLevelStart();
        Point explored = new Point(10, 10);
        Point temporary = new Point(11, 10);
        ownedTiles.add(explored);
        controller.onTileOwnerChanged(List.of(explored));
        controller.startSightOfEvil(explored, 7, 64);
        controller.update(8);
        assertTrue(controller.isLightingRevealed(temporary));
        dirtyTiles.clear();
        Point replacement = new Point(7, 7);
        controller.startSightOfEvil(replacement, 7, 64);
        controller.update(.25f);
        assertTrue(controller.isLightingRevealed(replacement));
        assertFalse(controller.isLightingRevealed(temporary));
        assertTrue(dirtyTiles.contains(temporary));
        controller.update(16);
        assertTrue(controller.isExplored(explored));
        assertTrue(controller.isLightingRevealed(explored));
        assertFalse(controller.isLightingRevealed(replacement));
    }

    @Test
    void sightOfEvilAdmitsTileLightsAndStopsClaimScanLightLeakingOutsideItsDisc() {
        controller.start();
        controller.seedLevelStart();
        Point cast = new Point(10, 10);
        SceneLights lights = new SceneLights();
        lights.setFogOfWar(controller);
        MaterialDef definition = new MaterialDef(null, "Light data test");
        definition.addMaterialParamTexture(VarType.Texture2D, "LightData", ColorSpace.Linear, null);
        Material material = new Material(definition);
        lights.bindMaterials(List.of(material));
        FloatBuffer uploaded = material.getTextureParam("LightData").getTextureValue().getImage().getData(0).asFloatBuffer();
        List<LightSource> sources = List.of(
                new LightSource(LightSource.Kind.TORCH, cast, Vector3f.ZERO, 255, 255, 255, 1, 2),
                new LightSource(LightSource.Kind.TERRAIN, cast, Vector3f.ZERO, 255, 255, 255, 1, 2));
        lights.update(sources, null);
        assertEquals(0, uploaded.get(0));
        controller.startSightOfEvil(cast, 7, 64);
        controller.update(8);
        lights.update(sources, null);
        assertEquals(2, uploaded.get(0), "Both torch and terrain light reach the shader without the hand light");
        int terrainFlags = (int) uploaded.get((1 + 3) * 4 + 8);
        assertEquals(0, terrainFlags & 2, "Normal terrain light must respect the reveal mask instead of using the claim-scan exemption");
        controller.update(8);
        lights.update(sources, null);
        assertEquals(0, uploaded.get(0), "Temporary lights must disappear when the spell ends");
    }

    @Test
    void closingCueFiresWithTwentyTicksRemainingAndOnlyOnce() {
        controller.start();
        controller.seedLevelStart();
        Point cast = new Point(10, 10);
        controller.startSightOfEvil(cast, 7, 64);
        controller.update(10.75f); // 43 of 64 ticks: the reveal is shrinking, but the sound is not due yet.
        assertEquals(0, sightOfEvilClosingCount);
        controller.update(.25f);
        assertEquals(1, sightOfEvilClosingCount);
        assertEquals(cast, sightOfEvilClosingCentre);
        controller.update(4.75f);
        controller.update(.25f);
        controller.update(2);
        assertEquals(1, sightOfEvilClosingCount);
    }

    @Test
    void sightOfEvilLastsItsGameTicksAtAnyGameSpeed() {
        EntityId speed = entityData.createEntity();
        entityData.setComponent(speed, new GameSpeed(4));
        controller.start();
        controller.seedLevelStart();
        Point cast = new Point(10, 10);

        // 64 ticks are 16 s at 4 ticks a second, and 4 s at four times the speed
        controller.startSightOfEvil(cast, 7, 64);
        controller.update(2);
        assertTrue(controller.isVisible(cast));
        controller.update(2);
        assertFalse(controller.isVisible(cast));

        entityData.setComponent(speed, new GameSpeed(0.5f));
        controller.startSightOfEvil(cast, 7, 64);
        controller.update(24);
        assertTrue(controller.isVisible(cast));
        controller.update(8);
        assertFalse(controller.isVisible(cast));
    }

    @Test
    void recastingReplacesTheOldClockAndKeepsTheOriginalCastPositionAtAnEdge() {
        controller.start();
        controller.seedLevelStart();
        controller.startSightOfEvil(new Point(10, 10), 7, 64);
        controller.update(10.75f);
        Point replacement = new Point(0, 0);
        controller.startSightOfEvil(replacement, 7, 64);
        controller.update(.25f);
        assertEquals(0, sightOfEvilClosingCount);
        controller.update(10.75f);
        assertEquals(1, sightOfEvilClosingCount);
        assertEquals(replacement, sightOfEvilClosingCentre, "The sound uses the cast tile, not the clipped reveal centre");
    }

    @Test
    void expirySkippedInOneUpdateDoesNotPlayALateClosingCue() {
        controller.start();
        controller.seedLevelStart();
        controller.startSightOfEvil(new Point(10, 10), 7, 64);
        controller.update(20);
        assertEquals(0, sightOfEvilClosingCount);
    }

    @Test
    void shortSpellsNeverCrossTheNativeClosingCueThreshold() {
        controller.start();
        controller.seedLevelStart();
        for (int duration : new int[]{0, 12, 20}) {
            controller.startSightOfEvil(new Point(10, 10), 7, duration);
            controller.update(1);
            controller.update(10);
        }
        assertEquals(0, sightOfEvilClosingCount);
    }

    @Test
    void eachReplacementCanPlayItsOwnClosingCue() {
        controller.start();
        controller.seedLevelStart();
        controller.startSightOfEvil(new Point(10, 10), 7, 64);
        controller.update(11);
        assertEquals(1, sightOfEvilClosingCount);
        controller.startSightOfEvil(new Point(5, 5), 7, 96);
        controller.update(18.75f);
        assertEquals(1, sightOfEvilClosingCount);
        controller.update(.25f);
        assertEquals(2, sightOfEvilClosingCount);
    }

    @Test
    void heartDoesNotRevealTheTerrainAroundIt() {
        createHeart(10, 10);
        controller.start();
        controller.seedLevelStart();

        for (int i = 0; i < UPDATES; i++) {
            controller.update(0.2f);
        }

        assertFalse(controller.isExplored(GOLD_TILE), "The gold is not revealed by the heart");
        assertFalse(controller.isVisible(GOLD_TILE), "The gold does not show through the fog");
    }

    private void createHeart(int x, int y) {
        EntityId id = entityData.createEntity();
        entityData.setComponents(id,
                new RoomComponent((short) 1, false, new Point(x, y)),
                new Owner(VIEWER, VIEWER),
                new DungeonHeart());
    }

    @SuppressWarnings("unchecked")
    private IMapDataInformation<IMapTileInformation> neutralFloorMap() {
        IMapTileInformation[][] tiles = new IMapTileInformation[MAP_SIZE][MAP_SIZE];
        for (int x = 0; x < MAP_SIZE; x++) {
            for (int y = 0; y < MAP_SIZE; y++) {
                Point location = new Point(x, y);
                tiles[x][y] = proxy(IMapTileInformation.class, (proxy, method, args) -> switch (method.getName()) {
                    case "getTerrainId" ->
                        location.equals(GOLD_TILE) ? GOLD_ID : FLOOR_ID;
                    case "getOwnerId" ->
                        ownedTiles.contains(location) ? VIEWER : Player.NEUTRAL_PLAYER_ID;
                    case "getLocation" ->
                        location;
                    case "getX" ->
                        location.x;
                    case "getY" ->
                        location.y;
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
