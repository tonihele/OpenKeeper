package toniarts.openkeeper.view.animation;

import com.jme3.anim.AnimClip;
import com.jme3.anim.AnimComposer;
import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Mesh;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer.Type;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.utils.AssetUtils;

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
    void returnsNullWhenControlPointIsAbsent() {
        assertNull(AnimationLoader.getControlPoint(
                new Node(), CONTROL_ID, new Vector3f()));
    }

    @Test
    void selectsVisibleStartAnimation() {
        Node root = new Node();

        Node main = new Node("DRKnight-Walk");
        main.setCullHint(Spatial.CullHint.Always);
        root.attachChild(main);

        Node start = new Node("Start");
        start.setCullHint(Spatial.CullHint.Inherit);
        root.attachChild(start);

        var playback = AnimationLoader.getPlayback(root);

        assertNotNull(playback);
        assertSame(start, playback.spatial());
        assertEquals(AnimationLoader.AnimationPhase.START, playback.phase());
    }

    @Test
    void ignoresPermanentAttachmentsWhenSelectingPlayback() {
        Node root = new Node("Creature");

        Node attachment = new Node("PortalGem");
        attachment.setUserData(AssetUtils.USER_DATA_KEY_REMOVABLE, false);
        root.attachChild(attachment);

        Node main = new Node("DRKnight-Walk");
        root.attachChild(main);

        AnimationLoader.AnimationPlayback playback =
                AnimationLoader.getPlayback(root);

        assertNotNull(playback);
        assertSame(main, playback.spatial());
        assertEquals(AnimationLoader.AnimationPhase.MAIN, playback.phase());

        main.setCullHint(Spatial.CullHint.Always);

        assertNull(AnimationLoader.getPlayback(root));
    }

    @Test
    void selectsVisibleEndAnimationWithoutActiveComposer() {
        Node root = new Node("Creature");

        Node main = new Node("DRKnight-Walk");
        main.setCullHint(Spatial.CullHint.Always);
        root.attachChild(main);

        Node end = new Node("End");
        root.attachChild(end);

        AnimationLoader.AnimationPlayback playback =
                AnimationLoader.getPlayback(root);

        assertNotNull(playback);
        assertSame(end, playback.spatial());
        assertEquals(AnimationLoader.AnimationPhase.END, playback.phase());
        assertNull(playback.composer());
        assertFalse(playback.isActive());
    }

    @Test
    void distinguishesActivePlaybackFromHeldPose() {
        Node root = new Node("Creature");
        Node main = new Node("DRKnight-Walk");
        root.attachChild(main);

        AnimComposer composer = new AnimComposer();
        composer.addAnimClip(new AnimClip("Walk"));
        main.addControl(composer);
        composer.setCurrentAction("Walk");

        AnimationLoader.AnimationPlayback playback =
                AnimationLoader.getPlayback(root);

        assertNotNull(playback);
        assertSame(composer, playback.composer());
        assertTrue(playback.isActive());

        composer.setEnabled(false);

        assertSame(main, playback.spatial());
        assertSame(composer, playback.composer());
        assertFalse(playback.isActive());
    }

    @Test
    void playbackSpeedPreservesDirectionAcrossAnimationPhases() {
        Node root = new Node("Creature");

        Node main = new Node("DRKnight-Walk");
        AnimComposer mainComposer = new AnimComposer();
        mainComposer.setGlobalSpeed(-1f);
        main.addControl(mainComposer);
        root.attachChild(main);

        Node end = new Node("End");
        end.setCullHint(Spatial.CullHint.Always);
        AnimComposer endComposer = new AnimComposer();
        endComposer.setEnabled(false);
        end.addControl(endComposer);
        root.attachChild(end);

        AnimationLoader.setPlaybackSpeed(root, 0.5f);

        assertEquals(-0.5f, mainComposer.getGlobalSpeed());
        assertEquals(0.5f, endComposer.getGlobalSpeed());
        assertFalse(endComposer.isEnabled());
    }

    @Test
    void continuesSearchingWhenVisibleChildHasNoControlPoint() {
        Node root = new Node();

        Node withoutMarker = new Node("WithoutMarker");
        root.attachChild(withoutMarker);

        Node animation = createAnimation(1, 2, 3);
        root.attachChild(animation);

        assertEquals(new Vector3f(1, 2, 3),
                AnimationLoader.getControlPoint(
                        root, CONTROL_ID, new Vector3f()));
    }

    @Test
    void ignoresPermanentAttachmentsWhenSelectingControlPoint() {
        Node root = new Node();

        Node attachment = createAnimation(90, 90, 90);
        attachment.setUserData(AssetUtils.USER_DATA_KEY_REMOVABLE, false);
        root.attachChild(attachment);

        Node animation = createAnimation(1, 2, 3);
        root.attachChild(animation);

        assertEquals(new Vector3f(1, 2, 3),
                AnimationLoader.getControlPoint(
                        root, CONTROL_ID, new Vector3f()));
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
