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
package toniarts.openkeeper.gui.nifty.message;

import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.builder.ControlBuilder;
import de.lessvoid.nifty.builder.ControlDefinitionBuilder;
import de.lessvoid.nifty.builder.EffectBuilder;
import de.lessvoid.nifty.builder.ImageBuilder;
import de.lessvoid.nifty.builder.LayerBuilder;
import de.lessvoid.nifty.builder.ScreenBuilder;
import de.lessvoid.nifty.effects.EffectEventId;
import de.lessvoid.nifty.elements.Element;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.spi.time.impl.AccurateTimeProvider;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The messages on the HUD blink until they are read
 */
public class SystemMessageControlTest {

    @Test
    public void onlyUnreadMessagesBlinkWhenTheHudComesBack() {
        Nifty nifty = createHud();
        Element read = nifty.getCurrentScreen().findElementById("read");
        Element unread = nifty.getCurrentScreen().findElementById("unread");
        read.getControl(SystemMessageControl.class).setRead(true);
        assertFalse(read.isEffectActive(EffectEventId.onActive));

        nifty.gotoScreen("possession");
        nifty.update();
        nifty.gotoScreen("hud");
        nifty.update();

        assertFalse(read.isEffectActive(EffectEventId.onActive));
        assertTrue(unread.isEffectActive(EffectEventId.onActive));
    }

    private static Nifty createHud() {
        Nifty nifty = new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class),
                new AccurateTimeProvider());
        new ControlDefinitionBuilder("systemMessage") {
            {
                controller(SystemMessageControl.class.getName());
                image(new ImageBuilder() {
                    {
                        onActiveEffect(new EffectBuilder("imageOverlayPulsate") {
                            {
                                effectParameter("filename", "active.png");
                            }
                        });
                    }
                });
            }
        }.registerControlDefintion(nifty);
        new ScreenBuilder("possession").build(nifty);
        new ScreenBuilder("hud") {
            {
                layer(new LayerBuilder("layer") {
                    {
                        childLayoutHorizontal();
                        control(new ControlBuilder("read", "systemMessage"));
                        control(new ControlBuilder("unread", "systemMessage"));
                    }
                });
            }
        }.build(nifty);
        nifty.gotoScreen("hud");
        nifty.update();
        return nifty;
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            Class<?> returnType = method.getReturnType();
            if (returnType == boolean.class) {
                return false;
            }
            if (returnType == int.class) {
                return method.getName().equals("getHeight") ? 600 : method.getName().equals("getWidth") ? 800 : 0;
            }
            if (returnType.isInterface()) {
                return stub(returnType);
            }
            return null;
        });
    }
}
