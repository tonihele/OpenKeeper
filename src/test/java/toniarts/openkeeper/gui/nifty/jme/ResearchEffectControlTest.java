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
package toniarts.openkeeper.gui.nifty.jme;

import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.controls.Parameters;
import de.lessvoid.nifty.elements.Element;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.spi.time.impl.AccurateTimeProvider;
import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The progress pictures are drawn next to Nifty, so they have to follow it
 */
class ResearchEffectControlTest {

    @Test
    void progressIsHiddenWhileAnotherScreenIsShown() {
        Nifty nifty = new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class), new AccurateTimeProvider());
        String xml = """
                <nifty>
                  <screen id="hud"><layer childLayout="center"><panel id="payDay" width="32px" height="32px"/></layer></screen>
                  <screen id="cinematic"><layer childLayout="center"/></screen>
                </nifty>
                """;
        nifty.fromXml("screens", new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), "hud");
        nifty.update();
        Element payDay = nifty.getScreen("hud").findElementById("payDay");
        Properties properties = new Properties();
        properties.setProperty("image", "payday.png");
        ResearchEffectControl control = new ResearchEffectControl();
        control.bind(nifty, nifty.getScreen("hud"), payDay, new Parameters(properties));
        assertTrue(control.isControlVisible());

        show(nifty, "cinematic");
        assertFalse(control.isControlVisible());

        show(nifty, "hud");
        assertTrue(control.isControlVisible());

        payDay.hideWithoutEffect();
        assertFalse(control.isControlVisible());
    }

    private static void show(Nifty nifty, String screen) {
        nifty.gotoScreen(screen);
        nifty.update();
        nifty.update();
        assertTrue(nifty.getCurrentScreen() == nifty.getScreen(screen));
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getReturnType() == boolean.class) {
                return false;
            }
            if (method.getReturnType() == int.class) {
                return method.getName().equals("getWidth") ? 800 : method.getName().equals("getHeight") ? 600 : 0;
            }
            return method.getReturnType().isInterface() ? stub(method.getReturnType()) : null;
        });
    }
}
