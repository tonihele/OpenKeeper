package toniarts.openkeeper.tools.convert;

import com.jme3.anim.AnimComposer;
import com.jme3.anim.AnimTrack;
import com.jme3.anim.TransformTrack;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import java.util.ArrayList;
import java.util.Arrays;
import toniarts.openkeeper.tools.convert.kmf.Anim;

/** Preserves the native gem-emission marker, including its animated position. */
public final class KmfModelMarkers {
    public static final int PORTAL_GEM = 10001;
    public static final String MARKER_ID = "KmfMarkerId";

    private KmfModelMarkers() {
    }

    public static void addStatic(Node model, toniarts.openkeeper.tools.convert.kmf.Mesh mesh) {
        for (var control : mesh.getControls()) {
            if (control.getControlPointId() == PORTAL_GEM) {
                addMarker(model, convert(mesh.getGeometries().get(control.getGeometryIndex())));
            }
        }
    }

    public static void addAnimated(Node model, Anim anim) {
        var composer = model.getControl(AnimComposer.class);
        var clip = composer.getAnimClip(KmfModelLoader.DUMMY_ANIM_CLIP_NAME);
        var tracks = new ArrayList<AnimTrack>(Arrays.asList(clip.getTracks()));
        for (var control : anim.getControls()) {
            if (control.getControlPointId() != PORTAL_GEM) {
                continue;
            }
            var sprite = anim.getSprites().get(control.getSpriteIndex());
            int itabIndex = sprite.getVertices().get(control.getVertexIndex()).getItabIndex();
            float[] times = new float[anim.getFrames()];
            Vector3f[] positions = new Vector3f[times.length];
            for (int frame = 0; frame < times.length; frame++) {
                positions[frame] = sample(anim, itabIndex, frame);
                times[frame] = (frame + 1) / 30f;
            }
            Node marker = addMarker(model, positions[0]);
            tracks.add(new TransformTrack(marker, times, positions, null, null));
        }
        clip.setTracks(tracks.toArray(AnimTrack[]::new));
    }

    private static Vector3f sample(Anim anim, int itabIndex, int frame) {
        int geom = anim.getItab()[frame >> 7][itabIndex] + anim.getOffsets()[itabIndex][frame];
        var start = anim.getGeometries().get(geom);
        var end = anim.getGeometries().get(geom + 1);
        int span = end.getFrameBase() - start.getFrameBase();
        float weight = span <= 0 ? 0 : ((frame & 127) - start.getFrameBase()) / (float) span;
        return convert(start.getGeometry()).interpolateLocal(convert(end.getGeometry()), weight);
    }

    private static Vector3f convert(javax.vecmath.Vector3f point) {
        return new Vector3f(point.x, -point.z, point.y);
    }

    private static Node addMarker(Node model, Vector3f position) {
        Node marker = new Node("KMF marker " + PORTAL_GEM);
        marker.setUserData(MARKER_ID, PORTAL_GEM);
        marker.setLocalTranslation(position);
        model.attachChild(marker);
        return marker;
    }
}
