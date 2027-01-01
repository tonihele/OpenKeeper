/*
 * Copyright (C) 2014-2025 OpenKeeper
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
package toniarts.openkeeper.game.state.loop;

import com.simsilica.es.EntityData;
import toniarts.openkeeper.game.controller.GameController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.IGameWorldController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.OptionLevel;
import toniarts.openkeeper.game.data.Settings;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.BattleSystem;
import toniarts.openkeeper.game.logic.CallToArmsSystem;
import toniarts.openkeeper.game.logic.CasinoSystem;
import toniarts.openkeeper.game.logic.ChickenAiSystem;
import toniarts.openkeeper.game.logic.ChickenSpawnSystem;
import toniarts.openkeeper.game.logic.CreatureAiSystem;
import toniarts.openkeeper.game.logic.CreatureDisturbanceSystem;
import toniarts.openkeeper.game.logic.CreatureExperienceSystem;
import toniarts.openkeeper.game.logic.CreatureFallSystem;
import toniarts.openkeeper.game.logic.CreatureMoodSystem;
import toniarts.openkeeper.game.logic.CreatureSleepSystem;
import toniarts.openkeeper.game.logic.CreatureSpawnSystem;
import toniarts.openkeeper.game.logic.CreatureTorturingSystem;
import toniarts.openkeeper.game.logic.CreatureViewSystem;
import toniarts.openkeeper.game.logic.DeathSystem;
import toniarts.openkeeper.game.logic.DecaySystem;
import toniarts.openkeeper.game.logic.DoorPushSystem;
import toniarts.openkeeper.game.logic.DoorViewSystem;
import toniarts.openkeeper.game.logic.DungeonHeartConstruction;
import toniarts.openkeeper.game.logic.FreezeSystem;
import toniarts.openkeeper.game.logic.GameLogicManager;
import toniarts.openkeeper.game.logic.GraveyardSystem;
import toniarts.openkeeper.game.logic.HaulingSystem;
import toniarts.openkeeper.game.logic.HealthSystem;
import toniarts.openkeeper.game.logic.InfernoSystem;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.logic.IGameLogicUpdatable;
import toniarts.openkeeper.game.logic.KeeperAiSystem;
import toniarts.openkeeper.game.logic.KeeperDefeatSystem;
import toniarts.openkeeper.game.logic.LooseObjectSystem;
import toniarts.openkeeper.game.logic.ManaCalculatorLogic;
import toniarts.openkeeper.game.logic.MovementSystem;
import toniarts.openkeeper.game.logic.OnFireSystem;
import toniarts.openkeeper.game.logic.PayDaySystem;
import toniarts.openkeeper.game.logic.PlayerManufactureSystem;
import toniarts.openkeeper.game.logic.PlayerSpellbookSystem;
import toniarts.openkeeper.game.logic.PossessedMovementSystem;
import toniarts.openkeeper.game.logic.PossessedSystem;
import toniarts.openkeeper.game.logic.PrisonOvercrowdingSystem;
import toniarts.openkeeper.game.logic.ShotSystem;
import toniarts.openkeeper.game.logic.SlapSystem;
import toniarts.openkeeper.game.logic.SpecialIdleEffectSystem;
import toniarts.openkeeper.game.logic.SpinSystem;
import toniarts.openkeeper.game.logic.SummonedReaperSystem;
import toniarts.openkeeper.game.logic.TrainingDummySystem;
import toniarts.openkeeper.game.logic.TremorSystem;
import toniarts.openkeeper.game.logic.TrapSystem;
import toniarts.openkeeper.game.logic.TurncoatSystem;
import toniarts.openkeeper.game.logic.VerminSystem;
import toniarts.openkeeper.game.logic.WallDeteriorationSystem;
import toniarts.openkeeper.game.logic.WoodenBridgeDecaySystem;
import toniarts.openkeeper.game.state.session.GameSessionServerService;
import toniarts.openkeeper.game.task.ITaskManager;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.GameLoop;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 *
 * @author ArchDemon
 */
public final class GameLoopManager {

    // Read from other threads (a reader of the game, see readConsistent) while stop() empties it
    private final List<GameLoop> loops = new CopyOnWriteArrayList<>();
    private volatile boolean stopped;

    // The player actions that this thread queues can be cancelled, see sendCancellable
    private final ThreadLocal<AtomicBoolean> cancellation = new ThreadLocal<>();

    private final GameSessionServerService gameService;

    private final IGameController gameController;

    private final GameLogicManager gameLogicThread;
    private final PayDaySystem payDaySystem;

    /**
     * Single use game states
     *
     * @param level the level to load
     * @param gameService
     * @param players player participating in this game, can be {@code null}
     * @param campaign whether this is a campaign level
     */
    public GameLoopManager(IKwdFile level, GameSessionServerService gameService, List<Keeper> players, boolean campaign) {
        this.gameService = gameService;
        final EntityData entityData = gameService.getServerEntityData();
        final Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings = level.getVariables();

        gameController = new GameController(level, players, campaign, gameService.getServerEntityData(), gameSettings, gameService);
        final ILevelInfo levelInfo = gameController.getLevelInfo();
        final IGameWorldController gameWorldController = gameController.getGameWorldController();
        final IEntityPositionLookup positionSystem = gameController.getEntityLookupService();
        final Map<Short, IPlayerController> playerControllers = gameController.getPlayerControllers();
        final ITaskManager taskManager = gameController.getTaskManager();
        final GameEventService gameEventService = gameController.getGameEventService();

        payDaySystem = new PayDaySystem(entityData, levelInfo.getLevelData(), gameController.getGameTimer(),
                playerControllers.values(), gameSettings, gameEventService);

        // Game logic
        gameLogicThread = new GameLogicManager(
                gameWorldController.getMapController(),
                new DecaySystem(entityData),
                new WoodenBridgeDecaySystem(entityData, gameController.getGameTimer(), gameWorldController,
                        level, gameWorldController.getMapController(),
                        gameController.getLevelVariable(Variable.MiscVariable.MiscType.WOOD_BRIDGE_LIFE_ON_LAVA_SECONDS)),
                new VerminSystem(entityData, gameWorldController.getMapController(),
                        gameWorldController.getObjectsController(), playerControllers.values()),
                new TremorSystem(entityData, gameController.getGameTimer(), gameWorldController.getMapController(), gameSettings,
                        gameEventService),
                new WallDeteriorationSystem(gameWorldController.getMapController(), playerControllers.values(), gameSettings),
                new CreatureExperienceSystem(entityData, levelInfo.getLevelData(), gameSettings,
                        gameWorldController.getCreaturesController()),
                new CreatureSleepSystem(entityData, levelInfo.getLevelData(),
                        gameController.getGameTimer()),
                new CreatureMoodSystem(entityData, levelInfo.getLevelData(), playerControllers.values(),
                        gameController.getGameTimer(), gameSettings,
                        gameWorldController.getMapController()),
                new CreatureDisturbanceSystem(entityData, levelInfo.getLevelData(), gameWorldController.getMapController(),
                        gameWorldController.getCreaturesController(), gameController.getGameTimer()),
                payDaySystem,
                new SlapSystem(entityData, levelInfo.getLevelData(), playerControllers.values(), gameSettings,
                        gameWorldController.getObjectsController()),
                new TurncoatSystem(entityData, gameController.getGameTimer()),
                new HealthSystem(entityData, positionSystem, gameSettings, gameWorldController.getCreaturesController(),
                        levelInfo, playerControllers.values(), gameWorldController.getMapController(),
                        gameController.getGameTimer(), gameEventService),
                new InfernoSystem(entityData, positionSystem, levelInfo.getLevelData(), gameController.getGameTimer()),
                new CreatureTorturingSystem(entityData, gameWorldController.getCreaturesController(),
                        gameWorldController.getMapController(), gameEventService, gameSettings,
                        levelInfo.getLevelData().getGameLevel().getTicksPerSec()),
                new PrisonOvercrowdingSystem(entityData, gameWorldController.getMapController(), gameSettings),
                new KeeperDefeatSystem(entityData, levelInfo, gameController, gameWorldController.getMapController(),
                        gameWorldController.getObjectsController(), gameEventService, players != null && !players.isEmpty()),
                new DeathSystem(entityData, gameSettings, positionSystem),
                new GraveyardSystem(entityData, levelInfo.getLevelData(), gameSettings,
                        gameWorldController.getMapController(), gameWorldController.getCreaturesController(), gameEventService),
                new PlayerSpellbookSystem(entityData, levelInfo.getLevelData(), playerControllers.values(),
                        gameWorldController.getObjectsController()),
                new PlayerManufactureSystem(entityData, levelInfo.getLevelData(), playerControllers.values(),
                        gameController.getGameTimer()),
                (IGameLogicUpdatable) gameController,
                Settings.getInstance().getBoolean(Settings.Setting.COMPUTER_PLAYER)
                ? new KeeperAiSystem(entityData, level, playerControllers, gameWorldController, gameController.getNavigationService(),
                        gameController.getGameTimer(),
                        Settings.getInstance().getBoolean(Settings.Setting.COMPUTER_PLAYER_LOG))
                : new GameLogicManager(),
                new CreatureSpawnSystem(entityData, gameWorldController.getCreaturesController(), playerControllers.values(),
                        gameSettings, levelInfo, gameWorldController.getMapController(), gameEventService),
                new ChickenSpawnSystem(entityData, gameWorldController.getObjectsController(),
                        playerControllers.values(), gameSettings, gameWorldController.getMapController()),
                // Like DK II (0x4C10E0), the mana regeneration option counts in multiplayer games only. The players of a
                // loaded game include the good and the neutral player
                new ManaCalculatorLogic(playerControllers.values(), entityData,
                        players != null && players.stream().filter(player -> !player.isAi() && player.getId() >= Player.KEEPER1_ID).count() > 1
                        ? OptionLevel.fromSetting(Settings.getInstance().getSetting(Settings.Setting.MANA_REGENERATION)) : OptionLevel.NORMAL),
                new PossessedSystem(playerControllers.values(), entityData, gameController,
                        gameWorldController.getCreaturesController()),
                new SummonedReaperSystem(entityData, playerControllers.values(), gameWorldController.getCreaturesController(),
                        gameController.getGameTimer(), gameController.getNavigationService(), positionSystem,
                        gameWorldController.getDoorsController(), gameEventService),
                new CallToArmsSystem(entityData, level, playerControllers.values(),
                        gameWorldController.getCreaturesController(), gameController.getGameTimer(), gameEventService),
                new CreatureAiSystem(entityData, gameWorldController.getCreaturesController(), taskManager),
                new CasinoSystem(entityData, gameWorldController.getCreaturesController(),
                        gameWorldController.getMapController(), positionSystem, gameController.getGameTimer(), gameEventService, gameSettings),
                new ChickenAiSystem(entityData, gameWorldController.getObjectsController()),
                new TrainingDummySystem(entityData, levelInfo.getLevelData(), gameWorldController.getMapController(),
                        gameController.getGameTimer(), gameEventService),
                new DoorPushSystem(entityData, positionSystem, gameWorldController.getMapController(), levelInfo.getLevelData()),
                new CreatureViewSystem(entityData, levelInfo.getLevelData()),
                new DoorViewSystem(entityData, positionSystem, levelInfo),
                new BattleSystem(entityData, gameController.getGameTimer()),
                new SpinSystem(entityData, gameController.getGameTimer()),
                new LooseObjectSystem(entityData, gameWorldController.getMapController(), playerControllers, positionSystem),
                new HaulingSystem(entityData),
                new SpecialIdleEffectSystem(entityData, gameController.getGameTimer(),
                        level.getGameLevel().getTicksPerSec(), gameWorldController.getMapController(), gameEventService),
                new TrapSystem(entityData, level, gameController.getGameTimer(), positionSystem, playerControllers,
                        gameWorldController.getShotsController(), gameEventService),
                new FreezeSystem(entityData, gameWorldController.getCreaturesController(), gameController.getGameTimer()),
                new ShotSystem(entityData, level, gameEventService, gameWorldController.getShotsController(), positionSystem,
                        gameWorldController.getMapController(), playerControllers, gameController.getGameTimer()),
                new OnFireSystem(entityData, levelInfo.getLevelData(), gameController.getGameTimer(), gameEventService),
                (IGameLogicUpdatable) taskManager);

        loops.add(new GameLoop(gameLogicThread, 1_000_000_000 / levelInfo.getLevelData().getGameLevel().getTicksPerSec(), "Logic"));

        // Animation systems
        final GameLogicManager gameAnimationThread = new GameLogicManager(
                new DungeonHeartConstruction(
                        entityData,
                        gameController.getLevelVariable(Variable.MiscVariable.MiscType.TIME_BEFORE_DUNGEON_HEART_CONSTRUCTION_BEGINS),
                        levelInfo.getLevelData().getGameLevel().getTicksPerSec(), gameEventService),
                new CreatureFallSystem(entityData, gameController.getGameTimer(), gameEventService,
                        gameWorldController.getCreaturesController()));
        loops.add(new GameLoop(gameAnimationThread, GameLoop.INTERVAL_FPS_60, "Animation"));

        // Steering
        loops.add(new GameLoop(new GameLogicManager(new MovementSystem(entityData, gameWorldController.getMapController(), level),
                new PossessedMovementSystem(entityData, gameWorldController.getMapController(),
                        positionSystem, gameWorldController.getCreaturesController())), GameLoop.INTERVAL_FPS_60, "Steering"));
    }

    public void pause() {
        loops.stream().forEach(GameLoop::pause);
        gameService.setGamePaused(true);
    }

    public void resume() {
        loops.stream().forEach(GameLoop::resume);
        gameService.setGamePaused(false);
    }

    /**
     * Is the game paused. A paused game runs no loop and so no player action.
     *
     * @return true if paused
     */
    public boolean isPaused() {
        for (GameLoop loop : loops) {
            return loop.isPaused();
        }
        return false;
    }

    /**
     * Has the game been stopped, see {@link #stop()}. A stopped game runs no loop and no player action.
     *
     * @return true if stopped
     */
    public boolean isStopped() {
        return stopped;
    }

    public void start() {
        loops.stream().forEach(GameLoop::start);
    }

    public void stop() {
        stopped = true;
        loops.forEach(GameLoop::stop);
        loops.clear();
    }

    private static <T> T hold(GameLoop[] held, int loop, Supplier<T> action) {
        if (loop == held.length) {
            return action.get();
        }
        return held[loop].hold(() -> hold(held, loop + 1, action));
    }

    public IGameController getGameController() {
        return gameController;
    }

    /**
     * The server side entities of the game
     *
     * @return the server entity data
     */
    public EntityData getServerEntityData() {
        return gameService.getServerEntityData();
    }

    /**
     * Reads the game state while all loops are held between two frames, also
     * while the game is paused. Copy what is needed inside the reader, keep it
     * short, and never call this from the render thread
     *
     * @param <T> the type of the result
     * @param reader reads the state
     * @return what the reader returns
     */
    public <T> T readConsistent(Supplier<T> reader) {
        return hold(loops.toArray(GameLoop[]::new), 0, reader);
    }

    /**
     * Queues a player action to run at the start of the next game logic tick.
     * Player actions come from the render thread (or the network thread) and
     * change the same state as the game logic does
     *
     * @param action the player action
     */
    public void runPlayerAction(Runnable action) {
        AtomicBoolean cancelled = cancellation.get();
        gameLogicThread.enqueueAction(cancelled == null ? action : () -> {
            if (!cancelled.get()) {
                action.run();
            }
        });
    }

    /**
     * Runs a sender that queues player actions on this thread (a click through the game session), so that these
     * actions can be cancelled: one that has not run yet when the flag is set never runs. A paused game keeps its
     * queue, so what the sender queued would run when the game goes on, even if its caller gave up on it by then
     *
     * @param cancelled the flag that cancels the actions, set it from any thread
     * @param sender sends the actions
     */
    public void sendCancellable(AtomicBoolean cancelled, Runnable sender) {
        AtomicBoolean before = cancellation.get();
        cancellation.set(cancelled);
        try {
            sender.run();
        } finally {
            if (before == null) {
                cancellation.remove();
            } else {
                cancellation.set(before);
            }
        }
    }

    public PayDaySystem getPayDaySystem() {
        return payDaySystem;
    }

}
