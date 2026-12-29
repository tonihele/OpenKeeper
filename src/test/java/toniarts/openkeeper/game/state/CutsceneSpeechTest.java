package toniarts.openkeeper.game.state;

import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.sound.MentorType;

import static org.junit.jupiter.api.Assertions.*;

class CutsceneSpeechTest {

    @Test
    void numberedCutscenesUseSpeechEventFollowingCaptionId() {
        for (int level = 1; level <= 19; level++) {
            var cutscene = MainMenuScreenController.getCutscene(level);
            assertNotNull(cutscene, "Cutscene " + level);

            String caption = cutscene.moviename;
            int captionId = Integer.parseInt(
                    caption.substring("${speech.".length(),
                            caption.length() - 1));

            MentorType speech = MentorType.forMisc(
                    Integer.parseInt(cutscene.getSpeechId()));

            assertNotNull(speech, "Missing speech for cutscene " + level);
            assertEquals(captionId + 1, speech.getId(),
                    "Incorrect speech for cutscene " + level);
        }
    }
}
