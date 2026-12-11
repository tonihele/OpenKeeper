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

import com.jme3.bounding.BoundingBox;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer.Type;
import java.nio.FloatBuffer;
import com.jme3.math.Vector3f;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.map.TerrainDeformer;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SelectionOutlineTest {

    @Test
    void rendersSolidNondegenerateTriangles() {
        SelectionOutline mesh = new SelectionOutline(0, 0, 1, 1, null);
        assertEquals(Mesh.Mode.Triangles, mesh.getMode());
        var indices = mesh.getIndexBuffer();
        FloatBuffer positions = mesh.getFloatBuffer(Type.Position);
        for (int i = 0; i < indices.size(); i += 3) {
            var a = vertex(positions, indices.get(i));
            var b = vertex(positions, indices.get(i + 1));
            var c = vertex(positions, indices.get(i + 2));
            assertTrue(b.subtract(a).cross(c.subtract(a)).lengthSquared() > 0);
        }
    }

    @Test
    void stretchingASelectionPreservesBeamThicknessAndUpdatesBounds() {
        SelectionOutline singleTile = new SelectionOutline(0, 0, 1, 1, null);
        SelectionOutline rectangle = new SelectionOutline(0, 0, 7, 5, null);
        assertEquals(beamThickness(singleTile), beamThickness(rectangle), 1e-6f);
        var singleBounds = (BoundingBox) singleTile.getBound();
        var rectangleBounds = (BoundingBox) rectangle.getBound();
        assertEquals(singleBounds.getXExtent() + 3, rectangleBounds.getXExtent(), 1e-6f);
        assertEquals(singleBounds.getZExtent() + 2, rectangleBounds.getZExtent(), 1e-6f);
        assertEquals(singleBounds.getYExtent(), rectangleBounds.getYExtent(), 1e-6f);
    }

    @Test
    void hasNoGeometryBelowFloorThatCouldShowThroughLiquids() {
        SelectionOutline mesh = new SelectionOutline(0, 0, 5, 7, null);
        FloatBuffer positions = mesh.getFloatBuffer(Type.Position);
        for (int i = 1; i < positions.limit(); i += 3) {
            assertTrue(positions.get(i) >= WorldUtils.FLOOR_HEIGHT, "Outline must end at floor level");
        }
        assertEquals(8 * 8, mesh.getVertexCount(), "Only the top rim and four uprights");
    }

    @Test
    void subdividesSolidBeamsAndMovesTheirVerticesWithTheTerrain() {
        TerrainDeformer deformer = new TerrainDeformer(8, 8, (x, z) ->
                new TerrainDeformer.TileShape(x >= 3, 0.15f, 0.1f, new float[3], new float[3]));
        SelectionOutline flat = new SelectionOutline(2.5f, 2.5f, 4.5f, 4.5f, null);
        SelectionOutline bent = new SelectionOutline(2.5f, 2.5f, 4.5f, 4.5f, deformer);

        assertEquals(Mesh.Mode.Triangles, bent.getMode());
        assertTrue(bent.getVertexCount() > flat.getVertexCount());
        Vector3f expected = vertex(flat.getFloatBuffer(Type.Position), 0);
        deformer.deform(expected, expected, null);
        assertEquals(expected, vertex(bent.getFloatBuffer(Type.Position), 0));
    }

    private static float beamThickness(SelectionOutline mesh) {
        FloatBuffer positions = mesh.getFloatBuffer(Type.Position);
        // First beam runs along X; its Y cross-section must stay narrow.
        float min = Float.POSITIVE_INFINITY, max = Float.NEGATIVE_INFINITY;
        for (int vertex = 0; vertex < 8; vertex++) {
            float y = positions.get(vertex * 3 + 1);
            min = Math.min(min, y);
            max = Math.max(max, y);
        }
        return max - min;
    }

    private static Vector3f vertex(FloatBuffer positions, int index) {
        return new Vector3f(positions.get(index * 3),
                positions.get(index * 3 + 1), positions.get(index * 3 + 2));
    }
}
