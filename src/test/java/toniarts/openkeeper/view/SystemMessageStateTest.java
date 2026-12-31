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
package toniarts.openkeeper.view;

import com.jme3.app.state.AppStateManager;
import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.builder.ControlDefinitionBuilder;
import de.lessvoid.nifty.builder.LayerBuilder;
import de.lessvoid.nifty.builder.PanelBuilder;
import de.lessvoid.nifty.builder.ScreenBuilder;
import de.lessvoid.nifty.elements.Element;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.data.Settings;
import toniarts.openkeeper.gui.nifty.message.SystemMessageControl;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The message state is gone once a level ends, messages sent after that must
 * not crash the game. The tab icon is the message's graphic id in DK II's
 * message table (0x6A0B00)
 */
public class SystemMessageStateTest {

    @Test
    public void addMessageIfAttachedDoesNothingWithoutTheState() {
        AppStateManager stateManager = new AppStateManager(null);

        assertDoesNotThrow(() -> {
            assertFalse(SystemMessageState.addMessageIfAttached(stateManager,
                    SystemMessageState.MessageType.INFO, "${level.1}"));
        });
    }

    @Test
    void theTabIconIsTheMessagesGraphicId() {
        assertEquals(List.of(SystemMessageState.MessageType.INFO, SystemMessageState.MessageType.INFO,
                SystemMessageState.MessageType.CREATURE, SystemMessageState.MessageType.FIGHT,
                SystemMessageState.MessageType.OBJECTIVE, SystemMessageState.MessageType.ALLY_MSG,
                SystemMessageState.MessageType.PLAYER_EXIT),
                List.of(0, 1, 2, 3, 4, 5, 6).stream().map(SystemMessageState.MessageType::ofGraphic).toList());
    }

    @Test
    void noMessageIsTakenWhileTheSystemMessagesAreTurnedOffInTheOptions() {
        AppStateManager stateManager = new AppStateManager(null);
        SystemMessageState state = new SystemMessageState(null);
        stateManager.attach(state);
        state.initialize(stateManager, null);
        Settings settings = Settings.getInstance();
        Object shown = settings.getSetting(Settings.Setting.SYSTEM_MESSAGES);
        try {
            settings.setSetting(Settings.Setting.SYSTEM_MESSAGES, false);
            assertFalse(SystemMessageState.addMessageIfAttached(stateManager, SystemMessageState.MessageType.INFO, "${level.1}"));

            settings.setSetting(Settings.Setting.SYSTEM_MESSAGES, true);
            assertTrue(SystemMessageState.addMessageIfAttached(stateManager, SystemMessageState.MessageType.INFO, "${level.1}"));
        } finally {
            settings.setSetting(Settings.Setting.SYSTEM_MESSAGES, shown);
        }
    }

    @Test
    void messagesOfAPossessionShowTheirTabsAfterItIfTheirTimeHasNotRunOut() {
        Nifty nifty = createScreens();
        Element tabs = nifty.getScreen("hud").findElementById("systemMessages");
        AppStateManager stateManager = new AppStateManager(null);
        SystemMessageState state = new SystemMessageState(tabs);
        state.initialize(stateManager, null);

        show(nifty, "possession");
        state.addMessage(SystemMessageState.MessageType.INFO, "short", null, 20, 20);
        state.update(15);
        state.addMessage(SystemMessageState.MessageType.INFO, "long", null, 20, 20);
        state.update(10);
        assertEquals(0, tabs.getChildrenCount());

        show(nifty, "hud");
        state.update(0.1f);
        assertEquals(List.of("long"), tabs.getChildren().stream().map(tab -> tab.getControl(SystemMessageControl.class).getText()).toList());
    }

    private static Nifty createScreens() {
        Nifty nifty = new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class), () -> 0L);
        new ControlDefinitionBuilder("systemMessage") {
            {
                controller(new SystemMessageControl());
                panel(new PanelBuilder());
            }
        }.registerControlDefintion(nifty);
        for (String screen : List.of("hud", "possession")) {
            new ScreenBuilder(screen) {
                {
                    layer(new LayerBuilder() {
                        {
                            childLayoutVertical();
                            panel(new PanelBuilder("systemMessages") {
                                {
                                    childLayoutHorizontal();
                                }
                            });
                        }
                    });
                }
            }.build(nifty);
        }
        show(nifty, "hud");
        return nifty;
    }

    private static void show(Nifty nifty, String screen) {
        nifty.gotoScreen(screen);
        nifty.update();
        nifty.update();
        assertEquals(screen, nifty.getCurrentScreen().getScreenId());
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getReturnType() == boolean.class) {
                return false;
            }
            if (method.getReturnType() == int.class) {
                return 0;
            }
            return method.getReturnType().isInterface() ? stub(method.getReturnType()) : null;
        });
    }
}
