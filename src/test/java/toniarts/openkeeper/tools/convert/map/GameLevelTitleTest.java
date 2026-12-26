package toniarts.openkeeper.tools.convert.map;

import java.util.ListResourceBundle;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class GameLevelTitleTest {

    @Test
    void titleWithNameAndSubtitle() throws ReflectiveOperationException {
        assertEquals("\"Level name\" - Subtitle",
                level("Level name", "Subtitle").getTitle());
    }

    @Test
    void titleWithoutSubtitle() throws ReflectiveOperationException {
        assertEquals("\"Belegering\"",
                level("Belegering", "").getTitle());
    }

    @Test
    void titleWithoutName() throws ReflectiveOperationException {
        assertEquals("Secret level",
                level("", "Secret level").getTitle());
    }

    @Test
    void titleWithoutNameOrSubtitle() throws ReflectiveOperationException {
        assertEquals("", level("", "").getTitle());
    }

    private static GameLevel level(String name, String subtitle)
            throws ReflectiveOperationException {
        GameLevel level = new GameLevel();

        var field = GameLevel.class.getDeclaredField("resourceBundle");
        field.setAccessible(true);
        field.set(level, new ListResourceBundle() {
            @Override
            protected Object[][] getContents() {
                return new Object[][] {
                    {"0", name},
                    {"1", subtitle}
                };
            }
        });

        return level;
    }
}
