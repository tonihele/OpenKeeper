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
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import toniarts.openkeeper.utils.WorldUtils;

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

    private ParticleColorFade colorFade;

    // Share of the life spent at full alpha before the alpha fades out, 100 = no alpha fade
    private int alphaFadePercentage = 100;

    private ParticleScale particleScale;
    private boolean externallyUpdated;
    private boolean diesOnSolid;
    private float circularAngle;
    private BiConsumer<Vector3f, Float> nextEffect;
    private Consumer<Vector3f> deathElement;
    private final List<Particle> collidedParticles = new ArrayList<>();
    private Vector3f generationOrigin = Vector3f.ZERO;
    private BiPredicate<Integer, Integer> solidTile;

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

    void setSolidTiles(BiPredicate<Integer, Integer> solidTile) {
        this.solidTile = solidTile;
    }

    void setGenerationOrigin(Vector3f origin) {
        generationOrigin = origin;
    }

    void setParticleScale(float minScale, float maxScale, float ratio) {
        particleScale = new ParticleScale(minScale, maxScale, ratio);
    }

    void setExternallyUpdated(boolean externallyUpdated) {
        this.externallyUpdated = externallyUpdated;
    }

    void setDiesOnSolid(boolean diesOnSolid) {
        this.diesOnSolid = diesOnSolid;
    }

    void setCircularAngle(float angle) {
        circularAngle = angle;
    }

    void setNextEffect(BiConsumer<Vector3f, Float> nextEffect) {
        this.nextEffect = nextEffect;
    }

    void setDeathElement(Consumer<Vector3f> deathElement) {
        this.deathElement = deathElement;
    }

    void emitCubeParticle() {
        EffectParticleInfluencer influencer = (EffectParticleInfluencer) getParticleInfluencer();
        Vector3f position = new Vector3f();
        influencer.samplePosition(getShape(), position);
        emitAt(position);
    }

    void emitAt(Vector3f position) {
        Vector3f world = localToWorld(position, null);
        // DKII 0x435355 checks the tile before allocating an element.
        if (solidTile != null) {
            var tile = WorldUtils.vectorToPoint(world);
            if (solidTile.test(tile.x, tile.y)) {
                return;
            }
        }
        EffectParticleInfluencer influencer = (EffectParticleInfluencer) getParticleInfluencer();
        int slot = getNumVisibleParticles();
        influencer.setPreparedPosition(position);
        try {
            super.emitParticles(1);
        } finally {
            influencer.setPreparedPosition(null);
        }
        if (particleScale != null && getNumVisibleParticles() > slot) {
            particleScale.update(getParticles()[slot], true);
        }
    }

    void advanceParticles(float elapsed) {
        if (!isEnabled()) {
            return;
        }
        if (nextEffect != null || deathElement != null) {
            Particle[] particles = getParticles();
            int end = getNumVisibleParticles();
            for (int i = 0; i < end; i++) {
                Particle particle = particles[i];
                if (particle.life <= 0) {
                    continue;
                }
                // DKII 0x436484 uses the pre-movement pose, even on the expiry update.
                if (nextEffect != null) {
                    nextEffect.accept(localToWorld(particle.position, null), particle.angle);
                }
                if (deathElement != null && particle.life <= elapsed) {
                    deathElement.accept(localToWorld(particle.position, null));
                }
            }
        }
        super.updateFromControl(elapsed);
        if (!collidedParticles.isEmpty()) {
            Particle[] particles = getParticles();
            for (int i = getNumVisibleParticles() - 1; i >= 0; i--) {
                if (collidedParticles.contains(particles[i])) {
                    killParticle(i);
                }
            }
            collidedParticles.clear();
        }
    }

    @Override
    public void updateFromControl(float tpf) {
        if (!externallyUpdated) {
            advanceParticles(tpf);
        }
    }

    @Override
    protected void updateParticle(Particle p, float tpf, Vector3f min, Vector3f max) {
        float movementStep = externallyUpdated && tpf > 0 ? 1f / 20f : tpf;
        if (airFriction != 0) {
            float drag = 1f - 16f * airFriction;
            if (externallyUpdated) {
                // jME subtracts gravity inside updateParticle.
                Vector3f gravityStep = getGravity().mult(movementStep);
                p.velocity.subtractLocal(gravityStep).multLocal(drag).addLocal(gravityStep);
            } else {
                p.velocity.multLocal(FastMath.pow(drag, tpf * 20f));
            }
        }

        // The parent emitter's world Y offset - particles are stored in
        // the emitter's local space (see VisualEffect.createParticleElement's
        // setInWorldSpace(false)), same convention as EffectElementControl.
        float floorHeightLocal = WorldUtils.FLOOR_HEIGHT
                - (getWorldTranslation().y - getLocalTranslation().y);

        // A particle's first-ever update call always has life == startlife -
        // tpf (jME3 decrements life by tpf before calling updateParticle, in
        // every emission path), so this is the "just spawned" check - not
        // whirled on the spawn tick, same as EffectElementControl.
        boolean justSpawned = (p.startlife - p.life) <= tpf + 1e-4f;
        // Unlike EffectElementControl's persistent `landed` flag, a stuck
        // DIRECTIONAL_FRICTION particle re-derives floor contact every tick
        // from its position alone - checked pre-tick here so a landed
        // particle doesn't get nudged sideways by whirl forever.
        boolean wasLanded = directionalFriction && p.position.y <= floorHeightLocal;
        float preY = p.position.y;
        float preX = p.position.x;
        float preZ = p.position.z;

        // Gravity + position integration + color/size/angle/bounding volume
        // upkeep are all private to the base class, so they still have to
        // run through here rather than being reimplemented.
        super.updateParticle(p, movementStep, min, max);
        if (particleScale != null) {
            particleScale.update(p, !externallyUpdated && justSpawned);
            min.minLocal(new Vector3f(p.position.x - p.size,
                    p.position.y - p.size, p.position.z - p.size));
            max.maxLocal(new Vector3f(p.position.x + p.size,
                    p.position.y + p.size, p.position.z + p.size));
        }

        if (colorFade != null) {
            colorFade.update(p, justSpawned);
        }

        if (alphaFadePercentage < 100) {
            int life = Math.round(p.startlife * 20f);
            int fadeStart = life - life * alphaFadePercentage / 100;
            int remaining = life - (int) Math.floor((p.startlife - p.life) * 20f + 0.0001f);
            if (remaining < fadeStart) {
                p.color.a = remaining * 255 / fadeStart / 255f;
            }
        }

        if (whirlpoolRate != 0 && (externallyUpdated || !justSpawned) && !wasLanded) {
            Vector3f base = getLocalTranslation();
            Vector3f delta = EffectControl.whirlpoolDelta(whirlpoolRate, base.x + preX - generationOrigin.x, base.z + preZ - generationOrigin.z, movementStep);
            p.position.x += delta.x;
            p.position.z += delta.z;
        }

        if (circularAngle != 0 && tpf > 0) {
            // CUBE_GEN applies this offset to each existing element (DKII 0x438620).
            float x = preX - generationOrigin.x;
            float z = preZ - generationOrigin.z;
            float sin = FastMath.sin(circularAngle);
            float cos = FastMath.cos(circularAngle);
            p.position.addLocal(x * cos + z * sin - x, 0, z * cos - x * sin - z);
        }
        if (solidTile != null) {
            Vector3f from = localToWorld(new Vector3f(preX, preY, preZ), null);
            Vector3f to = localToWorld(p.position, null);
            Vector3f velocity = getWorldRotation().mult(p.velocity);
            boolean hit = EffectWallCollision.reflect(from, to, velocity, solidTile);
            if (hit && diesOnSolid) {
                recordCollision(p);
                return;
            }
            worldToLocal(to, p.position);
            getWorldRotation().inverse().mult(velocity, p.velocity);
        }

        if (externallyUpdated && p.position.y < floorHeightLocal && !directionalFriction) {
            if (diesOnSolid) {
                recordCollision(p);
                return;
            }
            p.position.y = floorHeightLocal + (floorHeightLocal - p.position.y) * elasticity;
            p.velocity.multLocal(elasticity);
            p.velocity.y = -p.velocity.y;
            p.rotateSpeed = 0;
        }

        if (directionalFriction) {
            if (p.position.y < floorHeightLocal) {
                if (externallyUpdated && diesOnSolid) {
                    recordCollision(p);
                    return;
                }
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
        }
    }
    private void recordCollision(Particle particle) {
        collidedParticles.add(particle);
        if (deathElement != null) {
            deathElement.accept(localToWorld(particle.position, null));
        }
    }
}
