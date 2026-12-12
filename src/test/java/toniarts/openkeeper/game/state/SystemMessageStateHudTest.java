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
package toniarts.openkeeper.game.state;

import de.lessvoid.nifty.builder.PanelBuilder;
import de.lessvoid.nifty.elements.Element;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.gui.nifty.message.SystemMessageControl;
import toniarts.openkeeper.view.SystemMessageState;
import toniarts.openkeeper.view.SystemMessageState.MessageType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The system messages on the real HUD: the icons the message state puts in the
 * queue of the HUD, and how they go away again
 */
class SystemMessageStateHudTest {

    private PlayerFixture game;
    private Element messages;

    @BeforeEach
    void setUp() throws Exception {
        game = new PlayerFixture();
        game.showHud();
        messages = game.screen.getMessages();
        game.update();
    }

    @AfterEach
    void tearDown() throws Exception {
        game.close();
    }

    @Test
    void aMessageIsAddedOnTheRenderThreadWithTheIconOfItsType() {
        SystemMessageState state = attached(new SystemMessageState(messages));
        int before = messages.getChildrenCount();

        assertTrue(SystemMessageState.addMessageIfAttached(game.stateManager, MessageType.FIGHT, "To arms"));
        assertEquals(before, messages.getChildrenCount(), "Not before the render thread runs it");
        game.headless.runQueuedTasks();
        game.update();

        List<SystemMessageControl> added = controls();
        assertEquals(1, added.size());
        assertEquals("To arms", added.get(0).getText());
        assertTrue(added.get(0).isUnread());
        assertTrue(state.isPauseable());
    }

    @Test
    void everyTypeHasAnIcon() {
        attached(new SystemMessageState(messages));

        for (MessageType type : MessageType.values()) {
            assertFalse(type.getIcon().isEmpty());
            game.headless.app().getStateManager().getState(SystemMessageState.class).addMessage(type, type.name());
        }
        game.headless.runQueuedTasks();
        game.update();

        assertEquals(MessageType.values().length, controls().size());
    }

    @Test
    void aDisabledStateShowsNoMessages() {
        SystemMessageState state = attached(new SystemMessageState(messages, false));

        state.addMessage(MessageType.INFO, "Hidden");
        game.headless.runQueuedTasks();
        game.update();

        assertTrue(controls().isEmpty());
    }

    @Test
    void aStateThatIsNotStartedShowsNoMessages() {
        SystemMessageState state = new SystemMessageState(messages);

        state.addMessage(MessageType.INFO, "Too early");
        game.headless.runQueuedTasks();
        game.update();

        assertTrue(controls().isEmpty());
    }

    @Test
    void aMessageForAStateThatWasDisabledMeanwhileIsDropped() {
        SystemMessageState state = attached(new SystemMessageState(messages));

        state.addMessage(MessageType.INFO, "Late");
        state.setEnabled(false);
        game.headless.runQueuedTasks();
        game.update();

        assertTrue(controls().isEmpty());
    }

    @Test
    void withoutAnApplicationTheMessageIsAddedAtOnce() {
        SystemMessageState state = new SystemMessageState(messages);
        state.initialize(game.stateManager, null);

        state.addMessage(MessageType.ALLY, "Right away");
        game.update();

        assertEquals(1, controls().size());
    }

    @Test
    void oldMessagesAreRemovedAndNewOnesStay() throws ReflectiveOperationException {
        SystemMessageState state = attached(new SystemMessageState(messages));
        state.addMessageIcon(MessageType.CREATURE, "Old");
        state.addMessageIcon(MessageType.CREATURE, "New");
        game.update();
        SystemMessageControl old = controls().get(0);
        HeadlessApp.set(old, "createdAt", 0L);

        state.update(1f);
        game.update();

        List<SystemMessageControl> left = controls();
        assertEquals(1, left.size());
        assertEquals("New", left.get(0).getText());
    }

    @Test
    void aStateWithoutAQueueHasNothingToUpdate() {
        SystemMessageState state = new SystemMessageState(null);

        state.update(1f);
        state.cleanup();

        assertTrue(state.isEnabled());
    }

    @Test
    void aNewStateAndTheCleanupClearTheQueue() {
        SystemMessageState first = attached(new SystemMessageState(messages));
        first.addMessageIcon(MessageType.PLAYER_EXIT, "Left");
        new PanelBuilder("not-a-message").build(messages);
        game.update();
        assertEquals(1, controls().size());
        assertNotNull(messages.findElementById("not-a-message"));

        // A state of a new level starts with an empty queue
        new SystemMessageState(messages);
        game.update();
        assertTrue(controls().isEmpty());
        assertTrue(messages.findElementById("not-a-message") == null);

        SystemMessageState second = attached(new SystemMessageState(messages));
        second.addMessageIcon(MessageType.ALLY_MSG, "Hello");
        game.update();
        assertEquals(1, controls().size());

        game.stateManager.detach(second);
        game.headless.app().getStateManager().update(0.1f);
        game.update();
        assertTrue(controls().isEmpty());
    }

    private SystemMessageState attached(SystemMessageState state) {
        game.stateManager.attach(state);
        game.stateManager.update(0.01f);
        return state;
    }

    private List<SystemMessageControl> controls() {
        return messages.getChildren().stream()
                .map(child -> child.getControl(SystemMessageControl.class))
                .filter(control -> control != null)
                .toList();
    }
}
