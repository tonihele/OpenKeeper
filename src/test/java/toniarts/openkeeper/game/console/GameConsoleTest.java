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
package toniarts.openkeeper.game.console;

import com.jme3.app.Application;
import com.jme3.app.state.AbstractAppState;
import com.jme3.app.state.AppStateManager;
import com.jme3.input.RawInputListener;
import de.lessvoid.nifty.controls.ConsoleCommands;
import de.lessvoid.nifty.input.NiftyStandardInputEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.game.state.CheatState;
import toniarts.openkeeper.game.state.PlayerFixture;
import toniarts.openkeeper.game.state.session.GameSessionServiceListener;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.view.PlayerInteractionState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The developer console of the game on the headless HUD of a local game: the
 * real console control of the HUD XML, the real Nifty command parsing and the
 * cheats as they reach the game session.
 * <p>
 * The game is opened once for all the tests: Nifty keeps its subscribers in
 * one global event service, so every closed fixture stays in memory until the
 * end of the test run. The tests put the console back as it was.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GameConsoleTest {

    private PlayerFixture fixture;
    private ConsoleState state;
    private GameConsole console;
    private ConsoleCommands commands;
    private final List<CheatState.CheatType> cheats = new ArrayList<>();
    private final List<String> sessionCalls = new ArrayList<>();

    private Interaction interaction;

    @BeforeAll
    void openTheGame() throws Exception {
        fixture = new PlayerFixture();
        fixture.showHud();
        fixture.stateManager.attach(new CheatState(fixture.headless.app()) {
            @Override
            public void onSuccess(CheatType cheat) {
                cheats.add(cheat);
            }
        });
        fixture.session.addGameSessionServiceListener(HeadlessApp.proxy(GameSessionServiceListener.class, (method, args) -> {
            if (method.getName().endsWith("CheatTriggered")) {
                sessionCalls.add(method.getName() + Arrays.toString(args));
            }
            return null;
        }));

        state = new ConsoleState();
        fixture.stateManager.attach(state);
        fixture.stateManager.update(0);
        assertTrue(state.isInitialized());
        console = (GameConsole) HeadlessApp.get(state, "console");
        commands = (ConsoleCommands) HeadlessApp.get(console, "consoleCommands");
    }

    @BeforeEach
    void closeTheConsole() throws Exception {
        state.setEnabled(false);
        if (console.isVisible()) {
            console.setVisible(false);
            assertFalse(waitForTheHideEffect());
        }
        HeadlessApp.set(console, "welcomeMessageShown", false);
        console.getConsole().clear();
        cheats.clear();
        sessionCalls.clear();
    }

    @AfterEach
    void removeTheInteraction() {
        if (interaction != null) {
            fixture.stateManager.detach(interaction);
            interaction = null;
        }
    }

    @AfterAll
    void closeTheGame() throws Exception {
        fixture.close();
    }

    private void type(String line) {
        console.getConsole().getTextField().setText(line);
        assertTrue(commands.keyEvent(NiftyStandardInputEvent.SubmitText));
    }

    /**
     * @return the text of the console lines, without their colour codes
     */
    private List<String> lines() {
        return Arrays.stream(console.getConsole().getConsoleContent())
                .map(line -> line.replaceFirst("^\\\\#[0-9a-fA-F]+#", ""))
                .toList();
    }

    /**
     * The console slides out in 200 ms (the onHide effect of the HUD XML), it
     * is hidden once the effect has ended. Nifty runs the effects while
     * rendering, on the render device that draws nothing here
     *
     * @return whether the console is still visible
     */
    private boolean waitForTheHideEffect() throws InterruptedException {
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (console.isVisible() && System.nanoTime() < deadline) {
            Thread.sleep(20);
            fixture.headless.nifty().update();
            fixture.headless.nifty().render(false);
        }
        return console.isVisible();
    }

    private String lastError() {
        String[] content = console.getConsole().getConsoleContent();
        String last = content[content.length - 1];
        assertTrue(last.startsWith("\\#f00"), "shown in red: " + last);
        return lines().get(content.length - 1);
    }

    @SuppressWarnings("unchecked")
    private List<RawInputListener> rawListeners() throws ReflectiveOperationException {
        Object list = HeadlessApp.get(fixture.headless.app().getInputManager(), "rawListeners");
        return new ArrayList<>((Collection<RawInputListener>) list);
    }

    private Creature fighter() {
        Creature imp = fixture.client.getLevelData().getImp();
        return fixture.client.getLevelData().getCreatureList().stream()
                .filter(creature -> creature != imp)
                .findFirst().orElseThrow();
    }

    private static String commandName(Creature creature) {
        return creature.getName().toLowerCase().replace(" ", "_");
    }

    @Test
    void theConsoleStartsClosedAndIsNotPaused() {
        assertFalse(state.isEnabled());
        assertFalse(console.isVisible());
        assertFalse(state.isPauseable());
        assertSame(console.getConsole(), state.getConsole());
        assertSame(fixture.player.getScreen().getConsole(), state.getConsole());
    }

    @Test
    void everyCommandIsRegisteredAndCreaturesCanBeCompleted() {
        List<String> registered = commands.getRegisteredCommands();
        for (String command : new String[]{"clear", "exit", "help", "loose_level", "level_max", "payday",
            "unlock_rooms", "unlock_spells", "unlock_doors_traps", "remove_fow", "reset_fow", "win_level",
            "jackpot", "add_gold", "add_mana", "spawn_imps"}) {
            assertTrue(registered.contains(command), command);
        }
        for (Creature creature : fixture.client.getLevelData().getCreatureList()) {
            assertTrue(registered.contains("spawn_creature " + commandName(creature)), creature.getName());
        }
        assertFalse(registered.contains("spawn_creature"), "only with a creature name");
    }

    @Test
    void showingTheConsoleGreetsOnlyOnce() throws InterruptedException {
        console.setVisible(true);
        assertTrue(console.isVisible());
        int greeting = lines().size();
        assertTrue(lines().stream().anyMatch(line -> line.contains("You can use the following commands")));
        assertTrue(lines().stream().anyMatch(line -> line.contains("spawn_creature <name> [level] [amount]")));
        assertTrue(lines().stream().anyMatch(line -> line.trim().equals("jackpot")));

        console.setVisible(false);
        assertFalse(waitForTheHideEffect());
        console.setVisible(true);
        assertEquals(greeting, lines().size(), "no second greeting");
    }

    @Test
    void helpAndClear() {
        type("help");
        assertTrue(lines().stream().anyMatch(line -> line.contains("Use TAB for autocomplete")));
        type("clear");
        assertTrue(lines().isEmpty() || lines().stream().allMatch(String::isEmpty), lines().toString());
    }

    @Test
    void theSimpleCheatsGoToTheCheatState() {
        for (String command : new String[]{"payday", "loose_level", "level_max", "unlock_rooms", "unlock_spells",
            "unlock_doors_traps", "remove_fow", "reset_fow", "win_level", "jackpot"}) {
            type(command);
        }
        assertEquals(List.of(CheatState.CheatType.PAY_DAY, CheatState.CheatType.LOOSE_LEVEL,
                CheatState.CheatType.LEVEL_MAX, CheatState.CheatType.UNLOCK_ROOMS, CheatState.CheatType.UNLOCK_SPELLS,
                CheatState.CheatType.UNLOCK_DOORS_TRAPS, CheatState.CheatType.REMOVE_FOW,
                CheatState.CheatType.RESET_FOW, CheatState.CheatType.WIN_LEVEL, CheatState.CheatType.JACKPOT), cheats);
    }

    @Test
    void exitClosesTheConsole() throws ReflectiveOperationException {
        state.setEnabled(true);
        assertTrue(state.isEnabled());
        assertTrue(rawListeners().contains(HeadlessApp.get(state, "inputListener")));

        type("exit");

        assertFalse(state.isEnabled());
        assertFalse(rawListeners().contains(HeadlessApp.get(state, "inputListener")));
    }

    @Test
    void goldAndManaNeedANumber() {
        type("add_gold 500");
        type("add_mana 250");
        assertEquals(List.of("onAddGoldCheatTriggered[500, " + PlayerFixture.KEEPER + "]",
                "onAddManaCheatTriggered[250, " + PlayerFixture.KEEPER + "]"), sessionCalls);

        type("add_gold lots");
        assertEquals("First parameter must be a number!", lastError());
        type("add_mana lots");
        assertEquals("First parameter must be a number!", lastError());
        type("add_gold");
        assertEquals("This command needs at least one parameter", lastError());
        assertEquals(2, sessionCalls.size());
    }

    @Test
    void impsSpawnWithDefaultsOrTheGivenLevelAndAmount() {
        short imp = fixture.client.getLevelData().getImp().getCreatureId();
        type("spawn_imps");
        type("spawn_imps 3");
        type("spawn_imps 4 2");
        assertEquals(List.of(
                "onSpawnCreatureCheatTriggered[" + imp + ", 1, 1, " + PlayerFixture.KEEPER + "]",
                "onSpawnCreatureCheatTriggered[" + imp + ", 3, 1, " + PlayerFixture.KEEPER + "]",
                "onSpawnCreatureCheatTriggered[" + imp + ", 4, 2, " + PlayerFixture.KEEPER + "]"), sessionCalls);

        type("spawn_imps x");
        assertEquals("Usage: spawn_imps [level] [amount]", lastError());
        type("spawn_imps 1 0");
        assertEquals("Amount must be at least 1!", lastError());
        assertEquals(3, sessionCalls.size());
    }

    @Test
    void creaturesSpawnByName() {
        Creature fighter = fighter();
        String name = commandName(fighter);
        type("spawn_creature " + name);
        type("spawn_creature " + name + " 5");
        type("spawn_creature " + name.toUpperCase() + " 2 3");
        assertEquals(List.of(
                "onSpawnCreatureCheatTriggered[" + fighter.getCreatureId() + ", 1, 1, " + PlayerFixture.KEEPER + "]",
                "onSpawnCreatureCheatTriggered[" + fighter.getCreatureId() + ", 5, 1, " + PlayerFixture.KEEPER + "]",
                "onSpawnCreatureCheatTriggered[" + fighter.getCreatureId() + ", 2, 3, " + PlayerFixture.KEEPER + "]"),
                sessionCalls);
    }

    @Test
    void wrongCreatureSpawnsAreRejected() {
        String name = commandName(fighter());
        type("spawn_creature");
        assertEquals("This command needs at least one parameter", lastError());
        type("spawn_creature no_such_thing");
        assertEquals("Creature no such thing doesn't exist", lastError());
        type("spawn_creature " + name + " high");
        assertEquals("Usage: spawn_creature <name> [level] [amount]", lastError());
        type("spawn_creature " + name + " 1 many");
        assertEquals("Usage: spawn_creature <name> [level] [amount]", lastError());
        type("spawn_creature " + name + " 1 0");
        assertEquals("Amount must be at least 1!", lastError());
        assertTrue(sessionCalls.isEmpty());
    }

    @Test
    void openingTheConsoleListensToTheKeysAndClosingStops() throws ReflectiveOperationException {
        Object listener = HeadlessApp.get(state, "inputListener");
        state.setEnabled(true);
        assertTrue(rawListeners().contains(listener));
        assertFalse(console.isVisible(), "without the player interaction the HUD console is left alone");

        state.setEnabled(false);
        assertFalse(rawListeners().contains(listener));
    }

    @Test
    void theConsoleTakesOverFromThePlayerInteraction() throws ReflectiveOperationException, InterruptedException {
        interaction = PlayerFixture.allocate(Interaction.class);
        HeadlessApp.set(AbstractAppState.class, interaction, "initialized", true);
        HeadlessApp.set(AbstractAppState.class, interaction, "enabled", true);
        fixture.stateManager.attach(interaction);

        state.setEnabled(true);
        assertFalse(interaction.isEnabled());
        assertTrue(console.isVisible());

        state.setEnabled(false);
        assertTrue(interaction.isEnabled());
        assertFalse(waitForTheHideEffect());
    }

    @Test
    void anInteractionThatIsNotRunningYetIsLeftAlone() throws ReflectiveOperationException {
        interaction = PlayerFixture.allocate(Interaction.class);
        HeadlessApp.set(AbstractAppState.class, interaction, "enabled", true);
        fixture.stateManager.attach(interaction);

        state.setEnabled(true);
        assertTrue(interaction.isEnabled());
        assertFalse(console.isVisible());
    }

    @Test
    void cleanupStopsListening() throws ReflectiveOperationException {
        // A second console, the one of the other tests stays
        ConsoleState other = new ConsoleState();
        fixture.stateManager.attach(other);
        fixture.stateManager.update(0);
        Object listener = HeadlessApp.get(other, "inputListener");
        other.setEnabled(true);
        assertTrue(rawListeners().contains(listener));

        fixture.stateManager.detach(other);
        fixture.stateManager.update(0);
        assertFalse(other.isInitialized());
        assertFalse(rawListeners().contains(listener));
    }

    /**
     * The player interaction of the game, only made (without its constructor)
     * to be switched on and off
     */
    static final class Interaction extends PlayerInteractionState {

        private Interaction() {
            super(null, null, null, null, null);
        }

        @Override
        public void initialize(AppStateManager stateManager, Application app) {
            // Not needed
        }

        @Override
        public void setEnabled(boolean enabled) {
            try {
                HeadlessApp.set(AbstractAppState.class, this, "enabled", enabled);
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException(ex);
            }
        }

        @Override
        public void update(float tpf) {
            // Not needed
        }

        @Override
        public void cleanup() {
            // Not needed
        }

        @Override
        protected void onInteractionStateChange(InteractionState interactionState) {
            // Not needed
        }
    }
}
