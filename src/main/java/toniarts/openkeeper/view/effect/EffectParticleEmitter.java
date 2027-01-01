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

import com.jme3.effect.Particle;
import com.jme3.effect.ParticleEmitter;
import com.jme3.effect.ParticleMesh;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.renderer.queue.RenderQueue;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.EffectElement;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.lighting.LightRules;
import toniarts.openkeeper.view.lighting.LightSource;
import toniarts.openkeeper.view.lighting.SceneLights;

/**
 * A {@link ParticleEmitter} extended with the per-tick air friction and
 * DIRECTIONAL_FRICTION sway/stick physics that mesh-based effect elements
 * already get from {@link EffectElementControl} - jME3's own particle update
 * only ever applies a constant gravity vector to each particle's velocity
 * (see {@code ParticleEmitter.updateParticle}) and has no friction or
 * per-particle lateral drift of its own, which otherwise leaves ALPHA/SPRITE
 * elements (e.g. feathers) drifting in a straight line forever instead of
 * settling to the floor like their mesh-based counterparts.
 */
public class EffectParticleEmitter extends ParticleEmitter {

    /**
     * Tunable: no confirmed source value for how strongly elasticity should
     * translate into sway magnitude; adjust by playtesting.
     */
    private static final float DIRECTIONAL_FRICTION_DRIFT_AMPLITUDE = 0.2f;

    // How far a particle may move in a frame, in tiles
    private static final float LIGHT_MARGIN = 0.5f;

    private ParticleColorFade colorFade;
    // Share of the life spent at full alpha before the alpha fades out, 100 = no alpha fade
    private int alphaFadePercentage = 100;
    // The light on the particles while the lights are not known, null = drawn in their own colour only
    private ColorRGBA light;
    private List<LightSource> lights;
    // How far the animation goes on in a turn, 4096 is all of it. 0 = it takes the whole life
    private int animationStep;
    private boolean animationLoops;
    private boolean dieWhenHitSolid;

    // A particle's size at its start is random between the limits, and at its end that times the ratio
    private float minStartSize;
    private float maxStartSize;
    private float sizeRatio = 1;
    private final Map<Particle, Float> startSizes = new IdentityHashMap<>();

    private final float airFriction;
    private final float elasticity;
    private final boolean directionalFriction;
    private final int whirlpoolRate;

    public EffectParticleEmitter(String name, ParticleMesh.Type type, int numParticles,
            float airFriction, float elasticity, boolean directionalFriction, int whirlpoolRate) {
        super(name, type, numParticles);
        this.airFriction = airFriction;
        this.elasticity = elasticity;
        this.directionalFriction = directionalFriction;
        this.whirlpoolRate = whirlpoolRate;

        // After the ambient occlusion, like the torch flames. It would draw the edges of the wall behind onto the mist
        setQueueBucket(RenderQueue.Bucket.Translucent);
    }

    void setColorFade(ParticleColorFade colorFade) {
        this.colorFade = colorFade;
    }

    /**
     * Like DK II, a particle keeps its full alpha for the given percentage of
     * its life and then fades out to nothing over the rest of it. The fade
     * starts when the remaining life drops under life - life * percentage /
     * 100 (0x435F20), and the alpha is then remaining * 255 / that start, in
     * whole 50 ms steps (0x436430).
     *
     * @param fadePercentage the element's fade percentage
     */
    void setAlphaFade(int fadePercentage) {
        alphaFadePercentage = fadePercentage;
    }

    /**
     * DK II adds the light on a sprite to its own colour, except on the
     * additive ones (0x57F7E0).
     *
     * @param light the light on all particles, until {@link #updateLights(LightRules)}
     */
    void setLight(ColorRGBA light) {
        this.light = light;
    }

    /**
     * Collects the lights around the particles. Each particle is lit at its own
     * place, so those of one emitter can be bright near the floor and dark
     * higher up.
     */
    void updateLights(LightRules lightRules) {
        float distance = 0;
        for (Particle particle : getParticles()) {
            if (particle.life > 0) {
                distance = Math.max(distance, particle.position.length());
            }
        }
        lights = lightRules.getLightsNear(getWorldTranslation(), distance + LIGHT_MARGIN);
    }

    /**
     * Like DK II, the animation goes on by one frame every 50 ms turn, however
     * long the particle lives. At its end it starts again or stays on the last
     * image (0x4B37D0, 0x4B3AD0)
     *
     * @param frames the turns the animation takes
     * @param loops whether it starts again
     */
    void setAnimation(int frames, boolean loops) {
        animationStep = 4096 / Math.max(1, frames);
        animationLoops = loops;
    }

    void setDieWhenHitSolid(boolean dieWhenHitSolid) {
        this.dieWhenHitSolid = dieWhenHitSolid;
    }

    /**
     * Like DK II, every particle draws its own scale between the limits of the
     * element. One that shrinks or expands ends its life at that times the
     * scale ratio (0x435F20). A sprite is as wide as its scale times the width
     * of its art (0x57F3D0), but for one that lies flat the scale is half its
     * width (0x57FB80)
     *
     * @param element the element the particles are
     * @param factor makes them larger or smaller than in the data, 1 for the
     * size in the data
     */
    final void setScale(EffectElement element, float factor) {
        ArtResource resource = element.getArtResource();

        // The size of a particle is half its width
        float halfWidth = resource.getFlags().contains(ArtResource.ArtResourceFlag.FLAT)
                ? 1 : resource.getData(ArtResource.KEY_WIDTH).floatValue() / 2;
        minStartSize = element.getMinScale() * halfWidth * factor;
        maxStartSize = element.getMaxScale() * halfWidth * factor;
        sizeRatio = element.getFlags().contains(EffectElement.EffectElementFlag.SHRINK)
                || element.getFlags().contains(EffectElement.EffectElementFlag.EXPAND) ? element.getScaleRatio() : 1;

        // The bounds are made with these
        setStartSize(maxStartSize);
        setEndSize(maxStartSize * sizeRatio);
    }

    @Override
    protected void updateParticle(Particle p, float tpf, Vector3f min, Vector3f max) {
        if (airFriction != 0) {
            p.velocity.multLocal(FastMath.pow(1f - 16f * airFriction, tpf * 20f));
        }

        // Particles are stored in the emitter's local space (see
        // VisualEffect.createParticleElement's setInWorldSpace(false))
        float floorHeightLocal = WorldUtils.FLOOR_HEIGHT - getWorldTranslation().y;

        // A particle's first-ever update call always has life == startlife -
        // tpf (jME3 decrements life by tpf before calling updateParticle, in
        // every emission path), so this is the "just spawned" check - not
        // whirled on the spawn tick, same as EffectElementControl.
        boolean justSpawned = (p.startlife - p.life) <= tpf + 1e-4f;
        if (justSpawned) {
            p.position.y = EffectControl.getStartHeight(p.position.y, floorHeightLocal, elasticity);
        }
        // Unlike EffectElementControl's persistent `landed` flag, a stuck
        // DIRECTIONAL_FRICTION particle re-derives floor contact every tick
        // from its position alone - checked pre-tick here so a landed
        // particle doesn't get nudged sideways by whirl forever.
        boolean wasLanded = directionalFriction && p.position.y <= floorHeightLocal;
        float preX = p.position.x;
        float preZ = p.position.z;

        // Gravity + position integration + color/size/angle/bounding volume
        // upkeep are all private to the base class, so they still have to
        // run through here rather than being reimplemented.
        super.updateParticle(p, tpf, min, max);
        if (animationStep != 0) {
            int position = (int) Math.floor((p.startlife - p.life) * 20f + 0.0001f) * animationStep;
            position = animationLoops ? position % 4096 : Math.min(position, 4095);
            p.imageIndex = position * getImagesX() / 4096;
        }
        if (justSpawned || !startSizes.containsKey(p)) {
            startSizes.put(p, minStartSize + FastMath.nextRandomFloat() * (maxStartSize - minStartSize));
        }
        p.size = startSizes.get(p) * (1 + (sizeRatio - 1) * (1 - p.life / p.startlife));
        if (colorFade != null) {
            colorFade.update(p, justSpawned);
        }
        if (light != null) {
            ColorRGBA added = lights == null ? light
                    : SceneLights.computeSpriteLight(localToWorld(p.position, null), lights);
            p.color.r = Math.min(1f, p.color.r + added.r);
            p.color.g = Math.min(1f, p.color.g + added.g);
            p.color.b = Math.min(1f, p.color.b + added.b);
        }
        if (alphaFadePercentage < 100) {
            int life = Math.round(p.startlife * 20f);
            int fadeStart = life - life * alphaFadePercentage / 100;
            int remaining = life - (int) Math.floor((p.startlife - p.life) * 20f + 0.0001f);
            if (remaining < fadeStart) {
                p.color.a = remaining * 255 / fadeStart / 255f;
            }
        }

        if (whirlpoolRate != 0 && !justSpawned && !wasLanded) {
            Vector3f base = getLocalTranslation();
            Vector3f delta = EffectControl.whirlpoolDelta(whirlpoolRate / 4, base.x + preX, base.z + preZ, tpf);
            p.position.x += delta.x;
            p.position.z += delta.z;
        }

        if (directionalFriction) {
            if (p.position.y < floorHeightLocal) {
                // Sticks where it lands instead of bouncing or sinking
                // through the floor, and stops spinning rather than
                // tumbling in place forever.
                p.position.y = floorHeightLocal;
                p.velocity.set(Vector3f.ZERO);
                p.rotateSpeed = 0f;
            } else {
                // Falls down in a sine wave, like a rubber band - elasticity
                // sets how wide the swing is - with each feather swinging at
                // its own random frequency and in its own random direction
                // (the particle pool has no room for custom fields, so its
                // own identity hash stands in for those two random values).
                float elapsed = p.startlife - p.life;
                int hash = System.identityHashCode(p);
                float frequency = 1f + (hash % 100) / 25f;
                float direction = (hash / 100 % 360) * FastMath.DEG_TO_RAD;
                float sway = FastMath.sin(elapsed * frequency) * DIRECTIONAL_FRICTION_DRIFT_AMPLITUDE * elasticity * tpf;
                p.position.x += sway * FastMath.cos(direction);
                p.position.z += sway * FastMath.sin(direction);
            }
        } else if (p.position.y < floorHeightLocal - 0.001f && EffectControl.isOverFloor(floorHeightLocal)) {
            hitFloor(p, floorHeightLocal);
        }
    }

    /**
     * Ends the particle or lets it bounce, like
     * {@link EffectElementControl} does with a mesh. One with no elasticity
     * stays on the floor for the rest of its life (0x446C70).
     */
    private void hitFloor(Particle p, float floorHeight) {
        if (dieWhenHitSolid) {
            // The base class frees it on the next update
            p.life = Float.MIN_VALUE;
            p.size = 0;
            return;
        }
        p.position.y = floorHeight + (floorHeight - p.position.y) * elasticity;
        p.velocity.multLocal(elasticity, -elasticity, elasticity);
        p.rotateSpeed = 0;
    }
}
