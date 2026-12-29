/*
 * Copyright (C) 2014-2015 OpenKeeper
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
package toniarts.openkeeper.game.console;

import com.jme3.app.SimpleApplication;
import com.jme3.app.state.AppStateManager;
import de.lessvoid.nifty.controls.Console;
import de.lessvoid.nifty.controls.ConsoleCommands;
import de.lessvoid.nifty.controls.ConsoleCommands.ConsoleCommand;
import de.lessvoid.nifty.tools.Color;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.state.CheatState;
import toniarts.openkeeper.game.state.GameClientState;
import toniarts.openkeeper.game.state.GameServerState;
import toniarts.openkeeper.game.state.PlayerState;
import toniarts.openkeeper.game.state.session.SaveGame;
import toniarts.openkeeper.game.state.session.SaveGameFolder;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.view.ControlPointDebugState;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;

/**
 *
 * @author ArchDemon
 */
public final class GameConsole {

    private final Console console;
    private ConsoleCommands consoleCommands;
    private boolean welcomeMessageShown = false;
    private final Color messageOutputColor = new Color("#bbbbbbff");
    private final AppStateManager stateManager;
    private final Main app;
    private final Keeper keeper;
    private Collection<Creature> creatures;

    /**
     * These Commands need at least one parameter to work
     */
    private enum ParameterCommands {
        ADD_GOLD("<amount>"),
        ADD_MANA("<amount>"),
        SPAWN_CREATURE("<name> [level] [amount]"),
        SPAWN_IMPS("[level] [amount]");

        final String param;

        private ParameterCommands(final String param) {
            this.param = param;
        }

        public String getParam() {
            return this.param;
        }
    };

    /**
     * These commands don't have parameter
     */
    private enum SimpleCommands {
        CLEAR,
        EXIT,
        HELP,
        LOOSE_LEVEL,
        LEVEL_MAX,
        PAYDAY,
        UNLOCK_ROOMS,
        UNLOCK_SPELLS,
        UNLOCK_DOORS_TRAPS,
        REMOVE_FOW,
        RESET_FOW,
        SAVE_GAME,
        LOAD_GAME,
        WIN_LEVEL,
        JACKPOT,
        SHOW_CONTROL_POINTS;
    };

    GameConsole(Main app, AppStateManager stateManager) {
        this.app = app;
        this.stateManager = stateManager;
        this.console = stateManager.getState(PlayerState.class).getScreen().getConsole();
        this.keeper = stateManager.getState(PlayerState.class).getPlayer();
        initialize();
    }

    private void initialize() {
        consoleCommands = new ConsoleCommands(app.getNifty(), console);
        creatures = stateManager.getState(GameClientState.class).getLevelData().getCreatureList();

        ConsoleCommand parameterCommand = new ParameterCommand();

        for (ParameterCommands parameterCmd : ParameterCommands.values()) {
            if (parameterCmd.equals(ParameterCommands.SPAWN_CREATURE)) {
                // make it easier to spawn them by creating an autocompletion
                creatures.forEach(creature -> {
                    consoleCommands.registerCommand(parameterCmd.toString().toLowerCase() + " " + creature.getName().toLowerCase().replace(" ", "_"), parameterCommand);
                });
            } else {
                consoleCommands.registerCommand(parameterCmd.toString().toLowerCase(), parameterCommand);
            }
        }

        ConsoleCommand simpleCommand = new SimpleCommand();
        for (SimpleCommands simpleCmd : SimpleCommands.values()) {
            consoleCommands.registerCommand(simpleCmd.toString().toLowerCase(), simpleCommand);
        }

        consoleCommands.enableCommandCompletion(true);
    }

    public void setVisible(boolean visible) {
        console.getElement().setVisible(visible);
        if (visible) {
            console.getTextField().setFocus();
            //console.setFocus();
            welcomeMessageShown = welcomeMessageShown || showHelpMessage();
        }
    }

    public boolean isVisible() {
        return console.getElement().isVisible();
    }

    public Console getConsole() {
        return console;
    }

    public final class SimpleCommand implements ConsoleCommand {

        @Override
        public void execute(final String[] args) {
            String command = args[0].toUpperCase();
            switch (SimpleCommands.valueOf(command)) {
                case CLEAR:
                    console.clear();
                    break;
                case HELP:
                    showHelpMessage();
                    break;
                case EXIT:
                    stateManager.getState(ConsoleState.class).setEnabled(false);
                    break;
                case SAVE_GAME:
                    saveGame(args.length > 1 ? args[1] : LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")));
                    break;
                case LOAD_GAME:
                    if (args.length > 1) {
                        loadGame(args[1]);
                    } else {
                        console.outputError("Give the name of the save");
                    }
                    break;
                case PAYDAY:
                    stateManager.getState(CheatState.class).executeCheat(CheatState.CheatType.PAY_DAY);
                    break;
                case LOOSE_LEVEL:
                case LEVEL_MAX:
                case UNLOCK_ROOMS:
                case UNLOCK_SPELLS:
                case UNLOCK_DOORS_TRAPS:
                case REMOVE_FOW:
                case RESET_FOW:
                case WIN_LEVEL:
                case JACKPOT:
                    stateManager.getState(CheatState.class).executeCheat(CheatState.CheatType.valueOf(command));
                    break;
                case SHOW_CONTROL_POINTS:
                    toggleControlPoints();
                    break;
                default:
                    console.outputError("Not supported");
            }
        }
    }

    private final class ParameterCommand implements ConsoleCommand {

        @Override
        public void execute(final String[] args) {
            String command = args[0].toUpperCase();
            if (args.length == 1 && !ParameterCommands.SPAWN_IMPS.name().equals(command)) {
                console.outputError("This command needs at least one parameter");
                return;
            }

            GameClientState gameClientState = stateManager.getState(GameClientState.class);
            switch (ParameterCommands.valueOf(command)) {
                case ADD_GOLD:
                    try {
                        int amount = Integer.parseInt(args[1]);
                        gameClientState.getGameClientService().triggerAddGoldCheat(amount);
                    } catch (NumberFormatException e) {
                        console.outputError("First parameter must be a number!");
                    }
                    break;
                case ADD_MANA:
                    try {
                        int amount = Integer.parseInt(args[1]);
                        gameClientState.getGameClientService().triggerAddManaCheat(amount);
                    } catch (NumberFormatException e) {
                        console.outputError("First parameter must be a number!");
                    }
                    break;
                case SPAWN_IMPS:
                    try {
                        int level = args.length > 1 ? Integer.parseInt(args[1]) : 1;
                        int amount = args.length > 2 ? Integer.parseInt(args[2]) : 1;
                        spawnImps(amount, level);
                    } catch (NumberFormatException e) {
                        console.outputError("Usage: spawn_imps [level] [amount]");
                    }
                    break;
                case SPAWN_CREATURE:
                    final String name = args[1].replace("_", " ");
                    int level = 1;
                    int amount = 1;
                    try {
                        if (args.length > 2) {
                            level = Integer.parseInt(args[2]);
                        }
                        if (args.length > 3) {
                            amount = Integer.parseInt(args[3]);
                        }
                    } catch (NumberFormatException e) {
                        console.outputError("Usage: spawn_creature <name> [level] [amount]");
                        return;
                    }
                    Creature creature = findCreature(name);
                    if (creature == null) {
                        console.outputError("Creature " + name + " doesn't exist");
                    } else {
                        spawnCreature(creature.getCreatureId(), level, amount);
                    }
                    break;
                default:
                    console.outputError("Not supported");
            }
        }
    }

    private Creature findCreature(final String name) {
        for (Creature creature : creatures) {
            if (creature.getName().equalsIgnoreCase(name)) {
                return creature;
            }
        }
        return null;
    }

    private void toggleControlPoints() {
        ControlPointDebugState controlPoints = stateManager.getState(ControlPointDebugState.class);
        if (controlPoints != null) {
            stateManager.detach(controlPoints);
            return;
        }
        SimpleApplication app = (SimpleApplication) stateManager.getApplication();
        stateManager.attach(new ControlPointDebugState(app.getAssetManager(),
                stateManager.getState(GameClientState.class).getEntityViewState().getRoot(), app.getRootNode()));
    }

    private void spawnImps(final int amount, final int level) {
        GameClientState gameClientState = stateManager.getState(GameClientState.class);
        spawnCreature(gameClientState.getLevelData().getImp().getCreatureId(), level, amount);
    }

    private void spawnCreature(short creatureId, int level, int amount) {
        if (amount < 1) {
            console.outputError("Amount must be at least 1!");
            return;
        }
        stateManager.getState(GameClientState.class).getGameClientService().triggerSpawnCreatureCheat(creatureId, level, amount);
    }

    private void saveGame(String name) {
        GameServerState gameServerState = stateManager.getState(GameServerState.class);
        if (gameServerState == null) {
            console.outputError("Only the host can save the game");
            return;
        }

        SaveGameFolder saveGameFolder = new SaveGameFolder();
        if (!saveGameFolder.isValidName(name)) {
            console.outputError("Not a valid save name: " + name);
            return;
        }
        Path file = saveGameFolder.getFile(name);
        console.output("Saving to " + file);
        gameServerState.save(file, stateManager.getState(PlayerState.class).getClientSave()).whenComplete((result, ex) -> stateManager.getApplication().enqueue(() -> {
            if (ex != null) {
                console.outputError("Failed to save: " + ex);
            } else {
                console.output("Saved " + file);
            }
        }));
    }

    private void loadGame(String name) {
        GameServerState gameServerState = stateManager.getState(GameServerState.class);
        if (gameServerState == null || gameServerState.isMultiplayer()) {
            console.outputError("Only a single player game can be loaded");
            return;
        }

        Path file = new SaveGameFolder().getFile(name);
        try {
            stateManager.getState(PlayerState.class).loadGame(SaveGame.read(file));
        } catch (IOException | RuntimeException ex) {
            console.outputError("Failed to load " + file + ": " + ex);
        }
    }

    private boolean showHelpMessage() {
        StringBuilder outputText = new StringBuilder();
        outputText.append("##########################################\n");
        outputText.append("### You can use the following commands ###\n");
        outputText.append("###      Use TAB for autocomplete      ###\n");
        outputText.append("##########################################\n");
        ConsoleCommand simpleCommand = new SimpleCommand();
        for (SimpleCommands simpleCmd : SimpleCommands.values()) {
            outputText.append("    ");
            outputText.append(simpleCmd.toString().toLowerCase());
            outputText.append("\n");
        }

        for (ParameterCommands parameterCmd : ParameterCommands.values()) {
            outputText.append("    ");
            outputText.append(parameterCmd.toString().toLowerCase().concat(" ").concat(parameterCmd.getParam()));
            outputText.append("\n");
        }

        outputText.append("##########################################");
        console.output(outputText.toString(), messageOutputColor);
        return true;
    }
}
