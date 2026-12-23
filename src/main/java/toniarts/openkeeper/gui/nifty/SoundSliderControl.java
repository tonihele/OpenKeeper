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

import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.controls.Parameters;
import de.lessvoid.nifty.controls.slider.SliderControl;
import de.lessvoid.nifty.elements.Element;
import de.lessvoid.nifty.elements.events.ElementDisableEvent;
import de.lessvoid.nifty.elements.events.ElementHideEvent;
import de.lessvoid.nifty.screen.Screen;
import org.bushe.swing.event.EventTopicSubscriber;
import toniarts.openkeeper.game.sound.GlobalCategory;
import toniarts.openkeeper.game.sound.GlobalType;
import toniarts.openkeeper.game.sound.SoundEngine;
import toniarts.openkeeper.game.sound.SoundManager;

/** Settings slider feedback at mouse press/release, independent of value changes. */
public final class SoundSliderControl extends SliderControl {

    private static final int PARCHMENT_LOOP = 0x31D;

    private final EventTopicSubscriber<ElementDisableEvent> disableSubscriber =
        (topic, event) -> {
            if (event.getElement() == getElement()) {
                cancelDrag();
            }
        };

    private final EventTopicSubscriber<ElementHideEvent> hideSubscriber =
        (topic, event) -> {
            if (event.getElement() == getElement()) {
                cancelDrag();
            }
        };

    private String soundCategory;
    private String dragCategory;
    private int dragEvent;
    private int dragSound = SoundEngine.NO_HANDLE;
    private Nifty nifty;
    private Screen screen;
    private boolean dragging;
    private boolean arrowHeld;

    @Override
    public void bind(Nifty nifty, Screen screen, Element element, Parameters parameter) {
        super.bind(nifty, screen, element, parameter);
        this.nifty = nifty;
        this.screen = screen;
        if ("voiceVolume".equals(element.getId())) {
            dragCategory = GlobalCategory.OPTIONS_SPEECH;
            dragEvent = GlobalType.OPTIONS_SPEECH.getId();
        } else if ("musicVolume".equals(element.getId())) {
            dragCategory = GlobalCategory.OPTIONS_MUSIC;
            dragEvent = GlobalType.OPTIONS_MUSIC.getId();
        } else if (Boolean.parseBoolean(parameter.get("parchmentLoop"))) {
            dragCategory = GlobalCategory.OBJECT_FE_PARCHMENT;
            dragEvent = PARCHMENT_LOOP;
        } else {
            dragCategory = null;
        }
        soundCategory = parameter.get("soundCategory");
        if (soundCategory == null) {
            soundCategory = GlobalCategory.OBJECT_FE_PARCHMENT;
        }
        cancelDrag();
        arrowHeld = false;
    }

    @Override
    public void onStartScreen() {
        super.onStartScreen();
        cancelDrag();
        arrowHeld = false;

        Element element = getElement();
        if (dragCategory != null && element != null && element.getId() != null) {
            nifty.unsubscribe(element.getId(), disableSubscriber);
            nifty.unsubscribe(element.getId(), hideSubscriber);

            nifty.subscribe(screen, element.getId(),
                    ElementDisableEvent.class, disableSubscriber);
            nifty.subscribe(screen, element.getId(),
                    ElementHideEvent.class, hideSubscriber);
        }
    }

    @Override
    public void onEndScreen() {
        cancelDrag();
        arrowHeld = false;

        Element element = getElement();
        if (dragCategory != null && element != null && element.getId() != null) {
            nifty.unsubscribe(element.getId(), disableSubscriber);
            nifty.unsubscribe(element.getId(), hideSubscriber);
        }

        super.onEndScreen();
    }

    public void decrease() {
        if (!arrowHeld) {
            arrowHeld = true;
            SoundManager.playSound(soundCategory, 0x306);
        }
        super.upClick();
    }

    public void increase() {
        if (!arrowHeld) {
            arrowHeld = true;
            SoundManager.playSound(soundCategory, 0x307);
        }
        super.downClick();
    }

    public void releaseArrow() {
        arrowHeld = false;
    }

    public void startDrag(int mouseX, int mouseY) {
        if (!dragging) {
            dragging = true;
            SoundManager.playSound(soundCategory, 0x304);
            if (dragCategory != null) {
                dragSound = SoundManager.playSound(dragCategory, dragEvent);
            }
        }
        super.mouseClick(mouseX, mouseY);
    }

    public void finishDrag() {
        if (dragging) {
            cancelDrag();
            Element element = getElement();
            if (nifty.getCurrentScreen() == screen && element != null
                    && element.isVisibleWithParent() && element.isEnabled()) {
                SoundManager.playSound(soundCategory, 0x305);
            }
        }
    }

    /** Ends a drag when its settings page closes. */
    public void cancelDrag() {
        dragging = false;
        if (dragSound != SoundEngine.NO_HANDLE) {
            SoundManager.stopSound(dragSound);
            dragSound = SoundEngine.NO_HANDLE;
        }
    }
}
