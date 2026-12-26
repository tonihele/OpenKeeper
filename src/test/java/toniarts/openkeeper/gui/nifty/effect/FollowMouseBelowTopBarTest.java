/*
 * Copyright (C) 2026 OpenKeeper
 *
 * OpenKeeper is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * OpenKeeper is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with OpenKeeper. If not, see <http://www.gnu.org/licenses/>.
 */
package toniarts.openkeeper.gui.nifty.effect;

import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.NiftyInputConsumer;
import de.lessvoid.nifty.builder.LayerBuilder;
import de.lessvoid.nifty.builder.PanelBuilder;
import de.lessvoid.nifty.builder.ScreenBuilder;
import de.lessvoid.nifty.effects.EffectProperties;
import de.lessvoid.nifty.elements.Element;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.spi.time.impl.AccurateTimeProvider;
import java.lang.reflect.Proxy;
import java.util.Properties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Where a tooltip lands on a screen of 1280 x 720, where 40 / 480 is 60 pixels
 */
class FollowMouseBelowTopBarTest {

    private int mouseX;
    private int mouseY;
    private Nifty nifty;
    private Element hint;

    @BeforeEach
    void setUp() {
        nifty = new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class), new AccurateTimeProvider());
        new ScreenBuilder("hud") {{
            layer(new LayerBuilder("layer") {{
                childLayoutAbsolute();
                panel(new PanelBuilder("hint") {{ width("300px"); height("32px"); }});
            }});
        }}.build(nifty);
        nifty.gotoScreen("hud");
        nifty.update();
        hint = nifty.getCurrentScreen().findElementById("hint");
    }

    @Test
    void aTooltipOfTheTopBarStartsBelowIt() {
        assertHintAt(180, 60, 100, 10);
    }

    @Test
    void aTooltipBelowTheTopBarStaysAtTheMouse() {
        assertHintAt(180, 60, 100, 30);
        assertHintAt(180, 61, 100, 31);
        assertHintAt(480, 430, 400, 400);
    }

    @Test
    void aTooltipStaysInsideTheScreen() {
        assertHintAt(980, 688, 1270, 710);
        assertHintAt(980, 60, 1270, 0);
    }

    private void assertHintAt(int x, int y, int mouseX, int mouseY) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        nifty.update();
        Properties offsets = new Properties();
        offsets.setProperty("offsetX", "80");
        offsets.setProperty("offsetY", "30");

        FollowMouseBelowTopBar effect = new FollowMouseBelowTopBar();
        effect.activate(nifty, hint, new EffectProperties(offsets));
        effect.execute(hint, 0, null, nifty.getRenderEngine());

        assertEquals(x, hint.getX());
        assertEquals(y, hint.getY());
    }

    @SuppressWarnings("unchecked")
    private <T> T stub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getName().equals("forwardEvents")) {
                ((NiftyInputConsumer) args[0]).processMouseEvent(mouseX, mouseY, 0, -1, false);
            }
            if (method.getReturnType() == boolean.class) {
                return false;
            }
            if (method.getReturnType() == int.class) {
                return method.getName().equals("getHeight") ? 720 : method.getName().equals("getWidth") ? 1280 : 0;
            }
            return method.getReturnType().isInterface() ? stub(method.getReturnType()) : null;
        });
    }
}
