package toniarts.openkeeper.game.state;

import com.jme3.app.Application;
import com.jme3.input.InputManager;
import com.jme3.input.KeyInput;
import com.jme3.input.MouseInput;
import com.jme3.input.event.KeyInputEvent;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.sound.ThingSounds;

import static org.junit.jupiter.api.Assertions.*;

class CheatStateTest {

    private final List<Integer> sounds = new ArrayList<>();
    private final List<CheatState.CheatType> executed = new ArrayList<>();
    private final InputManager input = new InputManager(device(MouseInput.class), device(KeyInput.class), null, null);
    private final Application app = (Application) Proxy.newProxyInstance(Application.class.getClassLoader(),
            new Class<?>[]{Application.class}, (proxy, method, args) ->
                    method.getName().equals("getInputManager") ? input : null);
    private final CheatState state = new CheatState(app, sounds::add) {
        @Override
        public void onSuccess(CheatType cheat) {
            assertEquals(ThingSounds.CHEAT_ACCEPTED, sounds.getLast(), "Acceptance is requested before dispatch");
            executed.add(cheat);
        }
    };

    @Test
    void enteringAndRepeatedEnableOnlyPlayOneEntryCue() {
        state.setEnabled(true);
        state.setEnabled(true);
        assertEquals(List.of(ThingSounds.CHEAT_ENTER), sounds);
        assertTrue(state.isEnabled());
    }

    @Test
    void eachValidCodeHasOneAcceptanceCueAndOneDispatch() {
        for (CheatState.CheatType code : CheatState.CheatType.values()) {
            sounds.clear();
            executed.clear();
            state.setEnabled(true);
            type(code.getMessage());
            assertEquals(List.of(ThingSounds.CHEAT_ENTER, ThingSounds.CHEAT_ACCEPTED), sounds);
            assertEquals(List.of(code), executed);
            assertFalse(state.isEnabled());
        }
    }

    @Test
    void anInvalidPrefixIsRejectedOnceWithoutExecutingACheat() {
        state.setEnabled(true);
        type("zzz"); // Remaining queued characters must be ignored after the first rejection.
        assertEquals(List.of(ThingSounds.CHEAT_ENTER, ThingSounds.CHEAT_REJECTED), sounds);
        assertTrue(executed.isEmpty());
        assertFalse(state.isEnabled());
    }

    @Test
    void cancellingAPartialCodeDoesNotSoundLikeARejectionAndClearsIt() {
        state.setEnabled(true);
        type("show me");
        state.setEnabled(false);
        state.setEnabled(false);
        assertEquals(List.of(ThingSounds.CHEAT_ENTER), sounds);
        state.setEnabled(true);
        type(CheatState.CheatType.MONEY.getMessage());
        assertEquals(List.of(CheatState.CheatType.MONEY), executed);
    }

    @Test
    void keyReleasesAndNonCharacterKeysDoNotChangeTheCode() {
        state.setEnabled(true);
        state.onKeyEvent(new KeyInputEvent(KeyInput.KEY_Z, 'z', false, false));
        state.onKeyEvent(new KeyInputEvent(KeyInput.KEY_LSHIFT, '\0', true, false));
        type(CheatState.CheatType.MONEY.getMessage());
        assertEquals(List.of(ThingSounds.CHEAT_ENTER, ThingSounds.CHEAT_ACCEPTED), sounds);
        assertEquals(List.of(CheatState.CheatType.MONEY), executed);
    }

    @Test
    void cleanupDoesNotPlayAnOutcomeCue() {
        state.setEnabled(true);
        type("show");
        state.cleanup();
        assertEquals(List.of(ThingSounds.CHEAT_ENTER), sounds);
        assertTrue(executed.isEmpty());
    }

    private void type(String text) {
        for (char character : text.toCharArray()) {
            state.onKeyEvent(new KeyInputEvent(0, character, true, false));
        }
    }

    private static <T> T device(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getReturnType() == boolean.class) return false;
            if (method.getReturnType() == int.class) return 0;
            if (method.getReturnType() == long.class) return 0L;
            return null;
        }));
    }
}
