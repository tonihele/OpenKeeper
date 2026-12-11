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

import com.jme3.math.Vector3f;
import com.jme3.scene.Mesh;
import com.jme3.scene.VertexBuffer.Type;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.map.TerrainDeformer;

/** The top rim and four uprights, drawn as solid beams that follow the terrain. */
final class SelectionOutline extends Mesh {

    // Visually fitted against DK II at matching projected tile size.
    private static final float HALF_THICKNESS = WorldUtils.TILE_WIDTH / 64f;
    private static final float OUTLINE_STEP = 0.25f;
    private static final float FLOOR_CLEARANCE = 0.04f;
    private static final float TILE_EDGE_MARGIN = 0.01f;
    private static final int[] BOX_INDICES = {
        0, 2, 3, 0, 3, 1, 4, 5, 7, 4, 7, 6,
        0, 1, 5, 0, 5, 4, 2, 6, 7, 2, 7, 3,
        0, 4, 6, 0, 6, 2, 1, 3, 7, 1, 7, 5
    };

    SelectionOutline(float minX, float minZ, float maxX, float maxZ, TerrainDeformer deformer) {
        minX -= TILE_EDGE_MARGIN;
        minZ -= TILE_EDGE_MARGIN;
        maxX += TILE_EDGE_MARGIN;
        maxZ += TILE_EDGE_MARGIN;
        float half = HALF_THICKNESS;
        float floor = WorldUtils.FLOOR_HEIGHT;
        float top = WorldUtils.TOP_HEIGHT + TILE_EDGE_MARGIN;
        int xSections = sectionCount(maxX - minX + 2 * half, deformer);
        int zSections = sectionCount(maxZ - minZ + 2 * half, deformer);
        int ySections = sectionCount(top + half - floor, deformer);
        int boxCount = 2 * (xSections + zSections) + 4 * ySections;
        FloatBuffer positions = BufferUtils.createFloatBuffer(boxCount * 8 * 3);
        IntBuffer indices = BufferUtils.createIntBuffer(boxCount * BOX_INDICES.length);

        for (float z : new float[]{minZ, maxZ}) {
            addBeam(positions, indices, new Vector3f(minX - half, top - half, z - half),
                    new Vector3f(maxX + half, top + half, z + half), 0, xSections, deformer);
        }
        for (float x : new float[]{minX, maxX}) {
            addBeam(positions, indices, new Vector3f(x - half, top - half, minZ - half),
                    new Vector3f(x + half, top + half, maxZ + half), 2, zSections, deformer);
            for (float z : new float[]{minZ, maxZ}) {
                addBeam(positions, indices, new Vector3f(x - half, floor, z - half),
                        new Vector3f(x + half, top + half, z + half), 1, ySections, deformer);
            }
        }

        positions.flip();
        indices.flip();
        setBuffer(Type.Position, 3, positions);
        setBuffer(Type.Index, 3, indices);
        updateBound();
        updateCounts();
    }

    private static int sectionCount(float length, TerrainDeformer deformer) {
        return deformer == null ? 1 : Math.max(1, (int) Math.ceil(length / OUTLINE_STEP));
    }

    private static void addBeam(FloatBuffer positions, IntBuffer indices, Vector3f min, Vector3f max,
            int axis, int sections, TerrainDeformer deformer) {
        Vector3f point = new Vector3f();
        Vector3f floor = new Vector3f();
        float start = min.get(axis);
        float length = max.get(axis) - start;
        for (int section = 0; section < sections; section++) {
            int firstVertex = positions.position() / 3;
            for (int vertex = 0; vertex < 8; vertex++) {
                point.set((vertex & 1) == 0 ? min.x : max.x,
                        (vertex & 2) == 0 ? min.y : max.y,
                        (vertex & 4) == 0 ? min.z : max.z);
                int end = (vertex >> axis) & 1;
                point.set(axis, start + length * (section + end) / sections);
                if (deformer != null) {
                    // The interpolated field can sit below the rendered floor between its vertices.
                    floor.set(point.x, WorldUtils.FLOOR_HEIGHT, point.z);
                    deformer.deform(floor, floor, null);
                    deformer.deform(point, point, null);
                    point.y = Math.max(point.y, floor.y + FLOOR_CLEARANCE);
                }
                positions.put(point.x).put(point.y).put(point.z);
            }
            for (int index : BOX_INDICES) {
                indices.put(firstVertex + index);
            }
        }
    }
}
