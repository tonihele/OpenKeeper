/*
 * Copyright (C) 2014-2016 OpenKeeper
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
package toniarts.openkeeper.gui.nifty.message;

import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.controls.AbstractController;
import de.lessvoid.nifty.controls.Parameters;
import de.lessvoid.nifty.effects.EffectEventId;
import de.lessvoid.nifty.elements.Element;
import de.lessvoid.nifty.input.NiftyInputEvent;
import de.lessvoid.nifty.screen.Screen;
import toniarts.openkeeper.game.sound.GlobalCategory;
import toniarts.openkeeper.game.sound.GlobalType;
import toniarts.openkeeper.gui.nifty.NiftyUtils;
import toniarts.openkeeper.gui.nifty.effect.MessageArrivalEffect;
import static toniarts.openkeeper.game.state.IPlayerScreenController.SCREEN_HUD_ID;

/**
 *
 * @author ufdada
 */
public final class SystemMessageControl extends AbstractController {

    private Nifty nifty;
    private Element element;
    private boolean unread = true;
    private String text = "";
    private final Long createdAt = System.currentTimeMillis();
    private long lifetime = 60000;
    private Screen hud;
    private SystemMessageTarget target;

    @Override
    public void bind(Nifty nifty, Screen screen, Element element, Parameters parameter) {
        super.bind(element);
        this.text = parameter.get("text");
        this.element = element;
        this.nifty = nifty;
        this.hud = this.nifty.getScreen(SCREEN_HUD_ID);
        // sync effects on adding messages
        syncActiveEffects();
    }

    @Override
    public void onStartScreen() {

        // Nifty starts the blinking of all the messages each time the screen starts
        if (!unread) {
            element.stopEffect(EffectEventId.onActive);
        }
    }

    @Override
    public boolean inputEvent(NiftyInputEvent inputEvent) {
        return false;
    }

    /**
     * Set the message as read
     * @param read
     */
    public void setRead(boolean read) {
        this.unread = !read;
        if (read) {
            this.element.stopEffect(EffectEventId.onActive);
        } else {
            syncActiveEffects();
        }
    }

    /**
     * Show a message in an info box
     */
    public void showMessage() {
        NiftyUtils.playSound(nifty, GlobalCategory.GUI_BUTTON_DEFAULT, GlobalType.GUI_BUTTON_CKICK.getId());
        this.setRead(true);
        hud.findControl("messageBox", MessageBoxControl.class).showSystemMessage(this, text);
    }

    /**
     * Remove a message from the message queue
     */
    public void dismissMessage() {
        NiftyUtils.playSound(nifty, GlobalCategory.GUI_BUTTON_DEFAULT, GlobalType.GUI_BUTTON_CKICK.getId());
        remove();
    }

    /** Cancels arrival audio as well as removing the icon. */
    public void remove() {
        for (var effect : element.getEffects(EffectEventId.onShow, MessageArrivalEffect.class)) {
            effect.getEffectImpl(MessageArrivalEffect.class).cancel();
        }
        this.element.markForRemoval();
    }

    /**
     * Used to sync the effect on active messages.
     * Otherwise all messages pulsate differently, which looks odd.
     */
    public void syncActiveEffects() {
        for(Element child : element.getParent().getChildren()) {
            SystemMessageControl control = child.getControl(SystemMessageControl.class);
            if (control != null && control.unread) {
                child.startEffect(EffectEventId.onActive);
            }
        }
    }

    /**
     * @return the time this message was created
     */
    public long getCreatedAt() {
        return this.createdAt;
    }

    /**
     * @return how long the message stays, in milliseconds
     */
    public long getLifetime() {
        return this.lifetime;
    }

    /**
     * Set how long the message stays
     *
     * @param lifetime the time in milliseconds
     */
    public void setLifetime(long lifetime) {
        this.lifetime = lifetime;
    }

    /**
     * @return true if system message unread by the user
     */
    public boolean isUnread() {
        return this.unread;
    }

    /**
     * @return text of the system message
     */
    public String getText() {
        return this.text;
    }

    /**
     * @return what the message is about, or {@code null} if it is about no
     * particular place
     */
    public SystemMessageTarget getTarget() {
        return this.target;
    }

    /**
     * Set what the message is about, the message box then offers to zoom to it
     *
     * @param target the target, or {@code null} if none
     */
    public void setTarget(SystemMessageTarget target) {
        this.target = target;
    }
}
