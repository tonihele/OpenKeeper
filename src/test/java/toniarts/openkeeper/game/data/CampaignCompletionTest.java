package toniarts.openkeeper.game.data;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class CampaignCompletionTest {

    @ParameterizedTest
    @CsvSource({
        "6, a",
        "6, b",
        "11, a",
        "11, b",
        "11, c",
        "15, a",
        "15, b"
    })
    void returnsActualCompletedVariation(int number, String variation) {
        CampaignLevel completed = Settings.getCompletedCampaignLevel(
                number,
                level -> level.getLevel() == number
                        && level.getVariation().equals(variation));

        assertNotNull(completed);
        assertEquals(number, completed.getLevel());
        assertEquals(variation, completed.getVariation());
        assertEquals(CampaignLevel.LevelType.Level, completed.getType());
    }

    @Test
    void returnsCompletedNonBranchingLevel() {
        CampaignLevel completed = Settings.getCompletedCampaignLevel(
                5, level -> level.getLevel() == 5
                        && level.getVariation().isEmpty());

        assertNotNull(completed);
        assertEquals(5, completed.getLevel());
        assertEquals("", completed.getVariation());
    }

    @Test
    void returnsNullWhenNoVariationIsCompleted() {
        for (int number : new int[]{5, 6, 11, 15}) {
            assertNull(Settings.getCompletedCampaignLevel(
                    number, level -> false));
        }
    }

    @Test
    void rejectsInvalidCampaignNumbers() {
        assertNull(Settings.getCompletedCampaignLevel(
                0, level -> true));
        assertNull(Settings.getCompletedCampaignLevel(
                21, level -> true));
    }

    @Test
    void preservesVariationLookupOrder() {
        CampaignLevel completed = Settings.getCompletedCampaignLevel(
                11, level -> true);

        assertNotNull(completed);
        assertEquals("a", completed.getVariation());
    }
}
