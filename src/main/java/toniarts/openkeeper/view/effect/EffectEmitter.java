/*
 * Copyright (C) 2014-2016 OpenKeeper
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
package toniarts.openkeeper.view.effect;

import com.jme3.anim.AnimComposer;
import com.jme3.math.Vector3f;
import com.jme3.renderer.queue.RenderQueue;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import java.util.function.Predicate;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.map.Effect;
import toniarts.openkeeper.tools.convert.map.EffectElement;

/**
 *
 * @author ArchDemon
 */
public abstract class EffectEmitter extends Node {
    private boolean enabled = true;

    //private static final EmitterShape DEFAULT_SHAPE = new EmitterPointShape(Vector3f.ZERO);
    //private EmitterShape shape = DEFAULT_SHAPE;

    private Spatial spatial;

    private float lowLife = 3f;
    private float highLife = 7f;

    private float gravity = 0;
    private float rotateSpeed;
    private Vector3f initialVelocity = Vector3f.ZERO;

    private float startSize = 0.2f;
    private float endSize = 2f;
    //variable that helps with computations
    private EffectElement effectElement;
    private Effect effect;

    public EffectEmitter(EffectElement effectElement, Effect effect) {
        super(effectElement.getName());
        this.effectElement = effectElement;
        this.effect = effect;
        this.setShadowMode(RenderQueue.ShadowMode.Off);
    }

    /**
     * For serialization only. Do not use.
     */
    protected EffectEmitter() {
        super();
    }

    public Spatial getSpatial() {
        return spatial;
    }

    public void setSpatial(Spatial spatial) {
        this.spatial = spatial;
    }

    public float getRotateSpeed() {
        return rotateSpeed;
    }

    public void setRotateSpeed(float rotateSpeed) {
        this.rotateSpeed = rotateSpeed;
    }

    public float getEndSize() {
        return endSize;
    }

    public void setEndSize(float endSize) {
        this.endSize = endSize;
    }

    public float getGravity() {
        return gravity;
    }

    public void setGravity(float gravity) {
        this.gravity = gravity;
    }

    public float getHighLife() {
        return highLife;
    }

    public void setHighLife(float highLife) {
        this.highLife = highLife;
    }

    public float getLowLife() {
        return lowLife;
    }

    public void setLowLife(float lowLife) {
        this.lowLife = lowLife;
    }
    public float getStartSize() {
        return startSize;
    }

    public void setStartSize(float startSize) {
        this.startSize = startSize;
    }

    public Vector3f getInitialVelocity() {
        return initialVelocity;
    }

    public void setInitialVelocity(Vector3f initialVelocity) {
        this.initialVelocity = initialVelocity;
    }

    public void emitAllParticles() {
        boolean cubeGen = effect.getGenerationType() == Effect.GenerationType.CUBE_GEN;
        for (int i = 0; i < effect.getElementsPerTurn(); i++) {
            spawnOne(cubeGen ? EffectControl.randomOriginOffset(effect) : null);
        }
    }

    /**
     * Spawns exactly one instance at this emitter's own local origin,
     * ignoring {@code elementsPerTurn} and CUBE_GEN placement - for
     * MESH_COLLECTION debris, where the instance count is dictated by the
     * group's part list rather than the effect's own generation parameters.
     */
    public void emitOne() {
        spawnOne(null);
    }

    void emitOneAt(Vector3f origin, Predicate<Vector3f> solid) {
        Vector3f position = EffectControl.randomOriginOffset(effect).addLocal(origin);
        if (!solid.test(localToWorld(position, null))) {
            spawnOne(position);
        }
    }

    private void spawnOne(Vector3f position) {
        Spatial s = spatial.clone();
        startAnimation(s, 1f);
        if (effect.getFlags().contains(Effect.EffectFlag.RANDOM_DISTRIBUTION)) {

        } else if (effect.getFlags().contains(Effect.EffectFlag.UNIFORM_DISTRIBUTION)) {
            // TODO add to all s uniform parameters
        }
        if (position != null) {
            // Each burst element gets its own random spot in the annulus/
            // height band and its own initial facing, instead of the whole
            // burst stacking on one shared point
            s.setLocalTranslation(position);
            s.setLocalRotation(EffectControl.randomOrientation(effect.getOrientationRange()));
        }
        s.addControl(new EffectElementControl(effectElement, effect.getSpriteSpinRateRange(), effect.getWhirlpoolRate()) {

            @Override
            public void onDie(Vector3f location) {
                if (effectElement.getDeathElementId() == effectElement.getEffectElementId()) {
                    EffectEmitter.this.respawnSelf(this, location);
                } else {
                    EffectEmitter.this.onDeath(location);
                }
            }

            @Override
            public void onHit(Vector3f location) {
                EffectEmitter.this.onHit(location);
            }
        });

        this.attachChild(s);
    }

    /**
     * Replaces exactly one dying element with a fresh one of its own kind,
     * in place, carrying over its position and spin rate
     */
    private void respawnSelf(EffectElementControl dying, Vector3f location) {
        Spatial replacement = spatial.clone();
        startAnimation(replacement, 1f);
        replacement.setLocalTranslation(location);
        replacement.setLocalRotation(dying.getSpatial().getLocalRotation());
        replacement.addControl(new EffectElementControl(effectElement, dying.getSpinX(), dying.getSpinY(), dying.getSpinZ(), effect.getWhirlpoolRate()) {

            @Override
            public void onDie(Vector3f loc) {
                if (effectElement.getDeathElementId() == effectElement.getEffectElementId()) {
                    EffectEmitter.this.respawnSelf(this, loc);
                } else {
                    EffectEmitter.this.onDeath(loc);
                }
            }

            @Override
            public void onHit(Vector3f loc) {
                EffectEmitter.this.onHit(loc);
            }
        });

        this.attachChild(replacement);
    }

    /**
     * Plays the baked KMF clip on a loaded effect model or spawned mesh instance.
     */
    static void startAnimation(Spatial instance, float speed) {
        instance.breadthFirstTraversal(spatial -> {
            AnimComposer animComposer = spatial.getControl(AnimComposer.class);
            if (animComposer != null && animComposer.hasAnimClip(KmfModelLoader.DUMMY_ANIM_CLIP_NAME)) {
                animComposer.setGlobalSpeed(speed);
                animComposer.setCurrentAction(KmfModelLoader.DUMMY_ANIM_CLIP_NAME);
            }
        });
    }

    public void killAllParticles() {
        for (Spatial s : this.getChildren()) {
            s.removeFromParent();
        }
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
        for (Spatial s : this.getChildren()) {
            s.getControl(EffectElementControl.class).setEnabled(enabled);
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public abstract void onDeath(Vector3f location);
    public abstract void onHit(Vector3f location);
}
