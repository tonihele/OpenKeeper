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

import com.simsilica.es.EntityId;
import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.api.Test;
import sun.reflect.ReflectionFactory;
import toniarts.openkeeper.view.PossessionInteractionState;
import toniarts.openkeeper.view.SystemMessageState;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What goes on while the player possesses a creature
 */
class PlayerStatePossessionTest {

    @Test
    void messagesGoOnDuringAPossession() throws Exception {
        PlayerState playerState = allocate(PlayerState.class);
        PlayerScreenController screen = allocate(PlayerScreenController.class);
        set(screen, "nifty", new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class), () -> 0L));
        set(playerState, "screen", screen);
        PossessionInteractionState possession = new PossessionInteractionState(false) {
            @Override
            public void setTarget(EntityId target) {
            }

            @Override
            protected void onEnter() {
            }

            @Override
            protected void onExitStart() {
            }

            @Override
            protected void onExit() {
            }

            @Override
            protected void onActionChange(PossessionInteractionState.Action action) {
            }
        };
        set(playerState, "possessionState", possession);
        SystemMessageState messages = new SystemMessageState(null);
        set(playerState, "appStates", List.of(possession, messages));

        Method startPossession = PlayerState.class.getDeclaredMethod("startPossession", EntityId.class);
        startPossession.setAccessible(true);
        startPossession.invoke(playerState, new EntityId(1));

        assertTrue(possession.isEnabled());
        assertTrue(messages.isEnabled(), "the messages are spoken and held");
    }

    /**
     * An instance without running a constructor, the player state loads the
     * whole HUD in it
     */
    private static <T> T allocate(Class<T> type) throws Exception {
        Constructor<?> constructor = ReflectionFactory.getReflectionFactory()
                .newConstructorForSerialization(type, Object.class.getDeclaredConstructor());
        return type.cast(constructor.newInstance());
    }

    private static void set(Object target, String fieldName, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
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
