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

import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.spi.time.impl.AccurateTimeProvider;
import de.lessvoid.nifty.tools.resourceloader.FileSystemLocation;
import java.io.File;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Shows an error message on the real main menu, without a window
 */
class MainMenuErrorMessageTest {

    @Test
    void closingAMessageThatIsNoConnectionErrorDoesNotLeaveTheLobby() throws Exception {
        Nifty nifty = new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class),
                new AccurateTimeProvider());
        nifty.getResourceLoader().addResourceLocation(new FileSystemLocation(new File("assets")));

        // Leaving the lobby needs the main menu state, there is none here
        MainMenuScreenController controller = new MainMenuScreenController(null, nifty);
        nifty.registerScreenController(controller);
        nifty.fromXml("Interface/MainMenu.xml", "empty");
        nifty.update();

        controller.showError("Missing Map", "ALCATRAZ");
        nifty.update();
        assertNotNull(nifty.getTopMostPopup());

        assertDoesNotThrow(controller::closeErrorMessage);
        nifty.update();
        nifty.update();
        assertNull(nifty.getTopMostPopup());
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
