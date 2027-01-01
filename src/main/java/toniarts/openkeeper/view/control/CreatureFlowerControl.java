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
import com.simsilica.es.EntityComponent;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.util.Collection;
import toniarts.openkeeper.game.component.CaptureMark;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.PlayerObjective;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.component.Turncoat;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Player;

/**
 * Unit flower control for creatures
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class CreatureFlowerControl extends UnitFlowerControl<Creature> {

    private enum Status {

        LEVEL, ACTIVITY, MOOD, REASON
    }

    private static final float CHANGE_STATUS_INTERVAL = 0.5f;
    private static final float REDRAW_INTERVAL = 0.1f;
    private static final long TURNCOAT_BLINK_MILLIS = 333;

    private final short playerId;
    private short currentDrawnOwnerId;
    private float timeCurrentStatusVisible = 0;
    private float timeCurrentVisible = 0;
    private Status currentStatus = Status.LEVEL;

    /**
     * Creates a flower for a creature
     *
     * @param entityId the creature entity
     * @param entityData the entity data
     * @param data the creature
     * @param assetManager the asset manager
     * @param playerId the player looking at it, only its own capture mark is
     * shown
     */
    public CreatureFlowerControl(EntityId entityId, EntityData entityData, Creature data, AssetManager assetManager, short playerId) {
        super(entityId, entityData, data, assetManager);

        this.playerId = playerId;
        currentDrawnOwnerId = getOwnerId();
    }

    @Override
    protected Collection<Class<? extends EntityComponent>> getWatchedComponents() {
        Collection<Class<? extends EntityComponent>> components = super.getWatchedComponents();
        components.add(CreatureAi.class);
        components.add(CreatureComponent.class);
        components.add(TaskComponent.class);
        components.add(PlayerObjective.class);
        components.add(CaptureMark.class);
        components.add(CreatureExperience.class);
        components.add(CreatureMood.class);
        components.add(Turncoat.class);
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
        Status[] statuses = Status.values();
        int currentOrdinal = currentStatus.ordinal();
        for (int i = 0; i < statuses.length; i++) {
            Status candidate = statuses[(currentOrdinal + i + 1) % statuses.length];
            if (hasIcon(candidate)) {
                currentStatus = candidate;
                return;
            }
        }
    }

    private boolean hasIcon(Status status) {
        switch (status) {
            case LEVEL:
                return getEntity().get(CreatureExperience.class) != null;
            case ACTIVITY:
                return getStatusIcon() != null;
            case MOOD:
                return getMoodIcon() != null;
            case REASON:
                return getMoodReasonIcon() != null;
            default:
                return false;
        }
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
        return getMoodState() > 0;
    }

    private int getMoodState() {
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
                case FLEE: {
                    return "Textures/GUI/moods/ST-Fear.png";
                }
                case DRAGGED:
                case UNCONSCIOUS: {
                    return "Textures/GUI/moods/SJ-Unconscious.png";
                }
                case STUNNED: {
                    return "Textures/GUI/moods/SJ-Stunned.png";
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
            case LEAVE:
                return "Textures/GUI/moods/SJ-Leaving.png";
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
            material.setBoolean("FlashColors", false);
            currentDrawnOwnerId = currentOwnerId;
            setFlowerColor(getPlayerColor(currentDrawnOwnerId));
        }
    }

    @Override
    protected void onMaterialCreated(Material material) {
        if (currentDrawnOwnerId == Player.NEUTRAL_PLAYER_ID) {
            material.setColor("Color1", getPlayerColor(Player.GOOD_PLAYER_ID));
            material.setColor("Color2", getPlayerColor(Player.NEUTRAL_PLAYER_ID));
            material.setColor("Color3", getPlayerColor(Player.KEEPER1_ID));
            material.setColor("Color4", getPlayerColor(Player.KEEPER2_ID));
            material.setColor("Color5", getPlayerColor(Player.KEEPER3_ID));
            material.setColor("Color6", getPlayerColor(Player.KEEPER4_ID));
            material.setColor("Color7", getPlayerColor(Player.KEEPER5_ID));
            material.setBoolean("FlashColors", true);
        }
    }

    private boolean isMarked() {
        CaptureMark mark = getEntity().get(CaptureMark.class);
        return mark != null && mark.isMarkedBy(playerId);
    }

    /**
     * The padlock ring on a creature the player has marked for capture
     * (0x5961A0)
     */
    @Override
    protected String getMarkIcon() {
        return isMarked() ? "Textures/GUI/moods/Imprison.png" : null;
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

                    // A marked one has the other star, inside the ring of the mark (0x596770)
                    return isMarked() ? "Textures/GUI/moods/Objective-2.png" : "Textures/GUI/moods/Objective.png";
            }
        }
        return null;
    }

}
