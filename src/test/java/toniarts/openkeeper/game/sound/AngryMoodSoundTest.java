package toniarts.openkeeper.game.sound;

import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.SoundFixtures;
import toniarts.openkeeper.view.control.CreatureViewControl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AngryMoodSoundTest {
    private static final String BANK = "TEST_ANGRY";
    private final DefaultEntityData data = new DefaultEntityData();
    private final EntityId id = data.createEntity();
    private final Node model = new Node();
    private final List<AudioSpec> requests = new ArrayList<>();
    private Map<String, SoundCategory> cache;
    private CreatureViewControl control;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setup() throws Exception {
        var archive = new SoundArchive("Global/Synthetic", Set.of(), null, List.of("angry.wav"));
        var sample = new SoundSample(1, 100, 1000, 0, archive);
        var group = new SoundEventGroup(100, 100, 0, 0, 0, 0, 0, 0, 0, 0, 100, 20, List.of(sample), List.of());
        var event = new SoundEvent(204, 20, Set.of(), List.of(group));
        var field = SoundCategory.class.getDeclaredField("CACHE");
        field.setAccessible(true);
        cache = (Map<String, SoundCategory>) field.get(null);
        cache.put("global:" + BANK, new SoundCategory(BANK, 1, Map.of(204, event)));
        SoundManager.init(spec -> {
            requests.add(spec);
            return null;
        });
        data.setComponents(id, new Owner((short) 3, (short) 3), new Health(10, 10));
        control = new CreatureViewControl(id, data, SoundFixtures.creature(BANK, (short) 50),
                null, null, null, null);
        model.setLocalTranslation(3, 0, 4);
        model.addControl(control);
    }

    @AfterEach
    void cleanup() {
        control.cleanup();
        SoundManager.shutdown();
        cache.remove("global:" + BANK);
        data.close();
    }

    private void update(int anger) {
        data.setComponent(id, new CreatureMood(0, anger, 0, 0, 0, 0));
        control.update(0.1f);
        SoundManager.tick();
    }

    @Test
    void playsAtTheCreatureOncePerAngryMoodPeriod() {
        update(32767);
        assertTrue(requests.isEmpty());
        update(32768);
        update(40000);
        data.setComponent(id, new CreatureMood(50000, 0, 0, 0, 0, 0));
        control.update(0.1f);
        SoundManager.tick();
        assertEquals(1, requests.size());
        assertTrue(requests.getFirst().positional());
        assertEquals(3f, requests.getFirst().x());
        assertEquals(4f, requests.getFirst().z());
        update(32767);
        assertEquals(1, requests.size());
        update(40000);
        assertEquals(2, requests.size());
    }

    @Test
    void angryAnimationDoesNotDoubleAnAlreadyQueuedMoodVoice() {
        data.setComponent(id, new CreatureMood(0, 40000, 0, 0, 0, 0));
        control.update(0.1f);
        control.setTargetState(Creature.AnimationType.ANGRY);
        SoundManager.tick();
        assertEquals(1, requests.size());
    }

    @Test
    void angryAnimationAlreadyVoicedTheReaction() {
        control.setTargetState(Creature.AnimationType.ANGRY);
        control.setTargetState(Creature.AnimationType.STAND_STILL);
        update(40000);
        update(41000);
        assertEquals(1, requests.size());
    }

    @Test
    void onlyKeeperCreaturesReact() {
        data.setComponent(id, new Owner((short) 2, (short) 2));
        update(40000);
        assertTrue(requests.isEmpty());
        data.setComponent(id, new Owner((short) 3, (short) 3));
        update(40000);
        assertEquals(1, requests.size());
    }

    @Test
    void pickupCancelsPendingReaction() {
        data.setComponent(id, new CreatureMood(0, 40000, 0, 0, 0, 0));
        control.update(0.1f);
        assertEquals(1, SoundManager.getEngine().getActiveVoiceCount());
        data.setComponent(id, new InHand());
        control.update(0.1f);
        SoundManager.tick();
        assertEquals(0, SoundManager.getEngine().getActiveVoiceCount());
        assertTrue(requests.isEmpty());
    }

    @Test
    void waitsForVisibleLivingCreatureAndDoesNotReplayAfterHiding() {
        model.setCullHint(Spatial.CullHint.Always);
        update(40000);
        model.setCullHint(Spatial.CullHint.Inherit);
        data.setComponent(id, new InHand());
        update(40000);
        data.removeComponent(id, InHand.class);
        SoundManager.setPaused(true);
        update(40000);
        assertTrue(requests.isEmpty());
        SoundManager.setPaused(false);
        update(40000);
        assertEquals(1, requests.size());
        model.setCullHint(Spatial.CullHint.Always);
        update(40000);
        model.setCullHint(Spatial.CullHint.Inherit);
        update(40000);
        update(0);
        data.setComponent(id, new Death());
        update(40000);
        assertEquals(1, requests.size());
    }
}
