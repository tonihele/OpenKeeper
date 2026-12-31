/*
 * Copyright (C) 2014-2017 OpenKeeper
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

import com.jme3.app.Application;
import com.jme3.app.state.AbstractAppState;
import com.jme3.app.state.AppStateManager;
import com.jme3.asset.AssetManager;
import com.jme3.math.Vector3f;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.ViewPort;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.control.AbstractControl;
import com.jme3.system.Timer;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityContainer;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.event.EventBus;
import com.simsilica.event.EventListener;
import com.simsilica.event.EventType;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.DoorViewState;
import toniarts.openkeeper.game.component.LightningStruck;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.RoomEffect;
import toniarts.openkeeper.game.component.ShotViewState;
import toniarts.openkeeper.game.component.TrapViewState;
import toniarts.openkeeper.game.controller.ObjectsController;
import toniarts.openkeeper.game.controller.room.TempleController;
import toniarts.openkeeper.game.event.ClientEvents;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GeneratedEffect;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.state.PlayerState;
import toniarts.openkeeper.game.map.IMapDataInformation;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.tools.convert.kmf.ControlPointType;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Creature.CreatureFlag;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.Effect;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Light;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Shot;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.Trap;
import toniarts.openkeeper.utils.AssetUtils;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.animation.AnimationLoader;
import toniarts.openkeeper.view.control.CreatureFlowerControl;
import toniarts.openkeeper.view.control.CreatureViewControl;
import toniarts.openkeeper.view.control.DoorFlowerControl;
import toniarts.openkeeper.view.control.DoorViewControl;
import toniarts.openkeeper.view.control.EntityViewControl;
import toniarts.openkeeper.view.control.IEntityViewControl;
import toniarts.openkeeper.view.control.IUnitFlowerControl;
import toniarts.openkeeper.view.control.ObjectViewControl;
import toniarts.openkeeper.view.control.SpecialObjectViewControl;
import toniarts.openkeeper.view.control.ShotFlightControl;
import toniarts.openkeeper.view.control.TortureWheelSpinControl;
import toniarts.openkeeper.view.control.TrapFlowerControl;
import toniarts.openkeeper.view.control.TrapTurnControl;
import toniarts.openkeeper.view.control.TrapViewControl;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.effect.VisualEffect;
import toniarts.openkeeper.view.effect.procedural.ProceduralMeshFactory;
import toniarts.openkeeper.view.loader.CreatureLoader;
import toniarts.openkeeper.view.loader.DoorLoader;
import toniarts.openkeeper.view.loader.ILoader;
import toniarts.openkeeper.view.loader.ObjectLoader;
import toniarts.openkeeper.view.loader.ShotLoader;
import toniarts.openkeeper.view.loader.TrapLoader;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;
import toniarts.openkeeper.view.lighting.LightConstants;
import toniarts.openkeeper.view.lighting.LightRules;
import toniarts.openkeeper.view.lighting.LightSource;
import toniarts.openkeeper.view.text.TextParser;

/**
 * A state that handles the showing of entities
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public class PlayerEntityViewState extends AbstractAppState {

    private static final Logger logger = System.getLogger(PlayerEntityViewState.class.getName());

    /**
     * "Creature Dazed Effect", the stars over a creature lying stunned after it was dropped
     */
    private static final int DAZED_EFFECT_ID = 101;
    private static final String DAZED_NODE_NAME = "Dazed";
    /**
     * The control point of the creature animations at the head
     */
    private static final int HEAD_CONTROL_POINT = ControlPointType.HEAD.getFirstId();
    /**
     * "Blood Pool Effect", under the head of a creature that died and left a body
     */
    private static final int BLOOD_POOL_EFFECT_ID = 140;

    /**
     * "Level up Effect", the sparkles around a creature that gained a level
     */
    private static final int LEVEL_UP_EFFECT_ID = 339;

    /**
     * "Call to arms active effect", the banner gives it every third call
     */
    private static final int CALL_TO_ARMS_EFFECT_ID = 330;

    /**
     * "Horny End of level", the beams of the Portal Gem the Horned Reaper picked up
     */
    private static final int REAPER_GEM_EFFECT_ID = 258;

    /**
     * "Reaper Blood Drip Effect", the drip from the Horned Reaper's scythe.
     * DK II has it in its data but never starts it
     */
    private static final int BLOOD_DRIP_EFFECT_ID = 280;

    /**
     * Used where no fog of war applies: everything is simply always visible.
     */
    private static final IFogOfWarInformation ALWAYS_VISIBLE = new IFogOfWarInformation() {
        @Override
        public boolean isVisible(Point p) {
            return true;
        }

        @Override
        public boolean isExplored(Point p) {
            return true;
        }

        @Override
        public boolean isPerceived(Point p) {
            return true;
        }

        @Override
        public boolean isHighlightable(Point p) {
            return true;
        }

        @Override
        public boolean isPendingTagged(Point p) {
            return false;
        }
    };

    private AppStateManager stateManager;
    private Timer timer; // The clock the torture wheels and their victims share
    private final IKwdFile kwdFile;
    private final AssetManager assetManager;
    private final EntityData entityData;
    private final short playerId;
    private final Node rootNode;
    private final IMapDataInformation<? extends IMapTileInformation> mapData;
    private final IFogOfWarInformation fogOfWarInformation;
    private boolean unfinishedExtras;

    private final TextParser textParser;
    private final Node root;
    private final Node nodeCreatures;
    private final Node nodeObjects;
    private final Node nodeDoors;
    private final Node nodeTraps;
    private final Node nodeShots;
    private final ObjectModelContainer objectModelContainer;
    private final CreatureModelContainer creatureModelContainer;
    private final LightningStruckContainer lightningStruckContainer;
    private final DoorModelContainer doorModelContainer;
    private final TrapModelContainer trapModelContainer;
    private final RoomEffectContainer roomEffectContainer;
    private final PortalEffectState portalEffects;
    private final HaulingSoundState haulingSounds;
    private final TortureWheelSoundState tortureWheelSounds;
    private final BurningSoundState burningSounds;
    private final ShotSoundState shotSounds;
    private final ShotModelContainer shotModelContainer;
    private final EventListener<GameEvent> gameEventListener = this::onGameEvent;
    private final EventListener<GeneratedEffect> generatedEffectListener = (type, effect) ->
            stateManager.getApplication().enqueue(() -> showGeneratedEffect(effect));

    private final ILoader<ObjectViewState> objectLoader;
    private final ILoader<CreatureViewState> creatureLoader;
    private final ILoader<DoorViewState> doorLoader;
    private final ILoader<TrapViewState> trapLoader;
    private final ILoader<ShotViewState> shotLoader;

    private final Map<EntityId, IUnitFlowerControl> flowerControls = new HashMap<>();
    private final Map<EntityId, IEntityViewControl> entityViewControls = new HashMap<>();
    private final Map<EntityId, VisualEffect> shotTrails = new HashMap<>();
    private final Set<Spatial> shockedCreatures = new HashSet<>();
    private final Map<Node, Node> chairArcs = new HashMap<>();
    private final Set<Node> shockedChairMeshes = new HashSet<>();
    private final Map<EntityId, VisualEffect> candleFlames = new HashMap<>();
    private Spatial hiddenSpatial;
    private final Map<EntityId, Short> lightOwners = new HashMap<>(); // Owner a PLAYER_COLOURED light was built for
    /** Arches, big steps, plug and obstacle */
    private static final Set<Integer> DUNGEON_HEART_PART_IDS = Set.of(86, 88, 96, 100);
    private final Map<EntityId, TrackedLight> trackedLights = new HashMap<>(); // Things with a light, driven every frame
    /** DK II lifts the victim on a torture wheel by 0x200 (1/8 tile) */
    private static final float TORTURE_WHEEL_VICTIM_LIFT = 0.125f;
    /** The coals and water troughs under the wheels on the wall, and their effects (DK II 0x499300) */
    private static final short TORTURE_WHEEL_OBJECT_ID = 8;
    private static final short ELECTRIC_CHAIR_OBJECT_ID = 61;
    private static final short TORTURE_COALS_OBJECT_ID = 62;
    private static final short TORTURE_WATER_OBJECT_ID = 63;
    private static final int TORTURE_COALS_EFFECT_ID = 274;
    private static final int TORTURE_WATER_EFFECT_ID = 279;

    /**
     * A thing whose light is created and positioned every frame (see
     * {@link #update(float)}), not only when its entity changes.
     */
    private record TrackedLight(Spatial spatial, Light light, float intensity, boolean honourPulse, boolean objectLight) {
    }

    public PlayerEntityViewState(IKwdFile kwdFile, AssetManager assetManager, EntityData entityData, short playerId, TextParser textParser, Node rootNode) {
        this(kwdFile, assetManager, entityData, playerId, textParser, rootNode, null, ALWAYS_VISIBLE);
    }

    public PlayerEntityViewState(IKwdFile kwdFile, AssetManager assetManager, EntityData entityData, short playerId,
            TextParser textParser, Node rootNode, IMapDataInformation<? extends IMapTileInformation> mapData) {
        this(kwdFile, assetManager, entityData, playerId, textParser, rootNode, mapData, ALWAYS_VISIBLE);
    }

    public PlayerEntityViewState(IKwdFile kwdFile, AssetManager assetManager, EntityData entityData, short playerId,
            TextParser textParser, Node rootNode, IMapDataInformation<? extends IMapTileInformation> mapData,
            IFogOfWarInformation fogOfWarInformation) {
        super(Short.toString(playerId));
        this.kwdFile = kwdFile;
        this.assetManager = assetManager;
        this.entityData = entityData;
        this.playerId = playerId;
        this.textParser = textParser;
        this.rootNode = rootNode;
        this.mapData = mapData;
        this.fogOfWarInformation = fogOfWarInformation;

        // Init the loaders
        objectLoader = new ObjectLoader(kwdFile);
        creatureLoader = new CreatureLoader(kwdFile);
        doorLoader = new DoorLoader(kwdFile);
        trapLoader = new TrapLoader(kwdFile);
        shotLoader = new ShotLoader(kwdFile);

        // Create the scene graph
        root = new Node("Things");
        nodeCreatures = new Node("Creatures");
        nodeObjects = new Node("Objects");
        nodeDoors = new Node("Doors");
        nodeTraps = new Node("Traps");
        root.attachChild(nodeCreatures);
        root.attachChild(nodeObjects);
        root.attachChild(nodeDoors);
        root.attachChild(nodeTraps);

        // Not under the root, the root is what the cursor picks from. Bolts and particles are nothing to point
        // at, and they would sit right in front of the creature the player keeps on striking
        nodeShots = new Node("Shots");

        // Create the model "listener"
        objectModelContainer = new ObjectModelContainer(entityData);
        creatureModelContainer = new CreatureModelContainer(entityData);
        lightningStruckContainer = new LightningStruckContainer(entityData);
        doorModelContainer = new DoorModelContainer(entityData);
        trapModelContainer = new TrapModelContainer(entityData);
        roomEffectContainer = new RoomEffectContainer(entityData);
        portalEffects = new PortalEffectState(kwdFile, entityData, rootNode, fogOfWarInformation);
        haulingSounds = new HaulingSoundState(kwdFile, entityData, fogOfWarInformation);
        tortureWheelSounds = new TortureWheelSoundState(kwdFile, entityData, fogOfWarInformation);
        burningSounds = new BurningSoundState(kwdFile, entityData, fogOfWarInformation);
        shotSounds = new ShotSoundState(kwdFile, entityData, fogOfWarInformation);
        shotModelContainer = new ShotModelContainer(entityData);
    }

    /**
     * Sets whether to show the effects that are in Dungeon Keeper II's data
     * but the original never shows. Off unless set
     *
     * @param unfinishedExtras true to show them
     */
    public void setUnfinishedExtras(boolean unfinishedExtras) {
        this.unfinishedExtras = unfinishedExtras;
    }

    @Override
    public void initialize(final AppStateManager stateManager, final Application app) {
        super.initialize(stateManager, app);
        this.stateManager = stateManager;
        this.timer = app.getTimer();

        // Attach the entities
        rootNode.attachChild(root);
        rootNode.attachChild(nodeShots);

        // Start loading stuff (maybe we should do this earlier...)
        objectModelContainer.start();
        creatureModelContainer.start();
        lightningStruckContainer.start();
        doorModelContainer.start();
        trapModelContainer.start();
        roomEffectContainer.start();
        stateManager.attach(portalEffects);
        stateManager.attach(haulingSounds);
        stateManager.attach(tortureWheelSounds);
        stateManager.attach(burningSounds);
        stateManager.attach(shotSounds);
        shotModelContainer.start();
        EventBus.addListener(ClientEvents.GAME_EVENT, gameEventListener);
        EventBus.addListener(ClientEvents.GENERATED_EFFECT, generatedEffectListener);
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        portalEffects.setEnabled(enabled);
        haulingSounds.setEnabled(enabled);
        tortureWheelSounds.setEnabled(enabled);
        burningSounds.setEnabled(enabled);
        shotSounds.setEnabled(enabled);
    }

    @Override
    public void update(float tpf) {

        // Update the models
        objectModelContainer.update();
        creatureModelContainer.update();
        lightningStruckContainer.update();
        doorModelContainer.update();
        trapModelContainer.update();
        roomEffectContainer.update();
        shotModelContainer.update();
        updateElectricChairArcs();

        // Lighting: re-derive attached-light positions and bind the
        // vertex-lit models every frame -- lights on other things
        // (a nearby flickering torch) change even for a thing that hasn't
        // itself moved, so this can't rely on EntityContainer's own
        // change-driven updateObject().
        LightRules lightRules = getLightRules();
        if (lightRules != null) {
            // Create missing thing lights and follow the (possibly moving)
            // owners: the local translation is what updateModelPosition just
            // set, whereas the world one lags a frame behind
            for (Map.Entry<EntityId, TrackedLight> entry : new ArrayList<>(trackedLights.entrySet())) {
                TrackedLight tracked = entry.getValue();
                applyThingLight(entry.getKey(), tracked.spatial(), tracked.light(), tracked.intensity(), tracked.honourPulse(), tracked.objectLight());
            }
            for (Spatial object : objectModelContainer.getModels()) {
                // The parts of the dungeon heart take no light from objects
                // (the heart's own glow, the arches' light), only from
                // effects, the hand, creatures, etc.
                ObjectViewControl control = object.getControl(ObjectViewControl.class);
                int objectId = control != null ? control.getDataObject().getObjectId() : -1;

                AssetUtils.applyVertexLight(assetManager, object, lightRules, false);
            }
            for (Spatial object : creatureModelContainer.getModels()) {
                // Creatures take no room / terrain ambient colour, only lights
                AssetUtils.applyVertexLight(assetManager, object, lightRules, false, false);
            }
            for (Spatial object : doorModelContainer.getModels()) {
                AssetUtils.applyVertexLight(assetManager, object, lightRules, false);
            }
            for (Spatial object : trapModelContainer.getModels()) {
                AssetUtils.applyVertexLight(assetManager, object, lightRules, false);
            }
        }
    }

    /**
     * The torture wheels spin all the time, and their victims with them. Each
     * gets a control, and they share the same clock so they stay at the same
     * angle.
     */
    private void setTortureWheelSpin(Spatial object, boolean spinning, boolean victim) {
        TortureWheelSpinControl control = object.getControl(TortureWheelSpinControl.class);
        if (spinning && control == null) {
            float ticksPerSecond = kwdFile.getGameLevel().getTicksPerSec();
            object.addControl(victim
                    ? new TortureWheelSpinControl(timer::getTimeInSeconds, ticksPerSecond,
                            () -> findObjectOnTile(object, o -> o.getCurrentState().state == GameObject.State.TORTURE_WHEEL_SPIN),
                            () -> findObjectOnTile(object, o -> o.getCurrentState().objectId == TORTURE_COALS_OBJECT_ID
                                    || o.getCurrentState().objectId == TORTURE_WATER_OBJECT_ID),
                            trough -> splashTrough(object, trough))
                    : new TortureWheelSpinControl(timer::getTimeInSeconds, ticksPerSecond));
        } else if (!spinning && control != null) {
            object.removeControl(control);
        }
    }

    /**
     * Gets the victim on a torture device
     *
     * @param device the model of an object
     * @return the control of the creature tortured on the device, {@code null}
     * if the object is no torture device or there is nobody on it
     */
    public IEntityViewControl getTortureVictimOn(Spatial device) {
        ObjectViewControl deviceControl = device.getControl(ObjectViewControl.class);
        if (deviceControl == null || deviceControl.getCurrentState() == null
                || (deviceControl.getCurrentState().objectId != TORTURE_WHEEL_OBJECT_ID
                && deviceControl.getCurrentState().objectId != ELECTRIC_CHAIR_OBJECT_ID)) {
            return null;
        }
        return getTortureVictimOn(WorldUtils.vectorToPoint(device.getLocalTranslation()));
    }

    /**
     * Gets the victim on a torture device on a tile
     *
     * @param tile the tile
     * @return the control of the creature tortured on a device on the tile,
     * {@code null} if there is nobody
     */
    public IEntityViewControl getTortureVictimOn(Point tile) {
        if (tile == null) {
            return null;
        }
        for (Spatial creature : creatureModelContainer.getModels()) {
            CreatureViewControl control = creature.getControl(CreatureViewControl.class);
            // A victim on a wheel turns with it, whatever animation its kind plays there
            if (control != null && (creature.getControl(TortureWheelSpinControl.class) != null
                    || control.getCurrentState() == Creature.AnimationType.TORTURED_WHEEL
                    || control.getCurrentState() == Creature.AnimationType.TORTURED_CHAIR
                    || control.getCurrentState() == Creature.AnimationType.TORTURED_CHAIR_SKELETON)
                    && WorldUtils.vectorToPoint(creature.getLocalTranslation()).equals(tile)) {
                return control;
            }
        }
        return null;
    }

    /**
     * Finds an object on the same tile as the given one
     */
    private Spatial findObjectOnTile(Spatial like, Predicate<ObjectViewControl> filter) {
        Point tile = WorldUtils.vectorToPoint(like.getLocalTranslation());
        for (Spatial object : objectModelContainer.getModels()) {
            ObjectViewControl control = object.getControl(ObjectViewControl.class);
            if (control != null && control.getCurrentState() != null && filter.test(control)
                    && WorldUtils.vectorToPoint(object.getLocalTranslation()).equals(tile)) {
                return object;
            }
        }
        return null;
    }

    private void updateElectricChairArcs() {
        // The skeleton state lasts for the whole shock. Resolve the chair again so a rebuilt room can
        // replace its model mid-shock. The arcs inherit the chair's orientation and fog visibility.
        shockedChairMeshes.clear();
        for (Spatial victim : shockedCreatures) {
            Spatial chair = findObjectOnTile(victim, control -> control.getCurrentState().objectId == ELECTRIC_CHAIR_OBJECT_ID);
            if (chair instanceof Node model && model.getQuantity() > 0 && model.getChild(0) instanceof Node mesh) {
                shockedChairMeshes.add(mesh);
                chairArcs.computeIfAbsent(mesh, chairMesh -> {
                    Node arcs = ProceduralMeshFactory.createElectricChairArcs(chairMesh, assetManager);
                    chairMesh.attachChild(arcs);
                    return arcs;
                });
            }
        }
        chairArcs.entrySet().removeIf(entry -> {
            if (shockedChairMeshes.contains(entry.getKey())) {
                return false;
            }
            entry.getValue().removeFromParent();
            return true;
        });
    }

    private void splashTrough(Spatial victim, Spatial trough) {
        boolean coals = trough.getControl(ObjectViewControl.class).getCurrentState().objectId == TORTURE_COALS_OBJECT_ID;
        stateManager.getState(EffectManagerState.class).load(nodeObjects, trough.getWorldTranslation().clone(),
                coals ? TORTURE_COALS_EFFECT_ID : TORTURE_WATER_EFFECT_ID, false);

        // And the victim cries out, from its own sounds (DK II 0x499300)
        CreatureViewControl creature = victim.getControl(CreatureViewControl.class);
        if (creature != null && creature.getDataObject() != null) {
            SoundManager.playSound(creature.getDataObject().getSoundCategory(),
                    coals ? ThingSounds.CREATURE_TORTURE_FIRE : ThingSounds.CREATURE_TORTURE_WATER,
                    WorldUtils.vectorToPoint(victim.getWorldTranslation()));
        }
    }

    protected LightRules getLightRules() {
        PlayerMapViewState mapViewState = stateManager.getState(PlayerMapViewState.class);
        // Guard against racing the map loader thread's LightRules writes
        // (see PlayerMapViewState.isMapLoaded()) with a ConcurrentModificationException.
        return mapViewState != null && mapViewState.isMapLoaded() ? mapViewState.getMapLoader().getLightRules() : null;
    }

    @Override
    public void cleanup() {
        shockedCreatures.clear();
        updateElectricChairArcs();
        objectModelContainer.stop();
        creatureModelContainer.stop();
        lightningStruckContainer.stop();
        doorModelContainer.stop();
        trapModelContainer.stop();
        roomEffectContainer.stop();
        stateManager.detach(portalEffects);
        stateManager.detach(haulingSounds);
        stateManager.detach(tortureWheelSounds);
        stateManager.detach(burningSounds);
        stateManager.detach(shotSounds);
        shotModelContainer.stop();
        EventBus.removeListener(ClientEvents.GAME_EVENT, gameEventListener);
        EventBus.removeListener(ClientEvents.GENERATED_EFFECT, generatedEffectListener);

        // Detach entities
        rootNode.detachChild(root);
        rootNode.detachChild(nodeShots);

        for (IEntityViewControl entityViewControl : entityViewControls.values()) {
            entityViewControl.cleanup();
        }
        for (IUnitFlowerControl flowerControl : flowerControls.values()) {
            flowerControl.cleanup();
        }

        super.cleanup();
    }

    /**
     * Gets the entity view root node (no map, just entities)
     *
     * @return the root node
     */
    public Node getRoot() {
        return root;
    }

    /**
     * Gets the model of an entity
     *
     * @param entityId the entity
     * @return the model, or {@code null} if the entity has no model (yet)
     */
    public Spatial getEntitySpatial(EntityId entityId) {
        IEntityViewControl control = entityViewControls.get(entityId);
        return control != null ? control.getSpatial() : null;
    }

    /**
     * Gets the view control of an entity, already holding the locally
     * resolved game data for the entity (e.g. the {@link Creature} for a
     * creature entity), so callers don't need to query the server for it
     *
     * @param entityId the entity
     * @return the view control, or {@code null} if the entity has no view
     * (yet)
     */
    public IEntityViewControl getEntityViewControl(EntityId entityId) {
        return entityViewControls.get(entityId);
    }

    /**
     * Hides the model of an entity regardless of fog of war, i.e. the creature
     * we are looking out of while possessing it
     *
     * @param entityId the entity to hide, {@code null} to show the previously
     * hidden one again
     */
    public void setHiddenEntity(EntityId entityId) {
        if (hiddenSpatial != null) {
            hiddenSpatial.setCullHint(Spatial.CullHint.Inherit);
        }
        Spatial previous = hiddenSpatial;
        hiddenSpatial = entityId != null ? getEntitySpatial(entityId) : null;
        if (hiddenSpatial != null) {
            hiddenSpatial.setCullHint(Spatial.CullHint.Always);
        }

        // The light's player colour depends on possession, drop the lights so
        // update() rebuilds them
        LightRules lightRules = getLightRules();
        if (lightRules != null) {
            for (Map.Entry<EntityId, TrackedLight> entry : trackedLights.entrySet()) {
                Spatial spatial = entry.getValue().spatial();
                if (spatial == previous || spatial == hiddenSpatial) {
                    lightRules.removeThingLight(entry.getKey());
                    lightOwners.remove(entry.getKey());
                }
            }
        }
    }

    private Spatial createObjectModel(Entity e) {

        // We can only draw the few basic types, maybe we can do it like this
        // Kinda cludge perhaps, but doors can have traps, but if a door is found from the entity, draw it as a door
        // Otherwise make an object type thingie
        // Also the syncing, I don't know do we need a "listener" for all these classes then...
        // TODO: object & gold amount are now separate, how to display the different amounts of gold, the model index?
        // The server doesn't need to know it, physics are based on different things I assume, never in the server we load assets
        // Also maybe would be nice to batch up room pillars like before
        Spatial result = null;
        ObjectViewState objectViewState = e.get(ObjectViewState.class);
        if (objectViewState != null) {
            result = objectLoader.load(assetManager, objectViewState);
            if (result != null) {
                Creature lairCreatureType = objectViewState.lairCreatureTypeId != 0
                        ? kwdFile.getCreature(objectViewState.lairCreatureTypeId) : null;
                boolean uniqueCreatureBed = lairCreatureType != null
                        && lairCreatureType.getFlags().contains(CreatureFlag.IS_UNIQUE);
                GameObject object = kwdFile.getObject(objectViewState.objectId);
                var objectTextParser = textParser != null ? textParser.getObjectTextParser() : null;
                int ticksPerSecond = kwdFile.getGameLevel().getTicksPerSec();
                ObjectViewControl control;
                if (object.getFlags().contains(GameObject.ObjectFlag.OBJECT_TYPE_SPECIAL)) {
                    control = new SpecialObjectViewControl(e.getId(), entityData, object, objectViewState,
                            assetManager, objectTextParser, mapData, uniqueCreatureBed, ticksPerSecond);
                } else {
                    control = new ObjectViewControl(e.getId(), entityData, object, objectViewState,
                            assetManager, objectTextParser, mapData, uniqueCreatureBed, ticksPerSecond);
                }
                result.addControl(control);

                result.setCullHint(objectViewState.visible ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);

                entityViewControls.put(e.getId(), control);
            }
        }
        if (result == null) {
            result = new Node("Wat"); // FIXME: Yeah...
        }
        nodeObjects.attachChild(result);
        return result;
    }

    /**
     * The candles of the Temple burn all the time. DKII.EXE starts the misc
     * effect of the candlestick again every four seconds (0x4A29E0), the
     * effect emits its flames for three and lets them burn out.
     */
    private void lightCandlestick(Spatial candlestick, Entity e) {
        short objectId = e.get(ObjectViewState.class).objectId;
        EffectManagerState effectManagerState = stateManager.getState(EffectManagerState.class);
        if (objectId != TempleController.OBJECT_TEMPLE_CANDLESTICK_ID || effectManagerState == null) {
            return;
        }
        VisualEffect flames = effectManagerState.load(nodeShots, e.get(Position.class).position.clone(),
                kwdFile.getObject(objectId).getMiscEffectId(), true, Player.NEUTRAL_PLAYER_ID, true);
        if (flames != null) {
            flames.getEffectNode().setCullHint(candlestick.getLocalCullHint());
            candleFlames.put(e.getId(), flames);
        }
    }

    private boolean isWater(Vector3f position) {
        if (mapData == null) {
            return false;
        }
        IMapTileInformation tile = mapData.getTile(WorldUtils.vectorToPoint(position));
        if (tile == null) {
            return false;
        }
        Terrain terrain = kwdFile.getTerrain(tile.getTerrainId());
        return terrain != null && terrain.getFlags().contains(Terrain.TerrainFlag.WATER);
    }

    private Spatial createCreatureModel(Entity e) {

        // We can only draw the few basic types, maybe we can do it like this
        // Kinda cludge perhaps, but doors can have traps, but if a door is found from the entity, draw it as a door
        // Otherwise make an object type thingie
        // Also the syncing, I don't know do we need a "listener" for all these classes then...
        // TODO: object & gold amount are now separate, how to display the different amounts of gold, the model index?
        // The server doesn't need to know it, physics are based on different things I assume, never in the server we load assets
        // Also maybe would be nice to batch up room pillars like before
        Spatial result = null;
        CreatureViewState creatureViewState = e.get(CreatureViewState.class);
        if (creatureViewState != null) {
            Creature creature = kwdFile.getCreature(creatureViewState.creatureId);
            result = creatureLoader.load(assetManager, creatureViewState);
            if (result != null) {
                CreatureViewControl control = new CreatureViewControl(e.getId(), entityData, creature, creatureViewState.state,
                        kwdFile.getObject(ObjectsController.OBJECT_CHICKEN_ID), assetManager, textParser != null ? textParser.getCreatureTextParser() : null);
                control.setWaterCheck(this::isWater);
                control.setFirstPersonCheck(model -> model == hiddenSpatial);
                control.setEffectManager(stateManager.getState(EffectManagerState.class));
                control.setUnfinishedExtras(unfinishedExtras);
                control.setTicksPerSecond(kwdFile.getGameLevel().getTicksPerSec());
                result.addControl(control);

                CreatureFlowerControl flowerControl = new CreatureFlowerControl(e.getId(), entityData, creature, assetManager);
                result.addControl(flowerControl);

                entityViewControls.put(e.getId(), control);
                flowerControls.put(e.getId(), flowerControl);
            }
        }
        if (result == null) {
            result = new Node("Wat"); // FIXME: Yeah...
        }
        nodeCreatures.attachChild(result);
        return result;
    }

    private Spatial createDoorModel(Entity e) {

        // We can only draw the few basic types, maybe we can do it like this
        // Kinda cludge perhaps, but doors can have traps, but if a door is found from the entity, draw it as a door
        // Otherwise make an object type thingie
        // Also the syncing, I don't know do we need a "listener" for all these classes then...
        // TODO: object & gold amount are now separate, how to display the different amounts of gold, the model index?
        // The server doesn't need to know it, physics are based on different things I assume, never in the server we load assets
        // Also maybe would be nice to batch up room pillars like before
        Spatial result = null;
        DoorViewState doorViewState = e.get(DoorViewState.class);
        if (doorViewState != null) {
            Door door = kwdFile.getDoorById(doorViewState.doorId);
            result = doorLoader.load(assetManager, doorViewState);
            EntityViewControl control = new DoorViewControl(e.getId(), entityData, door, doorViewState, assetManager, textParser != null ? textParser.getDoorTextParser() : null, kwdFile.getObject(door.getKeyObjectId()));
            result.addControl(control);

            DoorFlowerControl flowerControl = new DoorFlowerControl(e.getId(), entityData, door, assetManager);
            result.addControl(flowerControl);

            entityViewControls.put(e.getId(), control);
            flowerControls.put(e.getId(), flowerControl);
        }
        if (result == null) {
            result = new Node("Wat"); // FIXME: Yeah...
        }
        nodeDoors.attachChild(result);
        return result;
    }

    private Spatial createTrapModel(Entity e) {

        // We can only draw the few basic types, maybe we can do it like this
        // Kinda cludge perhaps, but doors can have traps, but if a door is found from the entity, draw it as a door
        // Otherwise make an object type thingie
        // Also the syncing, I don't know do we need a "listener" for all these classes then...
        // TODO: object & gold amount are now separate, how to display the different amounts of gold, the model index?
        // The server doesn't need to know it, physics are based on different things I assume, never in the server we load assets
        // Also maybe would be nice to batch up room pillars like before
        Spatial result = null;
        TrapViewState trapViewState = e.get(TrapViewState.class);
        if (trapViewState != null) {
            Trap trap = kwdFile.getTrapById(trapViewState.trapId);
            result = trapLoader.load(assetManager, trapViewState);
            EntityViewControl control = new TrapViewControl(e.getId(), entityData, trap, trapViewState, assetManager, textParser != null ? textParser.getTrapTextParser() : null);
            result.addControl(control);
            if (trap.getFlags().contains(Trap.TrapFlag.TRACK_NEAREST_TARGET)) {
                result.addControl(new TrapTurnControl(1f / kwdFile.getGameLevel().getTicksPerSec(), this::getTurnSpeed));
            }

            TrapFlowerControl flowerControl = new TrapFlowerControl(e.getId(), entityData, trap, assetManager);
            result.addControl(flowerControl);

            entityViewControls.put(e.getId(), control);
            flowerControls.put(e.getId(), flowerControl);
        }
        if (result == null) {
            result = new Node("Wat"); // FIXME: Yeah...
        }
        nodeTraps.attachChild(result);
        return result;
    }

    /**
     * The speed the game runs at, zero while it is paused
     */
    private double getTurnSpeed() {
        PlayerState playerState = stateManager.getState(PlayerState.class);
        return playerState != null && playerState.isPaused() ? 0 : 1;
    }

    private Spatial createShotModel(Entity e) {
        ShotViewState shotViewState = e.get(ShotViewState.class);
        Spatial result = shotLoader.load(assetManager, shotViewState);
        if (result == null) {
            result = new Node("Wat"); // FIXME: Yeah...
        }
        Spatial target = shotViewState.target != null ? getEntitySpatial(shotViewState.target) : null;
        if (target != null && result instanceof Node bolt) {
            ProceduralMeshFactory.aimLightningShot(bolt, target, assetManager);
        }
        if (shotViewState.velocity != null) {
            Node flyingShot = new Node(result.getName());
            flyingShot.attachChild(result);
            flyingShot.addControl(new ShotFlightControl(shotViewState.velocity));
            addShotTrail(e.getId(), kwdFile.getShotById(shotViewState.shotId), flyingShot);
            result = flyingShot;
        }
        nodeShots.attachChild(result);

        Shot shot = kwdFile.getShotById(shotViewState.shotId);
        Vector3f position = e.get(Position.class).position;
        if (fogOfWarInformation.isVisible(WorldUtils.vectorToPoint(position))) {
            playShotEffects(shot, position, shotViewState.target == null);
        }

        return result;
    }

    /**
     * A flying shot drags its general effect along, like the fire trail of the
     * cannon ball. DKII.EXE moves the effect with the shot every turn
     * (0x4AB180). The effect lasts as long as the shot flies.
     */
    private void addShotTrail(EntityId entityId, Shot shot, Node flyingShot) {
        EffectManagerState effectManagerState = stateManager.getState(EffectManagerState.class);
        if (effectManagerState == null) {
            return;
        }

        // The effect generates its elements every turn it lives, the fire around the cannon ball for one
        VisualEffect trail = effectManagerState.load(flyingShot, null, shot.getGeneralEffectId(), false);
        if (trail != null) {
            trail.generateThroughoutLifetime();
            shotTrails.put(entityId, trail);
        }
    }

    /**
     * Plays the effects a shot starts with. They are not part of the shot
     * model, the sparks and the smoke of a strike outlast the bolt itself.
     *
     * @param shot the shot
     * @param position where the shot is
     * @param hitsHere whether the shot hits where it starts, not so for
     * lightning on its way to a target
     */
    private void playShotEffects(Shot shot, Vector3f position, boolean hitsHere) {
        EffectManagerState effectManagerState = stateManager.getState(EffectManagerState.class);
        if (effectManagerState == null) {
            return;
        }

        // The effect generates its elements every turn it lives, an Inferno burns on that way
        VisualEffect creation = effectManagerState.load(nodeShots, position.clone(), shot.getCreationEffectId(), false);
        if (creation != null) {
            creation.generateThroughoutLifetime();
        }

        // A shot processed at its start hits there, a lightning strike for example
        if (hitsHere && shot.getShotProcessFlags().contains(Shot.ShotProcessFlag.AT_START)) {
            effectManagerState.load(nodeShots, position.clone(), shot.getHitThingEffectId(), false);
        }
    }

    /**
     * A temple's reward appears in the room's first effect. Not shown in the
     * fog of war.
     */
    private void showSacrificeRewardEffect(GameEvent event) {
        Room room = kwdFile.getRoomById(event.subjectId);
        if (room != null && !room.getEffects().isEmpty() && fogOfWarInformation.isVisible(event.position)) {
            Vector3f location = WorldUtils.pointToVector3f(event.position).addLocal(0, WorldUtils.FLOOR_HEIGHT, 0);
            stateManager.getState(EffectManagerState.class).load(nodeObjects, location, room.getEffects().get(0), false);
        }
    }

    private void updateCreatureModelAnimation(Spatial object, Entity e) {
        CreatureViewState viewState = e.get(CreatureViewState.class);

        Creature creature = kwdFile.getCreature(viewState.creatureId);
        applyThingLight(e.getId(), object, creature.getLight(), LightConstants.CREATURE_LIGHT_INTENSITY);
        IEntityViewControl control = object.getControl(IEntityViewControl.class);
        boolean wasAlreadyDead = control.getCurrentState() == Creature.AnimationType.DEATH_POSE;
        control.setTargetState(viewState.state);
        setTortureWheelSpin(object, viewState.state == Creature.AnimationType.TORTURED_WHEEL, true);
        if (viewState.state == Creature.AnimationType.TORTURED_CHAIR_SKELETON) {
            shockedCreatures.add(object);
        } else {
            shockedCreatures.remove(object);
        }

        updateDazedEffect(object, viewState, e.get(Position.class));

        // Trigger the death effects once, when the creature actually dies
        if (!wasAlreadyDead && viewState.state == Creature.AnimationType.DEATH_POSE) {
            showDeathEffects(object, control);
        }

        // Dead bodies are charred
        if (viewState.state == Creature.AnimationType.DEATH_POSE) {
            CharredOverlay.apply(object, assetManager);
        }
        applyFogCullHint(object, WorldUtils.vectorToPoint(e.get(Position.class).position), true);
    }

    /**
     * Like the original, a dying creature plays its own death effect where it is, and the body it leaves gets a
     * pool of blood once, on the floor under the head of the shown animation. A creature without a head point, like
     * the knights, gets the pool where it is.
     */
    private void showDeathEffects(Spatial object, IEntityViewControl control) {
        EffectManagerState effectManagerState = stateManager.getState(EffectManagerState.class);
        Vector3f position = object.getWorldTranslation();
        effectManagerState.load(nodeCreatures, position.clone(), control.getDeathEffectId(), false, control.getOwnerId());

        Vector3f bloodPool = position.clone();
        Vector3f head = new Vector3f();
        if (object instanceof Node creatureNode && AnimationLoader.getControlPoint(creatureNode, HEAD_CONTROL_POINT, head) != null) {
            creatureNode.localToWorld(head, head);
            bloodPool.set(head.x, position.y, head.z);
        }
        effectManagerState.load(nodeCreatures, bloodPool, BLOOD_POOL_EFFECT_ID, false, control.getOwnerId());
    }

    /**
     * A creature that lands stunned from the hand gets the dazed stars over its head, once per landing. The
     * creature gets a new model when it is dropped, so whether the stars were already played is remembered on the
     * model until the creature gets up.
     */
    private void updateDazedEffect(Spatial object, CreatureViewState viewState, Position position) {
        if (viewState.state != Creature.AnimationType.FALLBACK) {
            object.setUserData(DAZED_NODE_NAME, null);
            return;
        }
        Creature creature = kwdFile.getCreature(viewState.creatureId);
        if (position.position.y > WorldUtils.FLOOR_HEIGHT || creature.getAttributes().getStunDuration() == 0
                || object.getUserData(DAZED_NODE_NAME) != null || !(object instanceof Node creatureNode)) {
            return;
        }
        object.setUserData(DAZED_NODE_NAME, true);
        Node dazedNode = getDazedEffectNode(creatureNode, creature);
        stateManager.getState(EffectManagerState.class).load(dazedNode, null, DAZED_EFFECT_ID, false);

        // Like the original, the stars follow the head's control point while the creature falls over
        HeadFollowControl headFollowControl = dazedNode.getControl(HeadFollowControl.class);
        headFollowControl.setEnabled(true);
        headFollowControl.update(0);
    }

    /**
     * The node at the creature's head that holds its dazed stars. Changing the animation removes all the
     * creature's children that aren't marked as kept, so the stars get a kept node of their own.
     */
    private static Node getDazedEffectNode(Node creatureNode, Creature creature) {
        Node dazedNode = (Node) creatureNode.getChild(DAZED_NODE_NAME);
        if (dazedNode == null) {
            dazedNode = new Node(DAZED_NODE_NAME);
            dazedNode.setUserData(AssetUtils.USER_DATA_KEY_REMOVABLE, false);
            dazedNode.addControl(new HeadFollowControl(creature.getAttributes().getHeight()));
            creatureNode.attachChild(dazedNode);
        }
        return dazedNode;
    }

    /**
     * Keeps a node at the head's control point while the creature moves, like the original ties the dazed stars to
     * the control point. Some creatures, like the knights, have no head point, for them the front of the fallen
     * body is used. Stops once the effects on the node are gone.
     */
    private static final class HeadFollowControl extends AbstractControl {

        private final float height;
        private final Vector3f head = new Vector3f();

        private HeadFollowControl(float height) {
            this.height = height;
        }

        @Override
        protected void controlUpdate(float tpf) {
            if (((Node) spatial).getQuantity() == 0) {
                setEnabled(false);
                return;
            }
            if (AnimationLoader.getControlPoint(spatial.getParent(), HEAD_CONTROL_POINT, head) == null
                    && AnimationLoader.getFrontPoint(spatial.getParent(), head) == null) {
                head.set(0, height, 0);
            }
            spatial.setLocalTranslation(head);
        }

        @Override
        protected void controlRender(RenderManager rm, ViewPort vp) {
        }
    }

    private void updateDoorModelState(Spatial object, Entity e) {
        DoorViewState viewState = e.get(DoorViewState.class);
        object.getControl(DoorViewControl.class).setTargetState(viewState);
        applyFogCullHint(object, WorldUtils.vectorToPoint(e.get(Position.class).position), true);
    }

    private void updateObjectModelState(Spatial object, Entity e) {
        ObjectViewState viewState = e.get(ObjectViewState.class);
        ObjectViewControl control = object.getControl(ObjectViewControl.class);

        if (control != null) {

            // Phew, maybe should be dynamic...
            if (control.getDataObject().getObjectId() != viewState.objectId) {
                control.setDataObject(kwdFile.getObject(viewState.objectId));
            }

            control.setTargetState(viewState);
        }
        setTortureWheelSpin(object, viewState.state == GameObject.State.TORTURE_WHEEL_SPIN, false);
        applyFogCullHint(object, WorldUtils.vectorToPoint(e.get(Position.class).position), viewState.visible);

        GameObject gameObject = kwdFile.getObject(viewState.objectId);
        if (LightConstants.OBJECT_LIGHTS_ENABLED) {
            applyThingLight(e.getId(), object, gameObject.getLight(), LightConstants.OBJECT_LIGHT_INTENSITY,
                    LightConstants.OBJECT_LIGHTS_PULSE, true);
        }
    }

    private void showGeneratedEffect(GeneratedEffect effect) {
        if (!isInitialized() || kwdFile.getEffect(effect.effectId()) == null
                || effect.effectId() == BLOOD_DRIP_EFFECT_ID && !unfinishedExtras) {
            return;
        }
        Vector3f position = getEffectPosition(effect);
        if (!fogOfWarInformation.isVisible(WorldUtils.vectorToPoint(position))) {
            return;
        }
        VisualEffect visual = stateManager.getState(EffectManagerState.class)
                .load(root, position, effect.effectId(), false);
        if (visual != null) {
            if (kwdFile.getEffect(effect.effectId()).getGenerationType() == Effect.GenerationType.CUBE_GEN) {
                visual.generateThroughoutLifetime();
            }
            visual.getEffectNode().rotate(0, effect.yaw(), 0);
        }
    }

    /**
     * Where a generated effect goes: at the control point of the entity's model when the shown animation has the
     * point, like the strike point of a melee hit (0x498E30), and at the effect's own position otherwise
     */
    private Vector3f getEffectPosition(GeneratedEffect effect) {
        Spatial spatial = effect.entity() != null ? getEntitySpatial(effect.entity()) : null;
        Vector3f point = new Vector3f();
        if (spatial instanceof Node model && AnimationLoader.getControlPoint(model, effect.controlPointId(), point) != null) {
            return root.worldToLocal(model.localToWorld(point, point), point);
        }
        return effect.position();
    }

    private void showPossessionEffect(GameEvent event) {
        if (!isInitialized() || event.entity == null) {
            return;
        }
        Shot shot = kwdFile.getShotById((short) event.subjectId);
        if (shot == null || shot.getProcessType() != Shot.ProcessType.POSSESS_CREATURE) {
            return;
        }
        // Instant possession shots have no ShotViewState. Use the client model, since
        // client entity data does not support individual component lookups.
        Spatial creature = getEntitySpatial(event.entity);
        if (creature != null && fogOfWarInformation.isVisible(WorldUtils.vectorToPoint(creature.getLocalTranslation()))) {
            playShotEffects(shot, creature.getLocalTranslation(), true);
        }
    }

    private void onGameEvent(EventType<GameEvent> type, GameEvent event) {
        if (event.type == GameEventType.CREATURE_LEVEL_UP && event.entity != null) {

            // The events come from the game loop's thread
            stateManager.getApplication().enqueue(() -> showLevelUpEffect(event.entity));
        } else if (event.type == GameEventType.SLAPPED && event.subjectKind == GameEvent.ThingFlag.CREATURE
                && event.entity != null && getEntityViewControl(event.entity) instanceof CreatureViewControl creature) {
            creature.playSlapRecoil();
        } else if (event.type == GameEventType.SACRIFICE_REWARD && event.position != null) {
            stateManager.getApplication().enqueue(() -> showSacrificeRewardEffect(event));
        } else if (event.type == GameEventType.CALL_TO_ARMS && event.entity != null) {
            stateManager.getApplication().enqueue(() -> showCallToArmsEffect(event.entity));
        } else if (event.type == GameEventType.SHOT_HIT && event.subjectKind == GameEvent.ThingFlag.SHOT) {
            stateManager.getApplication().enqueue(() -> showPossessionEffect(event));
        } else if (event.type == GameEventType.REAPER_GEM_TAKEN && event.entity != null) {
            stateManager.getApplication().enqueue(() -> showReaperGemEffect(event.entity));
        }
    }

    /**
     * Like the original (DKII.EXE 0x4744F0), the gem's beams start once at the gem pick-up control point of the
     * Reaper's animation and don't follow him. Without the point there are no beams.
     */
    private void showReaperGemEffect(EntityId entityId) {
        Spatial reaper = isInitialized() ? getEntitySpatial(entityId) : null;
        if (!(reaper instanceof Node reaperNode)) {
            return;
        }
        Vector3f point = AnimationLoader.getControlPoint(reaperNode, ControlPointType.GEM_PICKUP.getFirstId(), new Vector3f());
        if (point != null) {
            Vector3f location = nodeCreatures.worldToLocal(reaperNode.localToWorld(point, point), null);
            stateManager.getState(EffectManagerState.class).load(nodeCreatures, location, REAPER_GEM_EFFECT_ID, false);
        }
    }

    /**
     * The banner's effect, in its keeper's colour. Not shown in the fog of war.
     */
    private void showCallToArmsEffect(EntityId entityId) {

        // The client must not look up components from the entity data, the banner's control knows its owner
        IEntityViewControl banner = isInitialized() ? getEntityViewControl(entityId) : null;
        if (banner == null || banner.getSpatial() == null) {
            return;
        }
        Vector3f location = banner.getSpatial().getLocalTranslation();
        if (fogOfWarInformation.isVisible(WorldUtils.vectorToPoint(location))) {
            stateManager.getState(EffectManagerState.class).load(nodeObjects, location.clone(), CALL_TO_ARMS_EFFECT_ID, false, banner.getOwnerId());
        }
    }

    /**
     * Like the original, the level up effect starts once at the creature's position and doesn't follow it. Not
     * shown for creatures in the fog of war or without a model (e.g. in the hand).
     */
    private void showLevelUpEffect(EntityId entityId) {
        Spatial creature = isInitialized() ? getEntitySpatial(entityId) : null;
        if (creature == null) {
            return;
        }
        Vector3f location = creature.getLocalTranslation();
        if (fogOfWarInformation.isVisible(WorldUtils.vectorToPoint(location))) {
            stateManager.getState(EffectManagerState.class).load(nodeCreatures, location.clone(), LEVEL_UP_EFFECT_ID, false);
        }
    }

    /**
     * The thing-light formula, for objects/creatures. Shots
     * and slab lights aren't wired here: there is no shot rendering and no slab-light data in this
     * codebase's parser. Everything else is implemented: the
     * colour-non-zero enable rule, over-bright bits, the player colour of
     * {@code PLAYER_COLOURED} lights, radius scale and pulse/flicker.
     */
    private void applyThingLight(EntityId id, Spatial object, Light light, float intensity) {
        applyThingLight(id, object, light, intensity, true, false);
    }

    /**
     * @param honourPulse false drops the data's PULSE/FLICKER request, as the
     * original does for object lights (the dungeon heart glow is constant)
     */
    private void applyThingLight(EntityId id, Spatial object, Light light, float intensity, boolean honourPulse, boolean objectLight) {
        LightRules lightRules = getLightRules();
        if (!LightConstants.isLightEnabled(light)) {
            trackedLights.remove(id);
            lightOwners.remove(id);
            if (lightRules != null) {
                lightRules.removeThingLight(id);
            }
            return;
        }
        trackedLights.put(id, new TrackedLight(object, light, intensity, honourPulse, objectLight));
        if (lightRules == null) {
            // Map still loading: update() creates the light as soon as the
            // map is ready, without waiting for the entity to change again
            // (an idle imp might never)
            return;
        }

        // A PLAYER_COLOURED light takes the owner's colour, so a change of
        // owner (e.g. a converted creature) needs the light rebuilt
        // ...except the creature being possessed, whose light stays neutral
        boolean possessed = object == hiddenSpatial;
        boolean playerColoured = !possessed && light.getFlags().contains(Light.LightFlag.PLAYER_COLOURED);
        // The view control already watches the entity's Owner
        IEntityViewControl viewControl = playerColoured ? entityViewControls.get(id) : null;
        Short ownerId = viewControl != null ? Short.valueOf(viewControl.getOwnerId()) : null;
        if (playerColoured && lightRules.getThingLight(id) != null
                && !Objects.equals(lightOwners.get(id), ownerId)) {
            lightRules.removeThingLight(id);
        }

        Vector3f offset = LightConstants.toJmeOffset(light.getmKPos());
        if (lightRules.getThingLight(id) == null) {
            if (playerColoured) {
                lightOwners.put(id, ownerId);
            }
            LightSource source = lightRules.addThingLight(id, object.getLocalTranslation(), light, ownerId,
                    intensity, honourPulse, !possessed);
            source.setObjectLight(objectLight);
        } else {
            lightRules.updateThingLightPosition(id, object.getLocalTranslation(), offset);
        }
    }

    /**
     * Hides things standing on non-visible tiles.
     * There is no "visible through fog" per-thing flag anywhere in this
     * codebase's creature/object/door/trap data, so this applies uniformly,
     * with no exceptions.
     */
    private void applyFogCullHint(Spatial object, Point tile, boolean baseVisible) {
        if (object == hiddenSpatial) {
            object.setCullHint(Spatial.CullHint.Always);
            return;
        }
        boolean visible = baseVisible;
        if (visible) {
            visible = fogOfWarInformation.isVisible(tile);
        }
        object.setCullHint(visible ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
    }

    /**
     * Fog-of-war state isn't an entity component, so a tile transitioning
     * between explored/unexplored produces no {@link Position}/view-state
     * component change on the (typically stationary) entities standing on
     * it - the normal {@code updateObject*} paths above, which only run on
     * such a change, would otherwise never re-run for them. This is called
     * whenever fog notifies of newly-dirty tiles (mirroring how
     * {@code MapViewController} re-derives terrain for the same tiles) to
     * directly re-evaluate cull hint for every currently-tracked entity
     * sitting on one of them.
     */
    public void onTilesDirty(Point[] points) {
        if (points.length == 0 || entityViewControls.isEmpty()) {
            return;
        }
        Set<Point> dirty = new HashSet<>(Arrays.asList(points));
        for (IEntityViewControl control : entityViewControls.values()) {

            // From the control: its spatial stands at the entity's position, and an object's control has the latest view state
            Spatial spatial = control.getSpatial();
            Point tile = WorldUtils.vectorToPoint(spatial.getLocalTranslation());
            if (!dirty.contains(tile)) {
                continue;
            }
            boolean baseVisible = (!(control instanceof ObjectViewControl objectViewControl) || objectViewControl.getCurrentState().visible)
                    && isTrapShown(control);
            applyFogCullHint(spatial, tile, baseVisible);
            VisualEffect flames = candleFlames.get(control.getEntityId());
            if (flames != null) {
                flames.getEffectNode().setCullHint(spatial.getLocalCullHint());
            }
        }
    }

    /**
     * Hidden traps and blueprints are shown only to their owner
     *
     * @param control the view control of the entity
     * @return false if the entity is a trap the player doesn't get to see
     */
    private boolean isTrapShown(IEntityViewControl<?, ?> control) {
        return !(control instanceof TrapViewControl trapControl)
                || trapControl.getCurrentState().isShownTo(trapControl.getOwnerId(), playerId);
    }

    private void updateModelPosition(Spatial object, Entity e) {
        Position position = e.get(Position.class);
        object.setLocalTranslation(position.position);
        object.setLocalRotation(object.getLocalRotation().fromAngles(0, position.rotation, 0));
    }

    private void removeModel(Spatial spatial, Entity e) {
        spatial.removeFromParent();
        EffectManagerState effectManagerState = stateManager.getState(EffectManagerState.class);
        if (effectManagerState != null && spatial instanceof Node model) {
            effectManagerState.removeEffects(model);
        }

        // Stop driving the light first, or update() would re-create it
        trackedLights.remove(e.getId());
        lightOwners.remove(e.getId());
        LightRules lightRules = getLightRules();
        if (lightRules != null) {
            lightRules.removeThingLight(e.getId());
        }

        IEntityViewControl entityViewControl = entityViewControls.remove(e.getId());
        if (entityViewControl != null) {
            entityViewControl.cleanup();
        }
        IUnitFlowerControl unitFlowerControl = flowerControls.remove(e.getId());
        if (unitFlowerControl != null) {
            unitFlowerControl.cleanup();
        }
    }

    public void showUnitFlower(EntityId entityId, int interval) {

        // FIXME: We may not yet have the entity as visible, is this a problem?
        IUnitFlowerControl flowerControl = flowerControls.get(entityId);
        if (flowerControl != null) {
            flowerControl.show(interval);
        }
    }

    /**
     * Contains the static(ish) objects...
     */
    private final class ObjectModelContainer extends EntityContainer<Spatial> {

        public ObjectModelContainer(EntityData ed) {
            super(ed, Position.class, ObjectViewState.class); // Stuff with position is on the map
        }

        @Override
        protected Spatial addObject(Entity e) {
            logger.log(Level.TRACE, "ObjectModelContainer.addObject({0})", e);
            Spatial result = createObjectModel(e);
            updateObject(result, e);
            lightCandlestick(result, e);
            return result;
        }

        @Override
        protected void updateObject(Spatial object, Entity e) {
            logger.log(Level.TRACE, "ObjectModelContainer.updateObject({0})", e);
            updateModelPosition(object, e);
            updateObjectModelState(object, e);
        }

        @Override
        protected void removeObject(Spatial object, Entity e) {
            VisualEffect flames = candleFlames.remove(e.getId());
            if (flames != null) {
                flames.removeEffect();
            }
            removeModel(object, e);
        }

        Spatial[] getModels() {
            return getArray();
        }

    }

    /**
     * Contains the creatures...
     */
    private final class CreatureModelContainer extends EntityContainer<Spatial> {

        public CreatureModelContainer(EntityData ed) {
            super(ed, Position.class, CreatureViewState.class); // Stuff with position is on the map
        }

        @Override
        protected Spatial addObject(Entity e) {
            logger.log(Level.TRACE, "CreatureModelContainer.addObject({0})", e);
            Spatial result = createCreatureModel(e);
            updateObject(result, e);
            return result;
        }

        @Override
        protected void updateObject(Spatial object, Entity e) {
            logger.log(Level.TRACE, "CreatureModelContainer.updateObject({0})", e);
            updateModelPosition(object, e);
            if (e.get(CreatureViewState.class).state == Creature.AnimationType.TORTURED_WHEEL) {
                object.move(0, TORTURE_WHEEL_VICTIM_LIFT, 0);
            }
            updateCreatureModelAnimation(object, e);
        }

        @Override
        protected void removeObject(Spatial object, Entity e) {
            shockedCreatures.remove(object);
            removeModel(object, e);
        }

        Spatial[] getModels() {
            return getArray();
        }

    }

    /**
     * The creatures struck by lightning. Like in DK II (0x48BE50), arcs jump
     * over a struck creature's body for a game tick each time its animation
     * changes while its lightning timer runs. The object is when the shown
     * animation started.
     */
    private final class LightningStruckContainer extends EntityContainer<double[]> {

        public LightningStruckContainer(EntityData ed) {
            super(ed, LightningStruck.class, CreatureViewState.class);
        }

        @Override
        protected double[] addObject(Entity e) {

            // The animation may have changed already since the strike
            double[] stateStartTime = {Double.NEGATIVE_INFINITY};
            updateObject(stateStartTime, e);
            return stateStartTime;
        }

        @Override
        protected void updateObject(double[] stateStartTime, Entity e) {
            CreatureViewState viewState = e.get(CreatureViewState.class);
            LightningStruck struck = e.get(LightningStruck.class);
            if (viewState.stateStartTime > stateStartTime[0] && viewState.stateStartTime >= struck.startTime
                    && viewState.stateStartTime < struck.endTime
                    && creatureModelContainer.getObject(e.getId()) instanceof Node creature) {
                ProceduralMeshFactory.showLightningStruckArcs(creature, 1f / kwdFile.getGameLevel().getTicksPerSec(), assetManager);
            }
            stateStartTime[0] = viewState.stateStartTime;
        }

        @Override
        protected void removeObject(double[] stateStartTime, Entity e) {
            // The arcs go out by themselves
        }
    }

    /**
     * Contains the static doors...
     */
    private final class DoorModelContainer extends EntityContainer<Spatial> {

        private boolean stopped = false;

        public DoorModelContainer(EntityData ed) {
            super(ed, Position.class, DoorViewState.class); // Stuff with position is on the map
        }

        @Override
        public void stop() {
            stopped = true;
            super.stop();
        }

        @Override
        protected Spatial addObject(Entity e) {
            logger.log(Level.TRACE, "DoorModelContainer.addObject({0})", e);
            Spatial result = createDoorModel(e);
            updateObject(result, e);
            notifyTerrainOfDoor(e, true);
            return result;
        }

        @Override
        protected void updateObject(Spatial object, Entity e) {
            logger.log(Level.TRACE, "DoorModelContainer.updateObject({0})", e);
            updateModelPosition(object, e); // LOL, but ok
            updateDoorModelState(object, e);
        }

        @Override
        protected void removeObject(Spatial object, Entity e) {

            // A door that goes, destroyed or sold, leaves its death effect, a blueprint just vanishes
            DoorViewState viewState = e.get(DoorViewState.class);
            if (!stopped && viewState != null && !viewState.blueprint) {
                Door door = kwdFile.getDoorById(viewState.doorId);
                stateManager.getState(EffectManagerState.class).load(nodeDoors, object.getWorldTranslation().clone(),
                        door.getDeathEffectId(), false);
            }
            removeModel(object, e);
            notifyTerrainOfDoor(e, false);
        }

        Spatial[] getModels() {
            return getArray();
        }

        /**
         * The terrain next to a door is not bent, tell it about the door
         */
        private void notifyTerrainOfDoor(Entity e, boolean present) {
            PlayerMapViewState mapViewState = stateManager.getState(PlayerMapViewState.class);
            Position position = e.get(Position.class);
            if (mapViewState == null || !mapViewState.isMapLoaded() || position == null) {
                return; // The doors of the map file are known by the map loader itself
            }
            toniarts.openkeeper.utils.Point p = WorldUtils.vectorToPoint(position.position);
            mapViewState.getMapLoader().setDoor(p.x, p.y, present);
        }
    }

    /**
     * Contains the static traps...
     */
    private final class TrapModelContainer extends EntityContainer<Spatial> {

        public TrapModelContainer(EntityData ed) {
            super(ed, Position.class, TrapViewState.class); // Stuff with position is on the map
        }

        @Override
        protected Spatial addObject(Entity e) {
            logger.log(Level.TRACE, "TrapModelContainer.addObject({0})", e);
            Spatial result = createTrapModel(e);
            updateObject(result, e);
            return result;
        }

        @Override
        protected void updateObject(Spatial object, Entity e) {
            logger.log(Level.TRACE, "TrapModelContainer.updateObject({0})", e);
            TrapViewControl control = object.getControl(TrapViewControl.class);
            if (control != null) {
                control.setTargetState(e.get(TrapViewState.class));
            }
            updateModelPosition(object, e);
            //updateModelAnimation(object, e);
            applyFogCullHint(object, WorldUtils.vectorToPoint(e.get(Position.class).position), isTrapShown(control));
        }

        @Override
        protected void removeObject(Spatial object, Entity e) {
            removeModel(object, e);
        }

        Spatial[] getModels() {
            return getArray();
        }
    }

    /**
     * Watches for room-tied effects (currently only the hero gate's gem
     * holder swirl) and spawns them - fires identically regardless of
     * whether the map was loaded for the main menu or a real game, since
     * both attach a PlayerEntityViewState (or MainMenuEntityViewState).
     */
    private final class RoomEffectContainer extends EntityContainer<Boolean> {

        public RoomEffectContainer(EntityData ed) {
            super(ed, RoomEffect.class);
        }

        @Override
        protected Boolean addObject(Entity e) {
            logger.log(Level.TRACE, "RoomEffectContainer.addObject({0})", e);
            RoomEffect roomEffect = e.get(RoomEffect.class);
            // Effect 350 sits half a tile further than the gem holder's own
            // tile centre
            Vector3f location = WorldUtils.pointToVector3f(roomEffect.location)
                    .addLocal(0, WorldUtils.FLOOR_HEIGHT, 0.5f + roomEffect.offsetZ);
            VisualEffect visualEffect = stateManager.getState(EffectManagerState.class).load(root, location, roomEffect.effectId, !roomEffect.once,
                    Player.NEUTRAL_PLAYER_ID, roomEffect.emitOverLifetime);
            if (visualEffect != null && roomEffect.yaw != 0) {
                visualEffect.getEffectNode().rotate(0, roomEffect.yaw, 0);
            }
            return Boolean.TRUE;
        }

        @Override
        protected void updateObject(Boolean object, Entity e) {
            // Location/effect id never change after construction
        }

        @Override
        protected void removeObject(Boolean object, Entity e) {
            // Not individually removable today - only
            // EffectManagerState.clearActiveEffects() clears everything
        }
    }

    /**
     * Contains the shots, spells and missiles on their way or striking
     */
    private final class ShotModelContainer extends EntityContainer<Spatial> {

        public ShotModelContainer(EntityData ed) {
            super(ed, Position.class, ShotViewState.class);
        }

        @Override
        protected Spatial addObject(Entity e) {
            logger.log(Level.TRACE, "ShotModelContainer.addObject({0})", e);
            Spatial result = createShotModel(e);
            updateObject(result, e);
            return result;
        }

        @Override
        protected void updateObject(Spatial object, Entity e) {
            logger.log(Level.TRACE, "ShotModelContainer.updateObject({0})", e);
            updateModelPosition(object, e);
            applyFogCullHint(object, WorldUtils.vectorToPoint(e.get(Position.class).position), true);
        }

        @Override
        protected void removeObject(Spatial object, Entity e) {
            VisualEffect trail = shotTrails.remove(e.getId());
            if (trail != null) {
                trail.removeEffect();
            }
            removeModel(object, e);
        }
    }
}
