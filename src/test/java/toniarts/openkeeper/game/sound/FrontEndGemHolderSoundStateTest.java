package toniarts.openkeeper.game.sound;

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
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.ClientEntityData;

import static org.junit.jupiter.api.Assertions.*;

class FrontEndGemHolderSoundStateTest {

    private final DefaultEntityData server = new DefaultEntityData();
    private final List<Backend> backends = new ArrayList<>();
    private final SoundEngine engine = new SoundEngine(spec -> {
        Backend backend = new Backend(spec);
        backends.add(backend);
        return backend;
    });
    private final AtomicInteger categoryRequests = new AtomicInteger();
    private FrontEndGemHolderSoundState state;
    private SoundEngine currentEngine = engine;
    private SoundCategory category;
    private EntityId holder;

    @BeforeEach
    void start() {
        category = category();
        engine.setThrottleEnabled(false);
        engine.setListener(new Point(3, 4));
        state = new FrontEndGemHolderSoundState(new ClientEntityData(server), 0.04f, () -> currentEngine, () -> {
            categoryRequests.incrementAndGet();
            return category;
        });
        holder = object((short) 131, true);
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
    void holderUsesItsPositionalAmbienceAndRetainsOneVoiceAcrossUpdates() {
        object((short) 132, true); // The neighbouring chain must not request the gem-holder cue.
        update(0);
        assertEquals(1, backends.size());
        Backend first = backends.getFirst();
        assertEquals("Sounds/Global/Synthetic/gem.wav", first.spec.assetPath());
        assertTrue(first.spec.positional());
        assertEquals(3, first.spec.x());
        assertEquals(4, first.spec.z());
        for (int i = 0; i < 20; i++) {
            update(0.04f);
        }
        server.setComponent(holder, new Position(0, new Vector3f(5, 0, 6)));
        update(0.04f);
        assertEquals(1, backends.size());
        assertEquals(1, categoryRequests.get());
        assertEquals(5, first.x);
        assertEquals(6, first.z);
    }

    @Test
    void leavingTheMenuStopsImmediatelyAndReturningStartsOnlyOneVoice() {
        update(0);
        state.setEnabled(false);
        engine.tick();
        assertEquals(AudioBackend.Status.STOPPED, backends.getFirst().status);
        update(1);
        assertEquals(1, backends.size());
        state.setEnabled(true);
        update(0);
        update(0.04f);
        assertEquals(2, backends.size());
        state.cleanup();
        state = null;
        engine.tick();
        assertEquals(AudioBackend.Status.STOPPED, backends.getLast().status);
        assertEquals(0, engine.getActiveVoiceCount());
    }

    @Test
    void hidingOrRemovingTheHolderStopsItsVoice() {
        update(0);
        server.setComponent(holder, view((short) 131, false));
        update(0.04f);
        assertEquals(AudioBackend.Status.STOPPED, backends.getFirst().status);
        update(1);
        assertEquals(1, backends.size());
        server.setComponent(holder, view((short) 131, true));
        update(0.04f);
        assertEquals(2, backends.size());
        server.removeEntity(holder);
        update(0.04f);
        assertEquals(AudioBackend.Status.STOPPED, backends.getLast().status);
        assertEquals(0, engine.getActiveVoiceCount());
    }

    @Test
    void missingCategoryIsRetriedAtRoomTickCadenceAndCanRecover() {
        category = null;
        update(0);
        for (int i = 0; i < 3; i++) {
            update(0.01f);
        }
        assertEquals(1, categoryRequests.get());
        assertTrue(backends.isEmpty());
        category = category();
        update(0.011f);
        assertEquals(2, categoryRequests.get());
        assertEquals(1, backends.size());
    }

    @Test
    void releasingTheSoundEngineStopsItsVoiceAndRestoringItCanResume() {
        update(0);
        currentEngine = null;
        update(0.04f);
        assertEquals(AudioBackend.Status.STOPPED, backends.getFirst().status);
        currentEngine = engine;
        update(0);
        assertEquals(2, backends.size());
    }

    @Test
    void aFinishedVoiceCanBeRequestedAgainAtTheNextRoomTick() {
        category = category(Set.of());
        update(0);
        backends.getFirst().status = AudioBackend.Status.STOPPED;
        engine.tick();
        update(0.01f);
        assertEquals(1, backends.size());
        update(0.031f);
        assertEquals(2, backends.size());
        assertEquals(1, engine.getActiveVoiceCount());
    }

    private void update(float tpf) {
        state.update(tpf);
        engine.tick();
    }

    private EntityId object(short id, boolean visible) {
        EntityId entity = server.createEntity();
        server.setComponents(entity, view(id, visible), new Position(0, new Vector3f(3, 0, 4)));
        return entity;
    }

    private static ObjectViewState view(short id, boolean visible) {
        return new ObjectViewState(id, GameObject.State.NONE, null, visible);
    }

    private static SoundCategory category() {
        return category(Set.of(SoundEventFlag.SEGMENTED, SoundEventFlag.REPEATING));
    }

    private static SoundCategory category(Set<SoundEventFlag> flags) {
        SoundArchive archive = new SoundArchive("Global/Synthetic", Set.of(), null, List.of("gem.wav"));
        SoundSample sample = new SoundSample(1, 100, 1000, 0, archive);
        SoundEventGroup group = new SoundEventGroup(100, 100, 0, 0, 0, 0, 0, 0, 0, 0, 100, 20,
                List.of(sample), List.of());
        SoundEvent event = new SoundEvent(ThingSounds.AMBIENT_BED, 150, flags, List.of(group));
        return new SoundCategory("SYNTHETIC_GEM_HOLDER", 1, Map.of(ThingSounds.AMBIENT_BED, event));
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
