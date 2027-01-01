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

import com.jme3.app.state.AppStateManager;
import com.jme3.niftygui.NiftyJmeDisplay;
import com.simsilica.es.base.DefaultEntityData;
import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.controls.Label;
import de.lessvoid.nifty.elements.Element;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.screen.DefaultScreenController;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.tools.resourceloader.FileSystemLocation;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Enumeration;
import java.util.ResourceBundle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.tools.convert.map.Player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Opens the pause menu of the real game screens, without a window
 */
class PauseMenuTest {

    private Nifty nifty;
    private PlayerScreenController controller;
    private long time;

    @BeforeEach
    void setUp() throws Exception {
        nifty = new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class), () -> time);
        nifty.getResourceLoader().addResourceLocation(new FileSystemLocation(new File("assets")));

        // The texts come from DK II, here each is its own number
        nifty.addResourceBundle("menu", new ResourceBundle() {
            @Override
            protected Object handleGetObject(String key) {
                return key;
            }

            @Override
            public Enumeration<String> getKeys() {
                return Collections.emptyEnumeration();
            }
        });

        // The screens fill themselves from the level when they start, here there is none
        String xml = Files.readString(Path.of("assets/Interface/GameHUD.xml"))
                .replace(PlayerScreenController.class.getName(), DefaultScreenController.class.getName());
        nifty.fromXml("game", new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), PlayerScreenController.SCREEN_HUD_ID);
        controller = createPlayerState().getScreen();
        controller.setPause(false);
    }

    @Test
    void menuOpensOverTheKeepersView() {
        assertMenuOpensOnlyOn(PlayerScreenController.SCREEN_HUD_ID, PlayerScreenController.SCREEN_POSSESSION_ID);
    }

    @Test
    void menuOpensOverTheViewOutOfAPossessedCreature() {
        assertMenuOpensOnlyOn(PlayerScreenController.SCREEN_POSSESSION_ID, PlayerScreenController.SCREEN_HUD_ID);
    }

    private void assertMenuOpensOnlyOn(String screen, String otherScreen) {
        goToScreen(screen);
        assertFalse(menu(screen).isVisible());

        controller.onPaused(true);
        goOn();

        assertTrue(menu(screen).isVisible());
        assertFalse(menu(otherScreen).isVisible());
        assertEquals("94", menu(screen).findNiftyControl("#title", Label.class).getText());

        // Without a server no saving and loading
        assertEquals(2, menu(screen).findElementById("#columnOne").getChildrenCount());
        assertTrue(menu(screen).getHeight() > 0);

        controller.pauseMenuNavigate("GAME", null, null, null);
        goOn();
        assertEquals(2, menu(screen).findElementById("#columnOne").getChildrenCount());
        assertEquals(1, menu(screen).findElementById("#navigationColumnTwo").getChildrenCount());

        controller.onPaused(false);
        assertFalse(menu(screen).isVisible());
    }

    private PlayerState createPlayerState() throws Exception {
        var constructor = Main.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        Main app = constructor.newInstance();
        set(app, "niftyDisplay", new NiftyJmeDisplay() {
            @Override
            public Nifty getNifty() {
                return PauseMenuTest.this.nifty;
            }
        });
        set(app, "gameUiXml", "<nifty xmlns=\"http://nifty-gui.lessvoid.com/nifty-gui\"/>".getBytes(StandardCharsets.UTF_8));
        PlayerState playerState = new PlayerState(Player.KEEPER1_ID, null, new DefaultEntityData(), true, app, null, null);
        playerState.stateManager = new AppStateManager(app);
        return playerState;
    }

    private static void set(Main app, String name, Object value) throws ReflectiveOperationException {
        Field field = Main.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(app, value);
    }

    private Element menu(String screen) {
        return nifty.getScreen(screen).findElementById("optionsMenu");
    }

    private void goToScreen(String id) {
        nifty.gotoScreen(id);
        goOn();
        assertEquals(id, nifty.getCurrentScreen().getScreenId());
    }

    private void goOn() {
        for (int i = 0; i < 10; i++) {
            time += 1000;
            nifty.update();
        }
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
