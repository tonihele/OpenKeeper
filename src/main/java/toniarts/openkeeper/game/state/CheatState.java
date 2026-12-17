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
package toniarts.openkeeper.game.state;

import com.jme3.app.Application;
import com.jme3.input.RawInputListener;
import com.jme3.input.event.JoyAxisEvent;
import com.jme3.input.event.JoyButtonEvent;
import com.jme3.input.event.KeyInputEvent;
import com.jme3.input.event.MouseButtonEvent;
import com.jme3.input.event.MouseMotionEvent;
import com.jme3.input.event.TouchEvent;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.function.IntConsumer;
import javax.annotation.Nonnull;
import toniarts.openkeeper.game.sound.GlobalCategory;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.game.sound.ThingSounds;

/**
 * State for handling cheats
 *
 * @author ufdada
 */
public abstract class CheatState extends AbstractPauseAwareState implements RawInputListener {

    private static final Logger logger = System.getLogger(CheatState.class.getName());
    
    private final Application app;
    private final IntConsumer playSound;
    private String cheat = "";

    public enum CheatType {

        MONEY("show me the money"),
        MANA("ha ha thisaway ha ha thataway"),
        LEVEL_MAX("feel the power"),
        UNLOCK_ROOMS("this is my church"),
        UNLOCK_SPELLS("i believe its magic"),
        UNLOCK_DOORS_TRAPS("fit the best"),
        REMOVE_FOW("now the rain has gone"),
        RESET_FOW("now the rain has come back"),
        PAY_DAY("show me the wages"),
        LOOSE_LEVEL("fear the reaper"),
        WIN_LEVEL("do not fear the reaper"),
        JACKPOT("disco inferno");
        private final String cheatMessage;

        private CheatType(final String cheatMessage) {
            this.cheatMessage = cheatMessage;
        }

        public String getMessage() {
            return this.cheatMessage;
        }

        public static CheatType getCheatType(final String cheatMessage) {
            for (CheatType type : CheatType.values()) {
                if (type.getMessage().equals(cheatMessage)) {
                    return type;
                }
            }
            return null;
        }

        public static boolean hasCheat(final String cheatMessage) {
            for (CheatType type : CheatType.values()) {
                if (type.getMessage().startsWith(cheatMessage)) {
                    return true;
                }
            }
            return false;
        }
    }

    public CheatState(final Application app) {
        this(app, event -> SoundManager.playSound(GlobalCategory.GUI_BUTTON_SIZE, event));
    }

    CheatState(Application app, IntConsumer playSound) {
        this.app = app;
        this.playSound = playSound;
        super.setEnabled(false);
    }

    @Override
    public boolean isPauseable() {
        return false;
    }

    @Override
    public void setEnabled(boolean enabled) {
        if (isEnabled() == enabled) {
            return;
        }
        super.setEnabled(enabled);
        if (enabled) {
            playSound.accept(ThingSounds.CHEAT_ENTER);
            logger.log(Level.INFO, "Cheat mode activated. Please enter your cheat code");
            this.app.getInputManager().addRawInputListener(this);
        } else {
            this.app.getInputManager().removeRawInputListener(this);
            this.cheat = "";
        }
    }

    @Override
    public void cleanup() {
        this.app.getInputManager().removeRawInputListener(this);
        this.cheat = "";
        super.cleanup();
    }

    @Override
    public void onKeyEvent(KeyInputEvent evt) {
        if (isEnabled() && evt.isPressed() && evt.getKeyChar() != 0) {
            this.cheat += evt.getKeyChar();

            // Leave cheat mode if message was incorrect
            if (!CheatType.hasCheat(this.cheat)) {
                playSound.accept(ThingSounds.CHEAT_REJECTED);
                logger.log(Level.INFO, "Wrong cheat code. You entered {0}", this.cheat);
                this.setEnabled(false);
                return;
            }

            // Check if cheat code is completely entered
            CheatType cheatCode = CheatType.getCheatType(this.cheat);
            if (cheatCode != null) {
                playSound.accept(ThingSounds.CHEAT_ACCEPTED);
                executeCheat(cheatCode);
                this.setEnabled(false);
            }
        }
    }

    public void executeCheat(@Nonnull CheatType cheatCode) {
        logger.log(Level.INFO, "Executing cheat {0}", cheatCode.toString());
        this.onSuccess(cheatCode);
    }

    public abstract void onSuccess(CheatType cheat);

    @Override
    public void beginInput() {
    }

    @Override
    public void endInput() {
    }

    @Override
    public void onJoyAxisEvent(JoyAxisEvent evt) {
    }

    @Override
    public void onJoyButtonEvent(JoyButtonEvent evt) {
    }

    @Override
    public void onMouseMotionEvent(MouseMotionEvent evt) {
    }

    @Override
    public void onMouseButtonEvent(MouseButtonEvent evt) {
    }

    @Override
    public void onTouchEvent(TouchEvent evt) {
    }
}
