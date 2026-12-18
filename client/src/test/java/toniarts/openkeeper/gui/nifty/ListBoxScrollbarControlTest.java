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
package toniarts.openkeeper.gui.nifty;

import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.controls.Scrollbar;
import de.lessvoid.nifty.elements.Element;
import de.lessvoid.nifty.input.NiftyMouseInputEvent;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.tools.resourceloader.FileSystemLocation;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ListBoxScrollbarControlTest {

    @Test
    void unmarkedScrollbarReachesTheRootWithoutHangingAndStillScrolls() {
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            Nifty nifty = new Nifty(stub(RenderDevice.class), new NullSoundDevice(),
                    stub(InputSystem.class), () -> 10000L);
            nifty.getResourceLoader().addResourceLocation(new FileSystemLocation(new File("assets")));
            nifty.loadStyleFile("Interface/ScrollbarStyle.xml");
            nifty.loadControlFile("Interface/ListBoxScrollbarControl.xml");
            String xml = """
                    <nifty><screen id="test"><layer childLayout="vertical">
                      <control name="verticalScrollbar" id="plain" width="32px" height="200px"/>
                    </layer></screen></nifty>
                    """;
            nifty.fromXml("unmarked-scrollbar", new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), "test");
            nifty.update();
            Element root = nifty.getCurrentScreen().findElementById("plain");
            Scrollbar scrollbar = root.getNiftyControl(Scrollbar.class);
            assertInstanceOf(ListBoxScrollbarControl.class, scrollbar);
            scrollbar.setup(25, 100, 10, 1, 10);
            Element down = root.getChildren().getLast();
            NiftyMouseInputEvent press = new NiftyMouseInputEvent();
            press.initialize(down.getX() + down.getWidth() / 2,
                    down.getY() + down.getHeight() / 2, 0, true, false, false);
            press.setButton0InitialDown(true);
            nifty.getCurrentScreen().mouseEvent(press);
            nifty.update();
            assertTrue(scrollbar.getValue() > 25, "An unmarked scrollbar must retain its normal arrow behavior");
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getReturnType() == boolean.class) return false;
            if (method.getReturnType() == int.class) {
                if (method.getName().equals("getWidth")) return type == RenderDevice.class ? 800 : 32;
                if (method.getName().equals("getHeight")) return type == RenderDevice.class ? 600 : 32;
                return 0;
            }
            if (method.getReturnType().isInterface()) return stub(method.getReturnType());
            return null;
        });
    }
}
