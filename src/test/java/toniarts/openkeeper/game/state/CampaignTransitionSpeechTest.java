package toniarts.openkeeper.game.state;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CampaignTransitionSpeechTest {

    private final List<Integer> played = new ArrayList<>();
    private final List<Integer> stopped = new ArrayList<>();
    private final Set<Integer> playing = new HashSet<>();

    private boolean voiceEnabled = true;
    private boolean categoryAvailable = true;
    private int nextHandle = 1;

    private final SoundState state = new SoundState(
            true,
            () -> voiceEnabled,
            category -> categoryAvailable,
            (category, id) -> {
                played.add(id);
                int handle = nextHandle++;
                playing.add(handle);
                return handle;
            },
            playing::contains,
            handle -> {
                stopped.add(handle);
                playing.remove(handle);
            });

    @Test
    void playsNewsBeforeGeneralBriefing() {
        state.attachCampaignTransitionSpeech(1215, 1216);

        state.updateSpeech();
        assertEquals(List.of(1215), played);

        state.updateSpeech();
        assertEquals(List.of(1215), played);

        playing.clear();
        state.updateSpeech();
        assertEquals(List.of(1215, 1216), played);
    }

    @Test
    void skipsMissingRecordings() {
        state.attachCampaignTransitionSpeech(0, 1216, 0);
        state.updateSpeech();

        assertEquals(List.of(1216), played);

        playing.clear();
        state.updateSpeech();
        assertEquals(List.of(1216), played);
    }

    @Test
    void emptyTransitionQueuesNothing() {
        state.attachCampaignTransitionSpeech(0, 0);
        state.updateSpeech();

        assertTrue(played.isEmpty());
    }

    @Test
    void cancellationStopsActiveTransitionAndDiscardsPendingLine() {
        state.attachCampaignTransitionSpeech(1215, 1216);
        state.updateSpeech();

        state.clearCampaignTransitionSpeech();
        state.updateSpeech();

        assertEquals(List.of(1215), played);
        assertEquals(List.of(1), stopped);
    }

    @Test
    void cancellationBeforePlaybackDiscardsBothLines() {
        state.attachCampaignTransitionSpeech(1215, 1216);
        state.clearCampaignTransitionSpeech();
        state.updateSpeech();

        assertTrue(played.isEmpty());
        assertTrue(stopped.isEmpty());
    }

    @Test
    void cancellationPreservesActiveAndPendingOrdinarySpeech() {
        state.attachMentorSpeech(100, null);
        state.updateSpeech();

        state.attachCampaignTransitionSpeech(1215, 1216);
        state.attachMentorSpeech(101, null);

        state.clearCampaignTransitionSpeech();
        state.updateSpeech();

        assertEquals(List.of(100), played);
        assertTrue(stopped.isEmpty());
        assertTrue(playing.contains(1));

        playing.clear();
        state.updateSpeech();

        assertEquals(List.of(100, 101), played);
    }

    @Test
    void cancellationPreservesOrdinarySpeechAfterActiveTransition() {
        state.attachCampaignTransitionSpeech(1215, 1216);
        state.attachMentorSpeech(100, null);
        state.updateSpeech();

        state.clearCampaignTransitionSpeech();
        state.updateSpeech();

        assertEquals(List.of(1215, 100), played);
        assertEquals(List.of(1), stopped);
        assertTrue(playing.contains(2));
    }

    @Test
    void repeatedCancellationDoesNotStopHandleTwice() {
        state.attachCampaignTransitionSpeech(1215);
        state.updateSpeech();

        state.clearCampaignTransitionSpeech();
        state.clearCampaignTransitionSpeech();

        assertEquals(List.of(1), stopped);
    }

    @Test
    void respectsDisabledVoiceSetting() {
        voiceEnabled = false;
        state.attachCampaignTransitionSpeech(1215, 1216);
        state.updateSpeech();

        assertTrue(played.isEmpty());
    }

    @Test
    void missingCategoryDoesNotQueueSpeech() {
        categoryAvailable = false;
        state.attachCampaignTransitionSpeech(1215, 1216);
        state.updateSpeech();

        assertTrue(played.isEmpty());
    }

    @Test
    void preservesWaitingSpeechDeduplication() {
        state.attachCampaignTransitionSpeech(1215, 1215, 1216);

        state.updateSpeech();
        playing.clear();
        state.updateSpeech();
        playing.clear();
        state.updateSpeech();

        assertEquals(List.of(1215, 1216), played);
    }

    @Test
    void preservesQueueCapacity() {
        for (int id = 1; id <= 17; id++) {
            state.attachCampaignTransitionSpeech(id);
        }

        for (int i = 0; i < 17; i++) {
            state.updateSpeech();
            playing.clear();
        }

        assertEquals(16, played.size());
        assertEquals(16, played.getLast());
    }
}
