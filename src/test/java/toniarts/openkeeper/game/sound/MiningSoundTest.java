package toniarts.openkeeper.game.sound;

import com.jme3.anim.AnimClip;
import com.jme3.anim.AnimComposer;
import com.jme3.anim.TransformTrack;
import com.jme3.asset.AssetManager;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.KmfModelLoader;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.SoundFixtures;
import toniarts.openkeeper.tools.convert.map.Terrain;
import toniarts.openkeeper.tools.convert.map.TerrainFixtures;
import toniarts.openkeeper.tools.convert.map.TrapFiringFixtures;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.control.CreatureViewControl;

import static org.junit.jupiter.api.Assertions.*;

class MiningSoundTest {
    private static final String CATEGORY = "SYNTHETIC_MINER";
    private static final Point TARGET = new Point(4, 5);
    private final DefaultEntityData data = new DefaultEntityData();
    private final EntityId id = data.createEntity();
    private final List<Backend> backends = new ArrayList<>();
    private final Node root = new Node("miner");
    private Map<String, SoundCategory> cache;
    private CreatureViewControl control;
    private AssetManager assets;
    private Terrain terrain = terrain(3000, false);
    private int terrainReads;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void start() throws Exception {
        var field = SoundCategory.class.getDeclaredField("CACHE");
        field.setAccessible(true);
        cache = (Map<String, SoundCategory>) field.get(null);
        cache.put("global:" + CATEGORY, new SoundCategory(CATEGORY, 1, Map.of(
                ThingSounds.CREATURE_DIG, event(ThingSounds.CREATURE_DIG, 100, "dig.wav"),
                ThingSounds.CREATURE_MINE, event(ThingSounds.CREATURE_MINE, 150, "mine.wav"))));
        SoundManager.init(spec -> {
            Backend backend = new Backend(spec);
            backends.add(backend);
            return backend;
        });
        SoundManager.getEngine().setThrottleEnabled(false);
        data.setComponents(id, new CreatureAi(0, CreatureState.WORK, (short) 1), task(1, TARGET, true));
        assets = (AssetManager) Proxy.newProxyInstance(AssetManager.class.getClassLoader(),
                new Class<?>[]{AssetManager.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("loadModel")) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    Node container = new Node("container");
                    Node model = new Node("animation");
                    model.setUserData(KmfModelLoader.FRAME_FACTOR_FUNCTION, "WRAP");
                    AnimClip clip = new AnimClip(KmfModelLoader.DUMMY_ANIM_CLIP_NAME);
                    clip.setTracks(new TransformTrack[]{new TransformTrack(model, new float[]{0, 1},
                        new Vector3f[]{new Vector3f(), new Vector3f(0.25f, 0, 0)}, null, null)});
                    AnimComposer composer = new AnimComposer();
                    composer.addAnimClip(clip);
                    model.addControl(composer);
                    container.attachChild(model);
                    return container;
                });
        root.setLocalTranslation(2, 1, 3);
        createControl(TrapFiringFixtures.animation("synthetic-mining-work", 15, 20));
    }

    private void createControl(ArtResource work) {
        if (control != null) {
            control.cleanup();
            root.removeControl(control);
        }
        Creature creature = SoundFixtures.animatedCreature(CATEGORY, Creature.AnimationType.MELEE_ATTACK, work);
        control = new CreatureViewControl(id, data, creature, Creature.AnimationType.DIG, null, assets, null);
        control.setTerrainLookup(location -> {
            assertNotNull(location);
            terrainReads++;
            return terrain;
        });
        root.addControl(control);
    }

    @AfterEach
    void close() {
        if (control != null) {
            control.cleanup();
        }
        SoundManager.shutdown();
        cache.remove("global:" + CATEGORY);
        data.close();
    }

    @ParameterizedTest
    @CsvSource({"0,false,100,dig.wav", "3000,false,150,mine.wav", "3000,true,150,mine.wav"})
    void ordinaryDiggingGoldAndGemsUseTheirOwnEvent(int gold, boolean impenetrable, int priority, String clip)
            throws Exception {
        terrain = terrain(gold, impenetrable);
        update(.01f);
        assertEquals(1, backends.size());
        assertEquals("Sounds/Global/Synthetic/" + clip, backends.getFirst().spec.assetPath());
        assertTrue(backends.getFirst().spec.positional());
        assertFalse(backends.getFirst().spec.looping());
        assertEquals(2, backends.getFirst().spec.x());
        assertEquals(3, backends.getFirst().spec.z());
        assertEquals(priority, SoundManager.getEngine().getVoice(handle()).getEvent().getPriority());
    }

    @Test
    void shortRecordingWaitsForTheActualAnimationBoundary() {
        update(.01f);
        finishVoice();
        advance(.5f);
        assertEquals(1, backends.size(), "Finishing a recording must not trigger another voice");
        advance(.3f);
        assertEquals(2, backends.size(), "Returning to the main animation's strike pose requests the next voice");
        advance(2);
        assertEquals(2, backends.size(), "A voice still playing at a cycle boundary must not overlap");
    }

    @Test
    void nativeWorkResourceUsesItsAuthoredDuration() {
        update(.01f);
        var main = root.getChild("synthetic-mining-work");
        assertNotNull(main, "DIG work must load the native melee work resource");
        assertEquals(1 / .75f, main.getControl(AnimComposer.class).getGlobalSpeed(), .0001f);
    }

    @Test
    void windUpDoesNotProduceAnImpactBeforeTheMainStrikePose() {
        var art = TrapFiringFixtures.animation("synthetic-mining-wind-up", 15, 20);
        art.getFlags().add(ArtResource.ArtResourceFlag.HAS_START_ANIMATION);
        createControl(art);
        advance(.9f);
        assertEquals(0, backends.size(), "The start animation raises the tool and must remain silent");
        advance(.2f);
        assertEquals(1, backends.size(), "The impact belongs to the main animation's first pose");
    }

    @ParameterizedTest
    @ValueSource(ints = {30, 60, 144})
    void impactRequestsFollowTheStrikeAtDifferentRenderRates(int fps) {
        for (int i = 0; i < Math.round(2.4f * fps); i++) {
            update(1f / fps);
            if (!backends.isEmpty()) {
                finishVoice();
            }
        }
        assertEquals(4, backends.size(), "Initial contact and strikes at .75, 1.5 and 2.25 seconds");
    }

    @Test
    void identicalTaskUpdatesAndRepeatedAnimationStateDoNotReplay() {
        update(.01f);
        finishVoice();
        data.setComponent(id, task(1, TARGET, true));
        control.setTargetState(Creature.AnimationType.DIG);
        update(.01f);
        assertEquals(1, backends.size());
    }

    @Test
    void switchingTargetsOrTasksReplacesThePreviousWorkVoice() throws Exception {
        update(.01f);
        int first = handle();
        terrain = terrain(0, false);
        data.setComponent(id, task(2, new Point(5, 5), true));
        update(.01f);
        assertFalse(SoundManager.isPlaying(first));
        assertEquals(1, backends.size(), "A changed task must wait for contact instead of sounding mid-swing");
        advance(.8f);
        assertEquals(2, backends.size());
        assertEquals("Sounds/Global/Synthetic/dig.wav", backends.getLast().spec.assetPath());
        int second = handle();
        data.setComponent(id, task(2, new Point(6, 5), true));
        update(.01f);
        assertFalse(SoundManager.isPlaying(second));
        advance(.8f);
        assertEquals(3, backends.size());
    }

    @Test
    void unfinishedTasksAndOtherWorkStaySilent() {
        data.setComponent(id, task(1, TARGET, false));
        update(.01f);
        assertEquals(0, backends.size());
        data.setComponent(id, new TaskComponent(2, null, TARGET, TaskType.CLAIM_WALL, 0, true));
        advance(2);
        assertEquals(0, backends.size());
        assertEquals(0, terrainReads);
    }

    @Test
    void destroyedTerrainDoesNotStartAnOrdinaryDigSoundInTheLastSwing() throws Exception {
        update(.01f);
        int old = handle();
        terrain = TerrainFixtures.terrain((short) 1, EnumSet.noneOf(Terrain.TerrainFlag.class), 0,
                0, 0, (short) 1);
        advance(2);
        assertFalse(SoundManager.isPlaying(old));
        assertEquals(1, backends.size());
    }

    @Test
    void fogAndCleanupStopTheVoiceAndFogDoesNotReplayEachFrame() throws Exception {
        update(.01f);
        int old = handle();
        root.setCullHint(Spatial.CullHint.Always);
        advance(2);
        assertFalse(SoundManager.isPlaying(old));
        assertEquals(1, backends.size());
        root.setCullHint(Spatial.CullHint.Inherit);
        advance(.3f);
        assertEquals(2, backends.size());
        old = handle();
        control.cleanup();
        assertFalse(SoundManager.isPlaying(old));
        root.removeControl(control);
        control = null;
    }

    @Test
    void taskRemovalAndAnimationInterruptionPreventFurtherRequests() throws Exception {
        update(.01f);
        int old = handle();
        data.removeComponent(id, TaskComponent.class);
        advance(2);
        assertFalse(SoundManager.isPlaying(old));
        assertEquals(1, backends.size());
        data.setComponent(id, task(3, TARGET, true));
        advance(.3f);
        old = handle();
        control.setTargetState(null);
        advance(2);
        assertFalse(SoundManager.isPlaying(old));
        assertEquals(2, backends.size());
    }

    @Test
    void missingOrUnmineableTerrainStaysSilent() {
        terrain = null;
        advance(1);
        terrain = terrain(0, true);
        advance(1);
        assertEquals(0, backends.size());
    }

    @Test
    void detachingTheControlStopsItsVoice() throws Exception {
        update(.01f);
        int old = handle();
        root.removeControl(control);
        assertFalse(SoundManager.isPlaying(old));
    }

    @Test
    void missingMiningRecordingStaysSilentAtCycleBoundaries() {
        cache.put("global:" + CATEGORY, new SoundCategory(CATEGORY, 1, Map.of()));
        update(.01f);
        advance(2);
        assertEquals(0, backends.size());
    }

    private void update(float seconds) {
        root.updateLogicalState(seconds);
        SoundManager.getEngine().tick();
    }

    private void advance(float seconds) {
        for (int i = 0; i < Math.round(seconds * 100); i++) {
            update(.01f);
        }
    }

    private void finishVoice() {
        backends.getLast().status = AudioBackend.Status.STOPPED;
        SoundManager.getEngine().tick();
    }

    private int handle() throws Exception {
        var field = CreatureViewControl.class.getDeclaredField("digSound");
        field.setAccessible(true);
        return field.getInt(control);
    }

    private static TaskComponent task(long id, Point target, boolean started) {
        return new TaskComponent(id, null, target, TaskType.DIG_TILE, 0, started);
    }

    private static Terrain terrain(int gold, boolean impenetrable) {
        var flags = EnumSet.of(Terrain.TerrainFlag.SOLID);
        if (impenetrable) {
            flags.add(Terrain.TerrainFlag.IMPENETRABLE);
        }
        return TerrainFixtures.terrain((short) 6, flags, gold, 100, 100, (short) 6);
    }

    private static SoundEvent event(int id, int priority, String clip) {
        SoundArchive archive = new SoundArchive("Global/Synthetic", Set.of(), null, List.of(clip));
        SoundSample sample = new SoundSample(1, 100, 100, 0, archive);
        SoundEventGroup group = new SoundEventGroup(100, 100, 0, 0, 0, 0, 0, 0, 0, 0, 100, 20,
                List.of(sample), List.of());
        return new SoundEvent(id, priority, Set.of(), List.of(group));
    }

    private static final class Backend implements AudioBackend {
        private final AudioSpec spec;
        private Status status = Status.STOPPED;
        Backend(AudioSpec spec) { this.spec = spec; }
        public Status getStatus() { return status; }
        public void play() { status = Status.PLAYING; }
        public void stop() { status = Status.STOPPED; }
        public void pause() { status = Status.PAUSED; }
        public void setGain(float gain) { }
        public void setPitch(float pitch) { }
        public void setLooping(boolean looping) { }
        public void setTimeOffset(float seconds) { }
        public float getPlaybackTime() { return 0; }
        public float getDuration() { return 100; }
    }
}
