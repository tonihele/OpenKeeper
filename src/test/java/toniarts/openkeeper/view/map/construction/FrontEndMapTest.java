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
package toniarts.openkeeper.view.map.construction;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.data.CampaignLevel;
import toniarts.openkeeper.game.data.Settings;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.MapViewFixtures;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.RoomViewFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The campaign map of the front end hero gate and the controls it uses
 */
class FrontEndMapTest {

    private static final Settings.LevelStatus COMPLETED = Settings.LevelStatus.COMPLETED;

    private AssetManager assets;
    private IKwdFile kwd;
    private Node map;

    @BeforeEach
    void setUp() {
        Settings.getInstance().resetCampaignProgress();
        for (int i = 1; i <= 6; i++) {
            Settings.getInstance().setLevelStatus(new CampaignLevel(CampaignLevel.LevelType.MPD, i), Settings.LevelStatus.NOT_COMPLETED);
        }
        assets = SyntheticModels.assets();
        kwd = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> method.getName().equals("getCreatureList")
                ? List.of(MapViewFixtures.creature("Dwarf"), MapViewFixtures.creature("Guard"))
                : null);
    }

    @AfterEach
    void tearDown() {
        Settings.getInstance().resetCampaignProgress();
    }

    private Node build() {
        List<Point> tiles = new ArrayList<>();
        for (int y = 0; y < 3; y++) {
            for (int x = 0; x < 5; x++) {
                tiles.add(new Point(x, y));
            }
        }
        Room room = RoomViewFixtures.room("Hero Gate Frontend", Room.TileConstruction.HERO_GATE_FRONT_END, "FrontEnd" + System.nanoTime() + "_");
        RoomInstance instance = RoomViewFixtures.instance(room, null, tiles);
        Node floor = (Node) ((Node) new HeroGateFrontEndConstructor(assets, instance, kwd)
                .construct(IFogOfWarInformation.ALWAYS_VISIBLE)).getChild("Floor");
        map = (Node) floor.getChild("Map");
        return map;
    }

    private static void complete(int... levels) {
        for (int level : levels) {
            Settings.getInstance().setLevelStatus(new CampaignLevel(CampaignLevel.LevelType.Level, level), COMPLETED);
        }
    }

    private static FrontEndLevelControl control(Node map, String name) {
        return map.getChild(name).getControl(FrontEndLevelControl.class);
    }

    private static String diffuse(Spatial spatial) {
        String[] found = new String[1];
        spatial.depthFirstTraversal(s -> {
            if (s instanceof Geometry g && g.getMaterial().getTextureParam("DiffuseMap") != null) {
                found[0] = g.getMaterial().getTextureParam("DiffuseMap").getTextureValue().getKey().getName();
            }
        });
        return found[0];
    }

    @Test
    void theCampaignMapHasEveryLevelAndItsArrows() {
        build();

        for (int level = 1; level <= 20; level++) {
            if (level == 6 || level == 11 || level == 15) {
                assertNotNull(map.getChild("3dmap_level" + level + "a"), "level " + level);
                assertNotNull(map.getChild("3dmaplevel" + level + "a_arrows"), "arrows " + level);
            } else {
                assertNotNull(map.getChild("3dmap_level" + level), "level " + level);
                assertNotNull(map.getChild("3dmaplevel" + level + "_arrows"), "arrows " + level);
            }
        }
        assertNotNull(map.getChild("3dmap_level11c"));
        assertNotNull(map.getChild("3dmap_level21"));
        assertNull(map.getChild("Secret_Level1"));
    }

    @Test
    void discoveredSecretLevelsAreShown() {
        Settings.getInstance().setSecredLevelStatus(new CampaignLevel(CampaignLevel.LevelType.Secret, 2),
                Settings.SecretLevelStatus.DISCOVERED);
        Settings.getInstance().setSecredLevelStatus(new CampaignLevel(CampaignLevel.LevelType.Secret, 3),
                Settings.SecretLevelStatus.IN_PROGRESS);

        build();

        assertNotNull(map.getChild("Secret_Level2"));
        assertNotNull(map.getChild("Secret_Level3"));
        assertNull(map.getChild("Secret_Level1"));
        assertNull(map.getChild("Secret_Level4"));
    }

    @Test
    void onlyTheLevelsUpToTheNextOneArePlayable() {
        complete(1, 2, 3);
        build();

        assertTrue(control(map, "3dmap_level4").isPlayable());
        assertTrue(control(map, "3dmap_level1").isPlayable());
        assertFalse(control(map, "3dmap_level5").isPlayable());
        // The arrows of the current level are hidden until the selection screen shows them
        assertEquals(Spatial.CullHint.Always, map.getChild("3dmaplevel4_arrows").getCullHint());
        assertNotNull(map.getChild("3dmaplevel4_arrows").getControl(ArrowBlinkControl.class));
        assertNull(map.getChild("3dmaplevel5_arrows").getControl(ArrowBlinkControl.class));
    }

    @Test
    void branchingLevelsHaveAnArrowPerVariation() {
        complete(1, 2, 3, 4, 5);
        build();

        assertTrue(control(map, "3dmap_level6a").isPlayable());
        assertTrue(control(map, "3dmap_level6b").isPlayable());
        assertNotNull(map.getChild("3dmaplevel6a_arrows").getControl(ArrowBlinkControl.class));
        assertNotNull(map.getChild("3dmaplevel6b_arrows").getControl(ArrowBlinkControl.class));
        assertEquals("3dmaplevel6a_arrows", map.getChild("3dmaplevel6a_arrows").getName());
    }

    @Test
    void theArrowsAreShownOnTheSelectionScreenOnly() {
        complete(1, 2, 3);
        build();

        HeroGateFrontEndConstructor.setArrowsVisible(map, true);
        assertNotEquals(Spatial.CullHint.Always, map.getChild("3dmaplevel4_arrows").getCullHint());
        assertEquals(Spatial.CullHint.Always, map.getChild("3dmaplevel5_arrows").getCullHint());

        HeroGateFrontEndConstructor.setArrowsVisible(map, false);
        assertEquals(Spatial.CullHint.Always, map.getChild("3dmaplevel4_arrows").getCullHint());

        // Progress moves on, the old blink controls are replaced
        complete(4);
        HeroGateFrontEndConstructor.applyCampaignProgression(map);
        assertNull(map.getChild("3dmaplevel4_arrows").getControl(ArrowBlinkControl.class));
        assertNotNull(map.getChild("3dmaplevel5_arrows").getControl(ArrowBlinkControl.class));
        assertTrue(control(map, "3dmap_level5").isPlayable());
    }

    @Test
    void completedLevelsGetTheDecayedTexture() {
        complete(1, 2);
        build();

        HeroGateFrontEndConstructor.applyProgressTextures(map, assets);

        assertEquals("Textures/Level_D.png", diffuse(map.getChild("3dmap_level1")));
        assertEquals("Textures/Level_D.png", diffuse(map.getChild("3dmap_level2")));
        assertEquals("Textures/Level.png", diffuse(map.getChild("3dmap_level3")));
    }

    @Test
    void theHighlightedLevelsGetTheBlueTexture() {
        complete(1, 2, 3, 4, 5, 6);
        Settings.getInstance().setLevelStatus(new CampaignLevel(CampaignLevel.LevelType.Level, 6, "a"), COMPLETED);
        build();
        // Level 7 is next: 7 and 8 are highlighted, the finished ones decayed
        HeroGateFrontEndConstructor.applyLevelTextures(map, assets);

        assertEquals("Textures/Level_E.png", diffuse(map.getChild("3dmap_level7")));
        assertEquals("Textures/Level_E.png", diffuse(map.getChild("3dmap_level8")));
        assertEquals("Textures/Level_D.png", diffuse(map.getChild("3dmap_level1")));
        assertEquals("Textures/Level.png", diffuse(map.getChild("3dmap_level9")));
    }

    @Test
    void theHighlightBlinksAndThenSettlesOnTheBlueTexture() {
        complete(1, 2, 3, 4, 5, 6);
        Settings.getInstance().setLevelStatus(new CampaignLevel(CampaignLevel.LevelType.Level, 6, "a"), COMPLETED);
        build();
        Spatial seven = map.getChild("3dmap_level7");
        Spatial nine = map.getChild("3dmap_level9");

        HeroGateFrontEndConstructor.startHighlightBlink(map, assets);

        assertNotNull(seven.getControl(HighlightBlinkControl.class));
        assertNull(nine.getControl(HighlightBlinkControl.class));
        seven.updateLogicalState(0.1f);
        seven.updateLogicalState(0.1f);
        seven.updateLogicalState(0.1f);
        assertNotNull(diffuse(seven));
        seven.updateLogicalState(9f);
        seven.updateLogicalState(1f);
        assertEquals("Textures/Level_E.png", diffuse(seven));

        HeroGateFrontEndConstructor.stopHighlightBlink(map, assets);
        assertNull(seven.getControl(HighlightBlinkControl.class));
        assertEquals("Textures/Level.png", diffuse(seven));
    }

    @Test
    void theLevelRisesWhenActiveAndSinksWhenNot() throws InterruptedException {
        build();
        Spatial level = map.getChild("3dmap_level1");
        FrontEndLevelControl control = control(map, "3dmap_level1");
        Vector3f base = level.getLocalTranslation().clone();
        ArrowBlinkControl arrow = new ArrowBlinkControl(map.getChild("3dmaplevel1_arrows"));
        control.setArrowBlinkControl(arrow);

        control.setActive(true);
        control.setActive(true);
        long deadline = System.currentTimeMillis() + 5000;
        while (level.getLocalTranslation().y <= base.y + 0.0249f && System.currentTimeMillis() < deadline) {
            level.updateLogicalState(0.05f);
            Thread.sleep(20);
        }
        assertEquals(base.y + 0.025f, level.getLocalTranslation().y, 1e-4f);

        control.setActive(false);
        deadline = System.currentTimeMillis() + 5000;
        while (level.getLocalTranslation().y > base.y + 1e-4f && System.currentTimeMillis() < deadline) {
            level.updateLogicalState(0.05f);
            Thread.sleep(50);
        }
        assertEquals(base.y, level.getLocalTranslation().y, 1e-4f);
        assertEquals(new CampaignLevel(CampaignLevel.LevelType.Level, 1).getLevel(), control.getLevel().getLevel());
    }

    @Test
    void theArrowBlinksUntilItIsSolidRed() {
        Node arrowModel = new Node("arrow");
        Geometry geometry = new Geometry("g", new com.jme3.scene.shape.Quad(1, 1));
        Material material = new Material(assets, "Common/MatDefs/Light/Lighting.j3md");
        geometry.setMaterial(material);
        arrowModel.attachChild(geometry);
        ArrowBlinkControl control = new ArrowBlinkControl(arrowModel);
        arrowModel.addControl(control);

        arrowModel.updateLogicalState(0.1f);
        ColorRGBA blinking = (ColorRGBA) material.getParam("Ambient").getValue();
        assertTrue(blinking.g < 1f || blinking.b < 1f || blinking.r == 1f);

        control.setSolidRed(true);
        assertEquals(new ColorRGBA(1f, 0f, 0f, 1f), material.getParam("Ambient").getValue());
        arrowModel.updateLogicalState(0.3f);
        assertEquals(new ColorRGBA(1f, 0f, 0f, 1f), material.getParam("Ambient").getValue());
        control.setSolidRed(false);
        arrowModel.updateLogicalState(0.3f);
        assertNotEquals(new ColorRGBA(1f, 0f, 0f, 1f), material.getParam("Ambient").getValue());
    }

    @Test
    void anArrowOfAnUnshadedMaterialUsesTheColourParameter() {
        Node arrowModel = new Node("arrow");
        Geometry geometry = new Geometry("g", new com.jme3.scene.shape.Quad(1, 1));
        Material material = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        geometry.setMaterial(material);
        arrowModel.attachChild(geometry);
        ArrowBlinkControl control = new ArrowBlinkControl(arrowModel);

        control.setSolidRed(true);

        assertEquals(new ColorRGBA(1f, 0f, 0f, 1f), material.getParam("Color").getValue());
    }

    @Test
    void theMpdCreatureShowsTheFurthestCompletedMpdLevel() {
        build();
        assertNull(map.getParent().getChild(HeroGateFrontEndConstructor.MPD_CREATURE_NODE_NAME));

        Settings.getInstance().setLevelStatus(new CampaignLevel(CampaignLevel.LevelType.MPD, 1), COMPLETED);
        Settings.getInstance().setLevelStatus(new CampaignLevel(CampaignLevel.LevelType.MPD, 2), COMPLETED);
        build();

        assertNotNull(map.getParent().getChild(HeroGateFrontEndConstructor.MPD_CREATURE_NODE_NAME));
    }

    @Test
    void anMpdCreatureThatIsNotInTheGameIsLeftOut() {
        Settings.getInstance().setLevelStatus(new CampaignLevel(CampaignLevel.LevelType.MPD, 4), COMPLETED);

        build();

        // Lord Of The Land is not in the creature list of this level
        assertNull(map.getParent().getChild(HeroGateFrontEndConstructor.MPD_CREATURE_NODE_NAME));
    }
}
