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
package toniarts.openkeeper.game.logic;

import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.filter.FieldFilter;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import toniarts.openkeeper.game.component.CasinoBigWinner;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureEfficiency;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureSleep;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.component.Mobile;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Slapped;
import toniarts.openkeeper.game.component.SpeedChange;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.RoomAttackMessages;
import toniarts.openkeeper.game.controller.entity.EntityController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.player.PlayerStatsControl;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.GameTimeCounter;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Manages slapping of entities, the added effects etc
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class SlapSystem extends GameTimeCounter {

    private final static int EFFICIENCY_BONUS = 10;
    /**
     * The anger all of the keeper's creatures get when his Casino's big winner
     * is slapped again, as in DK II
     */
    private final static int BIG_WINNER_SLAPPED_AGAIN_ANGER = 5000;
    /**
     * A slap makes the creature 50 % faster for 100 seconds. DKII.EXE has both
     * numbers in its code, it doesn't read SLAP_SPEED_UP_DURATION_SECONDS
     */
    private final static int SLAP_SPEED_UP_PERCENTAGE = 150;
    private final static int SLAP_SPEED_UP_SECONDS = 100;
    /**
     * A slap makes the creature work faster for 100 ticks. DKII.EXE sets its
     * work faster timer to 100 and counts it down by one a tick (0x48B8A0,
     * 0x48E160). The faster research lasts the level's
     * INCREASED_WORK_RATE_DURATION_FROM_SLAPPING_SECONDS (0x4C2DC0)
     */
    private final static int WORK_FASTER_TICKS = 100;

    private final IKwdFile kwdFile;
    private final EntitySet creatureEntities;
    private final EntitySet objectEntities;
    private final EntitySet speedChangeEntities;
    private final EntityData entityData;
    private final IObjectsController objectsController;
    private final int maxSlapDuration;
    private final int maxGoldPile;
    private final Map<Short, PlayerStatsControl> statControls;
    private final RoomAttackMessages messages;
    private final Map<EntityId, Double> slapStartTimesByEntityId = new HashMap<>();

    public SlapSystem(EntityData entityData, IKwdFile kwdFile, Collection<IPlayerController> playerControllers,
            Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings, IObjectsController objectsController,
            RoomAttackMessages messages) {
        this.kwdFile = kwdFile;
        this.messages = messages;
        this.entityData = entityData;
        this.objectsController = objectsController;
        statControls = HashMap.newHashMap(playerControllers.size());
        for (IPlayerController playerController : playerControllers) {
            statControls.put(playerController.getKeeper().getId(), playerController.getStatsControl());
        }
        maxSlapDuration = (int) gameSettings.get(Variable.MiscVariable.MiscType.INCREASED_WORK_RATE_DURATION_FROM_SLAPPING_SECONDS).getValue();
        maxGoldPile = (int) gameSettings.get(Variable.MiscVariable.MiscType.MAX_GOLD_PILE_OUTSIDE_TREASURY).getValue();

        creatureEntities = entityData.getEntities(Slapped.class, CreatureComponent.class, Owner.class);
        objectEntities = entityData.getEntities(Slapped.class, ObjectComponent.class, Interaction.class);
        speedChangeEntities = entityData.getEntities(SpeedChange.class, Mobile.class, CreatureComponent.class);
        processAddedCreatureEntities(creatureEntities);
        processAddedObjectEntities(objectEntities);
    }

    @Override
    public void processTick(float tpf) {
        super.processTick(tpf);

        // The work bonus ends after its ticks, before a new slap can start it again
        double workFasterSeconds = getWorkFasterSeconds();
        for (Map.Entry<EntityId, Double> entry : slapStartTimesByEntityId.entrySet()) {
            double slapped = timeElapsed - entry.getValue();
            if (slapped >= workFasterSeconds && slapped - tpf < workFasterSeconds) {
                addEfficiency(entry.getKey(), -EFFICIENCY_BONUS);
            }
        }

        if (creatureEntities.applyChanges()) {
            processDeletedEntities(creatureEntities.getRemovedEntities());
            processAddedCreatureEntities(creatureEntities.getAddedEntities());
            processChangedEntities(creatureEntities.getChangedEntities());
        }

        if (objectEntities.applyChanges()) {
            processDeletedEntities(objectEntities.getRemovedEntities());
            processAddedObjectEntities(objectEntities.getAddedEntities());
            processChangedEntities(objectEntities.getChangedEntities());
        }

        // Remove the slap effect from creatures
        // TODO: So many variables, for work efficiency and speeding up, so, figure out
        for (Map.Entry<EntityId, Double> entry : slapStartTimesByEntityId.entrySet()) {
            if (timeElapsed - entry.getValue() >= maxSlapDuration) {
                entityData.removeComponent(entry.getKey(), Slapped.class);
            }
        }

        processSpeedChanges();
    }

    private void processAddedCreatureEntities(Set<Entity> entities) {
        for (Entity entity : entities) {
            double startTime = entity.get(Slapped.class).startTime;
            short creatureId = entity.get(CreatureComponent.class).creatureId;
            short ownerId = entity.get(Owner.class).ownerId;

            // Slap
            slapStartTimesByEntityId.put(entity.getId(), startTime);
            handleCreatureSlap(entity, creatureId, ownerId);

            // Efficiency, this doesn't stack, so only when added
            addEfficiency(entity.getId(), EFFICIENCY_BONUS);
        }
    }

    private void addEfficiency(EntityId entityId, int bonus) {
        CreatureEfficiency efficiency = entityData.getComponent(entityId, CreatureEfficiency.class);
        if (efficiency != null) {
            entityData.setComponent(entityId, new CreatureEfficiency(efficiency.efficiencyPercentage + bonus));
        }
    }

    private double getWorkFasterSeconds() {
        return WORK_FASTER_TICKS / (double) kwdFile.getGameLevel().getTicksPerSec();
    }

    private void processAddedObjectEntities(Set<Entity> entities) {
        for (Entity entity : entities) {
            double startTime = entity.get(Slapped.class).startTime;
            Interaction interaction = entity.get(Interaction.class);

            // Slap
            slapStartTimesByEntityId.put(entity.getId(), startTime);
            handleObjectSlap(entity, interaction);
        }
    }

    private void handleObjectSlap(Entity entity, Interaction interaction) {
        if (interaction.dieWhenSlapped) {
            EntityController.setDamage(entityData, entity.getId(), Integer.MAX_VALUE);
        }
    }

    private void handleCreatureSlap(Entity entity, short creatureId, short ownerId) {

        // Stats and health
        Creature creature = kwdFile.getCreature(creatureId);

        // Stat
        statControls.get(ownerId).creatureSlapped(creature);

        // Damage
        int damage = creature.getAttributes().getSlapDamage();
        if (damage != 0) {
            EntityController.setDamage(entityData, entity.getId(), damage);
        }

        // Mood
        short moodChange = creature.getAttributes().getAngerSlap();
        if (moodChange != 0) {
            CreatureMood mood = entityData.getComponent(entity.getId(), CreatureMood.class);
            if (mood != null) {
                CreatureMood updatedMood = applySlapAnger(mood, moodChange);
                entityData.setComponent(entity.getId(), updatedMood);
                if (messages != null) {
                    messages.creatureMoodWorsened(entity.getId(), ownerId, creature, mood, updatedMood, RoomAttackMessages.MOOD_REASON_SLAPPED);
                }
            }
        }

        // The Casino's big winner
        CasinoBigWinner bigWinner = entityData.getComponent(entity.getId(), CasinoBigWinner.class);
        if (bigWinner != null) {
            slapBigWinner(entity, ownerId, bigWinner);
        }

        // Native state 0x53 removes one quarter of the full runtime sleep debt.
        CreatureAi creatureAi = entityData.getComponent(entity.getId(), CreatureAi.class);
        CreatureSleep creatureSleep = entityData.getComponent(entity.getId(), CreatureSleep.class);
        CreatureSleep updatedSleep = applySleepingSlap(creatureSleep,
                creatureAi == null ? null : creatureAi.getCreatureState(),
                creature.getAttributes().getTimeSleep(), kwdFile.getGameLevel().getTicksPerSec());
        if (updatedSleep != creatureSleep) {
            entityData.setComponent(entity.getId(), updatedSleep);
        }

        // Speed up, unless the speed is already changed (DKII.EXE 0x48B8A0)
        Mobile mobile = entityData.getComponent(entity.getId(), Mobile.class);
        if (mobile != null && entityData.getComponent(entity.getId(), SpeedChange.class) == null) {
            entityData.setComponent(entity.getId(), new Mobile(mobile.canFly, mobile.canWalkOnWater, mobile.canWalkOnLava,
                    mobile.maxSpeed * SLAP_SPEED_UP_PERCENTAGE / 100));
            entityData.setComponent(entity.getId(), new SpeedChange(entity.get(Slapped.class).startTime + SLAP_SPEED_UP_SECONDS));
        }

        // TODO: Apply the force
    }

    private void processSpeedChanges() {
        speedChangeEntities.applyChanges();
        for (Entity entity : speedChangeEntities) {
            if (timeElapsed >= entity.get(SpeedChange.class).endTime) {
                Mobile mobile = entity.get(Mobile.class);
                entityData.setComponent(entity.getId(), new Mobile(mobile.canFly, mobile.canWalkOnWater, mobile.canWalkOnLava,
                        entity.get(CreatureComponent.class).speed));
                entityData.removeComponent(entity.getId(), SpeedChange.class);
            }
        }
    }

    /**
     * Applies the slap anger of a creature. Unlike the per second anger rates,
     * the slap anger is a one-off delta and is applied as is, without the per
     * tick conversion
     *
     * @param mood the current mood
     * @param angerSlap the slap anger of the creature, signed
     * @return updated mood
     */
    static CreatureMood applySlapAnger(CreatureMood mood, int angerSlap) {
        return mood.add(CreatureMood.REASON_OTHER, angerSlap);
    }

    /**
     * The big winner of the Casino drops a quarter of its winnings and gets
     * angrier. Slapping it again angers all of the keeper's creatures.
     */
    private void slapBigWinner(Entity entity, short ownerId, CasinoBigWinner bigWinner) {

        // The gold, in up to three piles
        Gold gold = entityData.getComponent(entity.getId(), Gold.class);
        int dropped = Math.min(bigWinner.winnings / 4, gold != null ? gold.gold : 0);
        if (dropped > 0) {
            entityData.setComponent(entity.getId(), new Gold(gold.gold - dropped, gold.maxGold));
            int piles = (dropped < 1000 ? 1 : dropped < 3000 ? 2 : 3);
            Point p = WorldUtils.vectorToPoint(entityData.getComponent(entity.getId(), Position.class).position);
            for (int i = 0; i < piles; i++) {
                // The first pile takes what doesn't split evenly, no gold is lost
                int pile = dropped / piles + (i == 0 ? dropped % piles : 0);
                objectsController.addLooseGold(p.x, p.y, pile, maxGoldPile);
            }
        }

        // Its own mood
        CreatureMood mood = entityData.getComponent(entity.getId(), CreatureMood.class);
        if (mood != null) {
            entityData.setComponent(entity.getId(), mood.add(CreatureMood.REASON_OTHER, mood.other / 4));
        }

        // Slapped again, all of the keeper's creatures get angry
        if (bigWinner.slapCount > 0) {
            for (EntityId creature : entityData.findEntities(new FieldFilter<>(Owner.class, "ownerId", ownerId), Owner.class, CreatureMood.class)) {
                if (!creature.equals(entity.getId())) {
                    CreatureMood creatureMood = entityData.getComponent(creature, CreatureMood.class);
                    entityData.setComponent(creature, creatureMood.add(CreatureMood.REASON_OTHER, BIG_WINNER_SLAPPED_AGAIN_ANGER));
                }
            }
        }

        entityData.setComponent(entity.getId(), new CasinoBigWinner(bigWinner.timeLeft, bigWinner.winnings, bigWinner.slapCount + 1));
    }

    static CreatureSleep applySleepingSlap(CreatureSleep sleep, CreatureState state,
            int authoredTimeSleep, int ticksPerSecond) {
        if (sleep == null || state != CreatureState.SLEEPING || sleep.sleepNeed == 0) {
            return sleep;
        }
        CreatureSleep updated = new CreatureSleep(sleep);
        int reduction = CreatureSleep.toRuntimeSleepNeed(authoredTimeSleep, ticksPerSecond) / 4;
        updated.sleepNeed = Math.max(0, sleep.sleepNeed - reduction);
        return updated;
    }

    private void processDeletedEntities(Set<Entity> entities) {
        for (Entity entity : entities) {
            Double startTime = slapStartTimesByEntityId.remove(entity.getId());
            if (startTime != null && timeElapsed - startTime < getWorkFasterSeconds()) {
                addEfficiency(entity.getId(), -EFFICIENCY_BONUS);
            }
        }
    }

    private void processChangedEntities(Set<Entity> entities) {
        for (Entity entity : entities) {
            double startTime = entity.get(Slapped.class).startTime;

            Double previousStartTime = slapStartTimesByEntityId.get(entity.getId());
            if (previousStartTime != startTime) {
                slapStartTimesByEntityId.put(entity.getId(), startTime);
                if (entity.get(CreatureComponent.class) != null) {

                    // The work bonus starts again, it is given again if it had run out
                    if (timeElapsed - previousStartTime >= getWorkFasterSeconds()) {
                        addEfficiency(entity.getId(), EFFICIENCY_BONUS);
                    }

                    short creatureId = entity.get(CreatureComponent.class).creatureId;
                    short ownerId = entity.get(Owner.class).ownerId;

                    // Slap
                    handleCreatureSlap(entity, creatureId, ownerId);
                }
            }
        }
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        creatureEntities.release();
        objectEntities.release();
        speedChangeEntities.release();
        slapStartTimesByEntityId.clear();
    }

}
