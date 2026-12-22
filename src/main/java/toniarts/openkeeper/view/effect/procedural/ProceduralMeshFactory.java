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
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.ViewPort;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.control.AbstractControl;
import com.jme3.scene.control.Control;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.function.Function;
import java.util.function.Supplier;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.utils.AssetUtils;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.animation.AnimationLoader;

/**
 * Creates the procedural meshes, the art resources that the original
 * generates in code rather than loads. The art resource only carries an ID.
 * <p>
 * The IDs found in the data are 2 (the keeper's Thunderbolt), 7 (the
 * creature and trap lightning, from the caster to the target) and 8 (an
 * effect called Lightning Bolt), which isn't done.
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

    /**
     * The lightning of the Fairy, the Mistress and the Lightning Trap, from the
     * shooter to the target
     */
    public static final int LIGHTNING_SHOT_ID = 7;

    /**
     * DK II thins a bolt out to 32 points at most (0x59FBE0)
     */
    private static final int LIGHTNING_SHOT_SEGMENTS = 32;

    /**
     * How far each midpoint moves, as a share of its segment (0x59F940 with
     * 192 / 2048)
     */
    static final float LIGHTNING_SHOT_JITTER = 192f / 2048;
    private static final float LIGHTNING_SHOT_HALF_WIDTH = 0.03f;

    private static final int CHAIR_ARC_SEGMENTS = 8;
    // The native arc displaces each midpoint by up to one eighth of the segment length (0x59FA1F).
    private static final float ARC_JITTER = 1f / 8;
    private static final int BODY_ARC_CONTROL_LIMIT = 2000;
    private static final int CHAIR_ARC_CONTROL_START = 4000;
    private static final int CHAIR_ARC_CONTROL_LIMIT = 5000;
    private static final String LIGHTNING_STRUCK_ARCS = "Lightning struck arcs";

    record ArcContact(int id, Vector3f position) {
    }

    record ArcSpan(Vector3f start, Vector3f end, int rollBound) {
    }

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
        } else if (id != null && id.intValue() == LIGHTNING_SHOT_ID) {
            logger.log(Level.TRACE, "{0} shows once it has a target", resource.getName());
        } else {
            logger.log(Level.DEBUG, "Procedural mesh {0} ({1}) is not implemented", id, resource.getName());
        }

        return node;
    }

    private static Geometry createThunderbolt(AssetManager assetManager) {
        LightningBoltMesh mesh = new LightningBoltMesh(THUNDERBOLT_SEGMENTS, THUNDERBOLT_HEIGHT, THUNDERBOLT_JITTER);
        return createBoltGeometry("Thunderbolt", mesh, createGlowMaterial(assetManager), new LightningBoltControl(mesh, new Random()));
    }

    /**
     * Draws the lightning of a trap or a creature. DK II draws three bolts from
     * the shot to where its target is now, and rolls new ones every frame
     * (0x5A01A0).
     *
     * @param shot the shot's model, it stands where the bolts start
     * @param target the target's model
     * @param assetManager the asset manager
     */
    public static void aimLightningShot(Node shot, Spatial target, AssetManager assetManager) {
        shot.addControl(new ArcFlickerControl(() -> getLightningShotSpans(shot, target), 3, createArcMaterial(assetManager),
                ProceduralMeshFactory::createLightningShotMesh));
    }

    static List<ArcSpan> getLightningShotSpans(Node shot, Spatial target) {
        if (target.getParent() == null) {
            return List.of(); // The target is gone
        }
        Vector3f end = shot.worldToLocal(target.getWorldTranslation(), null);

        return end.length() > LIGHTNING_SHOT_HALF_WIDTH ? List.of(new ArcSpan(Vector3f.ZERO, end, 1)) : List.of();
    }

    /**
     * The mesh is one long and scaled to the bolt's length, so the width is
     * scaled the other way
     */
    static LightningBoltMesh createLightningShotMesh(float length) {
        float widthScale = LIGHTNING_SHOT_HALF_WIDTH / LightningBoltMesh.LAYER_HALF_WIDTHS[1] / length;
        return new LightningBoltMesh(LIGHTNING_SHOT_SEGMENTS, 1, LIGHTNING_SHOT_JITTER, widthScale, true);
    }

    private static LightningBoltMesh createChairArcMesh(float length) {
        return new LightningBoltMesh(CHAIR_ARC_SEGMENTS, 1, ARC_JITTER, 0.65f, true);
    }

    /** Creates the arcs between the terminals and seat contacts of the Electric Chair. */
    public static Node createElectricChairArcs(Node chairMesh, AssetManager assetManager) {
        Node arcs = new Node("Electric Chair arcs");
        // DK II makes three passes over these contacts (0x5A4126).
        addArcControl(arcs, chairMesh, CHAIR_ARC_CONTROL_START, CHAIR_ARC_CONTROL_LIMIT, 3, assetManager);
        return arcs;
    }

    /** Attaches the smaller arcs to a seated creature mesh that supplies body contacts. */
    public static void attachElectricChairBodyArc(Node creatureMesh, AssetManager assetManager) {
        Node arcs = new Node("Electric Chair body arcs");
        // The native body pass uses only control points below 2000 (0x5A3B2D).
        if (addArcControl(arcs, creatureMesh, 0, BODY_ARC_CONTROL_LIMIT, 1, assetManager)) {
            creatureMesh.attachChild(arcs);
        }
    }

    /**
     * Shows the arcs that jump between the body points of a creature struck by
     * lightning. DK II draws them on the game tick the struck creature's
     * animation changes (0x48BE50), between the points below 2000 of the
     * animation, as on the Electric Chair (0x5A3B2D).
     *
     * @param creature the creature root, the arcs follow its animation
     * @param duration how long to show the arcs, in seconds
     * @param assetManager the asset manager
     */
    public static void showLightningStruckArcs(Node creature, float duration, AssetManager assetManager) {
        Spatial arcs = creature.getChild(LIGHTNING_STRUCK_ARCS);
        if (arcs == null) {
            arcs = new Node(LIGHTNING_STRUCK_ARCS);

            // Kept when the animation changes, which is when the arcs show
            arcs.setUserData(AssetUtils.USER_DATA_KEY_REMOVABLE, false);
            arcs.addControl(new ArcFlickerControl(() -> findArcSpans(getBodyContacts(creature)), 1, createArcMaterial(assetManager),
                    ProceduralMeshFactory::createChairArcMesh));
            creature.attachChild(arcs);
        }
        arcs.getControl(ArcFlickerControl.class).showFor(duration);
    }

    static List<ArcContact> getBodyContacts(Node creature) {
        List<ArcContact> contacts = new ArrayList<>();
        AnimationLoader.getControlPoints(creature, 0, BODY_ARC_CONTROL_LIMIT - 1)
                .forEach((id, point) -> contacts.add(new ArcContact(id, point)));

        // A pose that doesn't move is a static mesh. DK II hands its control points to the arcs the same way
        // (0x59B880), so the arcs show also when the creature comes to a standstill
        for (Spatial pose : creature.getChildren()) {
            List<String> points = pose.getUserData(KmfModelLoader.MESH_CONTROL_POINTS);
            if (points != null && pose.getCullHint() != Spatial.CullHint.Always) {
                points.stream()
                        .map(ProceduralMeshFactory::parseContact)
                        .filter(contact -> contact.id() < BODY_ARC_CONTROL_LIMIT)
                        .sorted(Comparator.comparingInt(ArcContact::id))
                        .forEach(contact -> {
                            pose.getLocalTransform().transformVector(contact.position(), contact.position());
                            contacts.add(contact);
                        });
            }
        }
        return contacts;
    }

    private static boolean addArcControl(Node arcs, Node model, int minId, int maxId, int passes, AssetManager assetManager) {
        List<String> points = model.getUserData(KmfModelLoader.MESH_CONTROL_POINTS);
        if (points == null) {
            return false;
        }
        List<ArcContact> contacts = points.stream()
                .map(ProceduralMeshFactory::parseContact)
                .filter(contact -> contact.id() >= minId && contact.id() < maxId)
                .sorted(Comparator.comparingInt(ArcContact::id))
                .toList();
        List<ArcSpan> spans = findArcSpans(contacts);
        if (spans.isEmpty()) {
            return false;
        }
        arcs.addControl(new ArcFlickerControl(() -> spans, passes, createArcMaterial(assetManager), ProceduralMeshFactory::createChairArcMesh));
        return true;
    }

    private static ArcContact parseContact(String point) {
        String[] parts = point.split(" ");
        return new ArcContact(Integer.parseInt(parts[0]),
                new Vector3f(Float.parseFloat(parts[1]), Float.parseFloat(parts[2]), Float.parseFloat(parts[3])));
    }

    private static List<ArcSpan> findArcSpans(List<ArcContact> contacts) {

        // The native renderer jumps across gaps in the IDs, skipping successive points in a run
        // (0x5A13A3). Each eligible pair gets one chance in eight times the later point's index.
        List<ArcSpan> spans = new ArrayList<>();
        for (int i = 1; i < contacts.size(); i++) {
            ArcContact end = contacts.get(i);
            int previousId = end.id();
            for (int j = i - 1; j >= 0; j--) {
                ArcContact start = contacts.get(j);
                if (previousId - start.id() <= 1) {
                    previousId = start.id();
                } else if (!start.position().equals(end.position())) {
                    spans.add(new ArcSpan(start.position(), end.position(), 8 * i));
                }
            }
        }
        return spans;
    }

    private static Material createArcMaterial(AssetManager assetManager) {
        Material material = createGlowMaterial(assetManager);
        // The native renderer binds the Lightning texture for its chair and body arcs (0x5984E2, 0x5A1340).
        material.setTexture("ColorMap", assetManager.loadTexture("Textures/Lightning.png"));
        return material;
    }

    private static final class ArcFlickerControl extends AbstractControl {

        private final Supplier<List<ArcSpan>> spans;
        private final int passes;
        private final Material material;
        private final Function<Float, LightningBoltMesh> meshes;
        private final Random random = new Random();
        private float timeLeft = Float.POSITIVE_INFINITY;

        ArcFlickerControl(Supplier<List<ArcSpan>> spans, int passes, Material material,
                Function<Float, LightningBoltMesh> meshes) {
            this.spans = spans;
            this.passes = passes;
            this.material = material;
            this.meshes = meshes;
        }

        void showFor(float duration) {
            timeLeft = duration;
        }

        @Override
        protected void controlUpdate(float tpf) {
            Node arcs = (Node) spatial;
            int visible = 0;
            List<ArcSpan> shown = timeLeft > 0 ? spans.get() : List.of();
            timeLeft -= tpf;
            for (int pass = 0; pass < passes; pass++) {
                for (ArcSpan span : shown) {
                    if (random.nextInt(span.rollBound()) == 0) {
                        showArc(arcs, visible++, span);
                    }
                }
            }
            for (int i = visible; i < arcs.getQuantity(); i++) {
                arcs.getChild(i).setCullHint(Spatial.CullHint.Always);
            }
        }

        private void showArc(Node arcs, int index, ArcSpan span) {
            if (index == arcs.getQuantity()) {
                Node arc = new Node("Arc contacts");
                LightningBoltMesh mesh = meshes.apply(span.start().distance(span.end()));
                arc.attachChild(createBoltGeometry("Electric arc", mesh, material, new ArcBillboardControl()));
                arcs.attachChild(arc);
            }

            Node arc = (Node) arcs.getChild(index);
            arc.setLocalScale(orientArc(arc, span.start(), span.end()));
            arc.setCullHint(Spatial.CullHint.Inherit);
            LightningBoltMesh mesh = (LightningBoltMesh) ((Geometry) arc.getChild(0)).getMesh();
            mesh.randomizePath(random);
        }

        @Override
        protected void controlRender(RenderManager renderManager, ViewPort viewPort) {
        }
    }

    private static final class ArcBillboardControl extends AbstractControl {

        private final Vector3f cameraInArcSpace = new Vector3f();
        private final Quaternion rotation = new Quaternion();

        @Override
        protected void controlUpdate(float tpf) {
        }

        @Override
        protected void controlRender(RenderManager renderManager, ViewPort viewPort) {
            // The parent aligns local Y with the contacts. Find the camera in that frame
            // so the ribbon turns toward it without moving either endpoint.
            spatial.getParent().worldToLocal(viewPort.getCamera().getLocation(), cameraInArcSpace);
            float angle = FastMath.atan2(cameraInArcSpace.x, cameraInArcSpace.z);
            spatial.setLocalRotation(rotation.fromAngleNormalAxis(angle, Vector3f.UNIT_Y));
            spatial.updateGeometricState();

            Spatial root = spatial;
            while (root.getParent() != null) {
                root = root.getParent();
            }
            root.getWorldBound();
        }
    }

    private static float orientArc(Node arc, Vector3f start, Vector3f end) {
        Vector3f direction = end.subtract(start);
        float length = direction.length();
        // The arc runs along local Y. The billboard rotates around that axis, keeping both contacts fixed.
        Vector3f up = direction.divideLocal(length);
        Vector3f right = up.cross(Math.abs(up.z) > 0.9f ? Vector3f.UNIT_X : Vector3f.UNIT_Z).normalizeLocal();
        arc.setLocalTranslation(start);
        arc.setLocalRotation(new Quaternion().fromAxes(right, up, right.cross(up)));
        return length;
    }

    private static Geometry createBoltGeometry(String name, LightningBoltMesh mesh, Material material, Control control) {
        Geometry geometry = new Geometry(name, mesh);
        geometry.setMaterial(material);
        geometry.setQueueBucket(RenderQueue.Bucket.Transparent);
        geometry.setShadowMode(RenderQueue.ShadowMode.Off);
        geometry.addControl(control);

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
