package toniarts.openkeeper.game.sound;

import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.DungeonHeart;
import toniarts.openkeeper.game.component.RoomComponent;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.*;
import static toniarts.openkeeper.game.sound.ThingSounds.ROOM_CASINO_DISCO_MUSIC;
import static toniarts.openkeeper.game.sound.ThingSounds.ROOM_CASINO_DISCO_OVER;

class HeartDiscoTest {

    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 12, 0, 58);
    private static final Point CENTRE = new Point(5, 6);
    private final DefaultEntityData data = new DefaultEntityData();
    private final SoundEngine engine = new SoundEngine(spec -> null);
    private final HeartDisco disco = new HeartDisco(data, HeartDiscoTest::casino);

    HeartDiscoTest() {
        engine.setThrottleEnabled(false);
        engine.setListener(CENTRE);
    }

    @AfterEach
    void close() {
        disco.cleanup(engine);
        data.close();
    }

    @Test
    void saturdayWindowSharesOneTrackAndStopsOnceWithinEarshot() {
        heart(CENTRE);
        heart(new Point(100, 100));
        disco.update(engine, START.minusDays(1));
        disco.update(engine, START.plusDays(1));
        disco.update(engine, START.minusNanos(1));
        assertEquals(0, engine.getActiveVoiceCount());

        disco.update(engine, START);
        disco.update(engine, START.plusMinutes(2).minusNanos(1));
        assertTrue(disco.isPlaying(engine));
        assertEquals(Map.of(ROOM_CASINO_DISCO_MUSIC, 1), engine.getEventPlayCounts());

        disco.update(engine, START.plusMinutes(2));
        disco.update(engine, START.plusMinutes(3));
        assertFalse(disco.isPlaying(engine));
        assertEquals(1, engine.getEventPlayCounts().get(ROOM_CASINO_DISCO_OVER));
    }

    @Test
    void loadingMidWindowTracksOnlyLiveHeartsAndRemovalIsSilent() {
        data.setComponent(data.createEntity(), new RoomComponent((short) 1, false, CENTRE));
        disco.update(engine, START.plusSeconds(10));
        assertFalse(disco.isPlaying(engine));
        EntityId first = heart(CENTRE);
        EntityId second = heart(new Point(100, 100));
        disco.update(engine, START.plusSeconds(20));
        assertTrue(disco.isPlaying(engine));
        data.setComponent(first, new RoomComponent((short) 1, true, CENTRE));
        disco.update(engine, START.plusSeconds(30));
        assertTrue(disco.isPlaying(engine));
        data.removeEntity(second);
        disco.update(engine, START.plusSeconds(40));
        assertFalse(disco.isPlaying(engine));
        assertFalse(engine.getEventPlayCounts().containsKey(ROOM_CASINO_DISCO_OVER));
    }

    @Test
    void rejectedPlaybackRetriesAndCleanupStopsWithoutNeedleSound() {
        heart(CENTRE);
        engine.setPaused(true);
        disco.update(engine, START);
        assertFalse(disco.isPlaying(engine));
        engine.setPaused(false);
        disco.update(engine, START.plusSeconds(1));
        assertTrue(disco.isPlaying(engine));
        disco.cleanup(engine);
        assertFalse(disco.isPlaying(engine));
        assertFalse(engine.getEventPlayCounts().containsKey(ROOM_CASINO_DISCO_OVER));
    }

    private EntityId heart(Point centre) {
        EntityId id = data.createEntity();
        data.setComponents(id, new DungeonHeart(), new RoomComponent((short) 1, false, centre));
        return id;
    }

    private static SoundCategory casino() {
        SoundArchive archive = new SoundArchive("Global/Synthetic", Set.of(), null, List.of("test.wav"));
        SoundSample sample = new SoundSample(1, 100, 1000, 0, archive);
        SoundEventGroup group = new SoundEventGroup(100, 100, 0, 0, 0, 0, 0, 0, 0, 0, 100, 20,
                List.of(sample), List.of());
        SoundEvent music = new SoundEvent(ROOM_CASINO_DISCO_MUSIC, 150, Set.of(), List.of(group));
        SoundEvent stop = new SoundEvent(ROOM_CASINO_DISCO_OVER, 150, Set.of(), List.of(group));
        return new SoundCategory("ROOM_CASINO", 1, Map.of(music.getId(), music, stop.getId(), stop));
    }
}
