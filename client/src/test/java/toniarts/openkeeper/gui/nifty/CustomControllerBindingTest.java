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
import de.lessvoid.nifty.builder.LayerBuilder;
import de.lessvoid.nifty.builder.PanelBuilder;
import de.lessvoid.nifty.builder.ScreenBuilder;
import de.lessvoid.nifty.controls.AbstractController;
import de.lessvoid.nifty.controls.Parameters;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.spi.time.impl.AccurateTimeProvider;
import java.lang.reflect.Proxy;
import java.util.Properties;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import toniarts.openkeeper.gui.nifty.guiicon.GuiIconControl;
import toniarts.openkeeper.gui.nifty.message.MessageBoxControl;
import toniarts.openkeeper.gui.nifty.message.SystemMessageControl;

import static org.junit.jupiter.api.Assertions.*;

class CustomControllerBindingTest {

    @ParameterizedTest
    @ValueSource(classes = {WorkerAmountControl.class, WorkerEqualControl.class, CreatureCardControl.class,
        GuiIconControl.class, MessageBoxControl.class, SystemMessageControl.class})
    void inheritedControlOperationsUseTheBoundElement(Class<? extends AbstractController> type) throws Exception {
        Nifty nifty = new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class),
                new AccurateTimeProvider());
        var screen = new ScreenBuilder("hud") {{
            layer(new LayerBuilder("layer") {{
                childLayoutAbsolute();
                panel(new PanelBuilder("control") {{ width("100px"); height("50px"); }});
            }});
        }}.build(nifty);
        var element = screen.findElementById("control");
        Properties properties = new Properties();
        properties.setProperty("creatureId", "1");
        AbstractController control = type.getConstructor().newInstance();

        control.bind(nifty, screen, element, new Parameters(properties));

        assertSame(element, control.getElement());
        assertEquals("control", control.getId());
        control.disable();
        assertFalse(element.isEnabled());
        assertFalse(control.isEnabled());
        control.enable();
        assertTrue(element.isEnabled());
        assertTrue(control.isEnabled());
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            Class<?> result = method.getReturnType();
            if (result == boolean.class) return false;
            if (result == int.class) return 800;
            if (result.isInterface()) return stub(result);
            return null;
        });
    }
}
