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
package toniarts.openkeeper.view.control;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer;
import com.jme3.util.BufferUtils;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * DK II's trails behind the limbs of a creature (0x5A3AA0, 0x5A14E0). While
 * the trail is shown, the last 6 drawn positions of the trail's points in the
 * animation are kept, and each run of points is drawn as a strip through them.
 * The strip is added to the scene in its colour times half of (frames - age) /
 * frames, so the newest edge is the brightest. When the trail isn't shown, or
 * the creature wasn't drawn, the positions are dropped
 */
final class CreatureTrail {

    /**
     * How many drawn frames the trail goes back
     */
    static final int FRAMES = 6;
    /**
     * The speed blur of a creature that was sped up, colour mode 2 of 0x5A14E0
     */
    static final ColorRGBA SPEED_BLUR = new ColorRGBA(0, 0.35f, 0.35f, 0);
    /**
     * The trail of a melee swing or a cast, colour mode 1 of 0x5A14E0
     */
    static final ColorRGBA ATTACK = new ColorRGBA(0.5f, 0, 0.35f, 0);

    private final AssetManager assetManager;
    private final String pointsKey;
    private final ColorRGBA color;
    private final Geometry geometry;
    private final List<Vector3f[]> history = new ArrayList<>(FRAMES);
    private Node animation;
    private int[][] points;
    private int[] runLengths;

    /**
     * A trail of a creature
     *
     * @param assetManager the asset manager
     * @param pointsKey the user data key of the animation nodes that holds the
     * points of the trail
     * @param color the colour of the trail
     */
    CreatureTrail(AssetManager assetManager, String pointsKey, ColorRGBA color) {
        this.assetManager = assetManager;
        this.pointsKey = pointsKey;
        this.color = color;
        geometry = new Geometry("CreatureTrail", new Mesh());
        geometry.setQueueBucket(RenderQueue.Bucket.Transparent);
        geometry.setShadowMode(RenderQueue.ShadowMode.Off);
    }

    /**
     * Takes the positions of this frame and redraws the trail
     *
     * @param creature the creature model
     * @param shown whether the trail is shown
     */
    void update(Spatial creature, boolean shown) {
        Node shownAnimation = shown && creature.getParent() != null && creature.getCullHint() != Spatial.CullHint.Always
                ? findAnimation(creature) : null;
        if (shownAnimation != animation) {
            history.clear();
            animation = shownAnimation;
            if (animation != null) {
                parsePoints(animation.getUserData(pointsKey));
            }
        }
        if (animation == null) {
            geometry.removeFromParent();
            return;
        }

        Node parent = creature.getParent();
        Vector3f[] positions = new Vector3f[points.length];
        for (int i = 0; i < points.length; i++) {
            Geometry part = (Geometry) animation.getChild(points[i][0]);
            FloatBuffer buffer = (FloatBuffer) part.getMesh().getBuffer(VertexBuffer.Type.Position).getData();
            int index = points[i][1] * 3;
            Vector3f world = part.localToWorld(new Vector3f(buffer.get(index), buffer.get(index + 1), buffer.get(index + 2)), null);
            positions[i] = parent.worldToLocal(world, null);
        }
        history.addFirst(positions);
        if (history.size() > FRAMES) {
            history.removeLast();
        }

        if (geometry.getParent() != parent) {
            if (geometry.getMaterial() == null) {
                geometry.setMaterial(createMaterial());
            }
            parent.attachChild(geometry);
        }
        fillMesh(geometry.getMesh(), history, runLengths, color);
        geometry.updateModelBound();
    }

    private Material createMaterial() {
        Material material = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        material.setBoolean("VertexColor", true);
        RenderState renderState = material.getAdditionalRenderState();
        renderState.setBlendMode(RenderState.BlendMode.Additive);
        renderState.setDepthWrite(false);
        renderState.setFaceCullMode(RenderState.FaceCullMode.Off);
        return material;
    }

    /**
     * Takes the trail off the scene
     */
    void remove() {
        geometry.removeFromParent();
        history.clear();
        animation = null;
    }

    /**
     * Builds the strips of the trail into the mesh. The trail is drawn anew on
     * every frame, so the buffers of the mesh are refilled while they are big
     * enough
     *
     * @param mesh the mesh to fill
     * @param history the positions of the points, the newest frame first
     * @param runLengths how many points each run has, in the order of the
     * points
     * @param color the colour of the trail
     */
    static void fillMesh(Mesh mesh, List<Vector3f[]> history, int[] runLengths, ColorRGBA color) {
        int frames = history.size();
        int count = frames > 0 ? history.getFirst().length : 0;
        FloatBuffer positions = getFloatBuffer(mesh, VertexBuffer.Type.Position, frames * count * 3);
        FloatBuffer colors = getFloatBuffer(mesh, VertexBuffer.Type.Color, frames * count * 4);
        for (int frame = 0; frame < frames; frame++) {
            ColorRGBA frameColor = color.mult((frames - frame) / (float) frames * 0.5f);
            for (Vector3f position : history.get(frame)) {
                positions.put(position.x).put(position.y).put(position.z);
                colors.put(frameColor.r).put(frameColor.g).put(frameColor.b).put(frameColor.a);
            }
        }

        int indexCount = 0;
        for (int runLength : runLengths) {
            indexCount += Math.max(runLength - 1, 0) * Math.max(frames - 1, 0) * 6;
        }
        IntBuffer indices = mesh.getBuffer(VertexBuffer.Type.Index) != null
                ? (IntBuffer) mesh.getBuffer(VertexBuffer.Type.Index).getData() : null;
        if (indices == null || indices.capacity() < indexCount) {
            indices = BufferUtils.createIntBuffer(indexCount);
        }
        indices.clear();
        int start = 0;
        for (int runLength : runLengths) {
            for (int frame = 0; frame < frames - 1; frame++) {
                for (int point = start; point < start + runLength - 1; point++) {
                    int corner = frame * count + point;
                    indices.put(corner).put(corner + 1).put(corner + count + 1).put(corner).put(corner + count + 1).put(corner + count);
                }
            }
            start += runLength;
        }

        mesh.setBuffer(VertexBuffer.Type.Position, 3, positions.flip());
        mesh.setBuffer(VertexBuffer.Type.Color, 4, colors.flip());
        mesh.setBuffer(VertexBuffer.Type.Index, 3, indices.flip());
        mesh.updateBound();
    }

    private static FloatBuffer getFloatBuffer(Mesh mesh, VertexBuffer.Type type, int size) {
        VertexBuffer buffer = mesh.getBuffer(type);
        FloatBuffer data = buffer != null ? (FloatBuffer) buffer.getData() : null;
        if (data == null || data.capacity() < size) {
            data = BufferUtils.createFloatBuffer(size);
        }
        return data.clear();
    }

    private Node findAnimation(Spatial creature) {
        Node[] found = new Node[1];
        creature.depthFirstTraversal(spatial -> {
            if (found[0] == null && spatial instanceof Node node && node.getUserData(pointsKey) != null
                    && node.getCullHint() != Spatial.CullHint.Always) {
                found[0] = node;
            }
        });
        return found[0];
    }

    private void parsePoints(String data) {
        String[] runs = data.split(";");
        List<int[]> parsed = new ArrayList<>();
        runLengths = new int[runs.length];
        for (int run = 0; run < runs.length; run++) {
            String[] runPoints = runs[run].split(",");
            runLengths[run] = runPoints.length;
            for (String point : runPoints) {
                String[] parts = point.split(":");
                parsed.add(new int[]{Integer.parseInt(parts[0]), Integer.parseInt(parts[1])});
            }
        }
        points = parsed.toArray(new int[0][]);
    }

}
