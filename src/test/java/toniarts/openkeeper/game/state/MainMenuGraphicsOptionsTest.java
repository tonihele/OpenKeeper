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
package toniarts.openkeeper.game.state;

import com.jme3.system.AppSettings;
import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.controls.DropDown;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.tools.resourceloader.FileSystemLocation;
import java.io.File;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.utils.display.DisplayMode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Opens the graphics options of the real main menu, without a window
 */
class MainMenuGraphicsOptionsTest {

    private final AppSettings settings = Main.getUserSettings().getAppSettings();
    private final int width = settings.getWidth();
    private final int height = settings.getHeight();
    private Nifty nifty;
    private long time;

    @BeforeEach
    void setUp() throws Exception {
        nifty = new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class), () -> time);
        nifty.getResourceLoader().addResourceLocation(new FileSystemLocation(new File("assets")));
        nifty.registerScreenController(new MainMenuScreenController(null, nifty));
        nifty.fromXml("Interface/MainMenu.xml", "empty");
        goToScreen("empty");
    }

    @AfterEach
    void restoreSettings() {
        settings.setResolution(width, height);
    }

    @Test
    void windowSizeTheMonitorDoesNotOfferIsListedAndSelected() {
        settings.setResolution(1234, 567);

        goToScreen("optionsGraphics");

        assertEquals(new DisplayMode(1234, 567), dropDown("resolution").getSelection());
        assertNotNull(dropDown("bitDepth").getSelection());
        assertNotNull(dropDown("refreshRate").getSelection());
    }

    @Test
    void listsStayTheSameWhenTheScreenIsOpenedAgain() {
        goToScreen("optionsGraphics");
        List<Integer> firstVisit = itemCounts();
        List<Object> firstSelections = selections();
        assertEquals(dropDown("bitDepth").getItems().stream().distinct().count(), dropDown("bitDepth").itemCount());
        assertEquals(dropDown("refreshRate").getItems().stream().distinct().count(), dropDown("refreshRate").itemCount());

        goToScreen("empty");
        goToScreen("optionsGraphics");

        assertEquals(firstVisit, itemCounts());
        assertEquals(firstSelections, selections());
    }

    private Stream<DropDown<Object>> dropDowns() {
        return Stream.of("resolution", "bitDepth", "refreshRate", "antialiasing", "anisotropicFiltering", "graphicsRenderer")
                .map(this::dropDown);
    }

    private List<Integer> itemCounts() {
        return dropDowns().map(DropDown::itemCount).toList();
    }

    private List<Object> selections() {
        return dropDowns().map(DropDown::getSelection).toList();
    }

    @SuppressWarnings("unchecked")
    private DropDown<Object> dropDown(String id) {
        return nifty.getCurrentScreen().findNiftyControl(id, DropDown.class);
    }

    private void goToScreen(String id) {
        nifty.gotoScreen(id);
        for (int i = 0; i < 10; i++) {
            time += 1000;
            nifty.update();
        }
        assertEquals(id, nifty.getCurrentScreen().getScreenId());
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            Class<?> result = method.getReturnType();
            if (result == boolean.class) {
                return false;
            }
            if (result == int.class) {
                return 800;
            }
            return result.isInterface() ? stub(result) : null;
        });
    }
}
