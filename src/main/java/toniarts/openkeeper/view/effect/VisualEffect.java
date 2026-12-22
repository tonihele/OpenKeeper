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
import com.jme3.effect.ParticleEmitter;
import com.jme3.effect.ParticleMesh;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import toniarts.openkeeper.game.map.IMapTileInformation;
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

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.*;
import java.util.Map.Entry;
import java.util.function.Predicate;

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
    private Map<Integer, Spatial> cubeEmitters;
    private final List<VisualEffect> effects;
    private final Node effectNode;
    private final IKwdFile kwdFile;
    private final AssetManager assetManager;
    private final EffectManagerState effectManagerState;
    private final short ownerId;
    private boolean infinite;
    private final Vector3f generationOrigin = new Vector3f();
    private Vector3f generationVelocity;
    private final Integer launchAngle;
    private final boolean nativePackets;
    private boolean sustainedGeneration;
    private boolean removed;
    private boolean shotAttached;
    private boolean stopAfterFirstPacketOpportunity;
    private Node shotEffectParent;
    private Node particleEffectParent;
    private final List<ElementBirth> pendingElementBirths = new ArrayList<>();
    private int generationStepsRemaining;
    private double generationStepRemainder;
    private Spatial lightTarget;
    private LightRules registeredLightRules;
    private Predicate<Vector3f> fogVisibility;
    private Node sceneRoot;
    private VisualEffect particleOwner;
    private List<VisualEffect> independentParticles;
    // Populated only for a MESH_COLLECTION effect:
    // one entry per part in the .kmf group, read once at load() and spawned
    // as debris regardless of the effect's own generation flags.
    private List<MeshCollectionPart> meshCollectionParts;
    private boolean deathEffectSpawned;

    private record ElementBirth(int id, Vector3f worldPosition) {
    }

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
        this(effectManagerState, node, location, effect, infinite, ownerId, emitOverLifetime, false);
    }

    VisualEffect(EffectManagerState effectManagerState, Node node, Vector3f location, Effect effect, boolean infinite,
            short ownerId, boolean emitOverLifetime, boolean sustainedGeneration) {
        this(effectManagerState, node, location, effect, infinite, ownerId, emitOverLifetime,
                sustainedGeneration, null);
    }

    private VisualEffect(EffectManagerState effectManagerState, Node node, Vector3f location, Effect effect,
            boolean infinite, short ownerId, boolean emitOverLifetime, boolean sustainedGeneration, Integer launchAngle) {
        this.launchAngle = launchAngle;
        particleEffectParent = node;
        this.effect = effect;
        nativePackets = sustainedGeneration && effect.getGenerationType() == Effect.GenerationType.CUBE_GEN;
        this.sustainedGeneration = sustainedGeneration;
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
        deathEffectSpawned = false;
        if (usesNativePackets()) {
            cubeEmitters = new HashMap<>();
        }
        if (sustainedGeneration) {
            resetGeneration();
        }
        ArtResource resource = effect.getArtResource();

        Spatial model = new Node();
        if (resource != null) {
            model = createEffectModel(resource);
            model.addControl(createEffectControl());
            effectNode.attachChild(model);

            if (resource.getType() == ArtResourceType.MESH_COLLECTION) {
                meshCollectionParts = loadMeshCollectionParts(resource);
            }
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

        // The next effect is chaining the effects, they'll start immediately
        if (effect.getNextEffectId() != 0) {
            addEffect(effect.getNextEffectId(), null, launchAngle);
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

    private void handleEffectHit(Vector3f location) {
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
                && effect.getHitLavaEffectId() != 0) {
            addEffect(effect.getHitLavaEffectId(), location);
        } else if (terrain.getFlags().contains(Terrain.TerrainFlag.WATER)
                && effect.getHitWaterEffectId() != 0) {
            addEffect(effect.getHitWaterEffectId(), location);
        } else if (effect.getHitSolidEffectId() != 0) {
            // && tile.getTerrain().getFlags().contains(Terrain.TerrainFlag.SOLID)) {
            if (effect.getFlags().contains(Effect.EffectFlag.DIE_WHEN_HIT_SOLID)) {
                if (effect.getDeathEffectId() != 0) {
                    addEffect(effect.getDeathEffectId(), location);
                }
            } else {
                addEffect(effect.getHitSolidEffectId(), location);
            }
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
                if (!usesNativePackets() || !cubeEmitters.containsKey(id)) {
                    addEffectElement(id, cubeGen ? null : randomGenerationOffset(), usesNativePackets());
                }
            }
        } else if (effect.getFlags().contains(Effect.EffectFlag.GENERATE_EFFECTS) && !usesNativePackets()) {
            for (Integer id : effect.getGenerateIds()) {
                addEffect(id, randomGenerationOffset());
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

    private void addEffect(Integer id, Vector3f location) {
        addEffect(id, location, null);
    }

    private void addEffect(Integer id, Vector3f location, Integer direction) {
        if (id.equals(0)) {
            return;
        }

        Effect definition = kwdFile.getEffect(id);
        if (definition != null) {
            Node parent = shotEffectParent == null ? effectNode : shotEffectParent;
            Vector3f placement = location;
            if (shotEffectParent != null) {
                placement = parent.worldToLocal(effectNode.localToWorld(
                        location == null ? Vector3f.ZERO : location, null), null);
            }
            VisualEffect child = new VisualEffect(effectManagerState, parent, placement, definition,
                    false, ownerId, false, usesNativePackets(), direction);
            if (sustainedGeneration && !usesNativePackets()) {
                child.generateThroughoutLifetime();
            }
            if (fogVisibility != null) {
                child.setFogVisibility(fogVisibility);
            }
            child.setParticleEffectParent(particleEffectParent);
            effects.add(child);
        }
    }

    private void addEffectElement(Integer id, Vector3f location) {
        addEffectElement(id, location, false);
    }

    private void addEffectElement(Integer id, Vector3f location, boolean packetEmitter) {
        if (id.equals(0)) {
            return;
        }

        EffectElement effectElement = kwdFile.getEffectElement(id);
        if (effectElement == null) {
            return;
        }
        Spatial emitter = loadElement(effectElement, packetEmitter);
        if (emitter != null) {
            if (location != null) {
                emitter.setLocalTranslation(location);
            }
            effectElements.put(emitter, effectElement);
            if (packetEmitter) {
                cubeEmitters.putIfAbsent(id, emitter);
            }
            effectNode.attachChild(emitter);
            if (emitter instanceof ParticleEmitter particleEmitter) {
                if (emitOverLifetime) {
                    lifetimeEmitters.add(particleEmitter);
                } else if (!packetEmitter) {
                    if (usesNativePackets() && particleEmitter instanceof EffectParticleEmitter nativeEmitter) {
                        nativeEmitter.emitAt(Vector3f.ZERO);
                    } else {
                        particleEmitter.emitAllParticles();
                    }
                }
            } else if (!packetEmitter && emitter instanceof EffectEmitter effectEmitter) {
                if (usesNativePackets()) {
                    effectEmitter.emitOne();
                } else {
                    effectEmitter.emitAllParticles();
                }
            }
        }

        // The next effect is chaining the effects, they'll start immediately
        if (!usesNativePackets() && effectElement.getNextEffectId() != 0) {
            addEffect(effectElement.getNextEffectId(), null);
        }
    }

    private Spatial loadElement(EffectElement element, boolean packetEmitter) {
        ArtResource resource = element.getArtResource();

        if (effect.getGenerationType() == Effect.GenerationType.NONE || resource == null) {
            return null;
        }

        switch (resource.getType()) {
            case ALPHA:
            case ADDITIVE_ALPHA:
            case SPRITE:
                return createParticleElement(element, resource, packetEmitter);

            case MESH:
            case ANIMATING_MESH:
            case PROCEDURAL_MESH:
                return createMeshElement(element, resource);

            default:
                logger.log(Level.WARNING, "Not supported effect element type {0}", resource.getType());
        }

        return null;
    }

    private ParticleEmitter createParticleElement(EffectElement element, ArtResource resource, boolean packetEmitter) {
        if (effect.getEffectId() == CHOSEN_CREATURE_EFFECT_ID) {
            ParticleEmitter emitter = new ChosenCreatureEmitter(effect, element);
            emitter.setMaterial(AssetUtils.createParticleMaterial(resource, assetManager));
            emitter.setImagesX(AssetUtils.getAnimationFrameCount(resource, assetManager));
            emitter.setImagesY(1);
            emitter.setSelectRandomImage(resource.getFlags().contains(ArtResource.ArtResourceFlag.RANDOM_START_FRAME));
            return emitter;
        }
        // Over the lifetime, the pool has to hold everything emitted while the first one is still alive
        int count = effect.getElementsPerTurn();
        if (packetEmitter && !effect.getFlags().contains(Effect.EffectFlag.RANDOM_DISTRIBUTION)) {
            count *= Collections.frequency(effect.getGenerateIds(), (int) element.getEffectElementId());
        }
        int poolSize = emitOverLifetime || sustainedGeneration ? count * (element.getMaxHp() + 1) : count;
        poolSize = usesNativePackets() && !packetEmitter ? 1 : Math.max(1, poolSize);
        EffectParticleEmitter emitter = new EffectParticleEmitter(element.getName(),
                ParticleMesh.Type.Triangle,
                poolSize,
                element.getAirFriction(),
                element.getElasticity(),
                element.getFlags().contains(EffectElement.EffectElementFlag.DIRECTIONAL_FRICTION),
                effect.getWhirlpoolRate());
        emitter.setGenerationOrigin(generationOrigin);
        emitter.setExternallyUpdated(usesNativePackets());
        emitter.setSolidTiles(effectManagerState::isSolidEffectTile);
        emitter.setDiesOnSolid(usesNativePackets()
                && element.getFlags().contains(EffectElement.EffectElementFlag.DIE_WHEN_HIT_SOLID));
        if (usesNativePackets()) {
            int rate = effect.getCircularPathRate();
            emitter.setCircularAngle((rate >= 128 ? rate - 256 : rate) * FastMath.TWO_PI / 2048f);
            if (element.getNextEffectId() != 0) {
                emitter.setNextEffect((position, angle) -> {
                    Vector3f forward = emitter.getWorldRotation().mult(Vector3f.UNIT_Z);
                    float yaw = FastMath.atan2(forward.x, forward.z) + angle;
                    effectManagerState.spawnParticleEffect(particleEffectParent, position,
                            element.getNextEffectId(), ownerId, yaw, this);
                });
            }
            if (element.getDeathElementId() != 0) {
                emitter.setDeathElement(position -> pendingElementBirths.add(
                        new ElementBirth(element.getDeathElementId(), position)));
            }
        }
        if (effect.getGenerationType() == Effect.GenerationType.CUBE_GEN) {
            // Scatter each particle's spawn point across the annulus/
            // height band instead of jME3's default emission point
            emitter.setShape(new EmitterCubeGenShape(effect));
        }
        configureParticleEmissionRate(emitter, element);

        Material material = AssetUtils.createParticleMaterial(resource, assetManager);
        emitter.setMaterial(material);
        emitter.setImagesX(AssetUtils.getAnimationFrameCount(resource, assetManager));
        emitter.setImagesY(1);
        emitter.setSelectRandomImage(resource.getFlags().contains(ArtResource.ArtResourceFlag.RANDOM_START_FRAME));
        emitter.setInWorldSpace(false);

        applyParticleColor(emitter, element);
        //
        // Every particle draws its own independent velocity sample from the
        // full minSpeedXy/maxSpeedXy/minSpeedYz/maxSpeedYz range, instead of
        // jME3's default of sharing one vector across the whole burst and
        // only lightly varying it (see EffectParticleInfluencer).
        emitter.setParticleInfluencer(new EffectParticleInfluencer(element, generationOrigin));
        //
        applyParticleScale(emitter, element);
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
        emitter.setRandomAngle(effect.getOrientationRange() != 0);
        emitter.setRotateSpeed(Math.abs(EffectControl.randomSpinRate(effect.getSpriteSpinRateRange())));
        emitter.setGravity(0, element.getMass() * GRAVITY_FACTOR, 0);
        emitter.setLowLife(element.getMinHp() / 20f);
        emitter.setHighLife(element.getMaxHp() / 20f);

        return emitter;
    }

    private void configureParticleEmissionRate(ParticleEmitter emitter, EffectElement element) {
        if (emitOverLifetime || sustainedGeneration) {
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
        emitter.setStartColor(rgb);
        emitter.setEndColor(rgb);
        if (!element.getFlags().contains(EffectElement.EffectElementFlag.FADE)) {
            return;
        }

        // DK II fades the colour channels to black at the end of the life
        // (0x4364dd..0x436566), and the alpha only by the fade percentage
        EffectParticleEmitter effectEmitter = (EffectParticleEmitter) emitter;
        Color color = element.getColor();
        int brightest = Math.max(color.getRed(), Math.max(color.getGreen(), color.getBlue()));
        if (element.getArtResource().getType() == ArtResourceType.ADDITIVE_ALPHA
                || element.getArtResource().getFlags().contains(ArtResource.ArtResourceFlag.PLAYER_COLOURED)) {
            effectEmitter.setColorFade(new ParticleColorFade(rgb, true));
        } else if (brightest > 0) {
            // Drawn with the brightest channel at full brightness, see getElementColor()
            effectEmitter.setColorFade(new ParticleColorFade(color.getRed(), color.getGreen(), color.getBlue(),
                    brightest, true));
        }
        effectEmitter.setAlphaFade(element.getFadePercentage());
    }

    /**
     * An element whose art resource is flagged PLAYER_COLOURED is authored
     * with its own color zeroed out (0,0,0) and takes its actual color from
     * the owning player instead - this is how e.g. the claim/tag burst ends
     * up tinted with the keeper's color
     */
    private ColorRGBA getElementColor(EffectElement element) {
        if (element.getArtResource().getFlags().contains(ArtResource.ArtResourceFlag.PLAYER_COLOURED)) {
            java.awt.Color playerColor = MapThumbnailGenerator.getPlayerColor(ownerId);
            return new ColorRGBA(playerColor.getRed() / 255f, playerColor.getGreen() / 255f,
                    playerColor.getBlue() / 255f, playerColor.getAlpha() / 255f);
        }

        Color color = element.getColor();
        if (element.getArtResource().getType() == ArtResourceType.ADDITIVE_ALPHA) {
            // Native initialization copies the authored bytes, without normalizing
            // the largest channel to white (0x43639b..0x4363b4).
            return new ColorRGBA(color.getRed() / 255f, color.getGreen() / 255f,
                    color.getBlue() / 255f, 1f);
        }
        int maxComponent = Math.max(color.getRed(), Math.max(color.getGreen(), color.getBlue()));
        if (maxComponent == 0) {
            return new ColorRGBA(1f, 1f, 1f, 1f);
        }
        return new ColorRGBA(color.getRed() / (float) maxComponent, color.getGreen() / (float) maxComponent,
                color.getBlue() / (float) maxComponent, 1f);
    }

    private void applyParticleScale(ParticleEmitter emitter, EffectElement element) {
        boolean changesScale = element.getFlags().contains(EffectElement.EffectElementFlag.SHRINK)
                || element.getFlags().contains(EffectElement.EffectElementFlag.EXPAND);
        // The two limits describe random starting sizes, not animation endpoints.
        // Native element initialization multiplies that sample by scaleRatio
        // and interpolates towards the result over the element's lifetime.
        ((EffectParticleEmitter) emitter).setParticleScale(element.getMinScale(), element.getMaxScale(),
                changesScale ? element.getScaleRatio() : 1f);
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
        Spatial group = AssetUtils.loadModel(assetManager, resource.getName(), resource);
        if (!(group instanceof Node groupNode)) {
            return Collections.emptyList();
        }

        List<MeshCollectionPart> parts = new ArrayList<>(groupNode.getQuantity());
        for (Spatial child : groupNode.getChildren()) {
            String partName = child.getUserData(KmfModelLoader.GROUP_PART_NAME);
            if (partName != null) {
                parts.add(new MeshCollectionPart(partName, child.getLocalTranslation()));
            }
        }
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
     * (owner = the effect itself). Fade modulators are left to
     * the effect system to trigger via {@code LightSource.startFade}.
     * {@code PLAYER_COLOURED} lights take the colour of the effect's owner.
     */
    private void applyEffectLight(Light effectLight) {
        LightRules lightRules = getLightRules();
        if (lightRules != null && LightConstants.isLightEnabled(effectLight)) {
            lightRules.addThingLight(this, effectNode.getWorldTranslation(), effectLight, ownerId,
                    LightConstants.EFFECT_LIGHT_INTENSITY, LightConstants.OBJECT_LIGHTS_PULSE);
            registeredLightRules = lightRules;
        }
    }

    private void releaseLight() {
        if (registeredLightRules != null) {
            registeredLightRules.removeThingLight(this);
            registeredLightRules = null;
        }
        lightTarget = null;
    }

    private LightRules getLightRules() {
        return effectManagerState.getLightRules();
    }

    /**
     * Emit particle elements each effect tick for the effect's authored lifetime.
     * Portal build-up needs a sustained emitter instead of the legacy one-shot burst.
     */
    public void generateThroughoutLifetime() {
        if (sustainedGeneration || emitOverLifetime || removed) {
            return;
        }

        sustainedGeneration = true;
        resetGeneration();
        effects.forEach(VisualEffect::generateThroughoutLifetime);
        for (Entry<Spatial, EffectElement> entry : effectElements.entrySet()) {
            if (entry.getKey() instanceof ParticleEmitter emitter) {
                int perTick = effect.getElementsPerTurn();
                emitter.setNumParticles(Math.max(perTick, perTick * (entry.getValue().getMaxHp() + 1)));
                emitter.setParticlesPerSec(0);
            }
        }
    }

    private boolean usesNativePackets() {
        return nativePackets;
    }

    private void resetGeneration() {
        generationOrigin.set(Vector3f.ZERO);
        if (launchAngle == null) {
            generationVelocity = EffectControl.calculateVelocity(effect);
        } else {
            float radians = launchAngle * FastMath.TWO_PI / 2048f;
            Vector3f velocity = EffectControl.calculateVelocity(effect, radians);
            generationVelocity = effectNode.getWorldRotation().inverse().mult(velocity);
        }
        generationStepsRemaining = FastMath.nextRandomInt(effect.getMinHp(), effect.getMaxHp());
        generationStepRemainder = 0;
    }

    /**
     * Regular style update, but also signals whether this effect has come to an
     * end
     *
     * @param tpf the update time
     * @return true if the effect is still valid, false if the effect has died
     */
    public boolean update(float tpf) {
        return update(tpf, -1);
    }

    boolean update(float tpf, int bridgeSteps) {
        if (removed) {
            return false;
        }
        if (sceneRoot != null) {
            if (!effectNode.hasAncestor(sceneRoot)) {
                removeEffect();
                return false;
            }
            trackScene(sceneRoot);
        }
        refreshFogVisibility();
        // New generators join the next traversal (DKII 0x43C007).
        int existingChildren = effects.size();
        int childBridgeSteps = bridgeSteps;
        if (sustainedGeneration) {
            int steps = bridgeSteps;
            if (!usesNativePackets() || steps < 0) {
                generationStepRemainder += tpf;
                steps = (int) ((generationStepRemainder + 1e-7) / 0.05);
                generationStepRemainder -= steps * 0.05;
            }
            if (usesNativePackets()) {
                childBridgeSteps = steps;
            }
            if (steps > 0) {
                if (generationStepsRemaining > 0 || (usesNativePackets() && !effectElements.isEmpty())) {
                    advanceGenerator((usesNativePackets() ? 1 : steps) * EFFECT_TICK);
                }
                if (usesNativePackets()) {
                    for (Spatial element : effectElements.keySet()) {
                        if (element instanceof EffectParticleEmitter emitter) {
                            emitter.advanceParticles(steps * EFFECT_TICK);
                        }
                    }
                    for (ElementBirth birth : pendingElementBirths) {
                        emitReplacement(birth);
                    }
                    pendingElementBirths.clear();
                }
                if (generationStepsRemaining > 0) {
                    if (usesNativePackets()) {
                        emitCubePacket();
                    } else if (effect.getFlags().contains(Effect.EffectFlag.GENERATE_EFFECTS)) {
                        for (int i = 0; i < effect.getElementsPerTurn(); i++) {
                            for (Integer id : effect.getGenerateIds()) {
                                addEffect(id, generationOrigin.add(randomGenerationOffset()));
                            }
                        }
                    } else {
                        for (Spatial element : effectElements.keySet()) {
                            if (element instanceof ParticleEmitter emitter) {
                                emitter.emitParticles(effect.getElementsPerTurn());
                            }
                        }
                    }
                    if (stopAfterFirstPacketOpportunity) {
                        generationStepsRemaining = 0;
                    } else if (!shotAttached) {
                        generationStepsRemaining = Math.max(0, generationStepsRemaining - steps);
                    }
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
        lightMeshElements(lightRules);

        // Update the child effects
        int elapsedBridgeSteps = childBridgeSteps;
        List<VisualEffect> updatingChildren = usesNativePackets() ? effects.subList(0, existingChildren) : effects;
        updatingChildren.removeIf(child -> !child.update(tpf, elapsedBridgeSteps));

        emitLifetimeElements(tpf);

        // Check the elements
        spawnDeathElements(updateElements());

        // If the whole effect has died, create the death effect
        if (effect.getFlags().contains(Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS) && effectElements.isEmpty()
                && generationStepsRemaining <= 0 && effect.getDeathEffectId() != 0 && !deathEffectSpawned) {
            deathEffectSpawned = true;
            if (kwdFile.getEffect(effect.getDeathEffectId()) == effect) {
                // Dies into itself (e.g. "3dfe lightbeam light"), i.e. it just loops. Nesting a copy each time
                // would grow the scene graph by a level per cycle until it overflows the stack, so restart instead.
                infinite = true;
            } else {
                addEffect(effect.getDeathEffectId(), null);
            }
        }

        return handleEffectCompletion();
    }

    /**
     * Lights the spawned mesh elements (dig rock / gold debris...). They move
     * on their own, so each one is vertex lit; they need no thing light of their own to be lit.
     */
    private void lightMeshElements(LightRules lightRules) {
        if (lightRules == null) {
            return;
        }
        for (Spatial element : effectElements.keySet()) {
            if (element instanceof EffectEmitter emitter) {
                for (Spatial instance : emitter.getChildren()) {
                    AssetUtils.applyVertexLight(assetManager, instance, lightRules, false);
                }
            }
        }
    }

    private void emitCubePacket() {
        boolean generatesEffects = effect.getFlags().contains(Effect.EffectFlag.GENERATE_EFFECTS);
        CubeEffectPacket.emit(effect, generatesEffects, CubeEffectPacket.FULL_DENSITY,
                bound -> FastMath.nextRandomInt(0, bound - 1), id -> {
            if (generatesEffects) {
                boolean relative = effect.getFlags().contains(Effect.EffectFlag.RANDOM_DISTRIBUTION);
                Vector3f forward = effectNode.getWorldRotation().mult(Vector3f.UNIT_Z);
                int parentAngle = launchAngle == null
                        ? Math.round(FastMath.atan2(-forward.x, forward.z) * 2048f / FastMath.TWO_PI)
                        : launchAngle;
                int angle = CubeEffectPacket.launchAngle(effect.getDirectionalSpread(), relative, parentAngle,
                        bound -> FastMath.nextRandomInt(0, bound - 1));
                Vector3f position = generationOrigin.add(randomGenerationOffset());
                Vector3f world = effectNode.localToWorld(position, null);
                if (!effectManagerState.isSolidEffectPosition(world)) {
                    addEffect(id, position, angle);
                }
            } else if (cubeEmitters.get(id) instanceof EffectParticleEmitter emitter) {
                emitter.emitCubeParticle();
            } else if (cubeEmitters.get(id) instanceof ParticleEmitter emitter) {
                emitter.emitParticles(1);
            } else if (cubeEmitters.get(id) instanceof EffectEmitter emitter) {
                emitter.emitOneAt(generationOrigin, effectManagerState::isSolidEffectPosition);
            }
        });
    }

    private void emitReplacement(ElementBirth birth) {
        if (cubeEmitters.get(birth.id()) instanceof EffectParticleEmitter emitter
                && emitter.getNumVisibleParticles() < emitter.getMaxNumParticles()) {
            emitter.emitAt(emitter.worldToLocal(birth.worldPosition(), null));
        } else {
            addEffectElement(birth.id(), effectNode.worldToLocal(birth.worldPosition(), null), false);
        }
    }

    private void advanceGenerator(float elapsed) {
        // Generators may have no art resource at all. Their movement still
        // changes each emission point; previously emitted particles stay put.
        if (generationVelocity == null || (generationVelocity.lengthSquared() == 0 && effect.getMass() == 0)) {
            return;
        }
        // DKII 0x4350CB and 0x447744: one step per update, with gravity before drag.
        float gravity = effect.getMass() * GRAVITY_FACTOR * elapsed;
        if (usesNativePackets()) {
            generationVelocity.y -= gravity;
        }
        float friction = effect.getAirFriction();
        if (friction != 0) {
            float drag = 1f - 16f * friction;
            generationVelocity.multLocal(usesNativePackets() ? drag : FastMath.pow(drag, elapsed * 20f));
        }
        Vector3f target = generationOrigin.add(generationVelocity.mult(elapsed));
        Vector3f fromWorld = effectNode.localToWorld(generationOrigin, null);
        Vector3f toWorld = effectNode.localToWorld(target, null);
        Vector3f velocityWorld = effectNode.getWorldRotation().mult(generationVelocity);
        EffectWallCollision.reflect(fromWorld, toWorld, velocityWorld, effectManagerState::isSolidEffectTile);
        effectNode.worldToLocal(toWorld, generationOrigin);
        effectNode.getWorldRotation().inverse().mult(velocityWorld, generationVelocity);
        if (!usesNativePackets()) {
            generationVelocity.y -= gravity;
        }
    }

    private void updateCircularPath(float tpf) {
        if (!usesNativePackets() && effect.getCircularPathRate() != 0) {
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
            boolean packetEmitter = cubeEmitters != null && cubeEmitters.containsValue(value);
            if (depleted && (generationStepsRemaining <= 0 || (usesNativePackets() && !packetEmitter))) {

                // Kill
                value.removeFromParent();
                iter.remove();
                if (packetEmitter) {
                    cubeEmitters.remove((int) entry.getValue().getEffectElementId(), value);
                }

                // Attach on death element
                if (!(usesNativePackets() && value instanceof EffectParticleEmitter)
                        && entry.getValue().getDeathElementId() != 0) {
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
        if (generationStepsRemaining <= 0 && lifetimeLeft <= 0
                && effectElements.isEmpty() && effects.isEmpty() && effectNode.getQuantity() == 0) {
            releaseLight();
            if (infinite) {
                load();
            } else {
                effectNode.removeFromParent();
                forgetParticleOwner();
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

    /** Holds the first generator's HP while it follows a shot (DKII 0x4AAED0). */
    public void attachToShot(Node independentParent) {
        shotAttached = true;
        if (!usesNativePackets()) {
            return;
        }
        shotEffectParent = independentParent;
        trackScene(independentParent);
        setParticleEffectParent(independentParent);
        for (VisualEffect child : effects) {
            var transform = child.effectNode.getWorldTransform().clone()
                    .combineWithParent(independentParent.getWorldTransform().invert());
            independentParent.attachChild(child.effectNode);
            child.effectNode.setLocalTransform(transform);
        }
    }

    /** Refreshes visibility for game effects whose children can leave their scene node. */
    public void setFogVisibility(Predicate<Vector3f> visibility) {
        fogVisibility = visibility;
        if (sceneRoot == null && effectNode.getParent() != null) {
            trackScene(effectNode.getParent());
        }
        refreshFogVisibility();
        effects.forEach(child -> child.setFogVisibility(visibility));
    }

    private void refreshFogVisibility() {
        if (fogVisibility != null) {
            effectNode.setCullHint(fogVisibility.test(effectNode.getWorldTranslation())
                    ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
        }
    }

    void trackScene(Node parent) {
        sceneRoot = parent;
        while (sceneRoot.getParent() != null) {
            sceneRoot = sceneRoot.getParent();
        }
    }

    void ownParticleEffect(VisualEffect child) {
        if (independentParticles == null) {
            independentParticles = new ArrayList<>();
        }
        independentParticles.add(child);
        child.particleOwner = this;
        if (fogVisibility != null) {
            child.setFogVisibility(fogVisibility);
        }
    }

    private void forgetParticleOwner() {
        if (particleOwner != null) {
            particleOwner.independentParticles.remove(this);
            particleOwner = null;
        }
    }

    private void setParticleEffectParent(Node parent) {
        particleEffectParent = parent;
        effects.forEach(child -> child.setParticleEffectParent(parent));
    }

    /** A brief shot's event has no client-side attachment interval to replay. */
    public void allowOneGenerationUpdate() {
        stopAfterFirstPacketOpportunity = true;
    }

    /** Ends root emission. Chained generators are independent of shot cleanup (DKII 0x4AB046). */
    public void finishShotAttachment(boolean killRoot) {
        shotAttached = false;
        generationStepsRemaining = 0;
        if (!usesNativePackets() && killRoot) {
            removeEffect();
            return;
        }
        if (killRoot && effects.isEmpty() && (independentParticles == null || independentParticles.isEmpty())) {
            removeEffect();
        } else if (killRoot) {
            effectElements.clear();
            if (cubeEmitters != null) {
                cubeEmitters.clear();
            }
            effectNode.detachAllChildren();
            releaseLight();
            deathEffectSpawned = true;
        }
    }

    public void removeEffect() {
        removed = true;
        releaseLight();
        forgetParticleOwner();
        if (independentParticles != null) {
            while (!independentParticles.isEmpty()) {
                independentParticles.removeLast().removeEffect();
            }
        }
        effects.forEach(VisualEffect::removeEffect);
        effects.clear();
        effectElements.clear();
        pendingElementBirths.clear();
        if (cubeEmitters != null) {
            cubeEmitters.clear();
        }
        effectNode.detachAllChildren();
        effectNode.removeFromParent();
        lifetimeEmitters.clear();
        lifetimeLeft = 0;
        infinite = false;
        generationStepsRemaining = 0;
    }
}
