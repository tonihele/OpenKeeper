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

import com.jme3.asset.AssetManager;
import com.jme3.asset.ModelKey;
import com.jme3.effect.ParticleEmitter;
import com.jme3.effect.ParticleMesh;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.AssetsConverter;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.map.*;
import toniarts.openkeeper.tools.convert.map.ArtResource.ArtResourceType;
import toniarts.openkeeper.utils.AssetUtils;
import toniarts.openkeeper.utils.Color;
import toniarts.openkeeper.utils.MapThumbnailGenerator;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.effect.procedural.ProceduralMeshFactory;
import toniarts.openkeeper.view.PlayerMapViewState;
import toniarts.openkeeper.view.lighting.LightConstants;
import toniarts.openkeeper.view.lighting.LightRules;
import toniarts.openkeeper.view.lighting.LightSource;

import java.io.File;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.*;
import java.util.Map.Entry;

/**
 * An effect & its elements, or a tree of effects & their elements. The logic is
 * quite here now, how the effects are chained and what they do, but:<br>
 * TODO
 * <ul>
 * <li>We probably need our own particle emitter, the stock wont probably do..
 * Just pass the Effect & EffectElement to our custom one and boom</li>
 * <li>Maybe cache the emitters?</li>
 * </ul>
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public class VisualEffect {

    private static final int CHOSEN_CREATURE_EFFECT_ID = 102;

    private static final Logger logger = System.getLogger(VisualEffect.class.getName());

    /**
     * Conversion from the file's mass unit (float32, 4096 = 1.0) to
     * tiles/s^2, derived from the effect clock (20 Hz) and the position vs.
     * velocity fixed-point precision difference (16x)
     */
    private static final float GRAVITY_FACTOR = 25f;

    private static final float EFFECT_TICK = 1f / 20f;
    private final Effect effect;
    private final boolean emitOverLifetime;
    // The emitters fed every effect tick, and how long the effect still emits
    private final List<ParticleEmitter> lifetimeEmitters = new ArrayList<>();
    private float lifetimeLeft;
    private boolean started;
    private float tickAccumulator;
    // Keyed by the spawned spatial (unique per instance), not the shared
    // EffectElement definition -- a burst spawns elementsPerTurn separate
    // instances of the same element id, which would otherwise collide as
    // map keys and orphan all but the last one (never cleaned up).
    private final Map<Spatial, EffectElement> effectElements;
    private final List<VisualEffect> effects;
    private final Node effectNode;
    private final IKwdFile kwdFile;
    private final AssetManager assetManager;
    private final EffectManagerState effectManagerState;
    private final short ownerId;
    private boolean infinite;
    private boolean generatingThroughoutLifetime;
    private int generationStepsRemaining;
    private double generationStepRemainder;
    private Spatial lightTarget;
    // Populated only for a MESH_COLLECTION effect:
    // one entry per part in the .kmf group, read once at load() and spawned
    // as debris regardless of the effect's own generation flags.
    private List<MeshCollectionPart> meshCollectionParts;
    private boolean deathEffectSpawned;
    private boolean removed;
    // An effect without art of its own flies all the same (0x434E80): where it
    // is now, seen from its node, and how fast it goes
    private final Vector3f origin = new Vector3f();
    private final Vector3f velocity = new Vector3f();
    private boolean flying;
    private boolean spent;
    private float flightTime;

    private record MeshCollectionPart(String name, Vector3f offset) {
    }

    public VisualEffect(EffectManagerState effectManagerState, Node node, Effect effect) {
        this(effectManagerState, node, null, effect, false, Player.NEUTRAL_PLAYER_ID);
    }

    public VisualEffect(EffectManagerState effectManagerState, Node node, Vector3f location, Effect effect, boolean infinite) {
        this(effectManagerState, node, location, effect, infinite, Player.NEUTRAL_PLAYER_ID);
    }

    /**
     * @param ownerId the player the effect belongs to, used for the colour of
     * {@code PLAYER_COLOURED} effect lights; {@code null} if none (the
     * light then takes the fallback player colour)
     */
    public VisualEffect(EffectManagerState effectManagerState, Node node, Vector3f location, Effect effect, boolean infinite, short ownerId) {
        this(effectManagerState, node, location, effect, infinite, ownerId, false);
    }

    /**
     * @param emitOverLifetime emit the particle elements every effect tick
     * ({@link #EFFECT_TICK}) while the effect's hp lasts, instead of a single
     * burst. Only for the sprite particle elements.
     */
    public VisualEffect(EffectManagerState effectManagerState, Node node, Vector3f location, Effect effect, boolean infinite,
            short ownerId, boolean emitOverLifetime) {
        this.effect = effect;
        this.emitOverLifetime = emitOverLifetime;
        this.kwdFile = effectManagerState.getKwdFile();
        this.assetManager = effectManagerState.getAssetManger();
        this.effectManagerState = effectManagerState;
        this.infinite = infinite;
        this.ownerId = ownerId;

        // Create the lists
        if (effect.getFlags().contains(Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS)) {
            effects = new ArrayList<>();
            effectElements = HashMap.newHashMap(effect.getGenerateIds().size());
        } else {
            effects = new ArrayList<>(effect.getGenerateIds().size());
            effectElements = Collections.emptyMap();
        }

        // Attach to scene graph
        effectNode = new Node(effect.getName());
        if (location != null) {
            effectNode.setLocalTranslation(location);
        }
        node.attachChild(effectNode); // We need to attach before emiting, it doesn't work otherwise

        // Load the effect
        load();
    }

    private void load() {
        ArtResource resource = effect.getArtResource();

        Spatial model = new Node();
        if (resource != null) {
            model = createEffectModel(resource);
            model.addControl(createEffectControl());
            effectNode.attachChild(model);

            if (resource.getType() == ArtResourceType.MESH_COLLECTION) {
                meshCollectionParts = loadMeshCollectionParts(resource);
            }
        } else {
            // Off the way it faces and upwards, at a speed within its limits (0x4347E0)
            origin.zero();
            velocity.set(0, effect.getMinSpeedYz() + FastMath.nextRandomFloat() * (effect.getMaxSpeedYz() - effect.getMinSpeedYz()),
                    effect.getMinSpeedXy() + FastMath.nextRandomFloat() * (effect.getMaxSpeedXy() - effect.getMinSpeedXy()));
            flying = effect.getMass() != 0 || velocity.lengthSquared() != 0;
            spent = false;
            flightTime = 0;
        }

        // The first batch comes on the next update
        lifetimeEmitters.clear();
        lifetimeLeft = emitOverLifetime ? effect.getMaxHp() * EFFECT_TICK : 0;
        if (emitOverLifetime && !started) {
            // Every instance is loaded at the same moment and would restart in lockstep forever. Cut the first
            // cycle short by a random amount so they end up at different points of their cycle (the original's
            // slabs drift apart through its random element lifetimes)
            lifetimeLeft *= 0.1f + 0.9f * FastMath.nextRandomFloat();
        }
        started = true;
        tickAccumulator = EFFECT_TICK;

        // Light
        lightTarget = model;
        applyEffectLight(effect.getLight());
        // Elements/effects
        generateChildren();

        // A MESH_COLLECTION's parts break off regardless of the effect's own
        // generation flags
        if (meshCollectionParts != null) {
            generateMeshCollectionParts();
        }

        // The next effect is chaining the effects, they'll start immediately, as in DK II (0x440350)
        if (effect.getNextEffectId() != 0) {
            addEffect(effect.getNextEffectId(), null);
        }
    }

    private Spatial createEffectModel(ArtResource resource) {
        Spatial model = new Node();
        switch (resource.getType()) {
            case MESH:
            case ANIMATING_MESH:
                model = AssetUtils.loadModel(assetManager, resource.getName(), resource);
                break;

            case PROCEDURAL_MESH:
                model = ProceduralMeshFactory.create(resource, assetManager);
                break;

            case MESH_COLLECTION:
                // The group's own art is never rendered - only the parts
                // spawned by generateMeshCollectionParts() are
                break;

            case ALPHA:
            case ADDITIVE_ALPHA:
            case SPRITE:
                EffectGeometry g = new EffectGeometry("effect", resource.getFlags().contains(ArtResource.ArtResourceFlag.FLAT));
                g.setFrames(AssetUtils.getAnimationFrameCount(resource, assetManager));
                g.setLooping(!resource.getFlags().contains(ArtResource.ArtResourceFlag.DOESNT_LOOP));
                g.setSelectRandomImage(resource.getFlags().contains(ArtResource.ArtResourceFlag.RANDOM_START_FRAME));

                Material material = AssetUtils.createParticleMaterial(resource, assetManager);
                g.setMaterial(material);
                if (resource.getFlags().contains(ArtResource.ArtResourceFlag.PLAYER_COLOURED)) {
                    java.awt.Color color = getPlayerColor(ownerId, System.nanoTime() / 1_000_000);
                    ((EffectMesh) g.getMesh()).setColor(new ColorRGBA().setAsSrgb(color.getRed() / 255f,
                            color.getGreen() / 255f, color.getBlue() / 255f, 1f));
                }
                if (!resource.getFlags().contains(ArtResource.ArtResourceFlag.FLAT)) {
                    g.addControl(new com.jme3.scene.control.BillboardControl());
                }

                ((Node) model).attachChild(g);
                break;

            default:
                logger.log(Level.WARNING, "Not supported effect type {0}", resource.getType());
        }

        applyMeshScale(model, resource);
        if (resource.getType() == ArtResourceType.ANIMATING_MESH) {
            Number fps = resource.getData(ArtResource.KEY_FPS);
            // KmfModelLoader bakes the pose tracks at 30 frames per second.
            float speed = fps != null && fps.floatValue() > 0f ? fps.floatValue() / 30f : 1f;
            EffectEmitter.startAnimation(model, speed);
        }
        return model;
    }

    private void applyMeshScale(Spatial model, ArtResource resource) {
        if (resource.getType() == ArtResourceType.MESH) {
            model.setLocalScale(resource.getData(ArtResource.KEY_SCALE));
        }
    }

    private EffectControl createEffectControl() {
        return new EffectControl(effect) {

            @Override
            public void onDie(Vector3f location) {
                if (effect.getDeathEffectId() != 0) {
                    VisualEffect.this.addEffect(effect.getDeathEffectId(), location);
                }
            }

            @Override
            public void onHit(Vector3f location) {
                handleEffectHit(location);
            }
        };
    }

    /**
     * What an effect leaves where it touches the ground goes by the ground:
     * lava, water or anything else (0x446C70)
     *
     * @param location where it touched, seen from the effect's node
     */
    private void handleEffectHit(Vector3f location) {
        int effectId = effect.getHitSolidEffectId();
        Terrain terrain = getTerrain(effectNode.localToWorld(location, null));
        if (terrain != null && terrain.getFlags().contains(Terrain.TerrainFlag.LAVA)) {
            effectId = effect.getHitLavaEffectId();
        } else if (terrain != null && terrain.getFlags().contains(Terrain.TerrainFlag.WATER)) {
            effectId = effect.getHitWaterEffectId();
        }
        addEffect(effectId, location.clone());
    }

    private Terrain getTerrain(Vector3f worldLocation) {
        PlayerMapViewState mapViewState = effectManagerState.getPlayerMapViewState();
        IMapTileInformation tile = mapViewState == null ? null
                : mapViewState.getMapInformation().getMapData().getTile(WorldUtils.vectorToPoint(worldLocation));
        return tile == null ? null : kwdFile.getTerrain(tile.getTerrainId());
    }

    /**
     * Moves an effect without art of its own by its speed, mass and air
     * friction, the way its art would move. The side of a solid tile stops
     * it and the ground throws it back up (0x4476E0, 0x446C70). An effect
     * that dies when it hits something makes no more elements from then on,
     * and comes to rest when the last of them is gone
     */
    private void fly(float tpf) {
        if (!flying || tpf <= 0 || spent && effectElements.isEmpty()) {
            return;
        }

        // In effect ticks however long the frame took, a long step would go deep into the ground
        for (flightTime += tpf; flightTime >= EFFECT_TICK; flightTime -= EFFECT_TICK) {
            flyTick();
        }

        // The light goes with it
        LightRules lightRules = getLightRules();
        if (lightRules != null && lightRules.getThingLight(this) != null) {
            lightRules.updateThingLightPosition(this, effectNode.localToWorld(origin, null),
                    LightConstants.toJmeOffset(effect.getLight().getmKPos()));
        }
    }

    private void flyTick() {
        velocity.y -= effect.getMass() * GRAVITY_FACTOR * EFFECT_TICK;
        velocity.multLocal(1f - 16f * effect.getAirFriction());
        boolean dies = effect.getFlags().contains(Effect.EffectFlag.DIE_WHEN_HIT_SOLID);
        Vector3f from = effectNode.localToWorld(origin, null);
        Vector3f step = velocity.mult(EFFECT_TICK);
        Vector3f to = effectNode.localToWorld(origin.add(step.x, 0, step.z), null);
        Terrain ahead = WorldUtils.vectorToPoint(to).equals(WorldUtils.vectorToPoint(from)) ? null : getTerrain(to);
        if (ahead != null && ahead.getFlags().contains(Terrain.TerrainFlag.SOLID)) {
            addEffect(effect.getHitSolidEffectId(), origin.clone());
            velocity.set(0, dies ? 0 : velocity.y, 0);
            step.set(velocity).multLocal(EFFECT_TICK);
        }
        origin.addLocal(step);
        float below = WorldUtils.FLOOR_HEIGHT - from.y - step.y;
        boolean landed = from.y >= WorldUtils.FLOOR_HEIGHT && below > 0;
        if (landed) {
            origin.y += below;
            handleEffectHit(origin);
            origin.y += below * effect.getElasticity();
            velocity.multLocal(effect.getElasticity(), -effect.getElasticity(), effect.getElasticity());
        }
        if (dies && (landed || ahead != null && velocity.lengthSquared() == 0)) {
            spent = true;
            generationStepsRemaining = 0;
            lifetimeLeft = 0;
        }
    }

    /**
     * One call per id: loadElement() already builds an emitter sized for
     * elementsPerTurn instances (ParticleEmitter's particle pool, or
     * EffectEmitter.emitAllParticles()'s own internal loop) - looping
     * elementsPerTurn times here too would square the count. For CUBE_GEN,
     * each of those instances rolls its own spot in the annulus/height band
     * (EffectEmitter.spawnOne() / EmitterCubeGenShape), so the container
     * itself stays at the effect's own origin instead of every instance in
     * the burst stacking on one shared random point.
     */
    private void generateChildren() {
        if (effect.getFlags().contains(Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS)) {
            boolean cubeGen = effect.getGenerationType() == Effect.GenerationType.CUBE_GEN;
            for (Integer id : effect.getGenerateIds()) {
                addEffectElement(id, cubeGen ? null : randomGenerationOffset());
            }
        } else if (effect.getFlags().contains(Effect.EffectFlag.GENERATE_EFFECTS)) {
            // Each flies off its own way: any way from the four slot type (0x439100), and
            // within the spread around the way its maker faces from the others (0x435720)
            float spread = effect.getGenerationType() == Effect.GenerationType.TEST_3 ? FastMath.TWO_PI
                    : effect.getDirectionalSpread() * FastMath.TWO_PI / 256;
            float floorHeight = WorldUtils.FLOOR_HEIGHT - effectNode.getWorldTranslation().y;
            for (Integer id : effect.getGenerateIds()) {
                Vector3f offset = randomGenerationOffset();
                if (id != 0) {
                    offset.y = EffectControl.getStartHeight(offset.y, floorHeight, kwdFile.getEffect(id).getElasticity());
                }
                VisualEffect generated = addEffect(id, offset);
                if (generated != null && generated.flying) {
                    generated.effectNode.rotate(0, (FastMath.nextRandomFloat() - 0.5f) * spread, 0);
                }
            }
        }
    }

    /**
     * A random offset within the effect's spawn annulus/height band
     * ({@code innerOriginRange}/{@code outerOriginRange},
     * {@code lowerHeightLimit}/{@code upperHeightLimit}), used to spread
     * generated elements/effects around the emission point instead of
     * stacking them all at the same spot.
     */
    private Vector3f randomGenerationOffset() {
        return EffectControl.randomOriginOffset(effect);
    }

    private VisualEffect addEffect(Integer id, Vector3f location) {
        if (id.equals(0)) {
            return null;
        }

        VisualEffect visualEffect = new VisualEffect(effectManagerState, effectNode, location, kwdFile.getEffect(id), false, ownerId);
        effects.add(visualEffect);
        effectNode.attachChild(visualEffect.effectNode);
        if (generatingThroughoutLifetime) {
            visualEffect.generateThroughoutLifetime();
        }
        return visualEffect;
    }

    private void addEffectElement(Integer id, Vector3f location) {
        if (id.equals(0)) {
            return;
        }

        EffectElement effectElement = kwdFile.getEffectElement(id);
        Spatial emitter = loadElement(effectElement);
        if (emitter != null) {
            if (location != null) {
                emitter.setLocalTranslation(location);
            }
            effectElements.put(emitter, effectElement);
            effectNode.attachChild(emitter);
            if (emitter instanceof ParticleEmitter particleEmitter) {
                if (emitOverLifetime) {
                    lifetimeEmitters.add(particleEmitter);
                } else {
                    particleEmitter.emitAllParticles();
                }
            } else if (emitter instanceof EffectEmitter effectEmitter) {
                effectEmitter.emitAllParticles();
            }
        }

        // The next effect is chaining the effects, they'll start immediately
        if (effectElement.getNextEffectId() != 0) {
            addEffect(effectElement.getNextEffectId(), null);
        }
    }

    private Spatial loadElement(EffectElement element) {
        ArtResource resource = element.getArtResource();

        if (effect.getGenerationType() == Effect.GenerationType.NONE || resource == null) {
            return null;
        }

        switch (resource.getType()) {
            case ALPHA:
            case ADDITIVE_ALPHA:
            case SPRITE:
                return createParticleElement(element, resource);

            case MESH:
            case ANIMATING_MESH:
            case PROCEDURAL_MESH:
                return createMeshElement(element, resource);

            default:
                logger.log(Level.WARNING, "Not supported effect element type {0}", resource.getType());
        }

        return null;
    }

    private ParticleEmitter createParticleElement(EffectElement element, ArtResource resource) {
        if (effect.getEffectId() == CHOSEN_CREATURE_EFFECT_ID) {
            ParticleEmitter emitter = new ChosenCreatureEmitter(effect, element);
            emitter.setMaterial(AssetUtils.createParticleMaterial(resource, assetManager));
            emitter.setImagesX(AssetUtils.getAnimationFrameCount(resource, assetManager));
            emitter.setImagesY(1);
            emitter.setSelectRandomImage(resource.getFlags().contains(ArtResource.ArtResourceFlag.RANDOM_START_FRAME));
            return emitter;
        }
        // Over the lifetime, the pool has to hold everything emitted while the first one is still alive
        int poolSize = emitOverLifetime ? effect.getElementsPerTurn() * (element.getMaxHp() + 1) : effect.getElementsPerTurn();
        EffectParticleEmitter emitter = new EffectParticleEmitter(element.getName(),
                ParticleMesh.Type.Triangle,
                poolSize,
                element.getAirFriction(),
                element.getElasticity(),
                element.getFlags().contains(EffectElement.EffectElementFlag.DIRECTIONAL_FRICTION),
                effect.getWhirlpoolRate());
        if (effect.getGenerationType() == Effect.GenerationType.CUBE_GEN) {
            // Scatter each particle's spawn point across the annulus/
            // height band instead of jME3's default emission point
            emitter.setShape(new EmitterCubeGenShape(effect, origin));
        }
        emitter.setDieWhenHitSolid(element.getFlags().contains(EffectElement.EffectElementFlag.DIE_WHEN_HIT_SOLID));
        configureParticleEmissionRate(emitter, element);

        Material material = AssetUtils.createParticleMaterial(resource, assetManager);
        emitter.setMaterial(material);
        emitter.setImagesX(AssetUtils.getAnimationFrameCount(resource, assetManager));
        emitter.setImagesY(1);
        emitter.setSelectRandomImage(resource.getFlags().contains(ArtResource.ArtResourceFlag.RANDOM_START_FRAME));
        if (resource.getFlags().contains(ArtResource.ArtResourceFlag.ANIMATING_TEXTURE) && !emitter.isSelectRandomImage()) {
            emitter.setAnimation(resource.getData(ArtResource.KEY_FRAMES).intValue(),
                    !resource.getFlags().contains(ArtResource.ArtResourceFlag.DOESNT_LOOP));
        }
        emitter.setInWorldSpace(false);

        applyParticleColor(emitter, element);
        //
        // Every particle draws its own independent velocity sample from the
        // full minSpeedXy/maxSpeedXy/minSpeedYz/maxSpeedYz range, instead of
        // jME3's default of sharing one vector across the whole burst and
        // only lightly varying it (see EffectParticleInfluencer).
        emitter.setParticleInfluencer(new EffectParticleInfluencer(element,
                flying && effect.getFlags().contains(Effect.EffectFlag.PASS_ON_VELOCITY) ? velocity : null));
        //
        emitter.setScale(element);
        //
        boolean flat = resource.getFlags().contains(ArtResource.ArtResourceFlag.FLAT);
        if (flat) {
            // Lies flat on the floor (e.g. a decal/splat) instead of the
            // default camera-facing billboard - takes priority over
            // ROTATE_TO_MOVEMENT_DIRECTION, since jME3's ParticleTriMesh
            // checks facingVelocity before faceNormal and would otherwise
            // silently ignore the latter.
            emitter.setFaceNormal(new Vector3f(0, 1, 0));
        }
        emitter.setFacingVelocity(!flat && element.getFlags().contains(EffectElement.EffectElementFlag.ROTATE_TO_MOVEMENT_DIRECTION));
        //
        emitter.setRandomAngle(true);
        emitter.setRotateSpeed(Math.abs(EffectControl.randomSpinRate(effect.getSpriteSpinRateRange())));
        emitter.setGravity(0, element.getMass() * GRAVITY_FACTOR, 0);
        emitter.setLowLife(element.getMinHp() / 20f);
        emitter.setHighLife(element.getMaxHp() / 20f);

        return emitter;
    }

    private void configureParticleEmissionRate(ParticleEmitter emitter, EffectElement element) {
        if (emitOverLifetime) {
            // Fed by hand every effect tick, see update()
            emitter.setParticlesPerSec(0);
        } else if (element.getDeathElementId() == element.getEffectElementId() && element.getMaxHp() > 0) {
            // keep the pool topped up forever via
            // jME3's own continuous emission instead of a single burst that
            // fades away for good.
            float avgLifeSeconds = (element.getMinHp() + element.getMaxHp()) / 2f / 20f;
            emitter.setParticlesPerSec(effect.getElementsPerTurn() / avgLifeSeconds);
        } else {
            emitter.setParticlesPerSec(0);
        }
    }

    private void applyParticleColor(ParticleEmitter emitter, EffectElement element) {
        ColorRGBA rgb = getElementColor(element);
        boolean lit = isLit(element.getArtResource());
        ColorRGBA color = lit ? rgb : new ColorRGBA().setAsSrgb(rgb.r, rgb.g, rgb.b, rgb.a);
        emitter.setStartColor(color);
        emitter.setEndColor(color);
        if (lit) {
            // Until the light around it is known, see lightElements()
            ((EffectParticleEmitter) emitter).setLight(ColorRGBA.White);
        }
        if (!element.getFlags().contains(EffectElement.EffectElementFlag.FADE)) {
            return;
        }

        // DK II fades the colour channels to black at the end of the life
        // (0x4364dd..0x436566), and the alpha only by the fade percentage
        EffectParticleEmitter effectEmitter = (EffectParticleEmitter) emitter;
        effectEmitter.setColorFade(new ParticleColorFade(rgb, true, !lit));
        effectEmitter.setAlphaFade(element.getFadePercentage());
    }

    /**
     * Neutral player-coloured sprites sample the shared seven-colour cycle at
     * creation. Keep the resulting tint on that sprite for its whole lifetime.
     * The colours themselves come from the converted game palette.
     */
    static java.awt.Color getPlayerColor(short ownerId, long milliseconds) {
        short colour = colorOwnerId(ownerId, milliseconds);
        // Neutral's cycle includes white, rather than its blue-grey map tint.
        if (ownerId == Player.NEUTRAL_PLAYER_ID && colour == Player.NEUTRAL_PLAYER_ID) {
            return java.awt.Color.WHITE;
        }
        return MapThumbnailGenerator.getPlayerColor(colour);
    }

    static short colorOwnerId(short ownerId, long milliseconds) {
        if (ownerId != Player.NEUTRAL_PLAYER_ID) {
            return ownerId;
        }
        return (short) (1 + Math.floorMod(Math.floorDiv(milliseconds, 100), 7));
    }

    /**
     * An element whose art resource is flagged PLAYER_COLOURED is authored
     * with its own color zeroed out (0,0,0) and takes its actual color from
     * the owning player instead - this is how e.g. the claim/tag burst ends
     * up tinted with the keeper's color
     */
    private ColorRGBA getElementColor(EffectElement element) {
        if (element.getArtResource().getFlags().contains(ArtResource.ArtResourceFlag.PLAYER_COLOURED)) {
            java.awt.Color playerColor = getPlayerColor(ownerId, System.nanoTime() / 1_000_000);
            return new ColorRGBA(playerColor.getRed() / 255f, playerColor.getGreen() / 255f,
                    playerColor.getBlue() / 255f, playerColor.getAlpha() / 255f);
        }

        // Native initialization copies the authored bytes, without normalizing
        // the largest channel to white (0x43639b..0x4363b4). A sprite is always white.
        if (element.getArtResource().getType() == ArtResourceType.SPRITE) {
            return new ColorRGBA(1f, 1f, 1f, 1f);
        }
        Color color = element.getColor();
        return new ColorRGBA(color.getRed() / 255f, color.getGreen() / 255f, color.getBlue() / 255f, 1f);
    }

    /**
     * Most of the alpha elements have a dark colour of their own, like rock chips
     * and feathers, and get their brightness from the light around them. The
     * additive ones glow by themselves.
     */
    static boolean isLit(ArtResource resource) {
        return resource.getType() == ArtResourceType.ALPHA
                && !resource.getFlags().contains(ArtResource.ArtResourceFlag.PLAYER_COLOURED);
    }

    private EffectEmitter createMeshElement(EffectElement element, ArtResource resource) {
        EffectEmitter emitter = newEffectEmitter(element);

        Node model;
        if (resource.getType() == ArtResourceType.PROCEDURAL_MESH) {
            model = ProceduralMeshFactory.create(resource, assetManager);
        } else {
            model = (Node) AssetUtils.loadModel(assetManager, resource.getName(), resource);
        }

        applyMeshScale(model, resource);
        emitter.setSpatial(model);
        return emitter;
    }

    private EffectEmitter newEffectEmitter(EffectElement element) {
        return new EffectEmitter(element, effect) {

            @Override
            public void onDeath(Vector3f location) {
                if (element.getDeathElementId() != 0) {
                    VisualEffect.this.addEffectElement(element.getDeathElementId(), location);
                }
            }

            @Override
            public void onHit(Vector3f location) {
                handleElementHit(element, location);
            }
        };
    }

    /**
     * Reads the {@code .kmf} group's part list - name and baked offset per
     * part - from the pre-converted group asset
     * The group's own art is never rendered; only these parts are.
     */
    private List<MeshCollectionPart> loadMeshCollectionParts(ArtResource resource) {
        // Not through AssetUtils.loadModel(), it sets every part back to the middle
        Spatial group = assetManager.loadModel(new ModelKey(AssetUtils.getCanonicalAssetKey(
                AssetsConverter.MODELS_FOLDER + File.separator + resource.getName() + ".j3o")));
        List<MeshCollectionPart> parts = new ArrayList<>();

        // The parts are not right below the model's root, the converted group has a node of its own there
        group.depthFirstTraversal(child -> {
            String partName = child.getUserData(KmfModelLoader.GROUP_PART_NAME);
            if (partName != null) {
                parts.add(new MeshCollectionPart(partName, child.getLocalTranslation().clone()));
            }
        });
        return parts;
    }

    /**
     * Spawns one debris element per part in the group, all sharing the
     * effect's first generation id
     */
    private void generateMeshCollectionParts() {
        List<Integer> generateIds = effect.getGenerateIds();
        if (generateIds.isEmpty()) {
            logger.log(Level.WARNING, "Mesh collection effect {0} has no generation id for its parts", effect.getName());
            return;
        }

        EffectElement effectElement = kwdFile.getEffectElement(generateIds.get(0));
        for (MeshCollectionPart part : meshCollectionParts) {
            EffectEmitter emitter = createMeshCollectionPartElement(effectElement, part);
            emitter.setLocalTranslation(part.offset());
            effectElements.put(emitter, effectElement);
            effectNode.attachChild(emitter);
            emitter.emitOne();
        }
    }

    private EffectEmitter createMeshCollectionPartElement(EffectElement element, MeshCollectionPart part) {
        EffectEmitter emitter = newEffectEmitter(element);

        // The part's mesh replaces whatever art the (typically art-less)
        // debris element would otherwise have, forced to its exported scale
        // rather than the element's own min/max scale roll.
        Spatial model = AssetUtils.loadModel(assetManager, part.name(), null);
        model.setLocalScale(1f);
        emitter.setSpatial(model);
        return emitter;
    }

    private void handleElementHit(EffectElement element, Vector3f location) {
        PlayerMapViewState mapViewState = effectManagerState.getPlayerMapViewState();
        if (mapViewState == null) {
            return;
        }
        IMapTileInformation tile = mapViewState.getMapInformation().getMapData().getTile(WorldUtils.vectorToPoint(location));
        if (tile == null) {
            logger.log(Level.WARNING, "Effect hit error");
            return;
        }

        Terrain terrain = kwdFile.getTerrain(tile.getTerrainId());
        if (terrain.getFlags().contains(Terrain.TerrainFlag.LAVA)
                && element.getHitLavaElementId() != 0) {
            addEffectElement(element.getHitLavaElementId(), location);
        } else if (terrain.getFlags().contains(Terrain.TerrainFlag.WATER)
                && element.getHitWaterElementId() != 0) {
            addEffectElement(element.getHitWaterElementId(), location);
        } else if (element.getHitSolidElementId() != 0) {
            // && tile.getTerrain().getFlags().contains(Terrain.TerrainFlag.SOLID)) {
            if (element.getFlags().contains(EffectElement.EffectElementFlag.DIE_WHEN_HIT_SOLID)) {
                if (element.getDeathElementId() != 0) {
                    addEffectElement(element.getDeathElementId(), location);
                }
            } else {
                addEffectElement(element.getHitSolidElementId(), location);
            }
        }
        removeEffect();
    }

    /**
     * The thing-light formula, applied to this effect
     * (owner = the effect itself). It fades as the effect's flags say (0x4347E0),
     * which a light that pulses does not (0x43A2E0).
     * {@code PLAYER_COLOURED} lights take the colour of the effect's owner.
     */
    private void applyEffectLight(Light effectLight) {
        LightRules lightRules = getLightRules();
        if (lightRules == null) {
            return;
        }
        if (!LightConstants.isLightEnabled(effectLight)) {
            lightRules.removeThingLight(this);
            return;
        }
        LightSource light = lightRules.addThingLight(this, effectNode.getWorldTranslation(), effectLight, ownerId,
                LightConstants.EFFECT_LIGHT_INTENSITY, LightConstants.OBJECT_LIGHTS_PULSE);
        light.setEffectLight(true);
        if (effect.getFadeDuration() <= 0 || effectLight.getFlags().contains(Light.LightFlag.PULSE)) {
            return;
        }
        if (effect.getFlags().contains(Effect.EffectFlag.FADE_IN)) {
            light.startFade(LightSource.FadeKind.IN, effect.getFadeDuration());
        } else if (effect.getFlags().contains(Effect.EffectFlag.FADE_OUT)) {
            light.startFade(LightSource.FadeKind.OUT, effect.getFadeDuration());
        } else if (effect.getFlags().contains(Effect.EffectFlag.FADE_IN_OUT)) {
            light.startFade(LightSource.FadeKind.FLASH, effect.getFadeDuration());
        }
    }

    private LightRules getLightRules() {
        return effectManagerState.getLightRules();
    }

    /**
     * Emit the elements each effect tick for the effect's authored lifetime.
     * Portal build-up needs a sustained emitter instead of the legacy one-shot burst.
     * The effects this one generates, chains to or dies into do the same, each
     * for its own lifetime, and the death effect comes when that is over. DK II
     * runs every effect's generator on each of its turns while its hp lasts
     * (0x434E80).
     */
    public void generateThroughoutLifetime() {
        generatingThroughoutLifetime = true;
        generationStepsRemaining = FastMath.nextRandomInt(effect.getMinHp(), effect.getMaxHp());
        generationStepRemainder = 0;
        for (Entry<Spatial, EffectElement> entry : effectElements.entrySet()) {
            if (entry.getKey() instanceof ParticleEmitter emitter) {
                int perTick = effect.getElementsPerTurn();
                int liveTicks = Math.min(effect.getMaxHp(), entry.getValue().getMaxHp()) + 1;
                emitter.setNumParticles(Math.max(perTick, perTick * liveTicks));
                emitter.setParticlesPerSec(0);
            } else if (entry.getKey() instanceof EffectEmitter emitter && !isOneTick(entry.getValue())) {
                emitter.killAllParticles();
            }
        }
        // The meshes start at once, the particles on the first tick
        if (!isTurnSkipped()) {
            emitElements(false, true);
        }
        // A mesh of one tick is there on every tick, the intact plug of the dungeon heart is one. The same one
        // stays, a new one would be drawn without light in its first frame
        oneTickMeshes().forEach(emitter -> prolong(emitter, generationStepsRemaining * EFFECT_TICK));
        if (isEffectGenerator()) {
            // Its effects come over the turns, only the next one of the chain is there from the start
            effects.forEach(VisualEffect::removeEffect);
            effects.clear();
            addEffect(effect.getNextEffectId(), null);
        } else {
            effects.forEach(VisualEffect::generateThroughoutLifetime);
        }
    }

    /**
     * A mesh of one tick is only made once. Made anew on every tick, each would
     * be drawn without light in its first frame.
     */
    private static boolean isOneTick(EffectElement element) {
        return element.getMaxHp() <= 1;
    }

    /**
     * An effect that makes other effects on every turn of its life, like the
     * fireworks of the Casino. One of a single turn has made them all already.
     */
    private boolean isEffectGenerator() {
        return effect.getFlags().contains(Effect.EffectFlag.GENERATE_EFFECTS)
                && effect.getGenerationType() == Effect.GenerationType.CUBE_GEN && effect.getMinHp() > 1;
    }

    /**
     * One turn of the generator of an effect that makes other effects. Every
     * one comes elementsPerTurn times, with a random distribution it is that
     * many in total and each is picked at random (0x4386F0).
     */
    private void emitEffects() {
        List<Integer> ids = effect.getGenerateIds();
        if (ids.isEmpty()) {
            return;
        }
        for (int i = 0; i < effect.getElementsPerTurn(); i++) {
            if (effect.getFlags().contains(Effect.EffectFlag.RANDOM_DISTRIBUTION)) {
                addEffect(ids.get(FastMath.nextRandomInt(0, ids.size() - 1)), randomGenerationOffset());
            } else {
                ids.forEach(id -> addEffect(id, randomGenerationOffset()));
            }
        }
    }

    /**
     * One turn of the generator of an effect that makes elements, by the same
     * rule as {@link #emitEffects()}
     *
     * @param particles emit the particle elements
     * @param meshes emit the mesh elements
     */
    private void emitElements(boolean particles, boolean meshes) {
        List<Entry<Spatial, EffectElement>> elements = new ArrayList<>(effectElements.entrySet());
        if (elements.isEmpty()) {
            return;
        }
        if (effect.getFlags().contains(Effect.EffectFlag.RANDOM_DISTRIBUTION)) {
            for (int i = 0; i < effect.getElementsPerTurn(); i++) {
                emit(elements.get(FastMath.nextRandomInt(0, elements.size() - 1)), 1, particles, meshes);
            }
        } else {
            elements.forEach(element -> emit(element, effect.getElementsPerTurn(), particles, meshes));
        }
    }

    private static void emit(Entry<Spatial, EffectElement> element, int count, boolean particles, boolean meshes) {
        if (particles && element.getKey() instanceof ParticleEmitter emitter) {
            emitter.emitParticles(count);
        } else if (meshes && element.getKey() instanceof EffectEmitter emitter && !isOneTick(element.getValue())) {
            emitter.emitParticles(count);
        }
    }

    private boolean isTurnSkipped() {
        return effect.getGenerationType() == Effect.GenerationType.CUBE_GEN
                && FastMath.nextRandomInt(0, effect.getGenerateRandomness()) != 0;
    }

    private List<EffectEmitter> oneTickMeshes() {
        List<EffectEmitter> emitters = new ArrayList<>();
        for (Entry<Spatial, EffectElement> entry : effectElements.entrySet()) {
            if (entry.getKey() instanceof EffectEmitter emitter && isOneTick(entry.getValue())) {
                emitters.add(emitter);
            }
        }
        return emitters;
    }

    private static void prolong(Node node, float seconds) {
        node.depthFirstTraversal(spatial -> {
            EffectElementControl control = spatial.getControl(EffectElementControl.class);
            if (control != null) {
                control.prolong(seconds);
            }
        });
    }

    /**
     * Regular style update, but also signals whether this effect has come to an
     * end
     *
     * @param tpf the update time
     * @return true if the effect is still valid, false if the effect has died
     */
    public boolean update(float tpf) {
        if (removed) {
            return false;
        }
        fly(tpf);
        if (generationStepsRemaining > 0) {
            generationStepRemainder += tpf;
            int steps = (int) ((generationStepRemainder + 1e-7) / 0.05);
            if (steps > 0) {
                generationStepRemainder -= steps * 0.05;
                generationStepsRemaining -= steps;
                // Native CBridge advances life by elapsed 50 ms steps, but CUBE_GEN
                // emits one packet per update call, including when that call catches up.
                // It skips calls at random, only one in generateRandomness + 1 emits (0x4386F0).
                if (!isTurnSkipped()) {
                    emitElements(true, generationStepsRemaining > 0);
                    if (isEffectGenerator()) {
                        emitEffects();
                    }
                }
                if (generationStepsRemaining <= 0) {
                    // Gone in the frame the next effect shows up
                    oneTickMeshes().forEach(EffectEmitter::killAllParticles);
                }
            }
        }
        updateCircularPath(tpf);

        // Lighting: bind the effect model to the vertex light every frame -- nearby lights flicker/pulse even though effectNode's
        // own position is set once at construction and never moves.
        LightRules lightRules = getLightRules();
        if (lightRules != null && lightTarget != null && lightRules.getThingLight(this) != null) {
            AssetUtils.applyVertexLight(assetManager, lightTarget, lightRules, false);
        }
        lightElements(lightRules);

        // Update the child effects
        effects.removeIf(visualEffect -> !visualEffect.update(tpf));

        emitLifetimeElements(tpf);

        // Check the elements
        spawnDeathElements(updateElements());

        // If the whole effect has died, create the death effect
        boolean dead = generatingThroughoutLifetime ? generationStepsRemaining <= 0 : effectElements.isEmpty();
        if (effect.getFlags().contains(Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS) && dead
                && effect.getDeathEffectId() != 0 && !deathEffectSpawned) {
            deathEffectSpawned = true;
            if (kwdFile.getEffect(effect.getDeathEffectId()) == effect) {
                // Dies into itself (e.g. "3dfe lightbeam light"), i.e. it just loops. Nesting a copy each time
                // would grow the scene graph by a level per cycle until it overflows the stack, so restart instead.
                infinite = true;
            } else {
                addEffect(effect.getDeathEffectId(), flying ? origin.clone() : null);
                if (generatingThroughoutLifetime) {
                    // It starts at the end of this one's life, not at the start of a frame that may be a slow
                    // one, like the first of a level. Its meshes get the time of the whole frame after this
                    VisualEffect deathEffect = effects.getLast();
                    float left = (float) (generationStepRemainder - generationStepsRemaining * 0.05);
                    deathEffect.update(left);
                    prolong(deathEffect.effectNode, tpf - left);
                }
            }
        }

        return handleEffectCompletion();
    }

    /**
     * Lights the spawned mesh elements (dig rock / gold debris...). They move
     * on their own, so each one is vertex lit; they need no thing light of their own to be lit.
     * Each particle of an emitter is lit at its own place too.
     */
    private void lightElements(LightRules lightRules) {
        if (lightRules == null) {
            return;
        }
        for (Entry<Spatial, EffectElement> entry : effectElements.entrySet()) {
            Spatial element = entry.getKey();
            if (element instanceof EffectParticleEmitter emitter && isLit(entry.getValue().getArtResource())) {
                emitter.updateLights(lightRules);
            } else if (element instanceof EffectEmitter emitter) {
                for (Spatial instance : emitter.getChildren()) {
                    AssetUtils.applyVertexLight(assetManager, instance, lightRules, false);
                }
            }
        }
    }

    private void updateCircularPath(float tpf) {
        if (effect.getCircularPathRate() != 0) {
            // All the generated elements swirl together as one rigid group
            // since none of them carry independent velocity, rotating the
            // whole effect node each tick is equivalent to rotating every
            // element's position vector individually, and far simpler.
            float rate = effect.getCircularPathRate() * FastMath.TWO_PI / 2048f * 20f;
            effectNode.rotate(0, rate * tpf, 0);
        }
    }

    /**
     * One batch of {@code elementsPerTurn} particles per element and effect
     * tick while the effect's hp lasts. Several ticks within a single frame
     * still give one batch.
     */
    private void emitLifetimeElements(float tpf) {
        if (lifetimeLeft <= 0) {
            return;
        }
        lifetimeLeft -= tpf;
        tickAccumulator += tpf;
        if (tickAccumulator < EFFECT_TICK) {
            return;
        }
        tickAccumulator = Math.min(tickAccumulator - EFFECT_TICK, EFFECT_TICK);
        for (ParticleEmitter emitter : lifetimeEmitters) {
            emitter.emitParticles(effect.getElementsPerTurn());
        }
    }

    /**
     * Removes depleted effect elements and collects the death elements they
     * should spawn in their place.
     */
    private List<Integer> updateElements() {
        if (lifetimeLeft > 0) {
            // Still emitting, an empty emitter is not depleted yet
            return null;
        }
        Iterator<Entry<Spatial, EffectElement>> iter = effectElements.entrySet().iterator();
        List<Integer> deathEffectElements = null;
        while (iter.hasNext()) {
            Entry<Spatial, EffectElement> entry = iter.next();
            Spatial value = entry.getKey();
            boolean depleted = (value instanceof ParticleEmitter particleEmitter && particleEmitter.getNumVisibleParticles() == 0)
                    || (value instanceof EffectEmitter effectEmitter && effectEmitter.getQuantity() == 0);
            if (depleted && generationStepsRemaining <= 0) {

                // Kill
                value.removeFromParent();
                iter.remove();

                // Attach on death element
                if (entry.getValue().getDeathElementId() != 0) {
                    if (deathEffectElements == null) {
                        deathEffectElements = new ArrayList<>();
                    }
                    deathEffectElements.add(entry.getValue().getDeathElementId());
                }
            }
        }
        return deathEffectElements;
    }

    private void spawnDeathElements(List<Integer> deathEffectElements) {
        if (deathEffectElements != null) {
            for (Integer id : deathEffectElements) {
                addEffectElement(id, null);
            }
        }
    }

    /**
     * If no children at all remain, either restarts an infinite effect or
     * detaches it for good.
     *
     * @return true if the effect is still valid, false if it has died
     */
    private boolean handleEffectCompletion() {
        if (generationStepsRemaining <= 0 && effectElements.isEmpty() && effects.isEmpty() && effectNode.getQuantity() == 0) {
            LightRules lightRules = getLightRules();
            // If infitine, just restart
            if (infinite) {
                if (lightRules != null) {
                    lightRules.removeThingLight(this);
                }
                load();
                if (generatingThroughoutLifetime) {
                    generateThroughoutLifetime();
                }
            } else {
                if (lightRules != null) {
                    lightRules.removeThingLight(this);
                }
                effectNode.removeFromParent();
                return false;
            }
        }
        return true;
    }

    /**
     * @return the node everything of this effect hangs from, for placing it
     */
    public Node getEffectNode() {
        return effectNode;
    }

    public void removeEffect() {
        removed = true;
        effects.forEach(VisualEffect::removeEffect);
        LightRules lightRules = getLightRules();
        if (lightRules != null) {
            lightRules.removeThingLight(this);
        }
        effects.clear();
        effectElements.clear();
        effectNode.detachAllChildren();
        effectNode.removeFromParent();
        lifetimeEmitters.clear();
        lifetimeLeft = 0;
        infinite = false;
        generationStepsRemaining = 0;
    }
}
