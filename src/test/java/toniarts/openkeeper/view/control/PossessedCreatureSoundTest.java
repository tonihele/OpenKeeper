/*
 * Copyright (C) 2014-2026 OpenKeeper
 *
 * OpenKeeper is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * OpenKeeper is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with OpenKeeper.  If not, see <http://www.gnu.org/licenses/>.
 */
package toniarts.openkeeper.view.control;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.asset.ModelKey;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.simsilica.es.base.DefaultEntityData;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.sound.SoundArchive;
import toniarts.openkeeper.game.sound.SoundCategory;
import toniarts.openkeeper.game.sound.SoundEvent;
import toniarts.openkeeper.game.sound.SoundEventFlag;
import toniarts.openkeeper.game.sound.SoundEventGroup;
import toniarts.openkeeper.game.sound.SoundManager;
import toniarts.openkeeper.game.sound.SoundSample;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.SoundFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The model of a possessed creature is hidden, like those in the fog of war,
 * but the player still hears it
 */
class PossessedCreatureSoundTest {

    private static final String CATEGORY = "global:JACK_BANK";

    private final DefaultEntityData entityData = new DefaultEntityData();
    private final Node model = new Node("Creature");
    private final Creature creature = SoundFixtures.jack();
    private final DesktopAssetManager assets = new DesktopAssetManager(true) {
        @Override
        public Spatial loadModel(ModelKey key) {
            Node root = new Node();
            root.attachChild(new Node("static"));
            return root;
        }
    };
    private final CreatureViewControl control = new CreatureViewControl(entityData.createEntity(), entityData,
            creature, null, null, assets, null);
    private Map<String, SoundCategory> categories;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        SoundSample sample = new SoundSample(1, 100, 1000, 0, new SoundArchive("Global/Synthetic", Set.of(), null, List.of("blow.wav")));
        SoundEventGroup group = new SoundEventGroup(100, 100, 0, 0, 0, 0, 0, 0, 0, 0, 100, 20, List.of(sample), List.of());
        var constructor = SoundCategory.class.getDeclaredConstructor(String.class, int.class, Map.class);
        constructor.setAccessible(true);
        var cache = SoundCategory.class.getDeclaredField("CACHE");
        cache.setAccessible(true);
        categories = (Map<String, SoundCategory>) cache.get(null);
        categories.put(CATEGORY, constructor.newInstance("JACK_BANK", 1, Map.of(
                338, new SoundEvent(338, 100, Set.of(SoundEventFlag.SEGMENTED, SoundEventFlag.REPEATING), List.of(group)),
                ThingSounds.CREATURE_MELEE, new SoundEvent(ThingSounds.CREATURE_MELEE, 100, Set.of(), List.of(group)),
                ThingSounds.CREATURE_DIG, new SoundEvent(ThingSounds.CREATURE_DIG, 100, Set.of(), List.of(group)))));
        startSounds();

        for (Creature.AnimationType animation : List.of(Creature.AnimationType.MELEE_ATTACK, Creature.AnimationType.DIG,
                Creature.AnimationType.STUNNED, Creature.AnimationType.STAND_STILL)) {
            creature.getAnimations().put(animation, new ArtResource("possessed-" + animation, ArtResource.ArtResourceType.MESH));
        }
        model.addControl(control);
        model.setCullHint(Spatial.CullHint.Always);
    }

    @AfterEach
    void close() {
        SoundManager.shutdown();
        categories.remove(CATEGORY);
        entityData.close();
    }

    @Test
    void creatureInTheFogOfWarIsNotHeard() {
        hitAndDig();

        assertEquals(0, SoundManager.getEngine().getActiveVoiceCount());
    }

    @Test
    void blowsOfThePossessedCreatureAreHeard() {
        control.setPossessedModel(() -> model);

        hitAndDig();

        assertEquals(2, SoundManager.getEngine().getActiveVoiceCount());
    }

    @Test
    void digOfThePossessedCreatureIsHeardOnceABlow() throws Exception {
        control.setPossessedModel(() -> model);
        control.setTargetState(Creature.AnimationType.DIG);
        assertEquals(1, SoundManager.getEngine().getActiveVoiceCount());

        // The sound is over long before the blow is
        startSounds();
        var nextDigSound = CreatureViewControl.class.getDeclaredField("nextDigSound");
        nextDigSound.setAccessible(true);
        nextDigSound.setLong(control, 0);
        control.update(0);
        assertEquals(0, SoundManager.getEngine().getActiveVoiceCount());

        // The next blow
        control.setTargetState(Creature.AnimationType.STAND_STILL);
        control.setTargetState(Creature.AnimationType.DIG);
        assertEquals(1, SoundManager.getEngine().getActiveVoiceCount());
    }

    @Test
    void nearbyFairyIsHeardOnlyDuringPossessionAndOutsideFog() throws Exception {
        var fairy = flyer(20);
        model.setCullHint(Spatial.CullHint.Inherit);
        fairy.update(0);
        var engine = SoundManager.getEngine();
        assertEquals(0, engine.getActiveVoiceCount());

        Node other = new Node();
        fairy.setPossessedModel(() -> other);
        fairy.update(0);
        var wingSound = CreatureViewControl.class.getDeclaredField("wingSound");
        wingSound.setAccessible(true);
        var voice = engine.getVoice(wingSound.getInt(fairy));
        assertEquals(new Point(0, 0), voice.getPosition());
        model.setLocalTranslation(2, 1, 3);
        fairy.update(0.1f);
        assertEquals(new Point(2, 3), voice.getPosition());
        assertEquals(Map.of(338, 1), engine.getEventPlayCounts());
        model.setCullHint(Spatial.CullHint.Always);
        fairy.update(0);
        engine.tick();
        assertEquals(0, engine.getActiveVoiceCount());
    }

    @Test
    void possessedFireflyStopsOnExitAndCleanup() {
        var firefly = flyer(12);
        var engine = SoundManager.getEngine();
        firefly.setPossessedModel(() -> model);
        firefly.update(0);
        assertEquals(Map.of(338, 1), engine.getEventPlayCounts());
        firefly.setPossessedModel(() -> null);
        firefly.update(0);
        engine.tick();
        assertEquals(0, engine.getActiveVoiceCount());
        firefly.setPossessedModel(() -> model);
        firefly.update(0);
        assertEquals(1, engine.getActiveVoiceCount());
        firefly.cleanup();
        engine.tick();
        assertEquals(0, engine.getActiveVoiceCount());
    }

    @Test
    void stunnedFairyFallsSilentUntilItFliesAgain() {
        var fairy = flyer(20);
        fairy.setPossessedModel(() -> model);
        fairy.update(0);
        var engine = SoundManager.getEngine();
        assertEquals(1, engine.getActiveVoiceCount());
        fairy.setTargetState(Creature.AnimationType.STUNNED);
        fairy.update(0);
        engine.tick();
        assertEquals(0, engine.getActiveVoiceCount());
        fairy.setTargetState(Creature.AnimationType.STAND_STILL);
        fairy.update(0);
        assertEquals(1, engine.getActiveVoiceCount());
    }

    @Test
    void uniqueFireflyDoesNotUseTheOrdinaryWingEvent() {
        var unique = flyer(32);
        unique.setPossessedModel(() -> model);
        unique.update(0);
        assertEquals(0, SoundManager.getEngine().getActiveVoiceCount());
    }

    private CreatureViewControl flyer(int id) {
        model.removeControl(control);
        var flyer = SoundFixtures.flyer((short) id, "JACK_BANK");
        flyer.getAnimations().putAll(creature.getAnimations());
        var view = new CreatureViewControl(entityData.createEntity(), entityData, flyer, null, null,
                assets, null);
        model.addControl(view);
        view.setTargetState(Creature.AnimationType.STAND_STILL);
        return view;
    }

    private static void startSounds() {
        SoundManager.init(spec -> null);
        SoundManager.getEngine().setThrottleEnabled(false);
    }

    private void hitAndDig() {
        control.setTargetState(Creature.AnimationType.MELEE_ATTACK);
        control.setTargetState(Creature.AnimationType.DIG);
        control.update(0);
    }
}
