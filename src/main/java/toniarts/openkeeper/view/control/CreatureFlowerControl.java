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
package toniarts.openkeeper.view.control;

import com.jme3.asset.AssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.simsilica.es.EntityComponent;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.util.Collection;
import java.util.function.IntFunction;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.PlayerObjective;
import toniarts.openkeeper.game.component.PortalGem;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.component.Turncoat;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Player;

/**
 * Unit flower control for creatures
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class CreatureFlowerControl extends UnitFlowerControl<Creature> {

    enum Status {

        LEVEL, ACTIVITY, MOOD, REASON, PRIORITY
    }

    /**
     * DK II steps the middle icon every 333 milliseconds (DKII.EXE 0x596410)
     */
    private static final float CHANGE_STATUS_INTERVAL = 0.333f;
    private static final float REDRAW_INTERVAL = 0.1f;
    private static final long TURNCOAT_BLINK_MILLIS = 333;

    private short currentDrawnOwnerId;
    private float timeCurrentStatusVisible = 0;
    private float timeCurrentVisible = 0;
    private Status currentStatus = Status.LEVEL;

    public CreatureFlowerControl(EntityId entityId, EntityData entityData, Creature data, AssetManager assetManager) {
        this(entityId, entityData, data, assetManager, ownerId -> getPlayerColor((short) ownerId));
    }

    // Package-private so scene tests can supply a synthetic palette without converted assets.
    CreatureFlowerControl(EntityId entityId, EntityData entityData, Creature data, AssetManager assetManager,
            IntFunction<ColorRGBA> playerColors) {
        super(entityId, entityData, data, assetManager, playerColors);
        currentDrawnOwnerId = getOwnerId();
    }

    @Override
    protected Collection<Class<? extends EntityComponent>> getWatchedComponents() {
        Collection<Class<? extends EntityComponent>> components = super.getWatchedComponents();
        components.add(CreatureAi.class);
        components.add(CreatureComponent.class);
        components.add(TaskComponent.class);
        components.add(PlayerObjective.class);
        components.add(PortalGem.class);
        components.add(CreatureExperience.class);
        components.add(CreatureMood.class);
        components.add(Turncoat.class);
        components.add(Unconscious.class);
        return components;
    }

    /**
     * Get the player whose color the flower shows. A turncoat blinks between
     * its owner's and the caster's colors
     *
     * @return the player id for the flower color
     */
    @Override
    protected short getOwnerId() {
        return getFlowerColorPlayerId(super.getOwnerId(), getEntity().get(Turncoat.class), System.currentTimeMillis());
    }

    /**
     * Get the player whose color the flower shows. A turncoat shows the
     * caster's color every other {@value #TURNCOAT_BLINK_MILLIS} milliseconds
     * and its owner's color in between. A neutral creature keeps cycling the
     * neutral colors
     *
     * @param ownerId the creature owner
     * @param turncoat the turncoat spell on the creature, can be {@code null}
     * @param timeMillis the current time in milliseconds
     * @return the player id for the flower color
     */
    static short getFlowerColorPlayerId(short ownerId, Turncoat turncoat, long timeMillis) {
        if (turncoat == null || ownerId == Player.NEUTRAL_PLAYER_ID) {
            return ownerId;
        }
        if ((timeMillis / TURNCOAT_BLINK_MILLIS) % 2 == 1) {
            return turncoat.playerId;
        }
        return ownerId;
    }

    @Override
    protected float getHeight() {
        CreatureComponent creatureComponent = getEntity().get(CreatureComponent.class);
        if (creatureComponent == null) {
            return 0;
        }
        return creatureComponent.height;
    }

    @Override
    public void onHide() {
        timeCurrentStatusVisible = 0;
        timeCurrentVisible = 0;
        currentStatus = Status.LEVEL;
    }

    @Override
    protected boolean onUpdate(float tpf) {
        timeCurrentStatusVisible += tpf;
        timeCurrentVisible += tpf;
        if (timeCurrentStatusVisible >= CHANGE_STATUS_INTERVAL) {
            timeCurrentStatusVisible = 0;
            changeStatus();
            return true;
        }

        // Redraw often
        if (timeCurrentVisible >= REDRAW_INTERVAL) {
            timeCurrentVisible = 0;
            return true;
        }

        return false;
    }

    private void changeStatus() {
        currentStatus = getNextStatus(currentStatus, getPriorityIcon() != null, getMoodState() > 0);
    }

    /**
     * What the middle of the flower shows next, as in DK II (DKII.EXE
     * 0x596410). The level always comes in between. A happy creature shows
     * what it is doing after it. An unhappy or angry one shows its mood and
     * then the reason instead. A creature that is unconscious, stunned,
     * leaving or afraid shows only that
     *
     * @param current what is shown now
     * @param priority the creature has a status that goes before all else
     * @param unhappy the creature is unhappy or angry
     * @return what to show next
     */
    static Status getNextStatus(Status current, boolean priority, boolean unhappy) {
        return switch (current) {
            case LEVEL ->
                priority ? Status.PRIORITY : unhappy ? Status.MOOD : Status.ACTIVITY;
            case MOOD ->
                unhappy ? Status.REASON : Status.ACTIVITY;
            default ->
                Status.LEVEL;
        };
    }

    @Override
    protected String getCenterIcon() {
        String icon = null;
        switch (currentStatus) {
            case ACTIVITY:
                icon = getStatusIcon();
                break;
            case MOOD:
                icon = getMoodIcon();
                break;
            case REASON:
                icon = getMoodReasonIcon();
                break;
            case PRIORITY:
                icon = getPriorityIcon();
                break;
            default:
                break;
        }
        if (icon != null) {
            return icon;
        }

        CreatureExperience creatureExperience = getEntity().get(CreatureExperience.class);
        if (creatureExperience == null) {
            return null;
        }

        // Level icon if nothing is found
        return "Textures/GUI/moods/SL-" + String.format("%02d", creatureExperience.level) + ".png";
    }

    @Override
    protected boolean isPersistentVisibilityRequired() {
        if (isUnconscious()) {
            return true;
        }
        CreatureAi ai = getEntity().get(CreatureAi.class);
        if (ai != null) {
            switch (ai.getCreatureState()) {
                case FIGHT, MELEE_ATTACK, CAST_SPELL:
                    return true;
                default:
                    break;
            }
        }
        Health health = getEntity().get(Health.class);
        // Native visibility uses a strict comparison with floor(maximum / 6).
        boolean criticallyHurt = health != null && health.health > 0 && health.maxHealth > 0
                && health.health < health.maxHealth / 6;
        return criticallyHurt || getMoodState() > 0;
    }

    private int getMoodState() {
        // Native heroes skip mood cycling; unconsciousness overrides mood for
        // every other owner, including enemy Keepers and neutral creatures.
        if (getOwnerId() == Player.GOOD_PLAYER_ID || isUnconscious()) {
            return 0;
        }
        CreatureMood mood = getEntity().get(CreatureMood.class);
        if (mood == null) {
            return 0;
        }
        int unhappyThreshold = CreatureMood.toRuntimeThreshold(
                getDataObject().getAttributes().getUnhappyThreshold());
        return mood.getState(unhappyThreshold);
    }

    private String getMoodIcon() {
        switch (getMoodState()) {
            case 1:
                return "Textures/GUI/moods/SM-Sad.png";
            case 2:
                return "Textures/GUI/moods/SM-Angry.png";
            default:
                return null;
        }
    }

    private String getMoodReasonIcon() {
        CreatureMood mood = getEntity().get(CreatureMood.class);
        if (mood == null || getMoodState() <= 0) {
            return null;
        }
        return switch (mood.getDominantReason()) {
            case CreatureMood.REASON_NO_FOOD -> "Textures/GUI/moods/SJ-Hungry.png";
            case CreatureMood.REASON_NO_LAIR -> "Textures/GUI/moods/SJ-Rest.png";
            case CreatureMood.REASON_NO_WORK -> "Textures/GUI/moods/SJ-Busy.png";
            case CreatureMood.REASON_NO_PAY -> "Textures/GUI/moods/SJ-PayDay.png";
            default -> "Textures/GUI/moods/SJ-Mistreat.png";
        };
    }

    private String getStatusIcon() {
        if (getOwnerId() == Player.GOOD_PLAYER_ID) {
            return null;
        }
        CreatureAi creatureAi = getEntity().get(CreatureAi.class);

        if (creatureAi != null) {
            switch (creatureAi.getCreatureState()) {
                case CAST_SPELL:
                case FIGHT:
                case MELEE_ATTACK: {
                    return "Textures/GUI/moods/SJ-Fighting.png";
                }
                case WORK: {
                    TaskComponent taskComponent = getEntity().get(TaskComponent.class);
                    if (taskComponent != null) {
                        String icon = getTaskIcon(taskComponent.taskType);
                        if (icon != null) {
                            return icon;
                        }
                    }
                    break;
                }
                case SLEEPING:
                case RECUPERATING: {
                    return "Textures/GUI/moods/SJ-Rest.png";
                }
                case TORTURED: {
                    return "Textures/GUI/moods/SJ-Torture.png";
                }
                case IMPRISONED: {
                    return "Textures/GUI/moods/SJ-Prison.png";
                }
            }
        }

        return null;
    }

    /**
     * The statuses DK II shows instead of the mood and the activity, in its
     * order (DKII.EXE 0x597270)
     *
     * @return the icon, {@code null} if the creature has no such status
     */
    private String getPriorityIcon() {
        if (getOwnerId() == Player.GOOD_PLAYER_ID) {
            return null;
        }
        if (isUnconscious()) {
            return "Textures/GUI/moods/SJ-Unconscious.png";
        }
        CreatureAi creatureAi = getEntity().get(CreatureAi.class);
        CreatureState state = creatureAi != null ? creatureAi.getCreatureState() : null;
        if (state == CreatureState.STUNNED) {
            return "Textures/GUI/moods/SJ-Stunned.png";
        }
        TaskComponent taskComponent = getEntity().get(TaskComponent.class);
        if (state == CreatureState.WORK && taskComponent != null && taskComponent.taskType == TaskType.LEAVE) {
            return "Textures/GUI/moods/SJ-Leaving.png";
        }
        if (state == CreatureState.FLEE) {
            return "Textures/GUI/moods/ST-Fear.png";
        }
        return null;
    }

    private boolean isUnconscious() {
        if (getEntity().get(Unconscious.class) != null) {
            return true;
        }
        CreatureAi ai = getEntity().get(CreatureAi.class);
        return ai != null && (ai.getCreatureState() == CreatureState.UNCONSCIOUS
                || ai.getCreatureState() == CreatureState.DRAGGED);
    }

    private static String getTaskIcon(TaskType taskType) {
        switch (taskType) {
            case CARRY_CREATURE_TO_LAIR:
            case CAPTURE_ENEMY_CREATURE:
            case CARRY_CREATURE_TO_JAIL:
            case CARRY_OBJECT_TO_STORAGE:
            case CARRY_CORPSE_TO_GRAVEYARD:
            case RESCUE_CREATURE:
            case FETCH_TRAP_CRATE:
            case DELIVER_TRAP_CRATE:
            case FETCH_DOOR_CRATE:
            case DELIVER_DOOR_CRATE:
                return "Textures/GUI/moods/SJ-Take_Crate.png";
            case CARRY_GOLD_TO_TREASURY:
                return "Textures/GUI/moods/SJ-Take_Gold.png";
            case CLAIM_TILE:
            case CLAIM_ROOM:
            case FETCH_OBJECT:
            case FETCH_CORPSE:
                return "Textures/GUI/moods/SJ-Claim.png";
            case REPAIR_WALL:
            case CLAIM_WALL:
                return "Textures/GUI/moods/SJ-Reinforce.png";
            case DIG_TILE:
                return "Textures/GUI/moods/SJ-Dig.png";
            case CLAIM_LAIR:
            case GO_TO_SLEEP:
                return "Textures/GUI/moods/SJ-Rest.png";
            case RESEARCH:
                return "Textures/GUI/moods/SJ-Library.png";
            case MANUFACTURE:
                return "Textures/GUI/moods/SJ-Workshop.png";
            case GO_TO_EAT:
                return "Textures/GUI/moods/SJ-Hungry.png";
            case TRAIN:
                return "Textures/GUI/moods/SJ-Training.png";
            case PRAY:
                return "Textures/GUI/moods/SJ-Temple.png";
            case GUARD:
                return "Textures/GUI/moods/SJ-Guarding.png";
            case GAMBLE:
                return "Textures/GUI/moods/SJ-Casino.png";
            case SULK:
                return "Textures/GUI/moods/SJ-Sulk.png";
            case TORTURE:
                return "Textures/GUI/moods/SJ-Torture.png";
            default:
                return null;
        }
    }

    @Override
    protected void onMaterialGenerated(Material material) {
        if (currentStatus == Status.LEVEL) {
            CreatureExperience creatureExperience = getEntity().get(CreatureExperience.class);
            if (creatureExperience == null) {
                material.setFloat("Experience", 0f);
            } else {
            material.setFloat("Experience", (float) creatureExperience.experience / creatureExperience.experienceToNextLevel);
            }
        } else {

            // When flashing the task icon, the experience progress is not visible
            material.setFloat("Experience", 1f);
        }

        // Set new owner
        short currentOwnerId = getOwnerId();
        if (currentDrawnOwnerId != currentOwnerId) {
            currentDrawnOwnerId = currentOwnerId;
            setFlowerColor(getPaletteColor(currentDrawnOwnerId));
        }
        boolean neutral = currentOwnerId == Player.NEUTRAL_PLAYER_ID;
        material.setBoolean("FlashColors", neutral);
        Health health = getEntity().get(Health.class);
        material.setBoolean("PulseBrightness", !neutral && health != null
                && health.maxHealth > 0 && health.health >= 0
                && health.health < health.maxHealth / 6);
    }

    @Override
    protected void onMaterialCreated(Material material) {
        // Populate the palette even for owned creatures: ownership can change.
        material.setColor("Color1", getPaletteColor(Player.GOOD_PLAYER_ID));
        material.setColor("Color2", getPaletteColor(Player.NEUTRAL_PLAYER_ID));
        material.setColor("Color3", getPaletteColor(Player.KEEPER1_ID));
        material.setColor("Color4", getPaletteColor(Player.KEEPER2_ID));
        material.setColor("Color5", getPaletteColor(Player.KEEPER3_ID));
        material.setColor("Color6", getPaletteColor(Player.KEEPER4_ID));
        material.setColor("Color7", getPaletteColor(Player.KEEPER5_ID));
    }

    @Override
    protected String getObjectiveIcon() {
        PlayerObjective playerObjective = getEntity().get(PlayerObjective.class);
        if (playerObjective != null && playerObjective.objective != null) {
            switch (playerObjective.objective) {
                case CONVERT:
                case IMPRISON:
                    return "Textures/GUI/moods/Imprison.png";
                case KILL:

                    // Hmm, is this so...?
                    PortalGem portalGem = getEntity().get(PortalGem.class);
                    if (portalGem != null) {
                        return "Textures/GUI/moods/Objective.png";
                    } else {
                        return "Textures/GUI/moods/Objective-2.png";
                    }
            }
        }
        return null;
    }

}
