package toniarts.openkeeper.game.sound;

import java.util.EnumSet;
import toniarts.openkeeper.tools.convert.sound.BankMapFileEntry.BankFlag;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SoundEngineTest {

    private static final int TEST_RANGE_TILES = 12;
    private static final int EVENT = 0x1C5;
    private static final int LOOP_EVENT = 0x200;
    private static final int DEFERRED_EVENT = 0x300;

    private List<RecordingBackend> backends;
    private SoundEngine engine;
    private SoundCategory category;

    @BeforeEach
    void setUp() {
        backends = new ArrayList<>();
        engine = new SoundEngine(spec -> {
            RecordingBackend backend = new RecordingBackend(spec);
            backends.add(backend);
            return backend;
        });
        category = category();
    }

    @Test
    void playsAnEventAndReturnsAGenerationCheckedHandle() {
        int handle = engine.play(category, EVENT);

        assertNotEquals(SoundEngine.NO_HANDLE, handle);
        // the voice is queued first and realised on the next tick
        assertTrue(engine.isPlaying(handle));
        assertEquals(0, backends.size());

        engine.tick();

        assertEquals(1, backends.size());
        assertTrue(engine.isPlaying(handle));
        assertTrue(backends.get(0).played);
        assertFalse(backends.get(0).spec.positional());

        engine.stop(handle);
        assertFalse(engine.isPlaying(handle));
    }

    @Test
    void unreadableSoundIsSkippedAndNotRetried() {
        int[] attempts = {0};
        SoundEngine failing = new SoundEngine(spec -> {
            attempts[0]++;
            throw new IllegalArgumentException("Failed to load " + spec.assetPath());
        });

        int first = failing.play(category, EVENT);
        failing.tick();
        int second = failing.play(category, EVENT);
        failing.tick();

        assertEquals(1, attempts[0]);
        assertFalse(failing.isPlaying(first));
        assertFalse(failing.isPlaying(second));
    }

    @Test
    void unknownEventIsNotPlayed() {
        assertEquals(SoundEngine.NO_HANDLE, engine.play(category, 0x4711));
        assertEquals(0, backends.size());
    }

    @Test
    void positionalEventCarriesThePosition() {
        engine.setListener(new Point(0, 0));

        int handle = engine.play(category, EVENT, new Point(3, 4));
        engine.tick();

        assertEquals(1, backends.size());
        assertTrue(backends.get(0).spec.positional());
        assertEquals(3.0f, backends.get(0).spec.x());
        assertEquals(4.0f, backends.get(0).spec.z());
        assertEquals(5.0f, voiceOf(handle).getDistanceToListener(), 0.001f);
        engine.stop(handle);
    }

    @Test
    void groupRangeIsConvertedBeforeAdmissionAndBackendCreation() {
        category = category(20.0f);
        engine.setThrottleEnabled(false);
        assertEquals(SoundEngine.NO_HANDLE, engine.play(category, EVENT, new Point(11, 0)));
        int handle = engine.play(category, EVENT, new Point(10, 0));
        engine.tick();
        assertTrue(engine.isPlaying(handle));
        assertEquals(1.0f, backends.get(0).spec.refDistance());
        assertEquals(10.0f, backends.get(0).spec.maxDistance());
        assertEquals(0.5f, backends.get(0).spec.rolloffFactor());
    }

    @Test
    void largeGroupRangeIsNotClippedToTwelveTiles() {
        category = category(100.0f);
        int handle = engine.play(category, EVENT, new Point(30, 0));
        engine.tick();
        assertTrue(engine.isPlaying(handle));
        assertEquals(50.0f, backends.get(0).spec.maxDistance());
    }

    @Test
    void chainedClipsKeepTheirOwnRangeAndFollowTheSource() {
        SoundEventGroup initial = group(20);
        SoundEventGroup next = new SoundEventGroup(100, 100, 0, 0, 1, 1,
                0, 0, 0, 0, 100, 6, initial.getSamples(), List.of());
        SoundEventGroup zeroWeight = new SoundEventGroup(100, 100, 0, 0, 1, 1,
                0, 0, 0, 0, 0, 20, initial.getSamples(), List.of());
        SoundEvent event = new SoundEvent(EVENT, 100, EnumSet.of(SoundEventFlag.REPEATING),
                List.of(zeroWeight, next));
        category = new SoundCategory("TEST", 0b11, Map.of(EVENT, event));
        int handle = engine.play(category, EVENT, new Point(0, 0));
        engine.tick();
        SoundVoice voice = voiceOf(handle);
        voice.setChainNextAt(0);
        voice.setChainDelay(1);
        engine.tick();
        assertEquals(2, backends.size());
        assertEquals(10, backends.get(0).spec.maxDistance());
        assertEquals(3, backends.get(1).spec.maxDistance());
        engine.move(handle, new Point(1, 0));
        assertEquals(1, backends.get(0).x);
        assertEquals(1, backends.get(1).x);
    }

    @Test
    void linearSequencePlaysGroupsInOrderAndTerminates() {
        SoundEvent event = new SoundEvent(EVENT, 100,
                EnumSet.of(
                        SoundEventFlag.REPEATING,
                        SoundEventFlag.SEGMENTED,
                        SoundEventFlag.LINEAR_SEQUENCE),
                List.of(group(20), group(40), group(60)));

        category = new SoundCategory("TEST", 0b11, Map.of(EVENT, event));

        int handle = engine.play(category, EVENT, new Point(0, 0));
        engine.tick();

        SoundVoice voice = voiceOf(handle);

        assertEquals(1, backends.size());
        assertEquals(10.0f, backends.get(0).spec.maxDistance());

        backends.get(0).stop();
        voice.setChainNextAt(0);
        engine.tick();

        assertEquals(2, backends.size());
        assertEquals(20.0f, backends.get(1).spec.maxDistance());

        backends.get(1).stop();
        voice.setChainNextAt(0);
        engine.tick();

        assertEquals(3, backends.size());
        assertEquals(30.0f, backends.get(2).spec.maxDistance());

        backends.get(2).stop();
        voice.setChainNextAt(0);
        engine.tick();
        engine.tick();

        assertEquals(3, backends.size());
        assertFalse(engine.isPlaying(handle));
        assertEquals(0, engine.getActiveVoiceCount());

        for (RecordingBackend backend : backends) {
            assertFalse(backend.spec.looping());
        }
    }

    @Test
    void loopingLinearSequenceReturnsToFirstGroup() {
        SoundEvent event = new SoundEvent(EVENT, 100,
                EnumSet.of(
                        SoundEventFlag.REPEATING,
                        SoundEventFlag.SEGMENTED,
                        SoundEventFlag.LINEAR_SEQUENCE,
                        SoundEventFlag.LOOP_EACH),
                List.of(group(20), group(40), group(60)));

        category = new SoundCategory("TEST", 0b11, Map.of(EVENT, event));

        int handle = engine.play(category, EVENT, new Point(0, 0));
        engine.tick();

        SoundVoice voice = voiceOf(handle);

        float[] expectedRanges = {10, 20, 30, 10, 20, 30, 10};

        for (int i = 0; i < expectedRanges.length; i++) {
            assertEquals(i + 1, backends.size());

            RecordingBackend backend = backends.get(i);

            assertEquals(expectedRanges[i], backend.spec.maxDistance());
            assertFalse(backend.spec.looping(),
                    "Individual clips must not loop independently");
            assertTrue(engine.isPlaying(handle));

            if (i + 1 < expectedRanges.length) {
                backend.stop();
                voice.setChainNextAt(0);
                engine.tick();
            }
        }

        engine.stop(handle);
        engine.tick();

        assertFalse(engine.isPlaying(handle));
        assertEquals(0, engine.getActiveVoiceCount());
    }

    @Test
    void emptyEventDoesNotLeakVoiceSlots() {
        SoundEvent event = new SoundEvent(EVENT, 100,
                EnumSet.noneOf(SoundEventFlag.class),
                List.of());

        SoundCategory emptyCategory = new SoundCategory(
                "EMPTY", 0b11, Map.of(EVENT, event));

        for (int i = 0; i < SoundEngine.MAX_VOICES; i++) {
            assertEquals(SoundEngine.NO_HANDLE,
                    engine.play(emptyCategory, EVENT));
        }

        assertEquals(0, engine.getActiveVoiceCount());

        for (int i = 0; i < SoundEngine.MAX_VOICES; i++) {
            assertNotEquals(SoundEngine.NO_HANDLE,
                    engine.play(category, EVENT));
        }

        assertEquals(SoundEngine.MAX_VOICES,
                engine.getActiveVoiceCount());
    }

    @ParameterizedTest
    @CsvSource({"false", "true"})
    void stoppingLinearSequenceStopsAllClips(boolean looping) {
        EnumSet<SoundEventFlag> flags = EnumSet.of(
                SoundEventFlag.REPEATING,
                SoundEventFlag.SEGMENTED,
                SoundEventFlag.LINEAR_SEQUENCE);
        if (looping) {
            flags.add(SoundEventFlag.LOOP_EACH);
        }
        SoundEvent event = new SoundEvent(EVENT, 100, flags,
                List.of(group(20), group(40), group(60)));

        category = new SoundCategory("TEST", 0b11, Map.of(EVENT, event));

        int handle = engine.play(category, EVENT, new Point(0, 0));
        engine.tick();

        SoundVoice voice = voiceOf(handle);
        voice.setChainNextAt(0);
        engine.tick();

        assertEquals(2, backends.size());

        for (RecordingBackend backend : backends) {
            assertEquals(AudioBackend.Status.PLAYING, backend.getStatus());
        }

        engine.stop(handle);
        engine.tick();

        for (RecordingBackend backend : backends) {
            assertEquals(AudioBackend.Status.STOPPED, backend.getStatus());
        }

        assertFalse(engine.isPlaying(handle));
        assertEquals(0, engine.getActiveVoiceCount());
        assertEquals(2, backends.size());
    }

    @ParameterizedTest
    @CsvSource({"0x16, false", "0x1E, true"})
    void singleGroupSequenceEndsOrWraps(String mask, boolean looping) {
        category = categoryWithFlags(Integer.decode(mask));
        int handle = engine.play(category, EVENT);
        engine.tick();
        SoundVoice voice = voiceOf(handle);
        backends.get(0).stop();
        voice.setChainNextAt(0);
        engine.tick();

        assertEquals(looping ? 2 : 1, backends.size());
        assertEquals(looping, engine.isPlaying(handle));
        assertEquals(looping ? 1 : 0, engine.getActiveVoiceCount());
        for (RecordingBackend backend : backends) {
            assertFalse(backend.spec.looping());
        }
        engine.stop(handle);
        engine.tick();
        assertEquals(0, engine.getActiveVoiceCount());
        for (RecordingBackend backend : backends) {
            assertEquals(AudioBackend.Status.STOPPED, backend.getStatus());
        }
    }

    @Test
    void handleOfTheSameSlotIsNotValidAfterRestart() {
        int first = engine.play(category, EVENT);
        engine.tick();
        engine.stop(first);
        engine.tick();

        int second = engine.play(category, EVENT);
        engine.tick();

        assertNotEquals(first, second, "the handle must be generation checked");
        assertFalse(engine.isPlaying(first), "the old handle must not be valid anymore");
        assertTrue(engine.isPlaying(second));
        engine.stop(second);
    }

    @Test
    void onlyAsManyVoicesAsSlotsAreHandedOut() {
        List<Integer> handles = new ArrayList<>();
        for (int i = 0; i < SoundEngine.MAX_VOICES; i++) {
            int handle = engine.play(category, EVENT);
            assertNotEquals(SoundEngine.NO_HANDLE, handle);
            handles.add(handle);
        }

        assertEquals(SoundEngine.NO_HANDLE, engine.play(category, EVENT));
        assertEquals(SoundEngine.MAX_VOICES, engine.getActiveVoiceCount());

        engine.stopAll();
        assertEquals(0, engine.getActiveVoiceCount());
        assertNotEquals(SoundEngine.NO_HANDLE, engine.play(category, EVENT),
                "slots must be free again after stopAll");
    }

    @Test
    void loopEventKeepsPlaying() {
        int handle = engine.play(category, LOOP_EVENT);
        engine.tick();

        assertTrue(engine.isPlaying(handle));
        assertTrue(backends.get(0).spec.looping());

        engine.tick();
        assertTrue(engine.isPlaying(handle), "a loop event never finishes by itself");
        engine.stop(handle);
    }

    @Test
    void stoppingAChannelStopsOnlyTheVoicesOnIt() {
        int handle = engine.play(category, EVENT);
        engine.tick();

        // The test category plays on channels 0 and 1
        engine.stopChannel(2);
        assertTrue(engine.isPlaying(handle));

        engine.stopChannel(1);
        assertFalse(engine.isPlaying(handle));
    }

    @Test
    void channelVolumesAndMuteAffectTheGain() {
        int handle = engine.play(category, EVENT);
        engine.tick();

        SoundVoice voice = voiceOf(handle);
        assertEquals(1.0f, engine.effectiveGain(voice), 0.001f);

        engine.setChannelVolume(0, 50);
        assertEquals(50, engine.getMasterVolume());
        assertEquals(0.5f, engine.effectiveGain(voice), 0.001f);

        engine.setChannelMuted(0, true);
        assertEquals(0.0f, engine.effectiveGain(voice), 0.001f);

        engine.setChannelMuted(0, false);
        engine.setMasterVolume(100);
        assertEquals(100, engine.getChannelVolume(0));
        assertEquals(1.0f, engine.effectiveGain(voice), 0.001f);

        // Master volume uses the same clamped value as channel 0.
        engine.setMasterVolume(200);
        assertEquals(127, engine.getMasterVolume());
        assertEquals(127, engine.getChannelVolume(0));

        engine.setChannelVolume(0, 50);
        assertEquals(50, engine.getMasterVolume());
        assertEquals(0.5f, engine.effectiveGain(voice), 0.001f);

        engine.stop(handle);
    }

    @Test
    void speechPreviewLoopsAtLiveVoiceVolumeInThePauseMenu() {
        int id = GlobalType.OPTIONS_SPEECH.getId();
        SoundEvent event = new SoundEvent(id, 1000, EnumSet.of(SoundEventFlag.REPEATING,
                SoundEventFlag.HEAD_RELATIVE, SoundEventFlag.PROPERTY_LINKS), List.of(group(20), group(40)));
        SoundCategory speech = new SoundCategory(GlobalCategory.OPTIONS_SPEECH, 0b101, Map.of(id, event));
        engine.setPaused(true);
        int handle = engine.play(speech, id);
        engine.tick();
        SoundVoice voice = voiceOf(handle);
        assertFalse(backends.getFirst().spec.positional());
        engine.setChannelVolume(SoundManager.CHANNEL_SPEECH, 35);
        assertEquals(0.35f, engine.effectiveGain(voice), 0.001f);
        for (int expected : new int[]{1, 0}) {
            backends.getLast().stop();
            voice.setChainNextAt(0);
            engine.tick();
            assertEquals(expected, voice.getChainGroupIndex());
        }
        assertEquals(3, backends.size());
        engine.stop(handle);
        engine.tick();
        assertFalse(engine.isPlaying(handle));
        assertEquals(AudioBackend.Status.STOPPED, backends.getLast().getStatus());
    }

    @Test
    void musicPreviewLoopsAndRestoresLevelMusicAtTheNewVolume() {
        int id = GlobalType.OPTIONS_MUSIC.getId();
        SoundEvent event = new SoundEvent(id, 1000, EnumSet.of(SoundEventFlag.REPEATING,
                SoundEventFlag.SEGMENTED, SoundEventFlag.LINEAR_SEQUENCE, SoundEventFlag.LOOP_EACH,
                SoundEventFlag.HEAD_RELATIVE), List.of(group(20), group(40)));
        SoundCategory music = new SoundCategory(GlobalCategory.OPTIONS_MUSIC, 0b11, Map.of(id, event));
        engine.setPaused(true);
        engine.setMasterVolume(50);
        int handle = engine.play(music, id);
        assertEquals(0.5f, engine.getLevelMusicGain(), 0.001f);
        engine.tick();
        SoundVoice voice = voiceOf(handle);
        assertFalse(backends.getFirst().spec.positional());
        assertEquals(0f, engine.getLevelMusicGain());
        engine.setChannelVolume(SoundManager.CHANNEL_MUSIC, 60);
        assertEquals(0.3f, engine.effectiveGain(voice), 0.001f);
        for (int expected : new int[]{1, 0}) {
            backends.getLast().stop();
            voice.setChainNextAt(0);
            engine.tick();
            assertEquals(expected, voice.getChainGroupIndex());
            assertEquals(0f, engine.getLevelMusicGain());
        }
        engine.stop(handle);
        engine.tick();
        assertEquals(AudioBackend.Status.STOPPED, backends.getLast().getStatus());
        assertEquals(0.3f, engine.getLevelMusicGain(), 0.001f);
    }

    @Test
    void pausedEngineRejectsGameplaySounds() {
        engine.setPaused(true);

        assertEquals(SoundEngine.NO_HANDLE, engine.play(category, EVENT));
        assertEquals(0, backends.size());
    }

    @Test
    void deferredEventIsPlayedLater() {
        int handle = engine.play(category, DEFERRED_EVENT);

        assertTrue(engine.isPlaying(handle), "a deferred voice is queued, not finished");
        engine.tick();

        assertTrue(engine.isPlaying(handle));
        assertTrue(backends.size() <= 1);
    }

    @Test
    void stopAllForgetsQueuedVoices() {
        engine.play(category, EVENT);
        engine.play(category, EVENT);

        engine.stopAll();

        assertEquals(0, engine.getActiveVoiceCount());
        engine.tick();
        assertEquals(0, backends.size(), "queued voices must not be started after stopAll");
    }

    @Test
    void deferredSoundBeyondTheAudibleDistanceIsNotAccepted() {
        engine.setListener(new Point(0, 0));

        assertEquals(SoundEngine.NO_HANDLE, engine.play(category, DEFERRED_EVENT, distant()),
                "a deferred sound is dropped beyond the audible distance");

        int handle = engine.play(category, DEFERRED_EVENT, new Point(TEST_RANGE_TILES, 0));
        assertNotEquals(SoundEngine.NO_HANDLE, handle, "a deferred sound is accepted within the distance");
        engine.stop(handle);
    }

    @Test
    void distantPositionalOneShotsAreNotKeptForTheListener() {
        engine.setListener(new Point(0, 0));

        assertEquals(SoundEngine.NO_HANDLE, engine.play(category, EVENT, distant()),
                "a distant one-shot is not accepted");

        engine.setListener(distant());
        engine.tick();

        assertEquals(0, backends.size(), "the sound must not turn up when the listener arrives later");
    }

    @Test
    void queuedOneShotIsDroppedWhenTheListenerIsFarAway() {
        engine.setListener(new Point(0, 0));

        int handle = engine.play(category, EVENT, new Point(1, 0));
        engine.setListener(distant());
        engine.tick();

        assertFalse(engine.isPlaying(handle), "the one-shot went out of earshot before it was realised");
        assertEquals(0, backends.size());

        engine.setListener(new Point(1, 0));
        engine.tick();
        assertEquals(0, backends.size(), "and it does not come back");
    }

    @Test
    void distantLoopingBedsWaitForTheListener() {
        engine.setListener(new Point(0, 0));

        int handle = engine.play(category, LOOP_EVENT, distant());
        engine.tick();

        assertTrue(engine.isPlaying(handle), "the bed is queued, not finished");
        assertEquals(0, backends.size());

        engine.setListener(distant());
        engine.tick();

        assertEquals(1, backends.size(), "the bed starts once the listener is close enough");
        engine.stop(handle);
    }

    @Test
    void categoryMaskSelectsMixerChannels() {
        engine.setMasterVolume(50);
        engine.setChannelVolume(1, 80);
        engine.setChannelVolume(2, 60);
        engine.setChannelVolume(3, 40);

        int[] masks = {0x00, 0x01, 0x03, 0x05, 0x09};
        float[] expectedGains = {1.0f, 0.5f, 0.4f, 0.3f, 0.2f};

        for (int i = 0; i < masks.length; i++) {
            SoundCategory maskedCategory = new SoundCategory(
                    "TEST", masks[i], category.getEvents());

            int handle = engine.play(maskedCategory, EVENT);
            assertNotEquals(SoundEngine.NO_HANDLE, handle);

            assertEquals(expectedGains[i],
                    engine.effectiveGain(voiceOf(handle)), 0.001f,
                    "Channel mask: " + masks[i]);

            engine.stop(handle);
        }
    }

    @Test
    void masterVolumeOnlyAffectsCategoriesSelectingIt() {
        engine.setMasterVolume(0);

        SoundCategory effects = new SoundCategory(
                "TEST", 0x09, category.getEvents());
        SoundCategory unmasked = new SoundCategory(
                "TEST", 0x00, category.getEvents());

        int effectsHandle = engine.play(effects, EVENT);
        int unmaskedHandle = engine.play(unmasked, EVENT);

        assertNotEquals(SoundEngine.NO_HANDLE, effectsHandle);
        assertNotEquals(SoundEngine.NO_HANDLE, unmaskedHandle);

        assertEquals(0.0f,
                engine.effectiveGain(voiceOf(effectsHandle)), 0.001f);
        assertEquals(1.0f,
                engine.effectiveGain(voiceOf(unmaskedHandle)), 0.001f);

        engine.stopAll();
    }

    @Test
    void higherPriorityVoiceWinsOverLouderVoicesWhenAudibleSlotsAreFull() {
        engine.setThrottleEnabled(false);
        SoundEventGroup sampleGroup = group(24);
        SoundEventGroup loud = new SoundEventGroup(127, 127, 0, 0, 0, 0,
                0, 0, 0, 0, 100, 24, sampleGroup.getSamples(), List.of());
        SoundEventGroup quiet = new SoundEventGroup(1, 1, 0, 0, 0, 0,
                0, 0, 0, 0, 100, 24, sampleGroup.getSamples(), List.of());
        SoundCategory lowPriority = new SoundCategory("LOW", 0b11, Map.of(EVENT,
                new SoundEvent(EVENT, 1, EnumSet.noneOf(SoundEventFlag.class), List.of(loud))));
        SoundCategory highPriority = new SoundCategory("HIGH", 0b11, Map.of(EVENT,
                new SoundEvent(EVENT, 2, EnumSet.noneOf(SoundEventFlag.class), List.of(quiet))));
        for (int i = 0; i < SoundEngine.MAX_AUDIBLE_VOICES; i++) {
            assertNotEquals(SoundEngine.NO_HANDLE, engine.play(lowPriority, EVENT));
        }
        int handle = engine.play(highPriority, EVENT);
        assertNotEquals(SoundEngine.NO_HANDLE, handle);
        engine.tick();

        assertEquals(SoundEngine.MAX_AUDIBLE_VOICES, backends.size());
        assertTrue(voiceOf(handle).isRealised(), "Event priority must outweigh clip volume");
    }

    @Test
    void standaloneLoopEachLoopsTheClipUntilStopped() {
        category = categoryWithFlags(0x08);
        int handle = engine.play(category, EVENT);
        engine.tick();

        RecordingBackend backend = backends.get(0);
        assertTrue(backend.spec.looping());
        assertFalse(backend.spec.streamed(), "Looping MP2 clips must be buffered so OpenAL can repeat them");
        backend.playbackTime = Float.MAX_VALUE;
        engine.tick();
        assertTrue(engine.isPlaying(handle));
        assertEquals(1, backends.size());

        engine.stop(handle);
        engine.tick();
        assertEquals(AudioBackend.Status.STOPPED, backend.getStatus());
        assertEquals(0, engine.getActiveVoiceCount());
    }

    @ParameterizedTest
    @CsvSource({"0x00, false", "0x06, false", "0x04, true", "0x08, true", "0x16, false", "0x1E, true"})
    void onlyPersistentEventsWaitForTheListener(String mask, boolean persistent) {
        category = categoryWithFlags(Integer.decode(mask));
        int handle = engine.play(category, EVENT, distant());
        assertEquals(persistent, handle != SoundEngine.NO_HANDLE);
        engine.tick();
        assertEquals(0, backends.size());

        engine.setListener(distant());
        engine.tick();
        assertEquals(persistent ? 1 : 0, backends.size());
        engine.stop(handle);
        engine.tick();
        assertEquals(0, engine.getActiveVoiceCount());
    }

    @ParameterizedTest
    @CsvSource({"0x00, false", "0x06, false", "0x04, true", "0x08, true", "0x16, false", "0x1E, true"})
    void onlyPersistentPendingEventsSurviveExpiry(String mask, boolean persistent) throws Exception {
        category = categoryWithFlags(Integer.decode(mask));
        int handle = engine.play(category, EVENT);
        SoundVoice voice = voiceOf(handle);
        // Exercise expiry deterministically, without sleeping or changing playback timing.
        var reap = SoundEngine.class.getDeclaredMethod("dropStalePending", long.class);
        reap.setAccessible(true);
        reap.invoke(engine, voice.getStartTime() + 501);
        assertEquals(persistent, engine.isPlaying(handle));
        assertEquals(persistent ? 1 : 0, engine.getActiveVoiceCount());
        engine.stop(handle);
        engine.tick();
        assertEquals(0, backends.size(), "stopped pending voices must never create a backend");
        assertEquals(0, engine.getActiveVoiceCount());
    }

    @ParameterizedTest
    @CsvSource({"0x05", "0x07", "0x09", "0x1F"})
    void deferredEventsStillRequireInitialEligibility(String mask) {
        category = categoryWithFlags(Integer.decode(mask));
        assertEquals(SoundEngine.NO_HANDLE, engine.play(category, EVENT, distant()));
        engine.tick();
        assertEquals(0, engine.getActiveVoiceCount());
        assertEquals(0, backends.size());
    }

    @Test
    void stoppedPersistentPendingVoicesReleaseTheirSlots() {
        category = categoryWithFlags(0x1E);
        engine.setThrottleEnabled(false);
        for (int i = 0; i < SoundEngine.MAX_VOICES * 2; i++) {
            int handle = engine.play(category, EVENT, distant());
            assertNotEquals(SoundEngine.NO_HANDLE, handle);
            engine.stop(handle);
            engine.tick();
        }
        assertEquals(0, engine.getActiveVoiceCount());
        engine.setListener(distant());
        engine.tick();
        assertEquals(0, backends.size());
    }

    @Test
    void ordinaryRepeaterUsesBaseGapAndStopsRepeatingForZeroDelay() {
        SoundEventGroup initial = group(24);
        SoundEventGroup delayed = new SoundEventGroup(100, 100, 0, 0, 40, 40,
                0, 0, 0, 0, 100, 24, initial.getSamples(), List.of());
        category = new SoundCategory("TEST", 0b11, Map.of(EVENT,
                new SoundEvent(EVENT, 100, EnumSet.of(SoundEventFlag.REPEATING), List.of(delayed))));
        int handle = engine.play(category, EVENT);
        long before = System.nanoTime() / 1_000_000L;
        engine.tick();
        long after = System.nanoTime() / 1_000_000L;
        SoundVoice voice = voiceOf(handle);
        assertEquals(40, voice.getChainDelay());
        assertTrue(voice.getChainNextAt() >= before + 290);
        assertTrue(voice.getChainNextAt() <= after + 290);
        voice.setChainNextAt(0);
        voice.setChainDelay(0);
        engine.tick();
        assertEquals(1, backends.size());
        backends.get(0).stop();
        engine.tick();
        assertFalse(engine.isPlaying(handle));
    }

    private static SoundCategory categoryWithFlags(int mask) {
        EnumSet<SoundEventFlag> flags = EnumSet.noneOf(SoundEventFlag.class);
        for (SoundEventFlag flag : SoundEventFlag.values()) {
            if ((mask & flag.getFlagValue()) != 0) {
                flags.add(flag);
            }
        }
        return new SoundCategory("TEST", 0b11, Map.of(EVENT,
                new SoundEvent(EVENT, 100, flags, List.of(group(24)))));
    }

    private static Point distant() {
        return new Point(TEST_RANGE_TILES + 10, 0);
    }

    private SoundVoice voiceOf(int handle) {
        SoundVoice voice = engine.getVoice(handle);
        if (voice == null) {
            throw new AssertionError("no voice for handle " + handle);
        }
        return voice;
    }

    private static SoundCategory category() {
        return category(24.0f);
    }

    private static SoundCategory category(float maximum) {
        Map<Integer, SoundEvent> events = new HashMap<>();
        events.put(EVENT, new SoundEvent(EVENT, 100, EnumSet.noneOf(SoundEventFlag.class), List.of(group(maximum))));
        events.put(LOOP_EVENT, new SoundEvent(LOOP_EVENT, 100, EnumSet.of(SoundEventFlag.REPEATING, SoundEventFlag.LOOP_EACH), List.of(group(maximum))));
        events.put(DEFERRED_EVENT, new SoundEvent(DEFERRED_EVENT, 100, EnumSet.of(SoundEventFlag.DEFERRED), List.of(group(maximum))));
        // channel 0 is the master channel, channel 1 the music channel
        return new SoundCategory("TEST", 0b11, events);
    }

    private static SoundEventGroup group(float maximum) {
        SoundArchive archive = new SoundArchive("Global" + File.separator + "Test", EnumSet.of(BankFlag.RESIDENT), null,
                List.of("clip1.mp2"));
        SoundSample sample = new SoundSample(1, 100, 1000, 0, archive);
        return new SoundEventGroup(100, 100, 0, 0, 0, 0, 0, 0, 0, 0, 100, maximum, List.of(sample), List.of());
    }

    /**
     * Backend that records what the engine asked it to do.
     */
    private static final class RecordingBackend implements AudioBackend {

        private final AudioSpec spec;
        private Status status = Status.STOPPED;
        private float gain;
        private float x;
        private boolean played;
        private float playbackTime = 0.0f;

        RecordingBackend(AudioSpec spec) {
            this.spec = spec;
        }

        @Override
        public Status getStatus() {
            return status;
        }

        @Override
        public void play() {
            played = true;
            status = Status.PLAYING;
        }

        @Override
        public void pause() {
            status = Status.PAUSED;
        }

        @Override
        public void stop() {
            status = Status.STOPPED;
        }

        @Override
        public void setGain(float gain) {
            this.gain = gain;
        }

        @Override
        public void setPosition(float x, float y, float z) {
            this.x = x;
        }

        @Override
        public void setPitch(float pitch) {
        }

        @Override
        public void setLooping(boolean looping) {
        }

        @Override
        public void setTimeOffset(float seconds) {
        }

        @Override
        public float getPlaybackTime() {
            return playbackTime;
        }

        @Override
        public float getDuration() {
            return spec.streamed() ? Float.MAX_VALUE : 1.0f;
        }
    }
}