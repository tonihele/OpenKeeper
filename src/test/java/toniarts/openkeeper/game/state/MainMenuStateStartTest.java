/*
 * Copyright (C) 2014-2015 OpenKeeper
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

import com.jme3.app.LegacyApplication;
import com.jme3.app.state.AppStateManager;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.niftygui.NiftyJmeDisplay;
import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.spi.time.impl.AccurateTimeProvider;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.game.sound.SoundCategory;
import toniarts.openkeeper.game.sound.SoundEvent;
import toniarts.openkeeper.game.state.loading.SingleBarLoadingState;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The loading thread attaches the main menu state and asks for the start of
 * the game right after. Which of them the render thread gets to first is up to
 * chance
 */
class MainMenuStateStartTest {

    private AppStateManager stateManager;
    private MainMenuState menu;

    @BeforeEach
    void attachMenu() throws Exception {
        var constructor = Main.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        Main app = constructor.newInstance();
        set(LegacyApplication.class, app, "inputManager", new InputManager(stub(MouseInput.class), stub(KeyInput.class), null, null));
        Nifty screens = new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class),
                new AccurateTimeProvider());
        set(Main.class, app, "niftyDisplay", new NiftyJmeDisplay() {
            @Override
            public Nifty getNifty() {
                return screens;
            }
        });

        // There are no sound files here
        addCategory("MUSIC");
        addCategory("AMBIENCE");

        // Without its scene, the menu starts with loading it
        stateManager = new AppStateManager(app);
        set(LegacyApplication.class, app, "stateManager", stateManager);
        stateManager.attach(new SoundState(false));
        menu = new MainMenuState(false, null, app);
        stateManager.attach(menu);
    }

    @Test
    void menuComesUpWhenTheGameStartsBeforeTheFirstUpdate() {
        menu.setEnabled(true);
        stateManager.update(0.1f);

        assertNotNull(stateManager.getState(SingleBarLoadingState.class));
    }

    @Test
    void menuWaitsForTheStartOfTheGame() {
        stateManager.update(0.1f);
        assertNull(stateManager.getState(SingleBarLoadingState.class));

        menu.setEnabled(true);
        assertNotNull(stateManager.getState(SingleBarLoadingState.class));
    }

    @SuppressWarnings("unchecked")
    private static void addCategory(String name) throws Exception {
        var constructor = SoundCategory.class.getDeclaredConstructor(String.class, int.class, Map.class);
        constructor.setAccessible(true);
        var cache = SoundCategory.class.getDeclaredField("CACHE");
        cache.setAccessible(true);
        ((Map<String, SoundCategory>) cache.get(null)).put("global:" + name,
                constructor.newInstance(name, 1, Map.of(1, new SoundEvent(1, 100, Set.of(), List.of()))));
    }

    private static void set(Class<?> type, Object object, String name, Object value) throws Exception {
        var field = type.getDeclaredField(name);
        field.setAccessible(true);
        field.set(object, value);
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            Class<?> returnType = method.getReturnType();
            if (returnType == boolean.class) {
                return false;
            }
            if (returnType == long.class) {
                return 0L;
            }
            return returnType == int.class ? 0 : null;
        });
    }
}
