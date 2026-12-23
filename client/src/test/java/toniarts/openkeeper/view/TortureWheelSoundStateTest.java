package toniarts.openkeeper.view;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.base.DefaultEntityData;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.sound.AudioBackend.Status;
import toniarts.openkeeper.game.sound.SilentAudioBackend;
import toniarts.openkeeper.game.sound.SoundArchive;
import toniarts.openkeeper.game.sound.SoundCategory;
import toniarts.openkeeper.game.sound.SoundEngine;
import toniarts.openkeeper.game.sound.SoundEvent;
import toniarts.openkeeper.game.sound.SoundEventGroup;
import toniarts.openkeeper.game.sound.SoundSample;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.*;

class TortureWheelSoundStateTest {

    private final DefaultEntityData server = new DefaultEntityData();
    private final List<SilentAudioBackend> clips = new ArrayList<>();
    private final SoundEngine engine = new SoundEngine(spec -> {
        SilentAudioBackend clip = new SilentAudioBackend(spec, 5);
        clips.add(clip);
        return clip;
    });
    private TortureWheelSoundState state;
    private EntityId wheel;
    private boolean audioAvailable = true;
    private boolean visible = true;

    @BeforeEach
    void start() throws Exception {
        engine.setThrottleEnabled(false);
        engine.setListener(new Point(3, 5));
        SoundCategory sounds = wheelCategory();
        state = new TortureWheelSoundState(new ClientEntityData(server), 0.1f, () -> audioAvailable ? engine : null, id -> {
            assertEquals((short) 8, id.shortValue());
            return sounds;
        }, tile -> visible);
        wheel = object((short) 8, GameObject.State.TORTURE_WHEEL_SPIN, 3.48f, WorldUtils.FLOOR_HEIGHT + 0.5f);
    }

    @AfterEach
    void stop() {
        state.cleanup();
        engine.stopAll();
        server.close();
    }

    @Test
    void entitySetsStayCurrentWithoutAudioAndBetweenSoundTicks() throws ReflectiveOperationException {
        audioAvailable = false;
        EntityId victim = occupy(wheel);
        EntityId trough = object((short) 62, GameObject.State.NONE, 3.28f, WorldUtils.FLOOR_HEIGHT);
        update();
        EntitySet victims = entitySet("victims");
        EntitySet wheels = entitySet("wheels");
        EntitySet coals = entitySet("coals");
        assertTrue(victims.containsId(victim));
        assertTrue(wheels.containsId(wheel));
        assertTrue(coals.containsId(trough));

        audioAvailable = true;
        server.removeEntity(victim);
        server.removeEntity(wheel);
        server.removeEntity(trough);
        state.update(0.05f);
        engine.tick();
        assertTrue(victims.isEmpty());
        assertTrue(wheels.isEmpty());
        assertTrue(coals.isEmpty());

        occupy(object((short) 8, GameObject.State.TORTURE_WHEEL_SPIN, 3, WorldUtils.FLOOR_HEIGHT + 0.5f));
        state.update(0.01f);
        engine.tick();
        assertTrue(clips.isEmpty());
        state.update(0.05f);
        engine.tick();
        assertEquals(1, clips.size());
        assertEquals("Sounds/Global/Synthetic/wheel.wav", clips.getFirst().getSpec().assetPath());
    }

    private EntitySet entitySet(String name) throws ReflectiveOperationException {
        var field = TortureWheelSoundState.class.getDeclaredField(name);
        field.setAccessible(true);
        return (EntitySet) field.get(state);
    }

    @Test
    void regularCueFollowsOccupancyAndRepeatsOnlyOnceTheVoiceEnds() {
        update();
        assertTrue(clips.isEmpty());
        EntityId victim = occupy(wheel);
        update();
        SilentAudioBackend first = clips.getFirst();
        assertEquals("Sounds/Global/Synthetic/wheel.wav", first.getSpec().assetPath());
        assertTrue(first.getSpec().positional());
        assertEquals(3, first.getSpec().x());
        assertEquals(5, first.getSpec().z());
        update();
        assertEquals(1, clips.size());

        first.stop();
        engine.tick();
        update();
        assertEquals(2, clips.size());
        assertEquals(1, engine.getActiveVoiceCount());

        server.removeComponent(victim, CreatureTortured.class);
        update();
        assertEquals(Status.STOPPED, clips.getLast().getStatus());
        assertEquals(0, engine.getActiveVoiceCount());
    }

    @Test
    void onlyCoalsUnderTheOccupiedWheelSelectTheCoalsCue() {
        occupy(wheel);
        object((short) 63, GameObject.State.NONE, 3.28f, WorldUtils.FLOOR_HEIGHT);
        object((short) 62, GameObject.State.NONE, 4.28f, WorldUtils.FLOOR_HEIGHT);
        update();
        SilentAudioBackend regular = clips.getFirst();
        assertEquals("Sounds/Global/Synthetic/wheel.wav", regular.getSpec().assetPath());

        object((short) 62, GameObject.State.NONE, 3.28f, WorldUtils.FLOOR_HEIGHT);
        update();
        assertEquals(Status.STOPPED, regular.getStatus());
        assertEquals("Sounds/Global/Synthetic/coals.wav", clips.getLast().getSpec().assetPath());
        server.removeEntity(wheel);
        update();
        assertEquals(Status.STOPPED, clips.getLast().getStatus());
    }

    @Test
    void floorWheelAndChairAreSilentAndFogAndDisableStopTheWallWheel() {
        occupy(object((short) 8, GameObject.State.TORTURE_WHEEL_SPIN, 3, WorldUtils.FLOOR_HEIGHT));
        occupy(object((short) 61, GameObject.State.NONE, 3, WorldUtils.FLOOR_HEIGHT));
        update();
        assertTrue(clips.isEmpty());

        occupy(wheel);
        update();
        visible = false;
        update();
        assertEquals(Status.STOPPED, clips.getFirst().getStatus());
        visible = true;
        update();
        assertEquals(2, clips.size());

        state.setEnabled(false);
        engine.tick();
        assertEquals(Status.STOPPED, clips.getLast().getStatus());
        assertEquals(0, engine.getActiveVoiceCount());
    }

    private EntityId object(short id, GameObject.State objectState, float x, float height) {
        EntityId object = server.createEntity();
        server.setComponents(object, new Position(0, new Vector3f(x, height, 5)),
                new ObjectViewState(id, objectState, ObjectViewState.GameObjectAnimState.MESH_RESOURCE, true));
        return object;
    }

    private EntityId occupy(EntityId device) {
        EntityId victim = server.createEntity();
        server.setComponents(victim, new CreatureTortured(0, 0, 0, device),
                new Position(0, new Vector3f(3, WorldUtils.FLOOR_HEIGHT, 5)));
        return victim;
    }

    private void update() {
        state.update(0.1f);
        engine.tick();
    }

    private static SoundCategory wheelCategory() throws ReflectiveOperationException {
        SoundArchive archive = new SoundArchive("Global/Synthetic", Set.of(), null, List.of("wheel.wav", "coals.wav"));
        var constructor = SoundCategory.class.getDeclaredConstructor(String.class, int.class, Map.class);
        constructor.setAccessible(true);
        return constructor.newInstance("OBJECT_WHEEL", 1, Map.of(
                ThingSounds.TORTURE_WHEEL, event(ThingSounds.TORTURE_WHEEL, 1, archive),
                ThingSounds.TORTURE_WHEEL_COALS, event(ThingSounds.TORTURE_WHEEL_COALS, 2, archive)));
    }

    private static SoundEvent event(int id, int sampleId, SoundArchive archive) {
        SoundSample sample = new SoundSample(sampleId, 100, 1000, 0, archive);
        SoundEventGroup group = new SoundEventGroup(100, 100, 0, 0, 0, 0, 0, 0, 0, 0, 100, 20,
                List.of(sample), List.of());
        return new SoundEvent(id, 150, Set.of(), List.of(group));
    }
}
