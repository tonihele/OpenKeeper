/*
 * Copyright (C) 2014-2018 OpenKeeper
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
package toniarts.openkeeper.view.control;

import com.jme3.anim.AnimComposer;
import com.jme3.anim.tween.action.Action;
import com.jme3.asset.AssetManager;
import com.jme3.math.Vector3f;
import com.jme3.renderer.RenderManager;
import com.jme3.renderer.ViewPort;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.EntityComponent;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.lang.System.Logger;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.CastShot;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.component.OnFire;
import toniarts.openkeeper.game.component.PortalGem;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.DropValidator;
import toniarts.openkeeper.game.controller.SlapRules;
import toniarts.openkeeper.game.controller.creature.CreatureController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.logic.CreatureViewSystem;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.sound.FootstepSounds;
import toniarts.openkeeper.game.sound.SoundEngine;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.gui.CursorFactory;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.KmfModelMarkers;
import toniarts.openkeeper.tools.convert.kmf.ControlPointType;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Creature.CreatureFlag;
import toniarts.openkeeper.tools.convert.map.CreatureSpell;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.utils.AssetUtils;
import toniarts.openkeeper.utils.Utils;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.view.animation.AnimationLoader;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.effect.PortalGemEffect;
import toniarts.openkeeper.view.text.EntityTextParser;

/**
 * View control that is intended specifically for creatures
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class CreatureViewControl extends EntityViewControl<Creature, Creature.AnimationType> {

    private static final long IN_HAND_SOUND_INTERVAL_MS = 8000;
    private static final long DIG_SOUND_RETRY_MS = 250;
    /**
     * The "firey head effect" at the fire points of a burning creature
     */
    private static final int FIRE_EFFECT_ID = 262;
    /**
     * The "Charge up Effect spiral" at the hand of a casting creature. DK II
     * has it in its data but never starts it
     */
    private static final int CHARGE_UP_EFFECT_ID = 211;
    /**
     * The charge up spiral's elements are 1 to 2.5 tiles across in the data,
     * made for something much bigger than a hand. At a fortieth of that the
     * spiral fits the hand
     */
    private static final float CHARGE_UP_SIZE_FACTOR = 0.025f;
    /**
     * The "Fire Flame Effect" DK II gives off around a burning creature
     * (0x48E160), here the charge up of the fire spells. Its flames rise
     * about a tile, at a third of their size and an eighth of their speed
     * they stay a small flame on the staff
     */
    private static final int FIRE_CHARGE_UP_EFFECT_ID = 88;
    private static final float FIRE_CHARGE_UP_SIZE_FACTOR = 0.3f;
    private static final float FIRE_CHARGE_UP_SPEED_FACTOR = 0.12f;
    /**
     * The "Frost Ball", never started by DK II, here the charge up of Freeze.
     * Its elements fly tiles away, slowed to a seventieth they stay around
     * the hand
     */
    private static final int FREEZE_CHARGE_UP_EFFECT_ID = 27;
    private static final float FREEZE_CHARGE_UP_SIZE_FACTOR = 0.12f;
    private static final float FREEZE_CHARGE_UP_SPEED_FACTOR = 0.015f;
    /**
     * The "Vampire Drain Charge.", never started by DK II, here the charge up
     * of Drain. Its element is 0.55 tiles across, about a sixteenth fits the
     * hand
     */
    private static final int DRAIN_CHARGE_UP_EFFECT_ID = 135;
    private static final float DRAIN_CHARGE_UP_SIZE_FACTOR = 0.06f;
    /**
     * The "Lightning charge up effect" DK II plays when the Lightning shot is
     * made, here also its charge up. Its elements are 0.7 tiles across, a
     * tenth fits the hand
     */
    private static final int LIGHTNING_CHARGE_UP_EFFECT_ID = 283;
    private static final float LIGHTNING_CHARGE_UP_SIZE_FACTOR = 0.1f;
    /**
     * The "Horney Eye Glow Effect" at the Horned Reaper's head point
     */
    private static final int EYE_GLOW_EFFECT_ID = 241;
    /**
     * How long the Horned Reaper's eyes glow when it goes into a fight, and
     * how long it has to be without an attack target before the next fight
     * makes them glow again, in seconds
     */
    private static final float EYE_GLOW_SECONDS = 3;
    private static final float EYE_GLOW_REST_SECONDS = 5;
    /**
     * The Horned Reaper's "firey feet effect", and its "steaming feet" on water
     */
    private static final int FIERY_FEET_EFFECT_ID = 268;
    private static final int STEAMING_FEET_EFFECT_ID = 282;
    /**
     * The "persistent fire step" a foot of the Horned Reaper leaves on the
     * floor
     */
    private static final int FIRE_STEP_EFFECT_ID = 292;
    /**
     * How close to the floor a foot point has to be to leave a fire step, in
     * tiles (0x5A3AA0)
     */
    private static final float FIRE_STEP_HEIGHT = 0.01f;
    /**
     * The skeletons DK II shows on the Electric Chair for the creatures that
     * don't have their own, picked at random for each shock
     */
    private static final ArtResource[] ELECTROCUTE_SKELETONS = {
        new ArtResource("Electrocute1", ArtResource.ArtResourceType.ANIMATING_MESH),
        new ArtResource("Electrocute2", ArtResource.ArtResourceType.ANIMATING_MESH),
        new ArtResource("Electrocute3", ArtResource.ArtResourceType.ANIMATING_MESH),
        new ArtResource("Electrocute4", ArtResource.ArtResourceType.ANIMATING_MESH),
        new ArtResource("Electrocute5", ArtResource.ArtResourceType.ANIMATING_MESH),
        new ArtResource("Electrocute6", ArtResource.ArtResourceType.ANIMATING_MESH)
    };

    private EffectManagerState effectManager;
    private Node portalGemNode;
    private PortalGemEffect portalGemEffect;
    private PortalGemEffect fireEffect;
    private PortalGemEffect chargeUpEffect;
    private short chargeUpSpellId;
    private final Map<Integer, PortalGemEffect> fieryFeetEffects = new HashMap<>();
    private PortalGemEffect eyeGlowEffect;
    private float eyeGlowLeft;
    private float timeWithoutTarget = EYE_GLOW_REST_SECONDS;
    private boolean markersRendered;
    private boolean unfinishedExtras;

    private double pickedAnimationTime;
    private Creature.AnimationType interruptedBySlap;
    private long nextInHandSound;
    private int researchSound = SoundEngine.NO_HANDLE;
    private int digSound = SoundEngine.NO_HANDLE;
    private long nextDigSound;
    private static final Logger LOGGER = System.getLogger(CreatureViewControl.class.getName());

    private float previousStepTime = -1;
    private boolean stepWarningLogged;
    private double angryStartTime;
    private Predicate<Spatial> firstPersonCheck = model -> false;
    private Predicate<Vector3f> waterCheck = position -> false;
    private final GameObject chickenObject;
    private boolean drawnAsChicken;
    private int ticksPerSecond;
    private Vector3f walkedFrom;
    private int playsDone;

    /**
     * Creates a creature view control
     *
     * @param entityId the creature entity
     * @param entityData the entity data
     * @param data the creature
     * @param animation the starting animation
     * @param chickenObject the object the Chicken spell turns creatures into,
     * can be {@code null}
     * @param assetManager the asset manager
     * @param textParser the tooltip parser, can be {@code null}
     */
    public CreatureViewControl(EntityId entityId, EntityData entityData, Creature data, Creature.AnimationType animation,
            GameObject chickenObject, AssetManager assetManager, EntityTextParser<Creature> textParser) {
        super(entityId, entityData, data, animation, assetManager, textParser);
        this.chickenObject = chickenObject;

        drawnAsChicken = isDrawnAsChicken();
    }

    private boolean isDrawnAsChicken() {
        return chickenObject != null && getEntity() != null && isChicken();
    }

    @Override
    protected Collection<Class<? extends EntityComponent>> getWatchedComponents() {
        Collection<Class<? extends EntityComponent>> components = super.getWatchedComponents();
        components.add(CreatureAi.class);
        components.add(CreatureImprisoned.class);
        components.add(CreatureComponent.class);
        components.add(CreatureViewState.class);
        components.add(TaskComponent.class);
        components.add(PortalGem.class);
        components.add(OnFire.class);
        components.add(CastShot.class);
        components.add(AttackTarget.class);
        components.add(Death.class);
        components.add(Health.class);
        return components;
    }

    @Override
    public DroppableStatus getDroppableStatus(IMapTileInformation tile, Terrain terrain, short playerId) {
        CreatureComponent creatureComponent = getEntity().get(CreatureComponent.class);
        boolean tool = creatureComponent != null && creatureComponent.tool;
        return DropValidator.canDrop(getEntity().get(Interaction.class), tool, tile, terrain, playerId) ? DroppableStatus.DROPPABLE : DroppableStatus.NOT_DROPPABLE;
    }

    @Override
    public boolean isSlappable(short playerId) {
        Interaction interaction = getEntity().get(Interaction.class);
        if (interaction == null || !interaction.slappable) {
            return false;
        }

        boolean imprisoned = getEntity().get(CreatureImprisoned.class) != null;
        return SlapRules.canSlapCreature(playerId, getOwnerId(), getControlId(), imprisoned);
    }

    @Override
    public void setSpatial(Spatial spatial) {
        clearPortalGemEffect();
        clearFireEffect();
        clearFieryFeet();
        clearChargeUpEffect();
        clearEyeGlow();
        super.setSpatial(spatial);

        // Play the starting animation
        if (spatial != null && currentState != null) {
            playAnimation(currentState);
        }
    }

    @Override
    public void cleanup() {
        playResearchSound(null);
        digSound = SoundEngine.NO_HANDLE;
        clearPortalGemEffect();
        clearFireEffect();
        clearFieryFeet();
        clearChargeUpEffect();
        clearEyeGlow();
        super.cleanup();
    }

    @Override
    public String getTooltip(short playerId) {
        return getText(playerId, "2841");
    }

    /**
     * The text the Query Tool shows of the creature, DK II's 0x48D340. Own
     * creatures show their name, blood group, wage and the gold they hold
     *
     * @param playerId the player asking
     * @return the text, empty for another keeper's creature
     */
    public String getQueryText(short playerId) {
        return getText(playerId, "2409");
    }

    private String getText(short playerId, String ownCreatureTextId) {

        // Like DK II, only own creatures, heroes and neutral creatures have a tooltip, other keepers' creatures have none
        String tooltip;
        if (getOwnerId() == playerId) {

            // The Horned Reaper has a text of its own (0x48D880, 0x48D340)
            tooltip = Utils.getMainTextResourceBundle().getString(
                    getDataObject().getFlags().contains(Creature.CreatureFlag.IS_HORNY) ? "2793" : ownCreatureTextId);
        } else if (getOwnerId() == Player.GOOD_PLAYER_ID) {
            tooltip = Utils.getMainTextResourceBundle().getString("2412");
        } else if (getOwnerId() == Player.NEUTRAL_PLAYER_ID) {
            tooltip = Utils.getMainTextResourceBundle().getString("2415");
        } else {
            return "";
        }

        return textParser.parseText(tooltip, getEntity(), getDataObject());
    }


    @Override
    public boolean isStopAnimation() {
        return super.isStopAnimation() || (currentState != Creature.AnimationType.WALK && currentState != Creature.AnimationType.DRUNKED_WALK
                && currentState != Creature.AnimationType.IN_HAND && !isWorkAnimation() && !isAngryAgain());
    }

    /**
     * Play the confirmed slap once, independently of the creature's ongoing activity.
     * The slap event already supplies the voice. Starting a normal recoil through
     * setTargetState would also play the combat hit sound.
     */
    public void playSlapRecoil() {
        if (spatial == null || spatial.getCullHint() == Spatial.CullHint.Always || targetState == null
                || !canRecoil(targetState) || drawnAsChicken || isChicken() || getEntity().get(Death.class) != null) {
            return;
        }
        ArtResource recoil = getDataObject().getAnimation(Creature.AnimationType.RECOIL_FORWARDS);
        if (recoil == null || recoil.getType() != ArtResource.ArtResourceType.ANIMATING_MESH) {
            return;
        }
        if (interruptedBySlap == null) {
            interruptedBySlap = targetState;
        }
        playAnimation(Creature.AnimationType.RECOIL_FORWARDS);
        // A missing model cannot signal the end of its animation.
        if (getAnimComposer() == null) {
            resumeAfterSlap();
        }
    }

    private static boolean canRecoil(Creature.AnimationType state) {
        return switch (state) {
            case IN_HAND, DRAGGED, DIE, DEATH_POSE, FALLBACK, STUNNED, GET_UP,
                    TORTURED_WHEEL, TORTURED_CHAIR, TORTURED_CHAIR_SKELETON -> false;
            default -> true;
        };
    }

    private static boolean isIdleOrMoving(Creature.AnimationType state) {
        return switch (state) {
            case STAND_STILL, IDLE_1, IDLE_2, IDLE_3, IDLE_4, IDLE_3_1, IDLE_4_1, DRUNKED_IDLE,
                    WALK, RUN, DRUNKED_WALK, STEALTH_WALK, BACK_OFF -> true;
            default -> false;
        };
    }

    private void resumeAfterSlap() {
        boolean unchanged = interruptedBySlap == targetState;
        interruptedBySlap = null;
        if (unchanged) {
            playAnimation(targetState);
        } else {
            setTargetState(targetState);
        }
    }

    private void playAnimation(Creature.AnimationType animation) {
        CreatureViewState viewState = getEntity().get(CreatureViewState.class);
        pickedAnimationTime = viewState != null ? viewState.stateStartTime : 0;
        AnimationLoader.playAnimation(getSpatial(), getAnimationData(animation), assetManager);
        if (getAnimationData(animation) == getDataObject().getAnimation(animation) && getDataObject().getFlags().contains(CreatureFlag.IS_UNIQUE)) {
            CreatureVariantTextures.apply(getSpatial(), assetManager);
        }
        CreatureAi creatureAi = getEntity().get(CreatureAi.class);
        angryStartTime = creatureAi != null ? creatureAi.stateStartTime : 0;
        isAnimationPlaying = true;
        currentState = animation;
        previousStepTime = -1;
        playsDone = 0;
    }

    @Override
    public void onAnimationCycleDone() {
        playsDone++;
    }

    @Override
    protected void controlUpdate(float tpf) {
        super.controlUpdate(tpf);
        if (interruptedBySlap != null && !isAnimationPlaying) {
            resumeAfterSlap();
        }
        markersRendered = false;
        updatePortalGemEffect(tpf);
        updateFireEffect(tpf);
        updateFieryFeet(tpf);
        updateChargeUpEffect(tpf);
        updateEyeGlow(tpf);

        // A gambler can pick the same animation again
        CreatureViewState viewState = getEntity().get(CreatureViewState.class);
        if (viewState != null && viewState.state == currentState && viewState.stateStartTime != pickedAnimationTime) {
            playAnimation(currentState);
        }

        // The Chicken spell changes the look, and back again when it wears off
        boolean nowChicken = isDrawnAsChicken();
        if (nowChicken != drawnAsChicken) {
            ArtResource before = currentState != null ? getAnimationData(currentState) : null;
            drawnAsChicken = nowChicken;
            if (interruptedBySlap != null) {
                interruptedBySlap = null;
                currentState = targetState;
            }
            if (currentState != null && before != getAnimationData(currentState)) {
                playAnimation(currentState);
            }
        }

        // A prisoner can get angry again on the very tick it was done with it
        if (targetState == currentState && isAngryPrisoner() && getEntity().get(CreatureAi.class).stateStartTime != angryStartTime) {
            playAnimation(currentState);
        }

        // A creature in the hand talks, one line every few seconds as long as it is held. It is heard at the hand
        if (currentState == Creature.AnimationType.IN_HAND) {
            long now = System.currentTimeMillis();
            if (now >= nextInHandSound) {
                nextInHandSound = now + IN_HAND_SOUND_INTERVAL_MS;
                String category = getDataObject().getSoundCategory();
                if (category != null && !category.isEmpty()) {
                    SoundManager.playSound(category, ThingSounds.IN_HAND);
                }
            }
        } else {
            nextInHandSound = 0;
        }

        playDigSound();
        playFootsteps();
        playWalk(tpf);
    }

    /**
     * The walk and run play as fast as the creature walks
     */
    private void playWalk(float tpf) {
        if (spatial == null) {
            return;
        }
        Vector3f position = spatial.getWorldTranslation();
        if (walkedFrom == null) {
            walkedFrom = position.clone();
        }
        float speed = getWalkSpeed(position.x - walkedFrom.x, position.z - walkedFrom.z, tpf);
        walkedFrom.set(position);
        for (Spatial child : ((Node) spatial).getChildren()) {
            AnimComposer animComposer = child.getControl(AnimComposer.class);
            if (animComposer != null && animComposer.getGlobalSpeed() != speed) {
                animComposer.setGlobalSpeed(speed);
            }
        }
    }

    /**
     * How fast the shown animation plays for a step of the creature. DK II
     * (0x48BE50, 0x4B41E0) plays the walk and the run by the speed of the
     * creature: the start distance of the animation is the speed, in 1/4096
     * tiles a second, at which its frames play at their own frame rate. A step
     * is measured as its longer side plus half the shorter one, and the
     * animation plays less than a cycle a tick. Without a start distance it
     * doesn't play. Other animations play as they are.
     *
     * @param dx the step along x, in tiles
     * @param dz the step along z, in tiles
     * @param tpf how long the step took, in seconds
     * @return the speed for the animation, 1 plays it at
     * {@link KmfModelLoader#FRAMES_PER_SECOND}
     */
    float getWalkSpeed(float dx, float dz, float tpf) {

        // A chicken has only its walk, standing it holds still on it
        if (drawnAsChicken && currentState == Creature.AnimationType.STAND_STILL) {
            return 0;
        }
        ArtResource animation = getAnimationData(currentState);
        if ((currentState != Creature.AnimationType.WALK && currentState != Creature.AnimationType.RUN) || animation == null) {
            return 1;
        }
        Number startDistance = animation.getData(ArtResource.KEY_START_DIST);
        Number fps = animation.getData(ArtResource.KEY_FPS);
        if (startDistance == null || startDistance.floatValue() <= 0 || fps == null || tpf <= 0) {
            return 0;
        }

        float longer = Math.max(Math.abs(dx), Math.abs(dz));
        float shorter = Math.min(Math.abs(dx), Math.abs(dz));
        float framesPerSecond = fps.floatValue() * (longer + shorter / 2) * 4096 / startDistance.floatValue() / tpf;
        Number frames = animation.getData(ArtResource.KEY_FRAMES);
        if (frames != null && ticksPerSecond > 0) {
            framesPerSecond = Math.min(framesPerSecond, frames.floatValue() * ticksPerSecond * 4095 / 4096);
        }
        return framesPerSecond / KmfModelLoader.FRAMES_PER_SECOND;
    }

    /** Supplies the level definitions for the carried portal gem's sparkles, the fire, the fiery feet, the charge up and the eye glow. */
    public void setEffectManager(EffectManagerState effectManager) {
        clearPortalGemEffect();
        clearFireEffect();
        clearFieryFeet();
        clearChargeUpEffect();
        clearEyeGlow();
        this.effectManager = effectManager;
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

    private void updatePortalGemEffect(float tpf) {
        if (!(spatial instanceof Node node) || effectManager == null
                || getEntity().get(PortalGem.class) == null || getEntity().get(Death.class) != null
                || currentState == Creature.AnimationType.DEATH_POSE
                || currentState == Creature.AnimationType.IN_HAND) {
            clearPortalGemEffect();
            return;
        }
        if (portalGemEffect == null) {
            var effect = effectManager.getKwdFile().getEffect(PortalGemEffect.EFFECT_ID);
            if (effect == null) {
                return;
            }
            portalGemNode = new Node("Carried portal gem");
            // Animation changes hide model children; this attachment must survive them.
            portalGemNode.setUserData(AssetUtils.USER_DATA_KEY_REMOVABLE, false);
            node.attachChild(portalGemNode);
            portalGemEffect = new PortalGemEffect(effectManager);
            portalGemNode.attachChild(portalGemEffect);
        }
        portalGemEffect.advance(tpf);
    }

    /**
     * A creature on fire gives off the firey head effect at each of its fire
     * points every time it is drawn (DKII.EXE 0x5A3AA0, with the flag 0x48BE50
     * sets while the creature's fire timer runs)
     */
    private void updateFireEffect(float tpf) {
        if (!(spatial instanceof Node node) || effectManager == null
                || getEntity().get(OnFire.class) == null || getEntity().get(Death.class) != null
                || currentState == Creature.AnimationType.DEATH_POSE
                || currentState == Creature.AnimationType.IN_HAND) {
            clearFireEffect();
            return;
        }
        if (fireEffect == null) {
            if (effectManager.getKwdFile().getEffect(FIRE_EFFECT_ID) == null) {
                return;
            }
            fireEffect = new PortalGemEffect(effectManager, FIRE_EFFECT_ID);
            // Animation changes hide model children; this attachment must survive them.
            fireEffect.setUserData(AssetUtils.USER_DATA_KEY_REMOVABLE, false);
            node.attachChild(fireEffect);
        }
        fireEffect.advance(tpf);
    }

    private void clearFireEffect() {
        if (fireEffect != null) {
            fireEffect.clear();
            fireEffect.removeFromParent();
            fireEffect = null;
        }
    }

    /**
     * The Horned Reaper's feet burn all the time. DK II sets the flag for it
     * from the creature's IS_HORNY flag (0x48BE50) and the renderer makes the
     * effects at the feet points every time the creature is drawn (0x5A3AA0)
     */
    private void updateFieryFeet(float tpf) {
        if (!(spatial instanceof Node node) || effectManager == null
                || !getDataObject().getFlags().contains(CreatureFlag.IS_HORNY)
                || getEntity().get(Death.class) != null
                || currentState == Creature.AnimationType.DEATH_POSE
                || currentState == Creature.AnimationType.IN_HAND) {
            clearFieryFeet();
            return;
        }
        if (fieryFeetEffects.isEmpty()) {
            for (int effectId : new int[]{FIERY_FEET_EFFECT_ID, STEAMING_FEET_EFFECT_ID, FIRE_STEP_EFFECT_ID}) {
                if (effectManager.getKwdFile().getEffect(effectId) != null) {
                    PortalGemEffect effect = new PortalGemEffect(effectManager, effectId);
                    // Animation changes hide model children; this attachment must survive them.
                    effect.setUserData(AssetUtils.USER_DATA_KEY_REMOVABLE, false);
                    node.attachChild(effect);
                    fieryFeetEffects.put(effectId, effect);
                }
            }
        }
        for (PortalGemEffect effect : fieryFeetEffects.values()) {
            effect.advance(tpf);
        }
    }

    private void clearFieryFeet() {
        for (PortalGemEffect effect : fieryFeetEffects.values()) {
            effect.clear();
            effect.removeFromParent();
        }
        fieryFeetEffects.clear();
    }

    /**
     * Like DK II (0x5A3AA0), the feet give off the steaming feet on a water
     * tile and the fiery feet elsewhere. Off water, every feet point at floor
     * height also leaves a fire step
     */
    private void requestFieryFeet(Node root) {
        boolean water = waterCheck.test(root.getWorldTranslation());
        PortalGemEffect feet = fieryFeetEffects.get(water ? STEAMING_FEET_EFFECT_ID : FIERY_FEET_EFFECT_ID);
        PortalGemEffect step = water ? null : fieryFeetEffects.get(FIRE_STEP_EFFECT_ID);

        // The feet points follow each other from the first feet id
        Vector3f footPoint = new Vector3f();
        for (int id = ControlPointType.FIERY_FEET.getFirstId(); id <= ControlPointType.FIERY_FEET.getLastId()
                && AnimationLoader.getControlPoint(root, id, footPoint) != null; id++) {
            root.localToWorld(footPoint, footPoint);
            if (feet != null) {
                feet.request(footPoint);
            }
            if (step != null && Math.abs(footPoint.y - WorldUtils.FLOOR_HEIGHT) < FIRE_STEP_HEIGHT) {
                step.request(footPoint);
            }
        }
    }

    /**
     * A casting creature charges its spell up at its hand, the first launch
     * point, from the start of the cast until the shot leaves. DK II has the
     * point and the effects but never shows a charge up, and no data links a
     * spell to one. Which spell gets which effect is OpenKeeper's choice, by
     * the shot of the spell: fire for the Fireball and the Firebombs, the
     * frost, drain and lightning effects for Freeze, Drain and Lightning, and
     * the spiral for the others. It only shows with the unfinished extras on
     */
    private void updateChargeUpEffect(float tpf) {
        CastShot castShot = getEntity().get(CastShot.class);
        if (!unfinishedExtras || !(spatial instanceof Node node) || effectManager == null
                || castShot == null || getEntity().get(Death.class) != null
                || currentState == Creature.AnimationType.DEATH_POSE
                || currentState == Creature.AnimationType.IN_HAND) {
            clearChargeUpEffect();
            return;
        }
        if (chargeUpSpellId != castShot.creatureSpellId) {
            clearChargeUpEffect();
        }
        if (chargeUpEffect == null) {
            CreatureSpell spell = effectManager.getKwdFile().getCreatureSpellById(castShot.creatureSpellId);
            int effectId = CHARGE_UP_EFFECT_ID;
            float sizeFactor = CHARGE_UP_SIZE_FACTOR;

            // The elements of the spiral, drain and lightning effects don't move
            float speedFactor = 1;
            switch (spell != null ? spell.getShotTypeId() : 0) {
                case 1, 16, 56 -> {
                    effectId = FIRE_CHARGE_UP_EFFECT_ID;
                    sizeFactor = FIRE_CHARGE_UP_SIZE_FACTOR;
                    speedFactor = FIRE_CHARGE_UP_SPEED_FACTOR;
                }
                case 8 -> {
                    effectId = FREEZE_CHARGE_UP_EFFECT_ID;
                    sizeFactor = FREEZE_CHARGE_UP_SIZE_FACTOR;
                    speedFactor = FREEZE_CHARGE_UP_SPEED_FACTOR;
                }
                case 42 -> {
                    effectId = DRAIN_CHARGE_UP_EFFECT_ID;
                    sizeFactor = DRAIN_CHARGE_UP_SIZE_FACTOR;
                }
                case 30 -> {
                    effectId = LIGHTNING_CHARGE_UP_EFFECT_ID;
                    sizeFactor = LIGHTNING_CHARGE_UP_SIZE_FACTOR;
                }
            }
            if (effectManager.getKwdFile().getEffect(effectId) == null) {
                return;
            }
            chargeUpSpellId = castShot.creatureSpellId;
            chargeUpEffect = new PortalGemEffect(effectManager, effectId);
            chargeUpEffect.setSizeFactor(sizeFactor);
            chargeUpEffect.setSpeedFactor(speedFactor);
            // Animation changes hide model children; this attachment must survive them.
            chargeUpEffect.setUserData(AssetUtils.USER_DATA_KEY_REMOVABLE, false);
            node.attachChild(chargeUpEffect);
        }
        chargeUpEffect.advance(tpf);
    }

    private void clearChargeUpEffect() {
        if (chargeUpEffect != null) {
            chargeUpEffect.clear();
            chargeUpEffect.removeFromParent();
            chargeUpEffect = null;
        }
    }

    /**
     * The Horned Reaper's eyes glow for a moment when it goes into a fight, that
     * is when it gets an attack target after a while without one. A new target
     * in the same fight doesn't start the glow again. DK II has the head point
     * (7000) and the effect in its data but never starts it, so it only shows
     * with the unfinished extras on
     */
    private void updateEyeGlow(float tpf) {
        if (!unfinishedExtras || !(spatial instanceof Node node) || effectManager == null
                || !getDataObject().getFlags().contains(CreatureFlag.IS_HORNY)) {
            clearEyeGlow();
            return;
        }
        boolean fighting = getEntity().get(AttackTarget.class) != null;
        if (fighting && timeWithoutTarget >= EYE_GLOW_REST_SECONDS) {
            eyeGlowLeft = EYE_GLOW_SECONDS;
        }
        timeWithoutTarget = fighting ? 0 : timeWithoutTarget + tpf;
        eyeGlowLeft = Math.max(0, eyeGlowLeft - tpf);
        if (eyeGlowLeft <= 0 || getEntity().get(Death.class) != null) {
            clearEyeGlow();
            return;
        }
        if (eyeGlowEffect == null) {
            if (effectManager.getKwdFile().getEffect(EYE_GLOW_EFFECT_ID) == null) {
                return;
            }
            eyeGlowEffect = new PortalGemEffect(effectManager, EYE_GLOW_EFFECT_ID);
            // Animation changes hide model children; this attachment must survive them.
            eyeGlowEffect.setUserData(AssetUtils.USER_DATA_KEY_REMOVABLE, false);
            node.attachChild(eyeGlowEffect);
        }
        eyeGlowEffect.advance(tpf);
    }

    private void clearEyeGlow() {
        if (eyeGlowEffect != null) {
            eyeGlowEffect.clear();
            eyeGlowEffect.removeFromParent();
            eyeGlowEffect = null;
        }
    }

    @Override
    protected void controlRender(RenderManager renderManager, ViewPort viewPort) {
        if (markersRendered || spatial.getCullHint() == Spatial.CullHint.Always) {
            return;
        }

        markersRendered = true;

        Node root = (Node) spatial;
        if (fireEffect != null) {

            // The fire points follow each other from the first fire id in every model
            Vector3f firePoint = new Vector3f();
            for (int id = ControlPointType.FIRE.getFirstId(); id <= ControlPointType.FIRE.getLastId()
                    && AnimationLoader.getControlPoint(root, id, firePoint) != null; id++) {
                fireEffect.request(root.localToWorld(firePoint, firePoint));
            }
        }
        if (!fieryFeetEffects.isEmpty()) {
            requestFieryFeet(root);
        }

        // Creatures without the point, like the Elven Archer and the Monk, show no charge up
        Vector3f hand = chargeUpEffect != null
                ? AnimationLoader.getControlPoint(root, ControlPointType.LAUNCH_POINT.getFirstId(), new Vector3f()) : null;
        if (hand != null) {
            chargeUpEffect.follow(root.localToWorld(hand, hand));
        }

        Vector3f eyes = eyeGlowEffect != null
                ? AnimationLoader.getControlPoint(root, ControlPointType.REAPER_HEAD.getFirstId(), new Vector3f()) : null;
        if (eyes != null) {
            eyeGlowEffect.request(root.localToWorld(eyes, eyes));
        }
        if (portalGemEffect == null) {
            return;
        }

        Vector3f point = AnimationLoader.getControlPoint(
                root, KmfModelMarkers.PORTAL_GEM, new Vector3f());

        if (point != null) {
            portalGemEffect.request(root.localToWorld(point, point));
            return;
        }

        // Fall back to the markers for static models.
        spatial.depthFirstTraversal(child -> {
            if (Integer.valueOf(KmfModelMarkers.PORTAL_GEM)
                    .equals(child.getUserData(KmfModelMarkers.MARKER_ID))
                    && child.getCullHint() != Spatial.CullHint.Always) {
                portalGemEffect.request(child.getWorldTranslation());
            }
        });
    }

    private void clearPortalGemEffect() {
        if (portalGemEffect != null) {
            portalGemEffect.clear();
            portalGemEffect = null;
        }
        if (portalGemNode != null) {
            portalGemNode.removeFromParent();
            portalGemNode = null;
        }
    }

    /**
     * The digging sound is restarted when it ends so that it lasts as long as the work
     */
    private void playDigSound() {
        if (currentState != Creature.AnimationType.DIG || !isHeard()) {
            digSound = SoundEngine.NO_HANDLE;
            return;
        }
        // The possessed creature strikes blow by blow, each one brings its own sound
        if (firstPersonCheck.test(spatial)) {
            return;
        }
        // A dig that has no sound is not asked again on every frame
        long now = System.currentTimeMillis();
        if (now >= nextDigSound && (digSound == SoundEngine.NO_HANDLE || !SoundManager.isPlaying(digSound))) {
            digSound = ThingSounds.playCreature(getDataObject(), currentState, spatial.getWorldTranslation());
            nextDigSound = now + DIG_SOUND_RETRY_MS;
        }
    }

    /**
     * A creature out of sight is not heard, but the one the player looks out of
     * is, although its model is hidden
     */
    private boolean isHeard() {
        return spatial != null && (spatial.getCullHint() != Spatial.CullHint.Always || firstPersonCheck.test(spatial));
    }

    /**
     * A walking or running creature steps when the animation passes a footstep mark
     */
    private void playFootsteps() {
        int[] marks = FootstepSounds.getMarks(getDataObject(), currentState);
        if (marks == null || spatial == null || spatial.getCullHint() == Spatial.CullHint.Always) {
            previousStepTime = -1;
            return;
        }

        AnimComposer animComposer = getAnimComposer();
        Action action = animComposer != null ? animComposer.getCurrentAction() : null;
        if (action == null) {
            if (!stepWarningLogged) {
                stepWarningLogged = true;
                LOGGER.log(Logger.Level.WARNING, "No animation to follow for the footsteps of {0}", getDataObject().getName());
            }
            previousStepTime = -1;
            return;
        }

        float time = (float) animComposer.getTime(AnimComposer.DEFAULT_LAYER);
        if (previousStepTime >= 0) {
            int event = FootstepSounds.getStep(marks, previousStepTime, time, (float) action.getLength());
            if (event != FootstepSounds.NO_STEP && FootstepSounds.tryAcquire(System.currentTimeMillis())) {
                LOGGER.log(Logger.Level.DEBUG, "Footstep {0} of {1} at {2}", Integer.toHexString(event), getDataObject().getName(), time);
                Vector3f position = spatial.getWorldTranslation();
                ThingSounds.play(getDataObject().getSoundCategory(),
                        FootstepSounds.getEvent(event, waterCheck.test(position)), position);
            }
        }
        previousStepTime = time;
    }

    /**
     * @param waterCheck tells if a world position is on a water tile, creatures wade there
     */
    public void setWaterCheck(Predicate<Vector3f> waterCheck) {
        this.waterCheck = waterCheck;
    }

    /**
     * @param firstPersonCheck tells if a model is the one of the creature the
     * player looks out of
     */
    public void setFirstPersonCheck(Predicate<Spatial> firstPersonCheck) {
        this.firstPersonCheck = firstPersonCheck;
    }

    /**
     * @param ticksPerSecond the logic ticks a second of the level, the walk
     * and run play less than a cycle a tick
     */
    public void setTicksPerSecond(int ticksPerSecond) {
        this.ticksPerSecond = ticksPerSecond;
    }

    private AnimComposer getAnimComposer() {
        ArtResource animation = getDataObject().getAnimation(currentState);
        if (animation == null || !(spatial instanceof Node node)) {
            return null;
        }
        Spatial animNode = node.getChild(animation.getName());
        return animNode != null ? animNode.getControl(AnimComposer.class) : null;
    }

    /**
     * The paper of the library rustles for as long as the creature researches
     */
    private void playResearchSound(Creature.AnimationType state) {
        if (researchSound != SoundEngine.NO_HANDLE) {
            SoundManager.stopSound(researchSound);
            researchSound = SoundEngine.NO_HANDLE;
        }
        if (state == Creature.AnimationType.RESEARCHING) {
            researchSound = ThingSounds.play(ThingSounds.CATEGORY_LIBRARY, ThingSounds.ROOM_LIBRARY_PAPER,
                    spatial.getWorldTranslation());
        }
    }

    @Override
    public void setTargetState(Creature.AnimationType state) {
        super.setTargetState(state);
        if (interruptedBySlap != null) {
            // Work may give way to idling or walking on the same tick as the slap.
            // New actions such as attacks, pickup and death take over immediately.
            if (state == interruptedBySlap || isIdleOrMoving(state)) {
                return;
            }
            interruptedBySlap = null;
        }

        // Play immediately
        if (!Objects.equals(currentState, targetState)) {
            // Task and animation changes can arrive in the same client update.
            super.controlUpdate(0);
            playAnimation(state);
            if (isHeard()) {
                // Dummy training shares the melee animation, but has its own voice.
                TaskComponent task = getEntity().get(TaskComponent.class);
                Creature.AnimationType soundAnimation = state == Creature.AnimationType.MELEE_ATTACK
                        && task != null && task.taskType == TaskType.TRAIN && task.taskStarted && task.targetEntity == null
                        ? Creature.AnimationType.TRAINING : state;
                // Prisoners share the angry animation, but have their own reaction voice.
                int handle = state == Creature.AnimationType.ANGRY && getEntity().get(CreatureImprisoned.class) != null
                        ? ThingSounds.play(getDataObject().getSoundCategory(), ThingSounds.CREATURE_IMPRISONED,
                                spatial.getWorldTranslation())
                        : ThingSounds.playCreature(getDataObject(), soundAnimation, spatial.getWorldTranslation());
                digSound = state == Creature.AnimationType.DIG ? handle : SoundEngine.NO_HANDLE;
                nextDigSound = System.currentTimeMillis() + DIG_SOUND_RETRY_MS;
                playResearchSound(state);
            }
        }
    }

    @Override
    public int getSlapEffectId(short playerId) {
        return getDataObject().getSlapEffectId();
    }

     @Override
    public int getDeathEffectId() {
        return getDataObject().getDeathEffectId();
    }

    @Override
    public ArtResource getInHandIcon() {
        return getDataObject().getIcon1Resource();
    }

    @Override
    public ArtResource getInHandMesh() {
        return getAnimationData(Creature.AnimationType.IN_HAND);
    }

    @Override
    public CursorFactory.CursorType getInHandCursor() {
        return CursorFactory.CursorType.HOLD_THING;
    }

    @Override
    protected ArtResource getAnimationData(Creature.AnimationType state) {

        // A creature under the Chicken spell is drawn with the chicken object's mesh, also in hand,
        // but it dies with its own animations (0x48BE50)
        if (drawnAsChicken && state != Creature.AnimationType.DIE && state != Creature.AnimationType.DEATH_POSE) {
            return state == Creature.AnimationType.IN_HAND ? chickenObject.getInHandMeshResource() : chickenObject.getMeshResource();
        }
        ArtResource animation = getDataObject().getAnimation(state);
        if (animation == null && state == Creature.AnimationType.TORTURED_CHAIR_SKELETON) {
            return ELECTROCUTE_SKELETONS[ThreadLocalRandom.current().nextInt(ELECTROCUTE_SKELETONS.length)];
        }
        return animation;
    }

    /**
     * Whether the creature is a chicken, as by the Chicken spell
     *
     * @return true if the creature is a chicken
     */
    public boolean isChicken() {
        CreatureAi creatureAi = getEntity().get(CreatureAi.class);
        return creatureAi != null && creatureAi.getCreatureState() == CreatureState.CHICKEN;
    }

    /**
     * An angry prisoner plays the animation as many times as its state is
     * long, and then stays on the last frame until the state is over (DKII.EXE
     * 0x496AA0)
     */
    private boolean isAngryAgain() {
        return isAngryPrisoner() && playsDone < Math.round(getEntity().get(CreatureAi.class).stateDuration
                / CreatureController.getAnimationTime(getDataObject(), Creature.AnimationType.ANGRY));
    }

    private boolean isAngryPrisoner() {
        CreatureAi creatureAi = getEntity().get(CreatureAi.class);
        return currentState == Creature.AnimationType.ANGRY && creatureAi != null
                && creatureAi.getCreatureState() == CreatureState.IMPRISONED;
    }

    /**
     * Whether the creature is at its full health
     *
     * @return true if the creature has all of its health
     */
    public boolean isAtFullHealth() {
        Health health = getEntity().get(Health.class);
        return health != null && health.health == health.maxHealth;
    }

    private boolean isWorkAnimation() {
        CreatureAi creatureAi = getEntity().get(CreatureAi.class);
        if (creatureAi != null && !isPlayedOut()) {
            CreatureState state = creatureAi.getCreatureState();

            // Dancing in the Casino, the jackpot celebration and sleeping go on until the state changes. DK II starts
            // the sleep action again each time it ends (0x46FA60)
            return state == CreatureState.WORK || state == CreatureState.DANCING || state == CreatureState.CELEBRATING
                    || state == CreatureState.SLEEPING || state == CreatureState.RECUPERATING;
        }
        return false;
    }

    /**
     * A gambler plays its animation four times and the big winner its dance
     * once. The next animation only comes on a game turn, until then they stay
     * on the last frame instead of starting another play (DKII.EXE 0x496AA0)
     */
    private boolean isPlayedOut() {
        TaskComponent task = getEntity().get(TaskComponent.class);
        if (task != null && task.taskType == TaskType.GAMBLE) {
            return playsDone >= CreatureViewSystem.GAMBLE_PLAYS;
        }
        CreatureAi creatureAi = getEntity().get(CreatureAi.class);
        return currentState == Creature.AnimationType.DANCE && creatureAi != null
                && creatureAi.getCreatureState() == CreatureState.CELEBRATING && playsDone > 0;
    }

}
