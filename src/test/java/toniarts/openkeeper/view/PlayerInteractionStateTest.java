/*
 * Copyright (C) 2026 OpenKeeper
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
package toniarts.openkeeper.view;

import com.jme3.anim.AnimClip;
import com.jme3.anim.AnimComposer;
import com.jme3.anim.AnimTrack;
import com.jme3.collision.CollisionResults;
import com.jme3.effect.ParticleEmitter;
import com.jme3.effect.ParticleMesh;
import com.jme3.math.Ray;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.AssetLinkNode;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.shape.Box;
import com.simsilica.es.base.DefaultEntityData;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.animation.Pose;
import toniarts.openkeeper.animation.PoseTrack;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.GameObjectFixtures;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.PassiveExperienceFixtures;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.utils.AssetUtils;
import toniarts.openkeeper.view.control.EntityViewControl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class PlayerInteractionStateTest {

    private final DefaultEntityData entityData = new DefaultEntityData();
    private final Node root = new Node("Root");

    @Test
    void cursorBesideAThinModelButInsideItsCirclePicksIt() {
        var imp = add(PassiveExperienceFixtures.creature((short) 1), new Box(0.02f, 0.25f, 0.02f), 0, 0);
        root.updateGeometricState();

        // 0.2 tiles beside a pole 0.04 tiles thick and 0.5 tiles high: no triangle there, the circle reaches 0.25
        assertSame(imp, pick(0.2f, 0, 0.2f, 0));
        assertNull(pick(0.6f, 0, 2, 2));
    }

    @Test
    void ofTwoCirclesUnderTheCursorTheNearerToTheCameraWins() {
        add(PassiveExperienceFixtures.creature((short) 1), new Box(0.3f, 0.01f, 0.3f), 0, 0);
        var upper = add(GameObjectFixtures.goldPile(), new Box(0.3f, 0.01f, 0.3f), 0, 0);
        upper.getSpatial().setLocalTranslation(0, 2, 0);
        root.updateGeometricState();

        assertSame(upper, pick(0.35f, 0, 0.35f, 0));
    }

    @Test
    void creatureWithinHalfATileOfThePointedSpotIsPicked() {
        var far = add(PassiveExperienceFixtures.creature((short) 1), new Box(0.01f, 0.01f, 0.01f), 0.4f, 0);
        var near = add(PassiveExperienceFixtures.creature((short) 2), new Box(0.01f, 0.01f, 0.01f), -0.2f, 0);
        add(GameObjectFixtures.gameObject("Gold", GameObject.ObjectFlag.CAN_BE_PICKED_UP), new Box(0.01f, 0.01f, 0.01f), 0, 0.1f);
        root.updateGeometricState();

        // The cursor is far from every circle, the spot it points at on the floor is what counts
        assertSame(near, pick(5, 5, 0, 0));
        assertSame(far, pick(5, 5, 0.6f, 0.2f));

        // Longer side plus half the shorter one: 0.4 + 0.15 is too far, straight 0.45 is not
        assertNull(pick(5, 5, 0.8f, 0.3f));
        assertSame(far, pick(5, 5, 0.85f, 0));
    }

    @Test
    void onlyObjectsThatCanBePickedUpWithinAQuarterTileArePicked() {
        add(GameObjectFixtures.gameObject("Torch"), new Box(0.01f, 0.01f, 0.01f), 0, 0);
        var gold = add(GameObjectFixtures.gameObject("Gold", GameObject.ObjectFlag.CAN_BE_PICKED_UP), new Box(0.01f, 0.01f, 0.01f), 1, 0);
        var heart = add(GameObjectFixtures.gameObject("Heart", (short) 13, 0), new Box(0.01f, 0.01f, 0.01f), 3, 0);
        root.updateGeometricState();

        assertNull(pick(5, 5, 0.1f, 0));
        assertSame(gold, pick(5, 5, 1.2f, 0));
        assertNull(pick(5, 5, 1.3f, 0));
        assertSame(heart, pick(5, 5, 3, 0.2f));
    }

    @Test
    void aModelHasOneCircleAroundAllOfItsMeshes() {
        var model = new Node("Imp_Run");
        ((Node) add(PassiveExperienceFixtures.creature((short) 1), new Box(0.01f, 0.01f, 0.01f), 0, 0).getSpatial()).attachChild(model);

        // Two meshes that share the vertices of the whole model, the box spans -0.3 to 0.1
        var vertices = new Box(new Vector3f(-0.3f, 0, 0), new Vector3f(0.1f, 0, 0));
        model.attachChild(new Geometry("Imp_Run_0", vertices));
        model.attachChild(new Geometry("Imp_Run_1", vertices));

        // Neither its sparks, however far they fly, nor the flower above it
        var sparks = new ParticleEmitter("Sparks", ParticleMesh.Type.Triangle, 1);
        sparks.setMesh(new Box(3, 0.01f, 3));
        model.attachChild(sparks);
        var flower = new Node("Flower");
        flower.attachChild(new Geometry("Flower", new Box(3, 0.01f, 3)));
        flower.setUserData(AssetUtils.USER_DATA_KEY_REMOVABLE, false);
        model.getParent().attachChild(flower);
        root.updateGeometricState();

        // The circle is 0.2 around -0.1
        assertNotNull(pick(-0.29f, 0, 5, 5));
        assertNotNull(pick(0.09f, 0, 5, 5));
        assertNull(pick(0.15f, 0, 5, 5));
        assertNull(pick(-0.35f, 0, 5, 5));
    }

    @Test
    void theCircleCoversEveryFrameOfTheAnimation() {
        var model = new Node("Imp_Run");
        ((Node) add(PassiveExperienceFixtures.creature((short) 1), new Box(0.01f, 0.01f, 0.01f), 2, 2).getSpatial()).attachChild(model);
        var mesh = new Geometry("Imp_Run_0", new Box(0.01f, 0.01f, 0.01f));
        model.attachChild(mesh);

        // In a later frame a vertex reaches out to 0.4, the circle is 0.205 around 0.195
        var pose = new Pose("Reach", new Vector3f[]{new Vector3f(0.4f, 0, 0)}, new int[]{0});
        var clip = new AnimClip("Run");
        clip.setTracks(new AnimTrack[]{new PoseTrack(mesh, new float[]{1}, new PoseTrack.PoseFrame[]{
            new PoseTrack.PoseFrame(new Pose[]{pose, pose, null, null}, new float[]{1, 0})})});
        var composer = new AnimComposer();
        composer.addAnimClip(clip);
        model.addControl(composer);
        model.getParent().setLocalTranslation(0, 0, 0);
        root.updateGeometricState();

        assertNotNull(pick(0.39f, 0, 5, 5));
        assertNull(pick(-0.05f, 0, 5, 5));
    }

    @Test
    void aHiddenAnimationHasNoCircleAndThePartsOfAGroupHaveTheirOwn() {
        var entity = (Node) add(GameObjectFixtures.goldPile(), new Box(0.01f, 0.01f, 0.01f), 0, 0).getSpatial();
        entity.detachAllChildren();
        var hidden = new Node("Imp_Idle1");
        hidden.attachChild(new Geometry("Imp_Idle1_0", new Box(1, 0.01f, 1)));
        hidden.setCullHint(Spatial.CullHint.Always);
        entity.attachChild(hidden);
        for (float x : new float[]{-0.3f, 0.3f}) {
            var part = new AssetLinkNode();
            part.attachChild(new Geometry("Part", new Box(new Vector3f(x - 0.05f, 0, 0), new Vector3f(x + 0.05f, 0, 0))));
            entity.attachChild(part);
        }
        root.updateGeometricState();

        // Between the two parts, one circle around both would reach
        assertNull(pick(0, 0, 5, 5));
        assertNotNull(pick(0.27f, 0, 5, 5));
        assertNotNull(pick(-0.33f, 0, 5, 5));
    }

    @Test
    void aFallingStunnedOrLandingCreatureIsPassedOverNearThePointedSpot() {
        var imp = add(PassiveExperienceFixtures.creature((short) 1), new Box(0.01f, 0.01f, 0.01f), 0, 0);
        var other = add(PassiveExperienceFixtures.creature((short) 2), new Box(0.01f, 0.01f, 0.01f), 0.3f, 0);
        root.updateGeometricState();

        for (var state : Creature.AnimationType.values()) {
            imp.setTargetState(state);
            boolean passedOver = state == Creature.AnimationType.FALLBACK || state == Creature.AnimationType.STUNNED
                    || state == Creature.AnimationType.GET_UP;

            assertSame(passedOver ? other : imp, pick(5, 5, 0.1f, 0), state.name());

            // Its own circle still gives it to the hand
            assertSame(imp, pick(0.005f, 0, 0.1f, 0), state.name());
        }
    }

    @Test
    void onlySpellsForCreaturesAreCastOnWhatTheHandPointsAt() {
        var imp = add(PassiveExperienceFixtures.creature((short) 1), new Box(0.02f, 0.25f, 0.02f), 0, 0);

        for (var rule : KeeperSpell.TargetRule.values()) {
            var spell = ShotFixtures.keeperSpell(KeeperSpell.CastRule.OWN_LAND, rule, 0);
            boolean onTile = rule == KeeperSpell.TargetRule.LAND || rule == KeeperSpell.TargetRule.ALL;

            assertEquals(onTile ? null : imp.getEntityId(), PlayerInteractionState.getSpellTarget(spell, imp));
            assertNull(PlayerInteractionState.getSpellTarget(spell, null));
        }
    }

    private <T> EntityViewControl<T, Creature.AnimationType> add(T data, Box shape, float x, float z) {
        var control = new EntityViewControl<T, Creature.AnimationType>(entityData.createEntity(), entityData, data, null, null, null) {
            @Override
            protected ArtResource getAnimationData(Creature.AnimationType state) {
                return null;
            }

            @Override
            public Creature.AnimationType getCurrentState() {
                return targetState;
            }
        };
        var model = new Node("Model");
        model.addControl(control);
        model.attachChild(new Geometry("Mesh", shape));
        model.setLocalTranslation(x, 0, z);
        root.attachChild(model);

        return control;
    }

    /**
     * Picks with a camera 10 tiles straight above the origin
     *
     * @param cursorX where on the floor the cursor is drawn
     * @param cursorZ where on the floor the cursor is drawn
     * @param pointedX the spot on the floor the game says the cursor points at
     * @param pointedZ the spot on the floor the game says the cursor points at
     */
    private Object pick(float cursorX, float cursorZ, float pointedX, float pointedZ) {
        var camera = new Camera(800, 600);
        camera.setFrustumPerspective(45, 800f / 600, 0.1f, 100);
        camera.setLocation(new Vector3f(0, 10, 0));
        camera.lookAt(Vector3f.ZERO, Vector3f.UNIT_Z);
        var cursor = camera.getScreenCoordinates(new Vector3f(cursorX, 0, cursorZ));

        return PlayerInteractionState.findEntityViewControlNear(root, camera, new Vector2f(cursor.x, cursor.y), new Vector2f(pointedX, pointedZ));
    }

    @Test
    void resolvesGoldPileControlFromNestedMeshCollision() {
        var entityData = new DefaultEntityData();
        var control = new EntityViewControl<Void, Void>(entityData.createEntity(), entityData, null, null, null, null) {
            @Override
            protected ArtResource getAnimationData(Void state) {
                return null;
            }
        };
        var modelRoot = new Node("Root");
        var goldPile = new Node("Gold Pile");
        var meshGroup = new Node("Gold Pile_0");
        var mesh = new Geometry("Gold Pile_0:0", new Box(0.5f, 0.1f, 0.5f));
        modelRoot.addControl(control);
        modelRoot.attachChild(goldPile);
        goldPile.attachChild(meshGroup);
        meshGroup.attachChild(mesh);
        modelRoot.updateGeometricState();

        var results = new CollisionResults();
        modelRoot.collideWith(new Ray(new Vector3f(0, 1, 0), new Vector3f(0, -1, 0)), results);

        var collision = results.getClosestCollision();
        assertNotNull(collision);
        assertSame(control, PlayerInteractionState.findEntityViewControl(collision.getGeometry()));
    }

    @Test
    void ignoresGeometryWithoutAnEntityControl() {
        var root = new Node("Effects");
        var mesh = new Geometry("Effect");
        root.attachChild(mesh);

        assertNull(PlayerInteractionState.findEntityViewControl(mesh));
    }
}
