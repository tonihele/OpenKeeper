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
package toniarts.openkeeper.view;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.font.BitmapText;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.KmfModelMarkers;
import static org.junit.jupiter.api.Assertions.*;

class ControlPointDebugStateTest {

    private final Node scene = new Node("Scene");
    private final Node things = new Node("Things");
    private final Node creatures = new Node("Creatures");
    private final Node objects = new Node("Objects");

    ControlPointDebugStateTest() {
        things.attachChild(creatures);
        things.attachChild(objects);
        scene.attachChild(things);
    }

    @Test
    void marksEveryPointOfTheShownModelsWithItsId() {
        Node creature = creature(2, 3);
        creatures.attachChild(creature);
        Node fogged = creature(5, 5);
        fogged.setCullHint(Spatial.CullHint.Always);
        creatures.attachChild(fogged);

        Node object = new Node("Object");
        object.setLocalTranslation(7, 0, 1);
        Node gem = new Node("Gem");
        gem.setUserData(KmfModelMarkers.MARKER_ID, KmfModelMarkers.PORTAL_GEM);
        gem.setLocalTranslation(0, 1, 0);
        object.attachChild(gem);
        objects.attachChild(object);

        ControlPointDebugState state = new ControlPointDebugState(new DesktopAssetManager(true), things, scene);
        scene.updateGeometricState();
        state.update(0);

        Map<String, Vector3f> shown = shownMarkers();
        assertEquals(Map.of("5000", new Vector3f(2, 1, 3), "0", new Vector3f(2, 0.5f, 3),
                "10001", new Vector3f(7, 1, 1)), shown);

        // Points go away with their model, and with the view
        objects.detachChild(object);
        state.update(0);
        assertEquals(2, shownMarkers().size());

        scene.detachChild(things);
        state.update(0);
        assertTrue(shownMarkers().isEmpty());

        state.cleanup();
        assertNull(scene.getChild("Control points"));
    }

    /**
     * A creature with points 5000 and 0 on its shown animation and 3000 on a hidden one
     */
    private static Node creature(float x, float z) {
        Node creature = new Node("Creature");
        creature.setLocalTranslation(x, 0, z);
        creature.attachChild(animation(Map.of(5000, "0 1", 0, "0 2")));
        Node hidden = animation(Map.of(3000, "0 1"));
        hidden.setCullHint(Spatial.CullHint.Always);
        creature.attachChild(hidden);
        return creature;
    }

    private static Node animation(Map<Integer, String> points) {
        Mesh mesh = new Mesh();
        mesh.setBuffer(VertexBuffer.Type.Position, 3, new float[]{
            0, 0, 0,
            0, 1, 0,
            0, 0.5f, 0
        });
        Node animation = new Node("Animation");
        animation.attachChild(new Geometry("Mesh", mesh));
        points.forEach((id, vertex) -> animation.setUserData(KmfModelLoader.ANIM_CONTROL_POINT + id, vertex));
        return animation;
    }

    private Map<String, Vector3f> shownMarkers() {
        Map<String, Vector3f> shown = new HashMap<>();
        Node markers = (Node) scene.getChild("Control points");
        for (Spatial marker : markers.getChildren()) {
            BitmapText label = (BitmapText) ((Node) ((Node) marker).getChild("Control point id")).getChild(0);
            shown.put(label.getText(), marker.getLocalTranslation());
        }
        return shown;
    }
}
