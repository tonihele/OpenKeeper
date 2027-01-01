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
package toniarts.openkeeper.game.controller;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import toniarts.openkeeper.game.logic.GameLogicManager;
import toniarts.openkeeper.game.logic.IGameLogicUpdatable;
import toniarts.openkeeper.game.state.loop.GameLoopManager;
import toniarts.openkeeper.utils.GameLoop;

/**
 * Runs the loops of a {@link GameLoopManager} by hand, one tick at a time, on the calling thread. The loops must
 * not be started: their threads would run the same systems. Time only moves when {@link #step} is called, which
 * makes a run deterministic apart from what the game itself leaves to chance.
 * <p>
 * It is the way the headless {@link LevelWorld} runs its game, and the way the tests drive a game that a
 * {@code RunningGameSource} reads.
 */
public final class LoopDriver {

    /** The animation loop runs this many times a logic tick, the real loop is at 60 frames a second */
    public static final int ANIMATION_FRAMES = 4;

    private final GameController game;
    private final List<IGameLogicUpdatable> logic = new ArrayList<>();
    private final List<IGameLogicUpdatable> animation = new ArrayList<>();

    /**
     * @param manager the game, its loops are not started
     * @param errors told what a system throws, by source, as the manager logs and swallows it
     * @throws ReflectiveOperationException if the loops of the manager can't be reached
     */
    public LoopDriver(GameLoopManager manager, BiConsumer<String, Exception> errors) throws ReflectiveOperationException {
        game = (GameController) manager.getGameController();
        List<GameLoop> loops = loops(manager);
        logic.add(updatable(loops.get(0)));
        animation.add(updatable(loops.get(1)));
        // The steering loop runs the movement, at the frame rate like the animation loop
        animation.add(updatable(loops.get(2)));
        for (IGameLogicUpdatable updatable : List.of(logic.get(0), animation.get(0), animation.get(1))) {
            if (updatable instanceof GameLogicManager logicManager) {
                logicManager.setErrorListener(errors);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static List<GameLoop> loops(GameLoopManager manager) throws ReflectiveOperationException {
        Field field = GameLoopManager.class.getDeclaredField("loops");
        field.setAccessible(true);
        return (List<GameLoop>) field.get(manager);
    }

    private static IGameLogicUpdatable updatable(GameLoop loop) throws ReflectiveOperationException {
        Field field = GameLoop.class.getDeclaredField("gameLoopManager");
        field.setAccessible(true);
        return (IGameLogicUpdatable) field.get(loop);
    }

    /** Starts the game and its systems, what the loop threads do when they start */
    public void start() {
        game.start();
        for (IGameLogicUpdatable updatable : logic) {
            if (updatable != game) {
                updatable.start();
            }
        }
        for (IGameLogicUpdatable updatable : animation) {
            updatable.start();
        }
    }

    /**
     * Runs one tick: the animation frames of it, then the game logic, which first runs the player actions that
     * were queued
     *
     * @param tpf the time of the tick in seconds
     * @param errors told what a system throws that the manager did not catch itself, by source
     */
    public void step(float tpf, BiConsumer<String, Exception> errors) {
        run(animation, tpf / ANIMATION_FRAMES, ANIMATION_FRAMES, errors);
        run(logic, tpf, 1, errors);
    }

    private static void run(List<IGameLogicUpdatable> updatables, float tpf, int times, BiConsumer<String, Exception> errors) {
        for (int t = 0; t < times; t++) {
            for (IGameLogicUpdatable updatable : updatables) {
                try {
                    updatable.processTick(tpf);
                } catch (RuntimeException e) {
                    errors.accept(updatable.getClass().getSimpleName(), e);
                }
            }
        }
    }

    /** The manager of the game logic systems, to put something into its tick in a test */
    public GameLogicManager logicManager() {
        return (GameLogicManager) logic.get(0);
    }

    /** Stops the game logic, it can't be stepped afterwards */
    public void stop() {
        for (IGameLogicUpdatable updatable : animation) {
            stop(updatable);
        }
        for (IGameLogicUpdatable updatable : logic) {
            stop(updatable);
        }
        logic.clear();
        animation.clear();
    }

    private static void stop(IGameLogicUpdatable updatable) {
        try {
            updatable.stop();
        } catch (RuntimeException e) {
            // Nothing is left to do for a game that is thrown away
        }
    }
}
