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

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Random;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Creates the procedural meshes, the art resources that the original
 * generates in code rather than loads. The art resource only carries an ID.
 * <p>
 * The IDs found in the data are 2 (the keeper's Thunderbolt), 7 (the
 * creature and trap lightning, from the caster to the target) and 8 (an
 * effect called Lightning Bolt). Only the Thunderbolt is done.
 */
public final class ProceduralMeshFactory {

    private static final Logger logger = System.getLogger(ProceduralMeshFactory.class.getName());

    /**
     * The keeper's Thunderbolt, a bolt from above striking down at the origin
     */
    public static final int THUNDERBOLT_ID = 2;

    private static final int THUNDERBOLT_SEGMENTS = 12;
    private static final float THUNDERBOLT_HEIGHT = 3 * WorldUtils.TILE_HEIGHT;
    private static final float THUNDERBOLT_JITTER = 0.2f * WorldUtils.TILE_WIDTH;

    private static final int CHAIR_ARC_SEGMENTS = 8;
    private static final float CHAIR_ARC_JITTER = 0.07f * WorldUtils.TILE_WIDTH;
    private static final float CHAIR_ARC_WIDTH_SCALE = 0.3f;
    // The terminals and seat contacts in the chair's KMF control points.
    private static final int[][] CHAIR_ARC_CONTACTS = {{4000, 4004}, {4000, 4007}, {4002, 4005}, {4002, 4006}};

    private ProceduralMeshFactory() {
        // Nope
    }

    /**
     * Creates the procedural mesh
     *
     * @param resource the procedural mesh art resource
     * @param assetManager the asset manager
     * @return the mesh, an empty node for the ones not done yet
     */
    public static Node create(ArtResource resource, AssetManager assetManager) {
        Node node = new Node(resource.getName());
        Number id = resource.getData(ArtResource.KEY_ID);
        if (id != null && id.intValue() == THUNDERBOLT_ID) {
            node.attachChild(createThunderbolt(assetManager));
        } else {
            logger.log(Level.DEBUG, "Procedural mesh {0} ({1}) is not implemented", id, resource.getName());
        }

        return node;
    }

    private static Geometry createThunderbolt(AssetManager assetManager) {
        LightningBoltMesh mesh = new LightningBoltMesh(THUNDERBOLT_SEGMENTS, THUNDERBOLT_HEIGHT, THUNDERBOLT_JITTER);
        return createBoltGeometry("Thunderbolt", mesh, createGlowMaterial(assetManager));
    }

    /**
     * Creates arcs in the chair mesh's local space using its converted control points.
     */
    public static Node createElectricChairArcs(Node chairMesh, AssetManager assetManager) {
        Node arcs = new Node("Electric Chair arcs");
        Material material = null;
        for (int[] contacts : CHAIR_ARC_CONTACTS) {
            Vector3f start = chairMesh.getUserData(KmfModelLoader.MESH_CONTROL_POINT + contacts[0]);
            Vector3f end = chairMesh.getUserData(KmfModelLoader.MESH_CONTROL_POINT + contacts[1]);
            if (start == null || end == null || start.equals(end)) {
                continue;
            }
            if (material == null) {
                material = createGlowMaterial(assetManager);
            }

            Vector3f direction = end.subtract(start);
            float length = direction.length();
            // The arc runs along local Y. The billboard rotates around that axis, keeping both contacts fixed.
            Vector3f up = direction.divideLocal(length);
            Vector3f right = up.cross(Math.abs(up.z) > 0.9f ? Vector3f.UNIT_X : Vector3f.UNIT_Z).normalizeLocal();
            Node arc = new Node("Arc contacts");
            arc.setLocalTranslation(start);
            arc.setLocalRotation(new Quaternion().fromAxes(right, up, right.cross(up)));
            LightningBoltMesh mesh = new LightningBoltMesh(CHAIR_ARC_SEGMENTS, length, CHAIR_ARC_JITTER,
                    CHAIR_ARC_WIDTH_SCALE, true);
            arc.attachChild(createBoltGeometry("Electric arc", mesh, material));
            arcs.attachChild(arc);
        }
        return arcs;
    }

    private static Geometry createBoltGeometry(String name, LightningBoltMesh mesh, Material material) {
        Geometry geometry = new Geometry(name, mesh);
        geometry.setMaterial(material);
        geometry.setQueueBucket(RenderQueue.Bucket.Transparent);
        geometry.setShadowMode(RenderQueue.ShadowMode.Off);
        geometry.addControl(new LightningBoltControl(mesh, new Random()));

        return geometry;
    }

    private static Material createGlowMaterial(AssetManager assetManager) {
        Material material = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        material.setBoolean("VertexColor", true);
        RenderState renderState = material.getAdditionalRenderState();
        renderState.setBlendMode(RenderState.BlendMode.AlphaAdditive);
        renderState.setDepthWrite(false);
        renderState.setFaceCullMode(RenderState.FaceCullMode.Off);

        return material;
    }

}
