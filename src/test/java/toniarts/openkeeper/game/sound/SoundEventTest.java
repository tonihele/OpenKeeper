package toniarts.openkeeper.game.sound;

import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import toniarts.openkeeper.game.sound.SoundVoice.Behaviour;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SoundEventTest {

    @ParameterizedTest
    @CsvSource({
        "0x00, ONE_SHOT",
        "0x02, PLAY_ONCE_SEGMENTED",
        "0x04, REPEAT",
        "0x06, SEGMENTED_LOOP",
        "0x08, LOOP_EACH",
        "0x16, LINEAR_SEQUENCE",
        "0x1E, LINEAR_SEQUENCE_LOOP",
        "0x20, BACKEND_EVENT",
        "0x10, ONE_SHOT",
        "0x12, PLAY_ONCE_SEGMENTED"
    })
    void resolvesPlaybackBehaviour(String mask, Behaviour expected) {
        SoundEvent event = createEvent(Integer.decode(mask));

        assertEquals(expected, event.getBehaviour());
    }

    @Test
    void loopEachTakesPrecedenceOverRepeating() {
        assertEquals(Behaviour.LOOP_EACH,
                createEvent(0x0C).getBehaviour());
    }

    @ParameterizedTest
    @EnumSource(value = SoundEventFlag.class, names = {
        "DEFERRED",
        "HEAD_RELATIVE",
        "PROPERTY_LINKS"
    })
    void modifiersDoNotChangePlaybackBehaviour(SoundEventFlag modifier) {
        for (int mask : new int[]{
            0x00, 0x02, 0x04, 0x06,
            0x08, 0x16, 0x1E, 0x20
        }) {
            SoundEvent original = createEvent(mask);
            SoundEvent modified = createEvent(
                    mask | (int) modifier.getFlagValue());

            assertEquals(
                    original.getBehaviour(),
                    modified.getBehaviour(),
                    "Modifier " + modifier + " changed behaviour for "
                            + Integer.toHexString(mask));
        }
    }

    @ParameterizedTest
    @CsvSource({
        "ONE_SHOT, false",
        "PLAY_ONCE_SEGMENTED, false",
        "REPEAT, true",
        "SEGMENTED_LOOP, false",
        "LOOP_EACH, true",
        "LINEAR_SEQUENCE, false",
        "LINEAR_SEQUENCE_LOOP, true",
        "BACKEND_EVENT, false"
    })
    void persistenceDescribesPendingVoiceRetention(Behaviour behaviour, boolean expected) {
        assertEquals(expected, behaviour.isPersistent());
    }

    private static SoundEvent createEvent(int mask) {
        EnumSet<SoundEventFlag> flags =
                EnumSet.noneOf(SoundEventFlag.class);

        for (SoundEventFlag flag : SoundEventFlag.values()) {
            if ((mask & flag.getFlagValue()) != 0) {
                flags.add(flag);
            }
        }

        return new SoundEvent(0, 100, flags, List.of());
    }
}
