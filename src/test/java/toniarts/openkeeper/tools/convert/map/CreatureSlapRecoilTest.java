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
package toniarts.openkeeper.tools.convert.map;

import com.jme3.anim.AnimClip;
import com.jme3.anim.AnimComposer;
import com.jme3.anim.TransformTrack;
import com.jme3.asset.DesktopAssetManager;
import com.jme3.asset.ModelKey;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.base.DefaultEntityData;
import java.util.EnumSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.view.control.CreatureViewControl;

import static org.junit.jupiter.api.Assertions.*;
import static toniarts.openkeeper.tools.convert.map.Creature.AnimationType.*;

class CreatureSlapRecoilTest {

    private final Creature creature = new Creature();
    private final Node model = new Node();
    private CreatureViewControl control;

    @BeforeEach
    void start() {
        var data = new DefaultEntityData();
        creature.setFlags(EnumSet.noneOf(Creature.CreatureFlag.class));
        for (var animation : EnumSet.of(IDLE_1, WALK, RECOIL_FORWARDS, IN_HAND, DIE, DEATH_POSE, MELEE_ATTACK)) {
            creature.setAnimation(animation, new ArtResource("slap-test-" + animation,
                    ArtResource.ArtResourceType.ANIMATING_MESH));
        }
        var assets = new DesktopAssetManager() {
            @Override
            public Spatial loadModel(ModelKey key) {
                Node root = new Node();
                Node animated = new Node();
                animated.setUserData(KmfModelLoader.FRAME_FACTOR_FUNCTION, "WRAP");
                AnimClip clip = new AnimClip(KmfModelLoader.DUMMY_ANIM_CLIP_NAME);
                clip.setTracks(new TransformTrack[]{new TransformTrack(animated, new float[]{0, 1},
                    new Vector3f[]{new Vector3f(), new Vector3f(1, 0, 0)}, null, null)});
                AnimComposer composer = new AnimComposer();
                composer.addAnimClip(clip);
                animated.addControl(composer);
                root.attachChild(animated);
                return root;
            }
        };
        control = new CreatureViewControl(data.createEntity(), data, creature, IDLE_1, null, assets, null);
        model.addControl(control);
    }

    private void advance(int frames) {
        for (int i = 0; i < frames; i++) {
            model.updateLogicalState(0.05f);
        }
    }

    @Test
    void repeatedSlapRestartsTheClipAndThenResumesTheLatestActivity() {
        control.playSlapRecoil();
        advance(12);
        assertEquals(RECOIL_FORWARDS, control.getCurrentState());
        control.playSlapRecoil();
        control.setTargetState(WALK);
        advance(12);
        assertEquals(RECOIL_FORWARDS, control.getCurrentState());
        advance(12);
        assertEquals(WALK, control.getCurrentState());
        assertEquals(1, model.getQuantity());
    }

    @Test
    void positionUpdatesDoNotInterruptOrRestartTheReaction() {
        control.playSlapRecoil();
        for (int i = 0; i < 24; i++) {
            control.setTargetState(IDLE_1);
            advance(1);
            if (i < 18) {
                assertEquals(RECOIL_FORWARDS, control.getCurrentState());
            }
        }
        assertEquals(IDLE_1, control.getCurrentState());
    }

    @Test
    void pickupAndDeathTakePriorityEvenIfAnotherSlapArrives() {
        for (var state : EnumSet.of(IN_HAND, DIE, DEATH_POSE)) {
            control.setTargetState(IDLE_1);
            control.playSlapRecoil();
            control.setTargetState(state);
            control.playSlapRecoil();
            advance(24);
            assertEquals(state, control.getCurrentState());
        }
    }

    @Test
    void attacksAreNotDelayedUntilTheRecoilEnds() {
        control.playSlapRecoil();
        control.setTargetState(MELEE_ATTACK);
        assertEquals(MELEE_ATTACK, control.getCurrentState());
    }

    @Test
    void hiddenOrMissingRecoilLeavesTheCurrentModelAlone() {
        Spatial idle = model.getChild(0);
        model.setCullHint(Spatial.CullHint.Always);
        control.playSlapRecoil();
        assertSame(idle, model.getChild(0));
        model.setCullHint(Spatial.CullHint.Inherit);
        creature.setAnimation(RECOIL_FORWARDS, null);
        control.playSlapRecoil();
        assertSame(idle, model.getChild(0));
    }
}
