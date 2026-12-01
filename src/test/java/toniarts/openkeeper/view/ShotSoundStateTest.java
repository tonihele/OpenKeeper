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
import toniarts.openkeeper.game.component.ShotViewState;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.sound.AudioBackend;
import toniarts.openkeeper.game.sound.AudioSpec;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.game.sound.SoundEventFlag;
import toniarts.openkeeper.game.sound.SoundArchive;
import toniarts.openkeeper.game.sound.SoundCategory;
import toniarts.openkeeper.game.sound.SoundEngine;
import toniarts.openkeeper.game.sound.SoundEvent;
import toniarts.openkeeper.game.sound.SoundEventGroup;
import toniarts.openkeeper.game.sound.SoundSample;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.*;

class ShotSoundStateTest {
    private final DefaultEntityData server = new DefaultEntityData();
    private final List<Backend> backends = new ArrayList<>();
    private final SoundEngine engine = new SoundEngine(spec -> {
        Backend backend = new Backend(spec);
        backends.add(backend);
        return backend;
    });
    private final AtomicInteger categoryRequests = new AtomicInteger();
    private EntityId projectile;
    private ShotSoundState state;
    private boolean visible = true;

    @BeforeEach
    void start() throws Exception {
        SoundCategory sounds = category();
        engine.setThrottleEnabled(false);
        engine.setListener(new Point(3, 4));
        state = new ShotSoundState(new ClientEntityData(server), 0.25f, () -> engine, id -> {
            assertEquals((short) 1, id.shortValue());
            categoryRequests.incrementAndGet();
            return sounds;
        }, tile -> visible);
        projectile = server.createEntity();
        server.setComponents(projectile, new Position(0, new Vector3f(3, 1, 4)),
                new ShotViewState((short) 1, new Vector3f(1, 0, 0)));
    }

    @AfterEach
    void close() {
        if (state != null) {
            state.cleanup();
        }
        engine.stopAll();
        server.close();
    }

    @Test
    void flightVoiceStartsOnceAndFollowsItsOwnProjectile() {
        update(0);
        Backend first = backends.getFirst();
        assertEquals("Sounds/Global/Synthetic/flight.wav", first.spec.assetPath());
        assertTrue(first.spec.positional());
        assertFalse(first.spec.looping(), "Preserve the current engine interpretation of the authored flags");
        assertEquals(3, first.spec.x());
        assertEquals(4, first.spec.z());
        for (int i = 0; i < 20; i++) {
            update(0.01f);
        }
        assertEquals(1, backends.size());
        server.setComponent(projectile, new Position(0, new Vector3f(5, 1, 6)));
        update(0.01f);
        assertEquals(5, first.x);
        assertEquals(6, first.z);
        assertEquals(1, categoryRequests.get());
    }

    @Test
    void removingTheProjectileStopsItsVoice() {
        update(0);
        server.removeEntity(projectile);
        update(0.25f);
        assertEquals(AudioBackend.Status.STOPPED, backends.getFirst().status);
        update(1);
        assertEquals(1, backends.size());
    }

    @Test
    void losingPositionOrViewStateStopsPlayback() {
        update(0);
        server.removeComponent(projectile, Position.class);
        update(0.25f);
        assertEquals(AudioBackend.Status.STOPPED, backends.getFirst().status);
        server.setComponent(projectile, new Position(0, new Vector3f(3, 1, 4)));
        update(0.25f);
        assertEquals(2, backends.size());
        server.removeComponent(projectile, ShotViewState.class);
        update(0.25f);
        assertEquals(AudioBackend.Status.STOPPED, backends.getLast().status);
    }

    @Test
    void fogStopsTheVoiceAndRevealingAnExistingShotCanResumeIt() {
        visible = false;
        update(0);
        assertTrue(backends.isEmpty());
        visible = true;
        update(0.25f);
        assertEquals(1, backends.size());
        visible = false;
        update(0.25f);
        assertEquals(AudioBackend.Status.STOPPED, backends.getFirst().status);
        visible = true;
        update(0.25f);
        assertEquals(2, backends.size());
    }

    @Test
    void concurrentShotsOwnIndependentVoices() {
        EntityId other = server.createEntity();
        server.setComponents(other, new Position(0, new Vector3f(4, 1, 4)), new ShotViewState((short) 1));
        update(0);
        assertEquals(2, backends.size());
        server.removeEntity(projectile);
        update(0.25f);
        assertEquals(1, engine.getActiveVoiceCount());
        assertEquals(1, backends.stream().filter(b -> b.status == AudioBackend.Status.PLAYING).count());
    }

    @Test
    void disableAndCleanupStopVoices() {
        update(0);
        state.setEnabled(false);
        engine.tick();
        assertEquals(AudioBackend.Status.STOPPED, backends.getFirst().status);
        state.setEnabled(true);
        update(0.25f);
        assertEquals(2, backends.size());
        state.cleanup();
        state = null;
        engine.tick();
        assertEquals(AudioBackend.Status.STOPPED, backends.getLast().status);
    }

    @Test
    void missingCategoriesAndEventsStaySilentWithoutPerFrameRetries() throws Exception {
        state.cleanup();
        var constructor = SoundCategory.class.getDeclaredConstructor(String.class, int.class, Map.class);
        constructor.setAccessible(true);
        SoundCategory empty = constructor.newInstance("SYNTHETIC_EMPTY", 1, Map.of());
        state = new ShotSoundState(new ClientEntityData(server), 0.25f, () -> engine, id -> {
            categoryRequests.incrementAndGet();
            return empty;
        }, tile -> true);
        update(0);
        for (int i = 0; i < 10; i++) {
            update(0.01f);
        }
        assertEquals(1, categoryRequests.get());
        assertTrue(backends.isEmpty());
        state.cleanup();
        state = new ShotSoundState(new ClientEntityData(server), 0.25f, () -> engine, id -> null, tile -> true);
        update(1);
        assertTrue(backends.isEmpty());
    }

    @Test
    void completedClipsCanRestartWhileTheShotStillExists() {
        update(0);
        backends.getFirst().status = AudioBackend.Status.STOPPED;
        engine.tick();
        update(0.1f);
        assertEquals(1, backends.size());
        update(0.15f);
        assertEquals(2, backends.size());
        assertEquals(1, engine.getActiveVoiceCount());
    }

    @Test
    void pausedEngineDoesNotAdmitNewFlightVoices() {
        engine.setPaused(true);
        update(0);
        assertTrue(backends.isEmpty());
        engine.setPaused(false);
        update(0.25f);
        assertEquals(1, backends.size());
    }

    private void update(float tpf) {
        state.update(tpf);
        engine.tick();
    }

    private static SoundCategory category() throws Exception {
        SoundArchive archive = new SoundArchive("Global/Synthetic", Set.of(), null, List.of("flight.wav"));
        SoundSample sample = new SoundSample(1, 100, 1000, 0, archive);
        SoundEventGroup group = new SoundEventGroup(100, 100, 0, 0, 0, 0, 0, 0, 0, 0, 100, 20,
                List.of(sample), List.of());
        int eventId = ThingSounds.SHOT_LOOP;
        SoundEvent event = new SoundEvent(eventId, 150, Set.of(SoundEventFlag.LOOP_EACH), List.of(group));
        var constructor = SoundCategory.class.getDeclaredConstructor(String.class, int.class, Map.class);
        constructor.setAccessible(true);
        return constructor.newInstance("SYNTHETIC_SHOT", 1, Map.of(eventId, event));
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
        @Override public void setLooping(boolean looping) { assertFalse(looping); }
        @Override public void setTimeOffset(float seconds) { }
        @Override public float getPlaybackTime() { return 0; }
        @Override public float getDuration() { return 1; }
        @Override public void setPosition(float x, float y, float z) { this.x = x; this.z = z; }
    }
}
