package toniarts.openkeeper.game.sound;

import java.lang.reflect.Proxy;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Shot;
import toniarts.openkeeper.tools.convert.map.SoundFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SightOfEvilSoundTest {
    @Test
    void closingCueUsesTheAuthoredSightOfEvilShotBank() {
        IKwdFile level = level(List.of(
                SoundFixtures.shot(Shot.ProcessType.CREATE_CREATURE, "OTHER_BANK"),
                SoundFixtures.shot(Shot.ProcessType.SIGHT_OF_EVIL, "CUSTOM_SIGHT_BANK")));
        assertEquals("CUSTOM_SIGHT_BANK", ThingSounds.getSightOfEvilCategory(level));
        assertEquals(0xE8, ThingSounds.SIGHT_OF_EVIL_CLOSE);
    }

    @Test
    void noSightOfEvilDefinitionStaysSilent() {
        assertNull(ThingSounds.getSightOfEvilCategory(level(List.of())));
        assertEquals(SoundEngine.NO_HANDLE, ThingSounds.play(null, ThingSounds.SIGHT_OF_EVIL_CLOSE, new Point(3, 4)));
    }

    private static IKwdFile level(List<Shot> shots) {
        return (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getShots")) return shots;
                    throw new AssertionError(method.getName());
                });
    }
}
