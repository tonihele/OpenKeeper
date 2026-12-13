package toniarts.openkeeper.tools.convert;

import com.jme3.anim.AnimComposer;
import com.jme3.anim.AnimTrack;
import com.jme3.anim.TransformTrack;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import java.util.ArrayList;
import java.util.Arrays;
import toniarts.openkeeper.tools.convert.kmf.Anim;
import toniarts.openkeeper.tools.convert.kmf.ControlPointType;

/** Preserves the native gem-emission marker, including its animated position. */
public final class KmfModelMarkers {
    public static final int PORTAL_GEM = ControlPointType.PORTAL_GEM.getFirstId();
    public static final String MARKER_ID = "KmfMarkerId";

    private KmfModelMarkers() {
    }

    public static void addStatic(Node model, toniarts.openkeeper.tools.convert.kmf.Mesh mesh) {
        for (var control : mesh.getControls()) {
            if (control.getControlPointType() == ControlPointType.PORTAL_GEM) {
                addMarker(model, convert(mesh.getGeometries().get(control.getGeometryIndex())));
            }
        }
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
