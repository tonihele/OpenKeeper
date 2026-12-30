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

import com.jme3.app.state.AbstractAppState;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.input.event.JoyAxisEvent;
import com.jme3.input.event.JoyButtonEvent;
import com.jme3.input.event.KeyInputEvent;
import com.jme3.input.event.MouseButtonEvent;
import com.jme3.input.event.MouseMotionEvent;
import com.jme3.input.event.TouchEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The keys while the developer console is open
 */
class ConsoleInputListenerTest {

    private final AbstractAppState consoleState = new AbstractAppState() {
    };
    private final ConsoleInputListener listener = new ConsoleInputListener(consoleState);

    @Test
    void theConsoleKeyClosesTheConsole() {
        consoleState.setEnabled(true);
        KeyInputEvent press = new KeyInputEvent(ConsoleState.KEY, '\0', true, false);

        listener.onKeyEvent(press);

        assertFalse(consoleState.isEnabled());
        assertTrue(press.isConsumed());
    }

    @Test
    void releasingTheConsoleKeyKeepsItOpenAndGoesThrough() {
        consoleState.setEnabled(true);
        KeyInputEvent release = new KeyInputEvent(ConsoleState.KEY, '\0', false, false);

        listener.onKeyEvent(release);

        assertTrue(consoleState.isEnabled());
        assertFalse(release.isConsumed(), "releases reach the other listeners");
    }

    @Test
    void typedKeysAreForTheConsoleOnly() {
        consoleState.setEnabled(true);
        KeyInputEvent press = new KeyInputEvent(KeyInput.KEY_A, 'a', true, false);
        KeyInputEvent repeat = new KeyInputEvent(KeyInput.KEY_A, 'a', false, true);
        KeyInputEvent release = new KeyInputEvent(KeyInput.KEY_A, 'a', false, false);

        listener.onKeyEvent(press);
        listener.onKeyEvent(repeat);
        listener.onKeyEvent(release);

        assertTrue(consoleState.isEnabled());
        assertTrue(press.isConsumed());
        assertTrue(repeat.isConsumed());
        assertFalse(release.isConsumed());
    }

    @Test
    void theOtherInputIsLeftAlone() {
        consoleState.setEnabled(true);
        MouseMotionEvent motion = new MouseMotionEvent(1, 2, 3, 4, 0, 0);
        MouseButtonEvent button = new MouseButtonEvent(MouseInput.BUTTON_LEFT, true, 1, 2);
        JoyAxisEvent axis = new JoyAxisEvent(null, 0.5f);
        JoyButtonEvent joyButton = new JoyButtonEvent(null, true);
        TouchEvent touch = new TouchEvent();

        listener.beginInput();
        listener.onMouseMotionEvent(motion);
        listener.onMouseButtonEvent(button);
        listener.onJoyAxisEvent(axis);
        listener.onJoyButtonEvent(joyButton);
        listener.onTouchEvent(touch);
        listener.endInput();

        assertTrue(consoleState.isEnabled());
        assertFalse(motion.isConsumed());
        assertFalse(button.isConsumed());
        assertFalse(axis.isConsumed());
        assertFalse(joyButton.isConsumed());
        assertFalse(touch.isConsumed());
    }
}
