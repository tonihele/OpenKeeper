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
package toniarts.openkeeper.view.effect.procedural;

import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.KmfModelLoader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProceduralMeshFactoryTest {

    @Test
    void lightningShotFollowsItsTargetUntilItIsGone() {
        Node root = new Node();
        Node shot = new Node();
        Node target = new Node();
        root.attachChild(shot);
        root.attachChild(target);
        shot.setLocalTranslation(2, 1.5f, 3);
        target.setLocalTranslation(6, 1, 3);

        List<ProceduralMeshFactory.ArcSpan> spans = ProceduralMeshFactory.getLightningShotSpans(shot, target);
        assertEquals(List.of(new ProceduralMeshFactory.ArcSpan(new Vector3f(), new Vector3f(4, -0.5f, 0), 1)), spans);

        target.setLocalTranslation(6, 1, 5);
        spans = ProceduralMeshFactory.getLightningShotSpans(shot, target);
        assertEquals(new Vector3f(4, -0.5f, 2), spans.get(0).end());

        target.removeFromParent();
        assertTrue(ProceduralMeshFactory.getLightningShotSpans(shot, target).isEmpty());
    }

    @Test
    void lightningShotKeepsItsEndsAndStaysNearItsLine() {
        LightningBoltMesh mesh = ProceduralMeshFactory.createLightningShotMesh(4);
        int last = mesh.getPointCount() - 1;
        Random random = new Random(42);

        for (int roll = 0; roll < 100; roll++) {
            mesh.randomizePath(random);

            assertEquals(Vector3f.ZERO, mesh.getPoint(0));
            assertEquals(Vector3f.UNIT_Y, mesh.getPoint(last));

            // Each halving moves a point half as far as the one before, so never twice the first in all
            for (int i = 1; i < last; i++) {
                assertTrue(Math.abs(mesh.getPoint(i).x) < 2 * ProceduralMeshFactory.LIGHTNING_SHOT_JITTER);
                assertTrue(Math.abs(mesh.getPoint(i).z) < 2 * ProceduralMeshFactory.LIGHTNING_SHOT_JITTER);
            }
        }
    }

    @Test
    void staticPoseGivesItsBodyPointsToTheLightningArcs() {
        Node creature = new Node();
        Node standing = new Node();
        standing.setLocalTranslation(0, 0.5f, 0);

        // Out of order, with the head point (5000) that is no body point
        standing.setUserData(KmfModelLoader.MESH_CONTROL_POINTS, List.of("1000 1.0 2.0 3.0", "5000 0.0 4.0 0.0", "0 0.5 1.0 0.0"));
        Node hidden = new Node();
        hidden.setUserData(KmfModelLoader.MESH_CONTROL_POINTS, List.of("2 9.0 9.0 9.0"));
        hidden.setCullHint(Spatial.CullHint.Always);
        creature.attachChild(standing);
        creature.attachChild(hidden);

        assertEquals(List.of(new ProceduralMeshFactory.ArcContact(0, new Vector3f(0.5f, 1.5f, 0)),
                new ProceduralMeshFactory.ArcContact(1000, new Vector3f(1, 2.5f, 3))),
                ProceduralMeshFactory.getBodyContacts(creature));
    }

}
