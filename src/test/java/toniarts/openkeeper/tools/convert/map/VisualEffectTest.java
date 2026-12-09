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
import com.jme3.effect.ParticleEmitter;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.map.FakeMapData;
import toniarts.openkeeper.game.map.FakeMapInformation;
import toniarts.openkeeper.game.state.PlayerFixture;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.utils.Color;
import toniarts.openkeeper.tools.convert.map.ArtResource.ArtResourceType;
import toniarts.openkeeper.view.PlayerMapViewState;
import toniarts.openkeeper.view.effect.EffectEmitter;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.effect.VisualEffect;
import toniarts.openkeeper.view.effect.procedural.ProceduralMeshFactory;
import toniarts.openkeeper.view.lighting.LightRules;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Effects made of synthetic definitions: particle bursts and their death
 * elements, effects emitting over their lifetime, chained and generated
 * effects, meshes of all kinds, lights, and what an effect or element does
 * when it hits lava, water or a wall
 */
class VisualEffectTest {

    private static final AtomicInteger NAMES = new AtomicInteger();
    private static final short LAVA = 50;
    private static final short WATER = 51;
    private static final short ROCK = 52;

    private final Map<Integer, Effect> effects = new HashMap<>();
    private final Map<Integer, EffectElement> elements = new HashMap<>();
    private final Map<Short, Terrain> terrains = new HashMap<>();
    private final Map<String, Spatial> models = new HashMap<>();
    private final List<String> loadedModels = new ArrayList<>();
    private final Node root = new Node("root");
    private EffectManagerState state;
    private PlayerMapViewState mapView;
    private LightRules lightRules;

    /** Only made, to give the map the hits look at */
    static final class MapView extends PlayerMapViewState {

        private MapView() {
            super(null, null, null, null, null, (short) 0, false, null, null);
        }

        @Override
        protected void updateProgress(float progress) {
            // Not loaded
        }
    }

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        terrains.put(LAVA, WorldFixtures.terrain(LAVA, LAVA, 0, Terrain.TerrainFlag.LAVA));
        terrains.put(WATER, WorldFixtures.terrain(WATER, WATER, 0, Terrain.TerrainFlag.WATER));
        terrains.put(ROCK, WorldFixtures.terrain(ROCK, ROCK, 0, Terrain.TerrainFlag.SOLID));
        IKwdFile kwd = HeadlessApp.proxy(IKwdFile.class, (method, args) -> switch (method.getName()) {
            case "getEffect" -> effects.get((Integer) args[0]);
            case "getEffectElement" -> elements.get((Integer) args[0]);
            case "getEffectElements" -> elements;
            case "getTerrain" -> terrains.get((Short) args[0]);
            default -> HeadlessApp.defaultValue(method.getReturnType());
        });
        DesktopAssetManager assets = new DesktopAssetManager(true) {
            @Override
            public Spatial loadModel(ModelKey key) {
                loadedModels.add(key.getName());
                for (Map.Entry<String, Spatial> model : models.entrySet()) {
                    if (key.getName().contains(model.getKey())) {
                        return model.getValue().clone();
                    }
                }
                return new Node(key.getName());
            }
        };

        // A row of lava, water and rock tiles, and claimed land elsewhere
        FakeMapData mapData = new FakeMapData(5, 5);
        for (int x = 0; x < 5; x++) {
            for (int y = 0; y < 5; y++) {
                mapData.getTile(x, y).terrainId = (short) 3;
            }
        }
        terrains.put((short) 3, WorldFixtures.terrain((short) 3, (short) 3, 0));
        mapData.getTile(1, 1).terrainId = LAVA;
        mapData.getTile(2, 1).terrainId = WATER;
        mapData.getTile(3, 1).terrainId = ROCK;
        mapView = PlayerFixture.allocate(MapView.class);
        HeadlessApp.set(PlayerMapViewState.class, mapView, "mapInformation", new FakeMapInformation(mapData, terrains));
        HeadlessApp.set(com.jme3.app.state.AbstractAppState.class, mapView, "enabled", true);
        state = new EffectManagerState(kwd, assets) {
            @Override
            public PlayerMapViewState getPlayerMapViewState() {
                return mapView;
            }
        };
        lightRules = new LightRules();
        state.setLightRulesSupplier(() -> lightRules);
    }

    private static Effect effect(int id, ArtResource art, Effect.EffectFlag... flags) {
        Effect effect = new Effect();
        effect.setEffectId(id);
        effect.setName("effect " + id);
        effect.setArtResource(art);
        effect.setFlags(flags.length == 0 ? EnumSet.noneOf(Effect.EffectFlag.class) : EnumSet.of(flags[0], flags));
        effect.setGenerateIds(List.of());
        effect.setGenerationType(Effect.GenerationType.DEFAULT);
        effect.setElementsPerTurn((short) 2);
        effect.setMinHp(2);
        effect.setMaxHp(2);
        effect.setMinScale(1f);
        effect.setMaxScale(1f);
        return effect;
    }

    private Effect add(Effect effect) {
        effects.put(effect.getEffectId(), effect);
        return effect;
    }

    private EffectElement element(int id, ArtResource art, EffectElement.EffectElementFlag... flags) {
        EffectElement element = new EffectElement();
        element.setEffectElementId(id);
        element.setName("element " + id);
        element.setArtResource(art);
        element.setFlags(flags.length == 0 ? EnumSet.noneOf(EffectElement.EffectElementFlag.class) : EnumSet.of(flags[0], flags));
        element.setMinHp(1);
        element.setMaxHp(2);
        element.setMinScale(0.5f);
        element.setMaxScale(1f);
        element.setScaleRatio(2f);
        element.setColor(new Color(200, 100, 50));
        elements.put(id, element);
        return element;
    }

    private static ArtResource art(ArtResourceType type, ArtResource.ArtResourceFlag... flags) {
        ArtResource art = new ArtResource("syntheticEffect" + NAMES.incrementAndGet(), type);
        art.setFlags(flags.length == 0 ? EnumSet.noneOf(ArtResource.ArtResourceFlag.class) : EnumSet.of(flags[0], flags));
        if (type == ArtResourceType.MESH) {
            art.setData(ArtResource.KEY_SCALE, 1.5f);
        }
        return art;
    }

    private static ArtResource thunderbolt() {
        ArtResource art = art(ArtResourceType.PROCEDURAL_MESH);
        art.setData(ArtResource.KEY_ID, ProceduralMeshFactory.THUNDERBOLT_ID);
        return art;
    }

    private static Light light() throws ReflectiveOperationException {
        Light light = PlayerFixture.allocate(Light.class);
        HeadlessApp.set(light, "mKPos", new javax.vecmath.Vector3f(0, 0, 1));
        HeadlessApp.set(light, "radius", 2f);
        HeadlessApp.set(light, "flags", EnumSet.of(Light.LightFlag.PULSE));
        HeadlessApp.set(light, "color", new Color(255, 128, 0));
        return light;
    }

    /** Lets the scene and the effect run until the effect ends */
    private int runOut(VisualEffect effect, int maxFrames) {
        for (int frame = 0; frame < maxFrames; frame++) {
            root.updateLogicalState(0.05f);
            root.updateGeometricState();
            if (!effect.update(0.05f)) {
                return frame;
            }
        }
        return -1;
    }

    private static List<ParticleEmitter> emitters(Spatial spatial) {
        List<ParticleEmitter> found = new ArrayList<>();
        spatial.depthFirstTraversal(s -> {
            if (s instanceof ParticleEmitter emitter) {
                found.add(emitter);
            }
        });
        return found;
    }

    @Test
    void aBurstOfParticlesDiesIntoItsDeathElementsAndDeathEffect() throws ReflectiveOperationException {
        Effect burst = add(effect(1, null, Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS));
        burst.setGenerateIds(List.of(10));
        burst.setDeathEffectId(2);
        burst.setLight(light());
        burst.setCircularPathRate(100);
        burst.setOrientationRange(3);
        burst.setMass(1f);
        element(10, art(ArtResourceType.SPRITE, ArtResource.ArtResourceFlag.PLAYER_COLOURED, ArtResource.ArtResourceFlag.FLAT),
                EffectElement.EffectElementFlag.FADE, EffectElement.EffectElementFlag.SHRINK).setDeathElementId(11);
        elements.get(10).setFadePercentage((short) 50);
        element(11, art(ArtResourceType.ADDITIVE_ALPHA, ArtResource.ArtResourceFlag.RANDOM_START_FRAME),
                EffectElement.EffectElementFlag.ROTATE_TO_MOVEMENT_DIRECTION, EffectElement.EffectElementFlag.FADE);
        add(effect(2, null));

        VisualEffect effect = state.load(root, new Vector3f(1, 0, 1), 1, false, (short) 3);
        assertEquals(1, emitters(effect.getEffectNode()).size());
        assertNotNull(lightRules.getThingLight(effect), "the light of the effect");
        assertTrue(emitters(effect.getEffectNode()).get(0).getNumVisibleParticles() > 0, "a burst");

        assertTrue(runOut(effect, 400) >= 0, "the effect ends");
        assertNull(effect.getEffectNode().getParent());
        assertNull(lightRules.getThingLight(effect), "and its light is gone");
    }

    @Test
    void particlesEmitEveryTickOverTheLifetimeOfTheEffect() {
        Effect lasting = add(effect(1, null, Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS));
        lasting.setGenerateIds(List.of(10, 12));
        lasting.setMaxHp(10);
        lasting.setGenerationType(Effect.GenerationType.CUBE_GEN);
        lasting.setOuterOriginRange(4096);
        lasting.setUpperHeightLimit(100);
        element(10, art(ArtResourceType.ALPHA));
        element(12, art(ArtResourceType.ALPHA)).setColor(new Color(0, 0, 0));

        VisualEffect effect = state.load(root, null, 1, false, (short) 3, true);
        assertEquals(0, emitters(effect.getEffectNode()).get(0).getNumVisibleParticles(), "nothing before the first tick");
        root.updateLogicalState(0.05f);
        effect.update(0.05f);
        root.updateLogicalState(0.05f);
        effect.update(0.05f);
        assertTrue(emitters(effect.getEffectNode()).stream().anyMatch(e -> e.getNumVisibleParticles() > 0));

        assertTrue(runOut(effect, 400) >= 0);
    }

    @Test
    void anElementThatDiesIntoItselfKeepsEmittingUntilRemoved() {
        Effect looping = add(effect(1, null, Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS));
        looping.setGenerateIds(List.of(10));
        element(10, art(ArtResourceType.SPRITE)).setDeathElementId(10);

        VisualEffect effect = state.load(root, null, 1, false);
        assertTrue(emitters(effect.getEffectNode()).get(0).getParticlesPerSec() > 0, "jME keeps the pool topped up");

        effect.removeEffect();
        assertFalse(effect.update(0.05f));
        assertEquals(0, root.getQuantity());
    }

    @Test
    void generatedEffectsAndChainedEffectsRunAlongTheParent() {
        Effect parent = add(effect(1, null, Effect.EffectFlag.GENERATE_EFFECTS));
        parent.setGenerateIds(List.of(2, 0));
        parent.setNextEffectId(3);
        Effect child = add(effect(2, null, Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS));
        child.setGenerateIds(List.of(10, 0));
        element(10, art(ArtResourceType.SPRITE)).setNextEffectId(3);
        add(effect(3, null));

        VisualEffect effect = state.load(root, null, 1, false);
        assertTrue(effect.getEffectNode().getQuantity() >= 2, "the generated and the chained effect");
        assertTrue(runOut(effect, 400) >= 0);
    }

    @Test
    void anInfiniteEffectRestartsAndOneDyingIntoItselfLoops() {
        add(effect(1, null));
        VisualEffect infinite = state.load(root, null, 1, true);
        root.updateLogicalState(0.05f);
        assertTrue(infinite.update(0.05f), "restarted");
        assertTrue(infinite.update(0.05f));
        state.clearActiveEffects();
        assertNull(infinite.getEffectNode().getParent());

        Effect self = add(effect(2, null, Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS));
        self.setDeathEffectId(2);
        VisualEffect looping = state.load(root, null, 2, false);
        for (int i = 0; i < 5; i++) {
            assertTrue(looping.update(0.05f), "it loops instead of nesting copies");
        }
        looping.removeEffect();
        assertFalse(looping.update(0.05f));
    }

    @Test
    void meshesOfEveryKindAreLoaded() {
        // The effect itself as a mesh, an animating mesh and a thunderbolt
        add(effect(1, art(ArtResourceType.MESH)));
        VisualEffect mesh = state.load(root, null, 1, false);
        assertTrue(loadedModels.stream().anyMatch(name -> name.contains(effects.get(1).getArtResource().getName())));
        assertNotNull(mesh.getEffectNode().getChild(0));

        add(effect(2, thunderbolt()));
        VisualEffect bolt = state.load(root, null, 2, false);
        assertNotNull(((Node) bolt.getEffectNode().getChild(0)).getChild("Thunderbolt"));
        root.updateLogicalState(0.05f);

        // Not done: other procedural meshes, and kinds an effect can't be
        ArtResource other = art(ArtResourceType.PROCEDURAL_MESH);
        other.setData(ArtResource.KEY_ID, 7);
        add(effect(3, other));
        assertEquals(0, ((Node) state.load(root, null, 3, false).getEffectNode().getChild(0)).getQuantity());
        add(effect(4, art(ArtResourceType.TERRAIN_MESH)));
        state.load(root, null, 4, false);

        // Elements as meshes and thunderbolts, while lit
        Effect withMeshes = add(effect(5, null, Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS));
        withMeshes.setGenerateIds(List.of(10, 11, 12, 13));
        element(10, art(ArtResourceType.MESH));
        element(11, thunderbolt());
        element(12, art(ArtResourceType.TERRAIN_MESH));
        element(13, null);
        VisualEffect meshes = state.load(root, null, 5, false);
        long emitters = meshes.getEffectNode().getChildren().stream().filter(EffectEmitter.class::isInstance).count();
        assertEquals(2, emitters, "the unsupported and the art-less element are left out");
        root.updateLogicalState(0.05f);
        root.updateGeometricState();
        meshes.update(0.05f);

        // No generation at all
        Effect none = add(effect(6, null, Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS));
        none.setGenerateIds(List.of(10));
        none.setGenerationType(Effect.GenerationType.NONE);
        assertEquals(0, state.load(root, null, 6, false).getEffectNode().getQuantity());
        state.clearActiveEffects();
    }

    private ArtResource meshCollection() {
        ArtResource group = art(ArtResourceType.MESH_COLLECTION);
        Node groupModel = new Node("group");
        for (String part : new String[]{"partA", "partB"}) {
            Node child = new Node(part);
            child.setUserData(KmfModelLoader.GROUP_PART_NAME, part + "Mesh" + NAMES.incrementAndGet());
            child.setLocalTranslation(part.equals("partA") ? 1 : -1, 0, 0);
            groupModel.attachChild(child);
        }
        groupModel.attachChild(new Node("not a part"));
        models.put(group.getName(), groupModel);
        return group;
    }

    private static long parts(VisualEffect effect) {
        return effect.getEffectNode().getChildren().stream().filter(EffectEmitter.class::isInstance).count();
    }

    @Test
    void aMeshCollectionBreaksIntoItsParts() {
        Effect debris = add(effect(1, meshCollection(), Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS));
        debris.setGenerateIds(List.of(10));
        element(10, null);

        VisualEffect effect = state.load(root, null, 1, false);
        assertEquals(2, parts(effect));
        assertTrue(loadedModels.stream().anyMatch(name -> name.contains("partAMesh")));
        assertTrue(runOut(effect, 400) >= 0, "the parts fall and the effect ends");

        // Without an element for the parts, there are none
        add(effect(2, meshCollection(), Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS));
        assertEquals(0, parts(state.load(root, null, 2, false)));

        state.clearActiveEffects();
    }

    @Test
    void anEffectHittingLavaWaterOrAWallTurnsIntoItsHitEffect() throws ReflectiveOperationException {
        Effect thrown = add(effect(1, null));
        thrown.setHitLavaEffectId(2);
        thrown.setHitWaterEffectId(3);
        thrown.setHitSolidEffectId(4);
        thrown.setDeathEffectId(5);
        for (int id = 2; id <= 5; id++) {
            add(effect(id, null));
        }
        VisualEffect effect = state.load(root, null, 1, false);
        Method hit = VisualEffect.class.getDeclaredMethod("handleEffectHit", Vector3f.class);
        hit.setAccessible(true);
        int children = effect.getEffectNode().getQuantity();

        hit.invoke(effect, tileCentre(1, 1));
        hit.invoke(effect, tileCentre(2, 1));
        hit.invoke(effect, tileCentre(3, 1));
        assertEquals(children + 3, effect.getEffectNode().getQuantity(), "lava, water and wall");

        // Dying on the wall instead, or without a death effect
        thrown.setFlags(EnumSet.of(Effect.EffectFlag.DIE_WHEN_HIT_SOLID));
        hit.invoke(effect, tileCentre(3, 1));
        thrown.setDeathEffectId(0);
        hit.invoke(effect, tileCentre(3, 1));
        assertEquals(children + 4, effect.getEffectNode().getQuantity());

        // Nothing for lava and water without their own effects, nor off the map
        thrown.setHitLavaEffectId(0);
        thrown.setHitWaterEffectId(0);
        thrown.setHitSolidEffectId(0);
        hit.invoke(effect, tileCentre(1, 1));
        hit.invoke(effect, tileCentre(2, 1));
        hit.invoke(effect, tileCentre(40, 40));
        assertEquals(children + 4, effect.getEffectNode().getQuantity());

        // Without a map nothing happens
        mapView = null;
        hit.invoke(effect, tileCentre(1, 1));
        state.clearActiveEffects();
    }

    @Test
    void anElementHittingLavaWaterOrAWallTurnsIntoItsHitElement() throws ReflectiveOperationException {
        EffectElement thrown = element(10, null);
        thrown.setHitLavaElementId(11);
        thrown.setHitWaterElementId(12);
        thrown.setHitSolidElementId(13);
        thrown.setDeathElementId(14);
        for (int id = 11; id <= 14; id++) {
            element(id, art(ArtResourceType.SPRITE));
        }
        Effect holder = add(effect(1, null, Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS));
        Method hit = VisualEffect.class.getDeclaredMethod("handleElementHit", EffectElement.class, Vector3f.class);
        hit.setAccessible(true);

        int[][] tiles = {{1, 1}, {2, 1}, {3, 1}};
        for (int[] tile : tiles) {
            VisualEffect effect = state.load(root, null, 1, false);
            hit.invoke(effect, thrown, tileCentre(tile[0], tile[1]));
            assertNull(effect.getEffectNode().getParent(), "the effect is removed after the hit");
        }
        thrown.setFlags(EnumSet.of(EffectElement.EffectElementFlag.DIE_WHEN_HIT_SOLID));
        hit.invoke(state.load(root, null, 1, false), thrown, tileCentre(3, 1));
        thrown.setDeathElementId(0);
        hit.invoke(state.load(root, null, 1, false), thrown, tileCentre(3, 1));
        thrown.setHitLavaElementId(0);
        thrown.setHitWaterElementId(0);
        thrown.setHitSolidElementId(0);
        hit.invoke(state.load(root, null, 1, false), thrown, tileCentre(1, 1));
        hit.invoke(state.load(root, null, 1, false), thrown, tileCentre(2, 1));
        hit.invoke(state.load(root, null, 1, false), thrown, tileCentre(40, 40));

        mapView = null;
        VisualEffect untouched = state.load(root, null, 1, false);
        hit.invoke(untouched, thrown, tileCentre(1, 1));
        assertNotNull(untouched.getEffectNode().getParent(), "without a map nothing happens");
        assertTrue(holder.getGenerateIds().isEmpty());
        state.clearActiveEffects();
    }

    @Test
    void theGoldOfASaleShowsItsOwnDigits() {
        int id = 100;
        for (char digit : new char[]{'1', '2', '5'}) {
            element(id++, art(ArtResourceType.ALPHA)).setName("InGameDigit" + digit);
        }
        element(id, null).setName("InGameDigit9");
        com.jme3.renderer.Camera camera = new com.jme3.renderer.Camera(640, 480);

        state.loadGoldValue(root, new Vector3f(1, 2, 3), 1250, camera);
        Node digits = (Node) root.getChild("Gold value 1250");
        assertEquals(new Vector3f(1, 2, 3), digits.getLocalTranslation());
        assertEquals(List.of("InGameDigit1", "InGameDigit2", "InGameDigit5"),
                digits.getChildren().stream().map(Spatial::getName).toList(), "the 0 has no element");
        assertNotEquals(digits.getChild(0).getLocalTranslation(), digits.getChild(2).getLocalTranslation(),
                "side by side");

        // The digits fly up once and are gone
        root.updateLogicalState(0.01f);
        assertTrue(digits.getChildren().stream()
                .allMatch(emitter -> ((ParticleEmitter) emitter).getNumVisibleParticles() == 1));
        for (int frame = 0; frame < 20 && digits.getParent() != null; frame++) {
            root.updateLogicalState(0.05f);
        }
        assertNull(digits.getParent());

        // A loss or a missing digit shows nothing
        state.loadGoldValue(root, Vector3f.ZERO, -5, camera);
        state.loadGoldValue(root, Vector3f.ZERO, 9, camera);
        assertEquals(0, ((Node) root.getChild("Gold value -5")).getQuantity());
        assertEquals(0, ((Node) root.getChild("Gold value 9")).getQuantity());
    }

    private boolean isSolid(int x, int z) throws ReflectiveOperationException {
        Method solid = EffectManagerState.class.getDeclaredMethod("isSolidEffectTile", int.class, int.class);
        solid.setAccessible(true);
        return (boolean) solid.invoke(state, x, z);
    }

    private static Vector3f tileCentre(int x, int y) {
        return toniarts.openkeeper.utils.WorldUtils.pointToVector3f(new toniarts.openkeeper.utils.Point(x, y));
    }
}
