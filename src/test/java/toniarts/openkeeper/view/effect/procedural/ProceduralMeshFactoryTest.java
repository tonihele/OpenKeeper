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
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.KmfModelLoader;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProceduralMeshFactoryTest {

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
