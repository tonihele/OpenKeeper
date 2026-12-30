package toniarts.openkeeper.view.effect;

import com.jme3.effect.Particle;
import com.jme3.effect.ParticleMesh;
import com.jme3.effect.influencers.DefaultParticleInfluencer;
import com.jme3.effect.shapes.EmitterShape;
import com.jme3.material.RenderState.BlendMode;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.Effect;
import toniarts.openkeeper.tools.convert.map.EffectElement;
import toniarts.openkeeper.utils.AssetUtils;

/**
 * Native marker-driven effect, made at model points each time the model is
 * drawn (DKII.EXE 0x5A3AA0): 257 for the carried portal gem, 262 at the fire
 * points of a burning creature, or 268, 282 and 292 at the Horned Reaper's
 * feet. The charge up of a spell follows a casting creature's hand.
 * Particles outlive and trail the carrier.
 */
public final class PortalGemEffect extends EffectParticleEmitter {
    public static final int EFFECT_ID = 257;
    private static final float STEPS_PER_SECOND = 20;

    /**
     * DK II makes the effect each time it draws the model, so it gets denser
     * the faster the game draws. This is the drawing rate we keep to at any
     * frame rate
     */
    private static final float DRAW_INTERVAL = 1f / 30;
    private final Effect effect;
    private final EffectElement element;
    private final Map<Particle, Appearance> appearances = new IdentityHashMap<>();
    private final List<Generator> generators = new ArrayList<>();
    private final Vector3f origin = new Vector3f();
    private float stepRemainder;
    private float sizeFactor = 1;
    private float speedFactor = 1;
    private float drawTime = DRAW_INTERVAL;
    private boolean drawing = true;

    private static final class Generator {
        final Vector3f position;
        int life;
        Generator(Vector3f position, int life) {
            this.position = position.clone();
            this.life = life;
        }
    }

    private static final class Appearance {
        int red, green, blue, step;
        final int frame;
        Appearance(EffectElement element, int frame) {
            red = element.getColor().getRed();
            green = element.getColor().getGreen();
            blue = element.getColor().getBlue();
            this.frame = frame;
        }
    }

    public PortalGemEffect(EffectManagerState manager) {
        this(manager, EFFECT_ID);
    }

    /**
     * An emitter of another marker-driven effect
     *
     * @param manager the effect manager
     * @param effectId the effect
     */
    public PortalGemEffect(EffectManagerState manager, int effectId) {
        this(manager, manager.getKwdFile().getEffect(effectId));
    }

    private PortalGemEffect(EffectManagerState manager, Effect effect) {
        this(manager, effect, manager.getKwdFile().getEffectElement(effect.getGenerateIds().getFirst()));
    }

    private PortalGemEffect(EffectManagerState manager, Effect effect, EffectElement element) {
        // A particle pool bounds allocation; it does not determine emission density.
        super(effect.getName(), ParticleMesh.Type.Triangle, 2048,
                element.getAirFriction(), element.getElasticity(), false, effect.getWhirlpoolRate());
        this.effect = effect;
        this.element = element;
        var material = AssetUtils.createParticleMaterial(element.getArtResource(), manager.getAssetManger());
        material.getAdditionalRenderState().setBlendMode(BlendMode.Additive);
        material.getAdditionalRenderState().setDepthTest(true);
        material.getAdditionalRenderState().setDepthWrite(false);
        setMaterial(material);
        setImagesX(Math.max(1, element.getArtResource().getData(ArtResource.KEY_FRAMES)));
        setImagesY(1);
        setSelectRandomImage(true);
        setInWorldSpace(true);
        setParticlesPerSec(0);
        setLowLife(element.getMinHp() / STEPS_PER_SECOND);
        setHighLife(element.getMaxHp() / STEPS_PER_SECOND);
        setStartColor(new ColorRGBA(element.getColor().getRed() / 255f,
                element.getColor().getGreen() / 255f, element.getColor().getBlue() / 255f, 1));
        setEndColor(getStartColor());
        setScale(element, 1);
        setRandomAngle(true);
        setRotateSpeed(EffectControl.randomSpinRate(effect.getSpriteSpinRateRange()));
        setGravity(0, element.getMass() * 25, 0);
        setParticleInfluencer(new DefaultParticleInfluencer() {
            @Override
            public void influenceParticle(Particle particle, EmitterShape shape) {
                particle.position.set(EffectControl.randomOriginOffset(effect)).multLocal(sizeFactor).addLocal(origin);
                float angle = FastMath.nextRandomFloat() * FastMath.TWO_PI;
                float horizontal = random(element.getMinSpeedXy(), element.getMaxSpeedXy()) * 1.25f;
                particle.velocity.set(-FastMath.sin(angle) * horizontal,
                        random(element.getMinSpeedYz(), element.getMaxSpeedYz()) * 1.25f,
                        FastMath.cos(angle) * horizontal).multLocal(speedFactor);
                particle.life = particle.startlife = FastMath.nextRandomInt(element.getMinHp(), element.getMaxHp()) / STEPS_PER_SECOND;
                var appearance = new Appearance(element, FastMath.nextRandomInt(0, getImagesX() - 1));
                appearances.put(particle, appearance);
                particle.imageIndex = appearance.frame;
            }
        });
    }

    /**
     * Scales the effect made from now on, the size of its elements and how far
     * from the point they start, for an effect whose data size doesn't fit the
     * point it is shown at
     *
     * @param sizeFactor the factor, 1 for the size in the data
     */
    public void setSizeFactor(float sizeFactor) {
        this.sizeFactor = sizeFactor;
        setScale(element, sizeFactor);
    }

    /**
     * Scales how fast the elements made from now on leave the point, so that
     * a scaled down effect also stays close to it
     *
     * @param speedFactor the factor, 1 for the speed in the data
     */
    public void setSpeedFactor(float speedFactor) {
        this.speedFactor = speedFactor;
    }

    private static float random(float min, float max) {
        return min + FastMath.nextRandomFloat() * (max - min);
    }

    /**
     * Called for each visible marker every time the model is drawn. Only the
     * frames that we take as DK II's drawings start an effect
     *
     * @param worldPosition where the marker is now
     */
    public void request(Vector3f worldPosition) {
        if (drawing) {
            generators.add(new Generator(worldPosition, FastMath.nextRandomInt(effect.getMinHp(), effect.getMaxHp())));
        }
    }

    /**
     * Keeps one effect going at a point that moves, such as a hand: the running
     * effect moves to the point, and a new one starts there when it has run
     * out
     *
     * @param worldPosition where the point is now
     */
    public void follow(Vector3f worldPosition) {
        if (generators.isEmpty()) {
            request(worldPosition);
        } else {
            generators.getLast().position.set(worldPosition);
        }
    }

    /**
     * Moves the effects on. Like in DK II (DKII.EXE 0x43B220), an effect makes
     * its elements once in each 50 ms step and not in each frame, before its
     * lifetime is decremented
     *
     * @param tpf the time since the last frame
     */
    public void advance(float tpf) {
        drawTime += tpf;

        // Half a millisecond of leeway, so that a steady 30 or 60 fps doesn't miss a frame by a rounding error
        drawing = drawTime >= DRAW_INTERVAL - 0.0005f;
        if (drawing) {
            drawTime = Math.max(0, drawTime - DRAW_INTERVAL) % DRAW_INTERVAL;
        }

        stepRemainder += tpf * STEPS_PER_SECOND;
        int steps = (int) stepRemainder;
        stepRemainder -= steps;
        if (steps == 0) {
            return;
        }
        for (var iterator = generators.iterator(); iterator.hasNext();) {
            Generator generator = iterator.next();
            if (generator.life > 0) {
                getWorldTransform().transformInverseVector(generator.position, origin);
                emitParticles(scaledCount(effect.getElementsPerTurn(), generationScale(tpf)));
            }
            generator.life -= steps;
            if (generator.life <= 0) {
                iterator.remove();
            }
        }
    }

    /** Generation quality rises with the measured frame rate. */
    static int generationScale(float tpf) {
        // Measure frame duration in integer milliseconds.
        int millis = (int) (tpf * 1000);
        int fps = 1000 / Math.max(1, millis);
        return Math.clamp(50 + fps * 205 / 14, 50, 255);
    }

    static int scaledCount(int count, int scale) {
        return count == 0 ? 0 : Math.max(1, count * scale / 255);
    }

    @Override
    protected void updateParticle(Particle particle, float tpf, Vector3f min, Vector3f max) {
        super.updateParticle(particle, tpf, min, max);
        Appearance appearance = appearances.get(particle);
        int step = (int) ((particle.startlife - particle.life) * STEPS_PER_SECOND + 0.0001f);
        if (step > appearance.step) {
            // Apply one integer recurrence per update, even when
            // multiple effect steps were skipped. Fade affects RGB, not alpha.
            int life = Math.max(1, Math.round(particle.life * STEPS_PER_SECOND));
            if (element.getFlags().contains(EffectElement.EffectElementFlag.FADE)
                    && life <= Math.max(appearance.red, Math.max(appearance.green, appearance.blue))) {
                appearance.red = appearance.red * (life - 1) / life;
                appearance.green = appearance.green * (life - 1) / life;
                appearance.blue = appearance.blue * (life - 1) / life;
            }
            appearance.step = step;
        }
        particle.color.set(appearance.red / 255f, appearance.green / 255f, appearance.blue / 255f, 1);

        particle.imageIndex = (appearance.frame + step) % getImagesX();
    }

    public void clear() {
        generators.clear();
        killAllParticles();
        appearances.clear();
    }
}
