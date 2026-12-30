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
import com.jme3.asset.plugins.FileLocator;
import com.jme3.bounding.BoundingBox;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.texture.Texture;
import com.jme3.texture.image.ImageRaster;
import java.awt.image.BufferedImage;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.common.EntityInstance;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;
import toniarts.openkeeper.view.map.Water;
import toniarts.openkeeper.view.map.construction.room.TempleConstructor;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * How see-through the water is and how deep it lies, on the map and in the
 * pool of the Temple
 */
class WaterSurfaceTest {

    @TempDir
    private Path assets;
    private DesktopAssetManager assetManager;
    private Terrain waterTerrain;
    private Terrain lavaTerrain;

    @BeforeEach
    void setUp() throws Exception {
        String name = "water-" + UUID.randomUUID();
        Files.createDirectories(assets.resolve("Textures"));
        for (int frame = 0; frame < 2; frame++) {
            ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png",
                    assets.resolve("Textures/" + name + frame + ".png").toFile());
        }

        // The pieces of the Temple's floor don't matter here
        assetManager = new DesktopAssetManager(true) {
            @Override
            public Spatial loadModel(ModelKey key) {
                return new Node();
            }
        };
        assetManager.registerLocator(assets.toString(), FileLocator.class);

        waterTerrain = TerrainFixtures.terrain((short) 4, TerrainFixtures.flags(Terrain.TerrainFlag.WATER), 0, 0, 0, (short) 0);
        waterTerrain.setTopResource(resource(name));
        lavaTerrain = TerrainFixtures.terrain((short) 5, TerrainFixtures.flags(Terrain.TerrainFlag.LAVA), 0, 0, 0, (short) 0);
        lavaTerrain.setTopResource(resource(name + "0"));
    }

    @Test
    void waterIsAsOpaqueAsInDk2() {
        Geometry water = onTheMap(waterTerrain);

        Texture texture = (Texture) water.getMaterial().getParamValue("DiffuseMap");
        ColorRGBA colour = ImageRaster.create(texture.getImage()).getPixel(0, 0);
        assertEquals(0.6f, colour.a, 0.01f);
    }

    @Test
    void waterOnTheMapLiesATenthOfATileBelowTheFloor() {
        assertEquals(0.9f, height(onTheMap(waterTerrain)), 0.0001f);
    }

    @Test
    void lavaLiesDeeperThanWater() {
        assertEquals(0.85f, height(onTheMap(lavaTerrain)), 0.0001f);
    }

    @Test
    void waterOfTheTempleLiesDeeperThanOnTheMap() {
        Room temple = TempleFixtures.temple();
        temple.setCompleteResource(resource("temple-" + UUID.randomUUID()));
        RoomInstance roomInstance = new RoomInstance(temple);
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 3; x++) {
                roomInstance.addCoordinate(new Point(x, y));
            }
        }
        GameMap map = new GameMap(3, 3);
        map.setWater(waterTerrain);
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> {
                    assertEquals("getMap", method.getName());
                    return map;
                });

        Node room = (Node) new TempleConstructor(assetManager, roomInstance, kwdFile).construct(IFogOfWarInformation.ALWAYS_VISIBLE);

        assertEquals(0.85f, height(room.getChild("Water")), 0.0001f);
    }

    private Geometry onTheMap(Terrain terrain) {
        EntityInstance<Terrain> lake = new EntityInstance<>(terrain);
        lake.addCoordinate(new Point(0, 0));
        return (Geometry) Water.construct(assetManager, List.of(lake));
    }

    private static float height(Spatial water) {
        return ((BoundingBox) water.getWorldBound()).getCenter().y;
    }

    private static ArtResource resource(String name) {
        ArtResource resource = new ArtResource();
        resource.setName(name);
        resource.setType(ArtResource.ArtResourceType.ALPHA);
        resource.setFlags(EnumSet.of(ArtResource.ArtResourceFlag.ANIMATING_TEXTURE));
        return resource;
    }
}
