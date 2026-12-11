package toniarts.openkeeper.view.animation;

import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer.Type;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import static org.junit.jupiter.api.Assertions.*;

class AnimationLoaderTest {

    private static final int CONTROL_ID = 10001;

    @Test
    void controlPointFollowsCurrentVertexPosition() {
        Node root = new Node();
        Node animation = new Node();
        root.attachChild(animation);

        // A decoy geometry ensures the geometry index matters.
        animation.attachChild(createGeometry(90, 90, 90));

        Geometry geometry = createGeometry(1, 2, 3);
        animation.attachChild(geometry);

        animation.setUserData(
                KmfModelLoader.ANIM_CONTROL_POINT + CONTROL_ID,
                "1 1");

        assertEquals(new Vector3f(1, 2, 3),
                AnimationLoader.getControlPoint(
                        root, CONTROL_ID, new Vector3f()));

        // Simulate the pose evaluator updating the mesh.
        var positions = geometry.getMesh()
                .getFloatBuffer(Type.Position);

        positions.put(3, 4);
        positions.put(4, 5);
        positions.put(5, 6);

        assertEquals(new Vector3f(4, 5, 6),
                AnimationLoader.getControlPoint(
                        root, CONTROL_ID, new Vector3f()));
    }

    @Test
    void ignoresHiddenAnimations() {
        Node root = new Node();

        Node hidden = createAnimation(10, 20, 30);
        hidden.setCullHint(Spatial.CullHint.Always);
        root.attachChild(hidden);

        Node visible = createAnimation(1, 2, 3);
        root.attachChild(visible);

        assertEquals(new Vector3f(1, 2, 3),
                AnimationLoader.getControlPoint(
                        root, CONTROL_ID, new Vector3f()));

        visible.setCullHint(Spatial.CullHint.Always);

        assertNull(AnimationLoader.getControlPoint(
                root, CONTROL_ID, new Vector3f()));
    }

    @Test
    void returnsPointInRootLocalSpace() {
        Node root = new Node();
        root.setLocalTranslation(100, 200, 300);

        Node animation = createAnimation(1, 2, 3);
        animation.setLocalTranslation(10, 20, 30);
        animation.getChild(0).setLocalTranslation(2, 3, 4);

        root.attachChild(animation);
        root.updateGeometricState();

        assertEquals(new Vector3f(13, 25, 37),
                AnimationLoader.getControlPoint(
                        root, CONTROL_ID, new Vector3f()));
    }

    @Test
    void controlPointsInARangeComeInIdOrder() {
        Node root = new Node();

        Node hidden = createAnimation(10, 20, 30);
        hidden.setUserData(KmfModelLoader.ANIM_CONTROL_POINT + 5, "0 1");
        hidden.setCullHint(Spatial.CullHint.Always);
        root.attachChild(hidden);

        Node animation = new Node();
        animation.attachChild(createGeometry(1, 2, 3));
        animation.setUserData(KmfModelLoader.ANIM_CONTROL_POINT + 1001, "0 1");
        animation.setUserData(KmfModelLoader.ANIM_CONTROL_POINT + 0, "0 2");
        animation.setUserData(KmfModelLoader.ANIM_CONTROL_POINT + 2000, "0 0");
        animation.setUserData(KmfModelLoader.ANIM_FRONT_POINT, "0 0");
        root.attachChild(animation);

        var points = AnimationLoader.getControlPoints(root, 0, 1999);

        assertEquals(List.of(0, 1001), List.copyOf(points.keySet()));
        assertEquals(new Vector3f(0, 0, 0), points.get(0));
        assertEquals(new Vector3f(1, 2, 3), points.get(1001));
    }

    @Test
    void returnsNullWhenControlPointIsAbsent() {
        assertNull(AnimationLoader.getControlPoint(
                new Node(), CONTROL_ID, new Vector3f()));
    }

    private static Node createAnimation(float x, float y, float z) {
        Node animation = new Node();

        animation.attachChild(createGeometry(x, y, z));

        animation.setUserData(
                KmfModelLoader.ANIM_CONTROL_POINT + CONTROL_ID,
                "0 1");

        return animation;
    }

    private static Geometry createGeometry(float x, float y, float z) {
        Mesh mesh = new Mesh();

        mesh.setBuffer(Type.Position, 3, new float[]{
            99, 99, 99,
            x, y, z,
            0, 0, 0
        });

        mesh.updateBound();
        return new Geometry("Test geometry", mesh);
    }
}
