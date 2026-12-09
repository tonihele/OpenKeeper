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
package toniarts.openkeeper.game.sound;

import java.io.File;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.data.IIndexable;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Material;
import toniarts.openkeeper.tools.convert.sound.BankMapFileEntry.BankFlag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sound tables and the small records the sound categories are made of.
 */
class SoundDataTest {

    @Test
    void speechTablesAreNumberedFromOne() {
        for (List<? extends IIndexable> table : List.of(List.of(MpdType.values()), List.of(MultiplayerType.values()),
                List.of(HornyType.values()))) {
            for (int i = 0; i < table.size(); i++) {
                assertEquals(i + 1, table.get(i).getId(), table.get(i).toString());
            }
        }
        assertEquals(80, MpdType.values().length);
        assertEquals(MpdType.LVLSPE80, MpdType.valueOf("LVLSPE80"));
        assertEquals(60, MultiplayerType.values().length);
        assertEquals(HornyType.HORNG014, HornyType.valueOf("HORNG014"));
    }

    @Test
    void mentorSpeechByNumber() {
        assertEquals(MentorType.MISC075, MentorType.forMisc(75));
        assertNull(MentorType.forMisc(9999));
        assertNull(MentorType.forLevel(99, 0));
        MentorType briefing = MentorType.forLevel(1, 0);
        assertEquals("LEV01001", briefing.name());
    }

    @Test
    void weaponCategoriesFollowTheAttack() {
        assertNull(CombatSounds.getWeaponCategory(null));
        assertEquals(GlobalCategory.WEAPON_METAL, CombatSounds.getWeaponCategory(Creature.AttackType.MELEE_BLADE));
        assertEquals(GlobalCategory.WEAPON_WOOD, CombatSounds.getWeaponCategory(Creature.AttackType.MELEE_BLUNT));
        assertEquals(GlobalCategory.WEAPON_FLESH, CombatSounds.getWeaponCategory(Creature.AttackType.MELEE_BODY));
        assertEquals(GlobalCategory.WEAPON_SCYTHE, CombatSounds.getWeaponCategory(Creature.AttackType.MELEE_SCYTHE));
        assertNull(CombatSounds.getWeaponCategory(Creature.AttackType.GRENADE));
    }

    @Test
    void impactsFollowTheMaterialOfTheVictim() {
        assertEquals(-1, CombatSounds.getMeleeImpactEvent(null));
        assertEquals(CombatSounds.IMPACT_FLESH, CombatSounds.getMeleeImpactEvent(Material.FLESH));
        assertEquals(CombatSounds.IMPACT_ROCK, CombatSounds.getMeleeImpactEvent(Material.ROCK));
        assertEquals(CombatSounds.IMPACT_WOOD, CombatSounds.getMeleeImpactEvent(Material.WOOD));
        assertEquals(CombatSounds.IMPACT_METAL1, CombatSounds.getMeleeImpactEvent(Material.METAL1));
        assertEquals(CombatSounds.IMPACT_METAL2, CombatSounds.getMeleeImpactEvent(Material.METAL2));
        assertEquals(CombatSounds.IMPACT_METAL2, CombatSounds.getMeleeImpactEvent(Material.GLASS));
        assertEquals(CombatSounds.IMPACT_MAGIC, CombatSounds.getMeleeImpactEvent(Material.MAGIC));
        assertEquals(-1, CombatSounds.getMeleeImpactEvent(Material.NONE));

        assertEquals(CombatSounds.IMPACT_FLESH, CombatSounds.getShotImpactEvent(Material.FLESH));
        assertEquals(CombatSounds.IMPACT_METAL1, CombatSounds.getShotImpactEvent(Material.ROCK));
        assertEquals(CombatSounds.IMPACT_METAL1, CombatSounds.getShotImpactEvent(null));
    }

    private static SoundArchive archive() {
        return new SoundArchive("Global" + File.separator + "Test", EnumSet.of(BankFlag.RESIDENT), null,
                List.of("one.mp2", "two.mp2"));
    }

    private static SoundEventGroup group(SoundSample... samples) {
        return new SoundEventGroup(80, 90, -2, 3, 5, 6, 7, 8, 9, 10, 100, 12f, List.of(samples), List.of());
    }

    @Test
    void eventGroupsAndSamplesDescribeThemselves() {
        SoundSample sample = new SoundSample(2, 100, 1500, 1, archive());
        SoundEventGroup group = group(sample);

        assertEquals(7, group.getPropertyKey1());
        assertEquals(8, group.getPropertyFlags1());
        assertEquals(9, group.getPropertyKey2());
        assertEquals(10, group.getPropertyFlags2());
        assertEquals(6, group.getDelayMax());
        assertEquals("SoundEventGroup[vol=80..90, pitch=-2..3, samples=1, links=0]", group.toString());
        assertEquals("SoundSample[Global" + File.separator + "Test#2, w=100, dur=1500]", sample.toString());
        assertEquals("SoundSample[?#4, w=1, dur=2]", new SoundSample(4, 1, 2, 0, null).toString());
        assertNull(new SoundSample(4, 1, 2, 0, null).getAssetPath());
        assertEquals("Global/Test/two.mp2", sample.getAssetPath());
    }

    @Test
    void linksDescribeThemselves() {
        SoundLink link = new SoundLink(2, 3, 9);

        assertEquals(3, link.getPropertyMin());
        assertEquals(9, link.getPropertyMax());
        assertNull(link.getTarget());
        assertEquals("SoundLink[->2, 3..9]", link.toString());
        assertTrue(link.matchesProperty(-1));
    }

    @Test
    void eventBehaviourFollowsItsFlags() {
        assertEquals(SoundVoice.Behaviour.BACKEND_EVENT, event(SoundEventFlag.BACKEND_EVENT, SoundEventFlag.REPEATING).getBehaviour());
        assertEquals(SoundVoice.Behaviour.LOOP_EACH, event(SoundEventFlag.REPEATING, SoundEventFlag.LOOP_EACH).getBehaviour());
        assertEquals(SoundVoice.Behaviour.SEGMENTED_LOOP, event(SoundEventFlag.REPEATING, SoundEventFlag.SEGMENTED).getBehaviour());
        assertEquals(SoundVoice.Behaviour.REPEAT, event(SoundEventFlag.REPEATING).getBehaviour());
        assertEquals(SoundVoice.Behaviour.PLAY_ONCE_SEGMENTED, event(SoundEventFlag.SEGMENTED).getBehaviour());
        assertEquals(SoundVoice.Behaviour.ONE_SHOT, event().getBehaviour());

        assertTrue(event(SoundEventFlag.SEGMENTED).isSegmented());
        assertFalse(event().isSegmented());
        SoundEvent event = new SoundEvent(0x1C5, 7, EnumSet.noneOf(SoundEventFlag.class), List.of(group()));
        assertEquals("SoundEvent[0x1c5, prio=7, flags=[], groups=1]", event.toString());
        assertNull(event.getGroup(0));
        assertNull(event.getGroup(2));
    }

    private static SoundEvent event(SoundEventFlag... flags) {
        EnumSet<SoundEventFlag> set = EnumSet.noneOf(SoundEventFlag.class);
        set.addAll(List.of(flags));
        return new SoundEvent(1, 0, set, List.of());
    }

    @Test
    void groupsListTheFilesOfTheirEvent() {
        SoundSample one = new SoundSample(1, 50, 100, 1, archive());
        SoundSample two = new SoundSample(2, 100, 100, 1, archive());
        SoundSample lost = new SoundSample(5, 100, 100, 1, null);
        SoundEvent event = new SoundEvent(0x20, 0, EnumSet.noneOf(SoundEventFlag.class), List.of(group(one, two, lost)));
        SoundCategory category = new SoundCategory("TEST", 0b1, Map.of(0x20, event));
        SoundGroup group = category.getGroup(0x20);

        assertEquals(0x20, group.getId());
        assertSame(category, group.getCategory());
        assertSame(event, group.getEvent());
        assertEquals("SoundGroup{typeId=32}", group.toString());
        List<SoundFile> files = new ArrayList<>(group.getFiles());
        assertEquals(2, files.size(), "a sample without archive has no file");
        assertEquals("Global" + File.separator + "Test" + File.separator + "one.mp2", files.get(0).getFilename());

        SoundFile extra = new SoundFile(group, 9, "extra.mp2");
        group.addFile(extra);
        assertEquals(3, group.getFiles().size());

        SoundEvent empty = new SoundEvent(0x21, 0, EnumSet.noneOf(SoundEventFlag.class), List.of(group()));
        assertEquals(List.of(), new SoundGroup(category, empty).getFiles());
        assertEquals(List.of(), new SoundGroup(category, new SoundEvent(0x22, 0, EnumSet.noneOf(SoundEventFlag.class), List.of())).getFiles());
    }

    @Test
    void filesAreOrderedAndEqualByGroupAndId() {
        SoundEvent event = new SoundEvent(0x20, 0, EnumSet.noneOf(SoundEventFlag.class), List.of());
        SoundEvent other = new SoundEvent(0x21, 0, EnumSet.noneOf(SoundEventFlag.class), List.of());
        SoundCategory category = new SoundCategory("TEST", 0b1, Map.of(0x20, event, 0x21, other));
        SoundGroup first = new SoundGroup(category, event);
        SoundGroup second = new SoundGroup(category, other);
        SoundFile a = new SoundFile(first, 1, "a.mp2");
        SoundFile b = new SoundFile(first, 2, "b.mp2");
        SoundFile c = new SoundFile(second, 1, "c.mp2");

        assertEquals(a, new SoundFile(first, 1, "other name"));
        assertEquals(a.hashCode(), new SoundFile(first, 1, "x").hashCode());
        assertEquals(a, a); // skipcq: JAVA-E1012 equals must be reflexive
        assertNotEquals(a, b);
        assertNotEquals(a, c);
        assertFalse(a.equals(null));
        assertNotEquals(a, (Object) "a.mp2");
        assertTrue(a.compareTo(b) < 0);
        assertTrue(c.compareTo(b) > 0);
        assertEquals(0, a.compareTo(a));
        assertEquals("32 1 a.mp2", a.toString());
        assertSame(first, a.getGroup());
        assertNull(a.getEventGroup());
        assertNull(a.getSample());

        // Without an event group the file plays plainly
        assertEquals(100, a.getVolume());
        assertEquals(100.0f, a.getPitch());
        assertEquals(0, a.getDelay());
    }

    @Test
    void filesWithAnEventGroupVaryLikeTheGroup() {
        SoundSample sample = new SoundSample(1, 100, 100, 1, archive());
        SoundEventGroup eventGroup = new SoundEventGroup(70, 70, 0, 0, 30, 30, 0, 0, 0, 0, 100, 10f, List.of(sample), List.of());
        SoundEvent event = new SoundEvent(0x20, 0, EnumSet.noneOf(SoundEventFlag.class), List.of(eventGroup));
        SoundGroup group = new SoundGroup(new SoundCategory("TEST", 0b1, Map.of(0x20, event)), event);
        SoundFile file = new SoundFile(group, 1, "one.mp2", eventGroup, sample);

        assertEquals(70, file.getVolume());
        assertEquals(30, file.getDelay());
        assertEquals(SoundRng.pitch(eventGroup), file.getPitch());
        assertSame(sample, file.getSample());
        assertSame(eventGroup, file.getEventGroup());
    }

    @Test
    void silentBackendKeepsItsState() {
        AudioSpec spec = new AudioSpec("Sounds/x.mp2", false, true, false, 0.5f, 1.2f, 0, 0, 0, 1, 10, 1);
        SilentAudioBackend backend = new SilentAudioBackend(spec);
        SilentAudioBackend timed = new SilentAudioBackend(spec, 3.5f);

        assertSame(spec, backend.getSpec());
        assertEquals(0.5f, backend.getGain());
        assertEquals(1.2f, backend.getPitch());
        assertEquals(0.0f, backend.getDuration());
        assertEquals(3.5f, timed.getDuration());
        assertEquals(AudioBackend.Status.STOPPED, backend.getStatus());

        backend.pause();
        assertEquals(AudioBackend.Status.STOPPED, backend.getStatus(), "only a playing sound pauses");
        backend.play();
        assertEquals(AudioBackend.Status.PLAYING, backend.getStatus());
        backend.pause();
        assertEquals(AudioBackend.Status.PAUSED, backend.getStatus());

        backend.setGain(0.1f);
        backend.setPitch(0.9f);
        backend.setLooping(false);
        backend.setPosition(1, 2, 3);
        backend.setTimeOffset(2.0f);
        assertEquals(0.1f, backend.getGain());
        assertEquals(0.9f, backend.getPitch());
        assertEquals(2.0f, backend.getPlaybackTime());

        backend.stop();
        assertEquals(AudioBackend.Status.STOPPED, backend.getStatus());
        assertEquals(0.0f, backend.getPlaybackTime());
    }
}
