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
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.OnFire;
import toniarts.openkeeper.game.component.Position;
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

class BurningSoundStateTest {
    private final DefaultEntityData server = new DefaultEntityData();
    private final List<Backend> backends = new ArrayList<>();
    private final SoundEngine engine = new SoundEngine(spec -> {
        Backend backend = new Backend(spec);
        backends.add(backend);
        return backend;
    });
    private final AtomicInteger categoryRequests = new AtomicInteger();
    private EntityId creature;
    private BurningSoundState state;
    private boolean visible = true;

    @BeforeEach
    void start() throws Exception {
        SoundCategory sounds = category();
        engine.setThrottleEnabled(false);
        engine.setListener(new Point(3, 4));
        state = new BurningSoundState(new ClientEntityData(server), 0.25f, () -> engine, id -> {
            assertEquals((short) 1, id.shortValue());
            categoryRequests.incrementAndGet();
            return sounds;
        }, tile -> visible);
        creature = server.createEntity();
        server.setComponents(creature, new Position(0, new Vector3f(3, 1, 4)),
                new CreatureViewState((short) 1, 0, AnimationType.WALK), new OnFire(10));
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
    void fireFollowsTheCreatureWithoutLayeringWhenItsDurationIsRefreshed() {
        update(0);
        Backend first = backends.getFirst();
        assertEquals("Sounds/Global/Synthetic/fire.wav", first.spec.assetPath());
        assertTrue(first.spec.positional());
        assertFalse(first.spec.looping());
        assertEquals(3, first.spec.x());
        assertEquals(4, first.spec.z());
        server.setComponent(creature, new OnFire(20));
        for (int i = 0; i < 20; i++) {
            update(0.25f);
        }
        assertEquals(1, backends.size());
        server.setComponent(creature, new Position(0, new Vector3f(5, 1, 6)));
        update(0.01f);
        assertEquals(5, first.x);
        assertEquals(6, first.z);
        assertEquals(1, categoryRequests.get());
    }

    @Test
    void extinguishingStopsAndRelightingStartsANewVoice() {
        update(0);
        server.removeComponent(creature, OnFire.class);
        update(0.25f);
        assertEquals(AudioBackend.Status.STOPPED, backends.getFirst().status);
        update(1);
        assertEquals(1, backends.size());
        server.setComponent(creature, new OnFire(30));
        update(0.25f);
        assertEquals(2, backends.size());
    }

    @Test
    void pickupAndDeathStopWithoutStartingCorpseAudio() {
        update(0);
        server.setComponent(creature, new InHand());
        update(0.25f);
        assertEquals(AudioBackend.Status.STOPPED, backends.getFirst().status);
        update(1);
        assertEquals(1, backends.size());
        server.removeComponent(creature, InHand.class);
        update(0.25f);
        assertEquals(2, backends.size());
        server.setComponent(creature, new Death());
        update(0.25f);
        assertEquals(AudioBackend.Status.STOPPED, backends.getLast().status);
        update(1);
        assertEquals(2, backends.size());
    }

    @Test
    void fogHidesTheSoundAndVisibilityCanRestoreIt() {
        update(0);
        visible = false;
        update(0.25f);
        assertEquals(AudioBackend.Status.STOPPED, backends.getFirst().status);
        update(1);
        assertEquals(1, backends.size());
        visible = true;
        update(0.25f);
        assertEquals(2, backends.size());
    }

    @Test
    void removedPositionAndEntityDoNotLeaveVoicesBehind() {
        update(0);
        server.removeComponent(creature, Position.class);
        update(0.25f);
        assertEquals(AudioBackend.Status.STOPPED, backends.getFirst().status);
        server.setComponent(creature, new Position(0, new Vector3f(3, 1, 4)));
        update(0.25f);
        assertEquals(2, backends.size());
        server.removeEntity(creature);
        update(0.25f);
        assertEquals(AudioBackend.Status.STOPPED, backends.getLast().status);
    }

    @Test
    void independentCreaturesHaveIndependentVoices() {
        EntityId second = server.createEntity();
        server.setComponents(second, new Position(0, new Vector3f(4, 1, 4)),
                new CreatureViewState((short) 1, 0, AnimationType.WALK), new OnFire(10));
        update(0);
        assertEquals(2, backends.size());
        server.removeComponent(creature, OnFire.class);
        update(0.25f);
        assertEquals(1, backends.stream().filter(b -> b.status == AudioBackend.Status.PLAYING).count());
        assertEquals(1, engine.getActiveVoiceCount());
    }

    @Test
    void disablingAndCleanupStopActiveVoices() {
        update(0);
        state.setEnabled(false);
        engine.tick();
        assertEquals(AudioBackend.Status.STOPPED, backends.getFirst().status);
        state.setEnabled(true);
        update(0.25f);
        assertEquals(2, backends.size());
        state.cleanup();
        engine.tick();
        assertEquals(AudioBackend.Status.STOPPED, backends.getLast().status);
        state = null;
    }

    @Test
    void missingRecordingStaysSilentAndRetriesAtMostOncePerTick() throws Exception {
        state.cleanup();
        SoundCategory empty = emptyCategory();
        state = new BurningSoundState(new ClientEntityData(server), 0.25f, () -> engine, id -> {
            categoryRequests.incrementAndGet();
            return empty;
        }, tile -> true);
        update(0);
        for (int i = 0; i < 10; i++) {
            update(0.01f);
        }
        assertEquals(1, categoryRequests.get());
        assertTrue(backends.isEmpty());
        assertEquals(0, engine.getActiveVoiceCount());
    }

    private static SoundCategory emptyCategory() throws Exception {
        var constructor = SoundCategory.class.getDeclaredConstructor(String.class, int.class, Map.class);
        constructor.setAccessible(true);
        return constructor.newInstance("SYNTHETIC_SILENT", 1, Map.of());
    }

    private void update(float tpf) {
        state.update(tpf);
        engine.tick();
    }

    private static SoundCategory category() throws Exception {
        SoundArchive archive = new SoundArchive("Global/Synthetic", Set.of(), null, List.of("fire.wav"));
        SoundSample sample = new SoundSample(1, 100, 1000, 0, archive);
        SoundEventGroup group = new SoundEventGroup(100, 100, 0, 0, 0, 0, 0, 0, 0, 0, 100, 20,
                List.of(sample), List.of());
        int eventId = ThingSounds.CREATURE_ON_FIRE;
        SoundEvent event = new SoundEvent(eventId, 150, Set.of(SoundEventFlag.SEGMENTED, SoundEventFlag.REPEATING), List.of(group));
        var constructor = SoundCategory.class.getDeclaredConstructor(String.class, int.class, Map.class);
        constructor.setAccessible(true);
        return constructor.newInstance("SYNTHETIC_CREATURE", 1, Map.of(eventId, event));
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
