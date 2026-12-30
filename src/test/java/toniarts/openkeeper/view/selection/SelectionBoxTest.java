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
package toniarts.openkeeper.view.selection;

import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.scene.VertexBuffer.Type;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SelectionBoxTest {

    private static float[] positions(SelectionBox box) {
        return BufferUtils.getFloatArray((FloatBuffer) box.getGeo().getMesh().getBuffer(Type.Position).getData());
    }

    @Test
    void buildsFiveSidesAroundTheCentre() {
        SelectionBox box = new SelectionBox(new Vector3f(1, 2, 3), 0.5f, 1f, 1.5f);

        assertEquals(20, box.getVertexCount());
        assertEquals(10, box.getTriangleCount());
        assertEquals("SelectionBox", box.getGeo().getName());
        assertEquals(new Vector3f(1, 2, 3), box.getCenter());
        assertEquals(0.5f, box.getXExtent());
        assertNotNull(box.getBuffer(Type.Normal));
        assertNotNull(box.getBuffer(Type.TexCoord));
        assertNotNull(box.getBuffer(Type.Index));
    }

    @Test
    void otherConstructorsAndClone() {
        SelectionBox unit = new SelectionBox(1f, 2f, 3f);
        SelectionBox corners = new SelectionBox(new Vector3f(-1, -1, -1), new Vector3f(1, 1, 1));

        assertEquals(new Vector3f(), unit.getCenter());
        assertEquals(3f, unit.getZExtent());
        assertEquals(1f, corners.getXExtent());
        SelectionBox clone = unit.clone();
        assertEquals(unit.getCenter(), clone.getCenter());
        assertEquals(unit.getYExtent(), clone.getYExtent());
        assertNotSame(unit.getGeo(), clone.getGeo());
    }

    @Test
    void theGeometryCanBeReplaced() {
        SelectionBox box = new SelectionBox(1f, 1f, 1f);
        var other = new com.jme3.scene.Geometry("other", box);

        box.setGeo(other);

        assertSame(other, box.getGeo());
    }

    @Test
    void theVerticesFollowTheSelectedArea() {
        SelectionBox box = new SelectionBox(0.5f, 1f, 0.5f);

        box.updateSelectionBoxVertices(new SelectionArea(new Vector2f(2, 3), new Vector2f(6, 5)));

        float[] v = positions(box);
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minZ = Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        for (int i = 0; i < v.length; i += 3) {
            minX = Math.min(minX, v[i]);
            maxX = Math.max(maxX, v[i]);
            minZ = Math.min(minZ, v[i + 2]);
            maxZ = Math.max(maxZ, v[i + 2]);
        }
        assertEquals(2f, minX);
        assertEquals(6f, maxX);
        assertEquals(3f, minZ);
        assertEquals(5f, maxZ);
    }

    @Test
    void noAreaCollapsesTheBoxToTheOrigin() {
        SelectionBox box = new SelectionBox(0.5f, 1f, 0.5f);

        box.updateSelectionBoxVertices(null);

        float[] v = positions(box);
        for (int i = 0; i < v.length; i += 3) {
            assertEquals(0f, v[i]);
            assertEquals(0f, v[i + 2]);
        }
    }
}
