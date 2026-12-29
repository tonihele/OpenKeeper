/*
 * Copyright (C) 2026 OpenKeeper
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
package toniarts.openkeeper.view.effect;

import com.jme3.asset.AssetManager;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.map.ArtResource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MeshCollectionEffectTest {

    @Test
    void impArmsRetainTheirSeparateOffsetsInsideTheConvertedGroup() {
        Node root = new Node("Root");
        Node group = new Node("MeshGroup");
        root.attachChild(group);
        group.attachChild(part("Imparm2", -0.145f));
        group.attachChild(part("Imparm1", 0.145f));
        AssetManager assets = (AssetManager) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{AssetManager.class}, (proxy, method, args) -> {
                    assertEquals("loadModel", method.getName());
                    return root;
                });

        ArtResource arms = new ArtResource("Group_imparms", ArtResource.ArtResourceType.MESH_COLLECTION);
        assertEquals(List.of(
                new VisualEffect.MeshCollectionPart("Imparm2", new Vector3f(-0.145f, 0, 0)),
                new VisualEffect.MeshCollectionPart("Imparm1", new Vector3f(0.145f, 0, 0))),
                VisualEffect.loadMeshCollectionParts(assets, arms));
    }

    private static Node part(String name, float x) {
        Node link = new Node(name);
        link.setUserData(KmfModelLoader.GROUP_PART_NAME, name);
        link.setLocalTranslation(x, 0, 0);
        return link;
    }
}
