package toniarts.openkeeper.view;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.HauledBy;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.sound.AudioBackend;
import toniarts.openkeeper.game.sound.AudioSpec;
import toniarts.openkeeper.game.sound.SoundArchive;
import toniarts.openkeeper.game.sound.SoundCategory;
import toniarts.openkeeper.game.sound.SoundEngine;
import toniarts.openkeeper.game.sound.SoundEvent;
import toniarts.openkeeper.game.sound.SoundEventFlag;
import toniarts.openkeeper.game.sound.SoundEventGroup;
import toniarts.openkeeper.game.sound.SoundSample;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.tools.convert.map.Creature.AnimationType;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.*;

class CorpseFliesSoundStateTest {
    private final DefaultEntityData server = new DefaultEntityData();
    private final List<Backend> backends = new ArrayList<>();
    private final SoundEngine engine = new SoundEngine(spec -> {
        Backend backend = new Backend(spec);
        backends.add(backend);
        return backend;
    });
    private final AtomicInteger categoryRequests = new AtomicInteger();
    private SoundEngine currentEngine = engine;
    private SoundCategory sounds;
    private EntityId corpse;
    private CorpseFliesSoundState state;
    private boolean visible = true;

    @BeforeEach
    void start() throws Exception {
        sounds = category(Set.of(SoundEventFlag.REPEATING, SoundEventFlag.LOOP_EACH));
        engine.setThrottleEnabled(false);
        engine.setListener(new Point(3, 4));
        state = new CorpseFliesSoundState(new ClientEntityData(server), 0.25f, () -> currentEngine, () -> {
            categoryRequests.incrementAndGet();
            return sounds;
        }, tile -> visible);
        corpse = corpseAt(3, 4);
    }

    @AfterEach
    void close() {
        if (state != null) state.cleanup();
        engine.stopAll();
        server.close();
    }

    @Test
    void overheadViewIsSilentAndPossessionStartsOnePositionalLoop() {
        update(0);
        assertTrue(backends.isEmpty());
        assertEquals(0, categoryRequests.get());
        state.setPossessed(true);
        update(0.25f);
        Backend first = backends.getFirst();
        assertEquals("Sounds/Global/Synthetic/flies.wav", first.spec.assetPath());
        assertTrue(first.spec.positional());
        assertTrue(first.spec.looping());
        assertEquals(3, first.spec.x());
        assertEquals(4, first.spec.z());
        for (int i = 0; i < 20; i++) update(0.25f);
        assertEquals(1, backends.size());
        assertEquals(1, engine.getActiveVoiceCount());
        assertEquals(1, categoryRequests.get());
    }

    @Test
    void leavingPossessionStopsWithoutAnotherWorldUpdateAndReturningStartsOnlyOneNewVoice() {
        possess();
        state.setPossessed(false);
        engine.tick();
        assertEquals(AudioBackend.Status.STOPPED, backends.getFirst().status);
        update(1);
        assertEquals(1, backends.size());
        state.setPossessed(true);
        update(0.25f);
        state.setPossessed(true);
        update(0.25f);
        assertEquals(2, backends.size());
        assertEquals(1, engine.getActiveVoiceCount());
    }

    @Test
    void haulingAndDecayTimerRefreshMoveTheExistingVoiceWithTheCorpse() {
        possess();
        Backend first = backends.getFirst();
        server.setComponent(corpse, new HauledBy(server.createEntity()));
        server.setComponent(corpse, new Death(20));
        server.setComponent(corpse, new Position(0, new Vector3f(5, 1, 6)));
        update(0.25f);
        assertEquals(5, first.x);
        assertEquals(6, first.z);
        assertEquals(1, backends.size());
        assertEquals(1, categoryRequests.get());
    }

    @Test
    void storingAnExistingBodyDoesNotInventADifferentSoundOrRestartItsVoice() {
        possess();
        server.setComponent(corpse, new Stored(server.createEntity(), ObjectType.CORPSE));
        update(0.25f);
        assertEquals(1, backends.size());
        assertEquals(AudioBackend.Status.PLAYING, backends.getFirst().status);
        server.removeEntity(corpse);
        update(0.25f);
        assertEquals(0, engine.getActiveVoiceCount());
    }

    @Test
    void livingCreaturesUnconsciousCreaturesAndDeadObjectsStaySilent() {
        server.removeEntity(corpse);
        EntityId live = server.createEntity();
        server.setComponents(live, position(), view());
        EntityId unconscious = server.createEntity();
        server.setComponents(unconscious, position(), view(), new Unconscious(0));
        EntityId object = server.createEntity();
        server.setComponents(object, position(), new Death(0));
        possess();
        assertTrue(backends.isEmpty());
        assertEquals(0, categoryRequests.get());
    }

    @Test
    void heldCorpsesAreSilentUntilTheyReturnToTheWorld() {
        server.setComponent(corpse, new InHand());
        possess();
        assertTrue(backends.isEmpty());
        server.removeComponent(corpse, InHand.class);
        update(0.25f);
        assertEquals(1, backends.size());
        server.setComponent(corpse, new InHand());
        update(0.25f);
        assertEquals(AudioBackend.Status.STOPPED, backends.getFirst().status);
    }

    @Test
    void fogAndPositionLossStopWithoutPlayingDispersalAndCanResume() {
        possess();
        visible = false;
        update(0.25f);
        assertEquals(AudioBackend.Status.STOPPED, backends.getFirst().status);
        update(1);
        assertEquals(1, backends.size());
        visible = true;
        update(0.25f);
        assertEquals(2, backends.size());
        server.removeComponent(corpse, Position.class);
        update(0.25f);
        assertEquals(AudioBackend.Status.STOPPED, backends.getLast().status);
        server.setComponent(corpse, position());
        update(0.25f);
        assertEquals(3, backends.size());
    }

    @Test
    void removalAndRevivalReleaseOnlyTheAffectedCorpseVoice() {
        EntityId second = corpseAt(4, 4);
        possess();
        assertEquals(2, backends.size());
        server.removeEntity(corpse);
        update(0.25f);
        assertEquals(1, engine.getActiveVoiceCount());
        assertEquals(2, backends.size());
        server.removeComponent(second, Death.class);
        update(0.25f);
        assertEquals(0, engine.getActiveVoiceCount());
        assertTrue(backends.stream().allMatch(backend -> backend.status == AudioBackend.Status.STOPPED));
    }

    @Test
    void disabledStateAndCleanupStopVoicesWithoutDispersal() {
        possess();
        state.setEnabled(false);
        update(0.25f);
        assertEquals(AudioBackend.Status.STOPPED, backends.getFirst().status);
        assertEquals(1, backends.size());
        state.setEnabled(true);
        update(0.25f);
        assertEquals(2, backends.size());
        state.cleanup();
        engine.tick();
        assertEquals(AudioBackend.Status.STOPPED, backends.getLast().status);
        state = null;
        assertEquals(0, engine.getActiveVoiceCount());
    }

    @Test
    void missingCategoryAndRecordingRetryAtMostOncePerGameTick() throws Exception {
        sounds = null;
        possess();
        for (int i = 0; i < 10; i++) update(0.01f);
        assertEquals(1, categoryRequests.get());
        sounds = emptyCategory();
        update(0.25f);
        assertEquals(2, categoryRequests.get());
        for (int i = 0; i < 10; i++) update(0.01f);
        assertEquals(2, categoryRequests.get());
        assertTrue(backends.isEmpty());
        sounds = category(Set.of(SoundEventFlag.REPEATING, SoundEventFlag.LOOP_EACH));
        update(0.25f);
        assertEquals(1, backends.size());
    }

    @Test
    void audioEngineRemovalStopsTheOldVoiceAndRecoveryCanRestartIt() {
        possess();
        currentEngine = null;
        update(0.25f);
        assertEquals(AudioBackend.Status.STOPPED, backends.getFirst().status);
        currentEngine = engine;
        update(0.25f);
        assertEquals(2, backends.size());
    }

    @Test
    void authoredOneShotMetadataIsRespectedAndFinishedVoicesCanBeRequestedAgain() throws Exception {
        sounds = category(Set.of());
        possess();
        assertFalse(backends.getFirst().spec.looping());
        engine.stopAll();
        update(0.25f);
        assertEquals(2, backends.size());
        assertEquals(1, engine.getActiveVoiceCount());
    }

    private void possess() {
        state.setPossessed(true);
        update(0);
    }

    private void update(float tpf) {
        state.update(tpf);
        engine.tick();
    }

    private EntityId corpseAt(int x, int z) {
        EntityId id = server.createEntity();
        server.setComponents(id, new Position(0, new Vector3f(x, 1, z)), view(), new Death(0));
        return id;
    }

    private static Position position() {
        return new Position(0, new Vector3f(3, 1, 4));
    }

    private static CreatureViewState view() {
        return new CreatureViewState((short) 1, 0, AnimationType.DEATH_POSE);
    }

    private static SoundCategory emptyCategory() throws Exception {
        var constructor = SoundCategory.class.getDeclaredConstructor(String.class, int.class, Map.class);
        constructor.setAccessible(true);
        return constructor.newInstance("SYNTHETIC_SILENT", 1, Map.of());
    }

    private static SoundCategory category(Set<SoundEventFlag> flags) throws Exception {
        SoundArchive archive = new SoundArchive("Global/Synthetic", Set.of(), null, List.of("flies.wav"));
        SoundSample sample = new SoundSample(1, 100, 1000, 0, archive);
        SoundEventGroup group = new SoundEventGroup(100, 100, 0, 0, 0, 0, 0, 0, 0, 0, 100, 20,
                List.of(sample), List.of());
        SoundEvent event = new SoundEvent(ThingSounds.CORPSE_FLIES, 150, flags, List.of(group));
        var constructor = SoundCategory.class.getDeclaredConstructor(String.class, int.class, Map.class);
        constructor.setAccessible(true);
        return constructor.newInstance("SYNTHETIC_FLIES", 1, Map.of(ThingSounds.CORPSE_FLIES, event));
    }

    private static final class Backend implements AudioBackend {
        final AudioSpec spec;
        Status status = Status.STOPPED;
        float x;
        float z;
        Backend(AudioSpec spec) { this.spec = spec; }
        @Override public Status getStatus() { return status; }
        @Override public void play() { status = Status.PLAYING; }
        @Override public void pause() { status = Status.PAUSED; }
        @Override public void stop() { status = Status.STOPPED; }
        @Override public void setGain(float gain) { }
        @Override public void setPitch(float pitch) { }
        @Override public void setLooping(boolean looping) { }
        @Override public void setTimeOffset(float seconds) { }
        @Override public float getPlaybackTime() { return 0; }
        @Override public float getDuration() { return 1; }
        @Override public void setPosition(float x, float y, float z) { this.x = x; this.z = z; }
    }
}
