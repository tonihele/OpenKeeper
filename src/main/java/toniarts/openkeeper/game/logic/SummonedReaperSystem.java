/*
 * Copyright (C) 2014-2026 OpenKeeper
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
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.Mana;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.PortalGem;
import toniarts.openkeeper.game.component.Slapped;
import toniarts.openkeeper.game.component.SummonedReaper;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IDoorsController;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.navigation.INavigationService;

/**
 * Keeps the summoned Horned Reapers. The keeper pays nothing for the first 50
 * seconds, after that the Reaper costs the mana drain every second. When the
 * keeper has less mana than that, the Reaper leaves. A Reaper summoned for a
 * set time leaves when the time is up, and costs nothing. Slapping the Reaper
 * sends him back too, and so does running out of things to destroy. A leaving
 * Reaper stops what he is doing and is gone six seconds later. A Reaper sent for
 * the Portal Gem at the end of the level only goes for the gem.
 */
public final class SummonedReaperSystem implements IGameLogicUpdatable {

    /**
     * How long the Reaper is free of charge after he has been summoned
     */
    public static final double UPKEEP_DELAY_SECONDS = 50;

    /**
     * How long the Reaper takes to leave
     */
    public static final double LEAVE_DURATION_SECONDS = 6;

    private static final double MANA_CHECK_INTERVAL_SECONDS = 1;

    /**
     * How long the Reaper holds the Portal Gem before its beams go up (DKII.EXE
     * 0x4744F0)
     */
    public static final double GEM_PICK_UP_SECONDS = 13;

    /**
     * How long the level end waits for a Reaper who doesn't get to the Portal
     * Gem, because he can't find a way or is held up. DK II has no such limit,
     * its Reaper only looks for a way again on the next turn (DKII.EXE
     * 0x474430), so this is only a safety net for the player.
     */
    public static final double GEM_FETCH_LIMIT_SECONDS = 120;

    /**
     * Decides what a Reaper does next
     */
    @FunctionalInterface
    interface ReaperDecisions {

        /**
         * Lets the Reaper decide what to do next, when he isn't busy
         *
         * @param reaper the Reaper
         * @param ownerId the keeper who summoned him
         * @return {@code false} if there is nothing left for the Reaper to do
         */
        boolean think(EntityId reaper, short ownerId);

        /**
         * Lets the Reaper go for the Portal Gem and pick it up
         *
         * @param reaper the Reaper
         * @param gem the Portal Gem object
         */
        default void fetchPortalGem(EntityId reaper, EntityId gem) {
        }

        /**
         * Releases the resources
         */
        default void stop() {
        }

    }

    private final EntityData entityData;
    private final EntitySet reapers;
    private final Map<Short, IPlayerController> players;
    private final ICreaturesController creaturesController;
    private final IGameTimer gameTimer;
    private final ReaperDecisions decisions;
    private final GameEventService gameEventService;

    public SummonedReaperSystem(EntityData entityData, Collection<IPlayerController> playerControllers,
            ICreaturesController creaturesController, IGameTimer gameTimer, INavigationService navigationService,
            IEntityPositionLookup entityPositionLookup, IDoorsController doorsController, GameEventService gameEventService) {
        this(entityData, playerControllers, creaturesController, gameTimer, gameEventService,
                keepers -> new ReaperAi(entityData, keepers, creaturesController, doorsController, navigationService, entityPositionLookup, new Random()));
    }

    SummonedReaperSystem(EntityData entityData, Collection<IPlayerController> playerControllers,
            ICreaturesController creaturesController, IGameTimer gameTimer, GameEventService gameEventService,
            ReaperDecisions decisions) {
        this(entityData, playerControllers, creaturesController, gameTimer, gameEventService, keepers -> decisions);
    }

    private SummonedReaperSystem(EntityData entityData, Collection<IPlayerController> playerControllers,
            ICreaturesController creaturesController, IGameTimer gameTimer, GameEventService gameEventService,
            Function<Map<Short, Keeper>, ReaperDecisions> decisionsFactory) {
        this.entityData = entityData;
        this.creaturesController = creaturesController;
        this.gameTimer = gameTimer;
        this.gameEventService = gameEventService;
        Map<Short, Keeper> keepers = HashMap.newHashMap(playerControllers.size());
        players = HashMap.newHashMap(playerControllers.size());
        for (IPlayerController playerController : playerControllers) {
            Keeper keeper = playerController.getKeeper();
            keepers.put(keeper.getId(), keeper);
            players.put(keeper.getId(), playerController);
        }
        decisions = decisionsFactory.apply(keepers);

        reapers = entityData.getEntities(SummonedReaper.class, Owner.class);
    }

    @Override
    public void processTick(float tpf) {
        reapers.applyChanges();

        double gameTime = gameTimer.getGameTime();
        for (Entity entity : reapers) {
            EntityId entityId = entity.getId();
            SummonedReaper summonedReaper = entity.get(SummonedReaper.class);
            short ownerId = entity.get(Owner.class).ownerId;

            if (summonedReaper.gem != null) {

                // Nothing can stop him now, he does it once he is on his feet
                if (entityData.getComponent(entityId, CreatureAi.class) != null) {
                    decisions.fetchPortalGem(entityId, summonedReaper.gem);
                    if (entityData.getComponent(entityId, PortalGem.class) != null) {
                        setGemTime(entityId, summonedReaper, gameTime, summonedReaper.complete);
                        continue;
                    }
                }
                if (!summonedReaper.complete && isDoneWithGem(summonedReaper, gameTime)) {
                    setGemTime(entityId, summonedReaper, summonedReaper.gemTime, true);

                    // The gem's beams go up, once, if he got the gem (DKII.EXE 0x4744F0)
                    if (summonedReaper.gemTime != SummonedReaper.NOT_YET) {
                        gameEventService.emit(GameEventType.REAPER_GEM_TAKEN, entityId);
                    }
                }
            } else if (summonedReaper.isLeaving()) {
                if (gameTime >= summonedReaper.leaveTime + LEAVE_DURATION_SECONDS) {
                    creaturesController.createController(entityId).remove();
                }
            } else if (isDismissed(entityId, ownerId, summonedReaper, gameTime)) {
                leave(entityId, summonedReaper, gameTime);
            } else if (entityData.getComponent(entityId, CreatureAi.class) != null && !decisions.think(entityId, ownerId)) {

                // He only thinks when he is on his feet, not while still falling from the sky
                leave(entityId, summonedReaper, gameTime);
            }
        }
    }

    private boolean isDismissed(EntityId entityId, short ownerId, SummonedReaper summonedReaper, double gameTime) {

        // A slap sends him back
        Slapped slapped = entityData.getComponent(entityId, Slapped.class);
        if (slapped != null && slapped.startTime >= summonedReaper.summonTime) {
            return true;
        }

        if (summonedReaper.lifetime > 0) {
            return gameTime >= summonedReaper.summonTime + summonedReaper.lifetime;
        }
        if (summonedReaper.manaDrain > 0 && gameTime >= summonedReaper.summonTime + UPKEEP_DELAY_SECONDS) {
            return !payUpkeep(entityId, ownerId, summonedReaper, gameTime);
        }

        return false;
    }

    /**
     * Charges the upkeep
     *
     * @return {@code false} if the keeper can't pay
     */
    private boolean payUpkeep(EntityId entityId, short ownerId, SummonedReaper summonedReaper, double gameTime) {
        if (!summonedReaper.isPaying()) {
            addManaGeneration(entityId, -summonedReaper.manaDrain);
            setSummonedReaper(entityId, summonedReaper, gameTime, summonedReaper.leaveTime);
            return true;
        }
        if (gameTime - summonedReaper.manaCheckTime < MANA_CHECK_INTERVAL_SECONDS) {
            return true;
        }

        // The drain is already in the mana loss, he leaves if the keeper couldn't pay another second
        IPlayerController player = players.get(ownerId);
        if (player == null || player.getManaControl().getMana() < summonedReaper.manaDrain) {
            return false;
        }
        setSummonedReaper(entityId, summonedReaper, gameTime, summonedReaper.leaveTime);
        return true;
    }

    private void leave(EntityId entityId, SummonedReaper summonedReaper, double gameTime) {
        if (summonedReaper.isPaying()) {
            addManaGeneration(entityId, summonedReaper.manaDrain);
        }
        setSummonedReaper(entityId, summonedReaper, SummonedReaper.NOT_YET, gameTime);

        // He's done, nothing more to do or go to
        ICreatureController creatureController = creaturesController.createController(entityId);
        creatureController.unassingCurrentTask();
        entityData.removeComponent(entityId, CreatureAi.class);
        entityData.removeComponent(entityId, Navigation.class);
    }

    private void setSummonedReaper(EntityId entityId, SummonedReaper summonedReaper, double manaCheckTime, double leaveTime) {
        entityData.setComponent(entityId, new SummonedReaper(summonedReaper.summonTime, summonedReaper.lifetime,
                summonedReaper.manaDrain, manaCheckTime, leaveTime));
    }

    private void setGemTime(EntityId entityId, SummonedReaper old, double gemTime, boolean complete) {
        SummonedReaper summonedReaper = new SummonedReaper(old.summonTime, old.lifetime, old.manaDrain,
                old.manaCheckTime, old.leaveTime);
        summonedReaper.gem = old.gem;
        summonedReaper.sentTime = old.sentTime;
        summonedReaper.gemTime = gemTime;
        summonedReaper.complete = complete;
        entityData.setComponent(entityId, summonedReaper);
    }

    /**
     * The gem's beams go up 13 seconds after the pick-up. A Reaper who hasn't
     * picked it up is given up on after {@link #GEM_FETCH_LIMIT_SECONDS}.
     */
    private static boolean isDoneWithGem(SummonedReaper summonedReaper, double gameTime) {
        if (summonedReaper.gemTime != SummonedReaper.NOT_YET) {
            return gameTime >= summonedReaper.gemTime + GEM_PICK_UP_SECONDS;
        }
        return gameTime >= summonedReaper.sentTime + GEM_FETCH_LIMIT_SECONDS;
    }

    private void addManaGeneration(EntityId entityId, int amount) {
        Mana mana = entityData.getComponent(entityId, Mana.class);
        int manaGeneration = (mana != null ? mana.manaGeneration : 0) + amount;
        if (manaGeneration == 0) {
            entityData.removeComponent(entityId, Mana.class);
        } else {
            entityData.setComponent(entityId, new Mana(manaGeneration));
        }
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        reapers.release();
        decisions.stop();
    }

}
