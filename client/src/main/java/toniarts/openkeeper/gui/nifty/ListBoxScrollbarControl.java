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
package toniarts.openkeeper.gui.nifty;

import de.lessvoid.nifty.controls.scrollbar.ScrollbarControl;
import de.lessvoid.nifty.elements.Element;
import toniarts.openkeeper.game.sound.GlobalCategory;
import toniarts.openkeeper.game.sound.SoundManager;

/** Arrow feedback for the in-game selection lists that opt in. */
public final class ListBoxScrollbarControl extends ScrollbarControl {

    private static final String SOUND_ENABLED = ListBoxScrollbarControl.class.getName();
    private boolean arrowHeld;

    /** Keep the opt-in on the list: optional scrollbars can be recreated as it fills. */
    public static void enableFor(Element list) {
        list.setUserData(SOUND_ENABLED, Boolean.TRUE);
    }

    @Override
    public void onStartScreen() {
        super.onStartScreen();
        arrowHeld = false;
    }

    @Override
    public void upClick() {
        playArrow(0x341);
        super.upClick();
    }

    @Override
    public void downClick() {
        playArrow(0x33C);
        super.downClick();
    }

    @Override
    public boolean consumeRelease() {
        arrowHeld = false;
        return super.consumeRelease();
    }

    private void playArrow(int event) {
        if (arrowHeld) {
            return;
        }
        arrowHeld = true;
        for (Element parent = getElement(); parent != null; parent = parent.getParent()) {
            if (Boolean.TRUE.equals(parent.getUserData(SOUND_ENABLED))) {
                SoundManager.playSound(GlobalCategory.OPTIONS, event);
                return;
            }
            if (parent.getParent() == parent) {
                break;
            }
        }
    }
}
