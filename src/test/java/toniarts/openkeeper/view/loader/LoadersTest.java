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
package toniarts.openkeeper.view.loader;

import com.jme3.asset.AssetManager;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.lang.reflect.Proxy;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.DoorViewState;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.ShotViewState;
import toniarts.openkeeper.game.component.TrapViewState;
import toniarts.openkeeper.tools.convert.map.ArtResource.ArtResourceType;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.MapViewFixtures;
import toniarts.openkeeper.view.map.construction.SyntheticModels;

import static org.junit.jupiter.api.Assertions.*;

class LoadersTest {

    private static final java.util.concurrent.atomic.AtomicInteger COUNTER = new java.util.concurrent.atomic.AtomicInteger();

    private final AssetManager assets = SyntheticModels.assets();
    // The models are cached by name for the whole run
    private final String prefix = "L" + COUNTER.incrementAndGet() + "_";

    private IKwdFile kwd(Map<String, Object> things) {
        return (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (p, m, a) -> {
                    Object thing = things.get(m.getName() + a[0]);
                    if (thing == null && m.getName().startsWith("get")) {
                        throw new IllegalStateException("No such thing: " + m.getName() + a[0]);
                    }
                    return thing;
                });
    }

    @Test
    void anObjectLoadsItsMeshModel() {
        GameObject object = GameObjectFixtures.gameObject((short) 5, MapViewFixtures.resource(prefix + "Chest", ArtResourceType.MESH));
        ObjectLoader loader = new ObjectLoader(kwd(Map.of("getObject5", object)));

        Spatial spatial = loader.load(assets, new ObjectViewState((short) 5, null, ObjectViewState.GameObjectAnimState.MESH_RESOURCE, true));

        assertNotNull(spatial);
        assertTrue(SyntheticModels.asked().contains(prefix + "Chest"));
    }

    @Test
    void anObjectWithoutAModelShowsItsAdditionalResource() {
        GameObject object = GameObjectFixtures.gameObject((short) 6, null,
                MapViewFixtures.resource(prefix + "Extra1", ArtResourceType.MESH),
                MapViewFixtures.resource(prefix + "Extra2", ArtResourceType.MESH));
        ObjectLoader loader = new ObjectLoader(kwd(Map.of("getObject6", object)));

        Spatial second = loader.load(assets, new ObjectViewState((short) 6, null, ObjectViewState.GameObjectAnimState.ADDITIONAL_RESOURCE_2, true));

        assertNotNull(second);
        assertTrue(SyntheticModels.asked().contains(prefix + "Extra2"));
        // The mesh resource state has nothing to show, the object is only a light source
        assertNull(loader.load(assets, new ObjectViewState((short) 6, null, ObjectViewState.GameObjectAnimState.MESH_RESOURCE, true)));
    }

    @Test
    void anUnknownObjectLoadsNothing() {
        assertNull(new ObjectLoader(kwd(Map.of())).load(assets,
                new ObjectViewState((short) 9, null, ObjectViewState.GameObjectAnimState.MESH_RESOURCE, true)));
    }

    @Test
    void aCreatureIsAnEmptyRootThatIsNamedAfterIt() {
        Creature creature = MapViewFixtures.creature("Imp");
        CreatureLoader loader = new CreatureLoader(kwd(Map.of("getCreature3", creature)));

        Spatial spatial = loader.load(assets, new CreatureViewState((short) 3, 0, (Creature.AnimationType) null));

        assertEquals("Imp", spatial.getName());
        assertEquals(0, ((Node) spatial).getChildren().size());
        assertNull(new CreatureLoader(kwd(Map.of())).load(assets, new CreatureViewState((short) 4, 0, (Creature.AnimationType) null)));
    }

    @Test
    void aBarricadeUsesItsMeshAndADoorItsClosedResource() {
        var barricade = MapViewFixtures.door((short) 1, true, MapViewFixtures.resource(prefix + "BarricadeMesh", ArtResourceType.MESH),
                MapViewFixtures.resource(prefix + "BarricadeClosed", ArtResourceType.MESH));
        var door = MapViewFixtures.door((short) 2, false, MapViewFixtures.resource(prefix + "DoorMesh", ArtResourceType.MESH),
                MapViewFixtures.resource(prefix + "DoorClosed", ArtResourceType.MESH));
        DoorLoader loader = new DoorLoader(kwd(Map.of("getDoorById1", barricade, "getDoorById2", door)));

        assertNotNull(loader.load(assets, new DoorViewState((short) 1, false, false, false)));
        assertNotNull(loader.load(assets, new DoorViewState((short) 2, false, false, false)));
        assertNull(loader.load(assets, new DoorViewState((short) 3, false, false, false)));

        var asked = SyntheticModels.asked();
        assertTrue(asked.contains(prefix + "BarricadeMesh"));
        assertTrue(asked.contains(prefix + "DoorClosed"));
        assertFalse(asked.contains(prefix + "DoorMesh"));
    }

    @Test
    void aTrapLoadsItsMesh() {
        var trap = MapViewFixtures.trap((short) 7, MapViewFixtures.resource(prefix + "Trap", ArtResourceType.MESH));
        TrapLoader loader = new TrapLoader(kwd(Map.of("getTrapById7", trap)));

        assertNotNull(loader.load(assets, new TrapViewState((short) 7, false)));
        assertNull(loader.load(assets, new TrapViewState((short) 8, false)));
        assertTrue(SyntheticModels.asked().contains(prefix + "Trap"));
    }

    private Spatial shot(String name, ArtResourceType type, int shotId) {
        var shot = MapViewFixtures.shot((short) shotId, "Shot" + shotId,
                type == null ? null : MapViewFixtures.resource(name, type));
        return new ShotLoader(kwd(Map.of("getShotById" + shotId, shot))).load(assets, new ShotViewState((short) shotId));
    }

    @Test
    void aShotWithoutAMeshIsAnEmptyNodeOfItsName() {
        Spatial spatial = shot(null, null, 1);

        assertEquals("Shot1", spatial.getName());
        assertEquals(0, ((Node) spatial).getChildren().size());
    }

    @Test
    void aShotWithAModelLoadsTheModel() {
        assertNotNull(shot(prefix + "Arrow", ArtResourceType.MESH, 2));
        assertNotNull(shot(prefix + "Bolt", ArtResourceType.ANIMATING_MESH, 3));

        var asked = SyntheticModels.asked();
        assertTrue(asked.contains(prefix + "Arrow"));
        assertTrue(asked.contains(prefix + "Bolt"));
    }

    @Test
    void aSpriteShotIsABillboardPictureScaledInTiles() {
        Spatial spatial = shot(prefix + "Fireball", ArtResourceType.ADDITIVE_ALPHA, 4);

        assertNotNull(spatial);
        assertEquals(1, ((Node) spatial).getChildren().size());
        assertNotNull(spatial.getControl(com.jme3.scene.control.BillboardControl.class));
        assertEquals(prefix + "Fireball", spatial.getName());
    }

    @Test
    void aShotOfAnUnsupportedTypeIsNothing() {
        assertNull(shot(prefix + "Odd", ArtResourceType.TERRAIN_MESH, 5));
    }
}
