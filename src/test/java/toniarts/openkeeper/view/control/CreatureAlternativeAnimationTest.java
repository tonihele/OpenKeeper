/*
 * Copyright (C) 2026 OpenKeeper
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

import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import toniarts.openkeeper.tools.convert.ConversionUtils;
import toniarts.openkeeper.tools.convert.map.ArtResource;
import toniarts.openkeeper.tools.convert.map.ArtResource.ArtResourceFlag;
import toniarts.openkeeper.tools.convert.map.ArtResource.ArtResourceType;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Creature.AnimationType;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import static toniarts.openkeeper.view.control.CreatureViewControl.playbackSlot;

class CreatureAlternativeAnimationTest {

    private final Creature creature = new Creature();

    @Test
    void editorFlagsSelectSixDistinctAlternatives() {
        ArtResourceFlag[] alternatives = {
            ArtResourceFlag.ALTERNATIVE_ANIMATION_1, ArtResourceFlag.ALTERNATIVE_ANIMATION_2,
            ArtResourceFlag.ALTERNATIVE_ANIMATION_3, ArtResourceFlag.ALTERNATIVE_ANIMATION_4,
            ArtResourceFlag.ALTERNATIVE_ANIMATION_5, ArtResourceFlag.ALTERNATIVE_ANIMATION_6
        };
        for (int i = 0; i < alternatives.length; i++) {
            assertEquals(EnumSet.of(alternatives[i]), ConversionUtils.parseFlagValue(0x400 << i, ArtResourceFlag.class));
        }
    }

    @Test
    void impIdlesCanPlayTheFirstAlternative() {
        animation(AnimationType.SWIPE, "IMP-Idle4", 0);
        for (AnimationType idle : EnumSet.of(AnimationType.IDLE_1, AnimationType.IDLE_2)) {
            animation(idle, "Imp_Idle", 0x400);
            assertEquals(AnimationType.SWIPE, playbackSlot(creature, idle, () -> true));
            assertEquals(idle, playbackSlot(creature, idle, () -> false));
        }
    }

    @Test
    void missingAlternativeAndOtherFlagsLeaveTheIdleAlone() {
        animation(AnimationType.IDLE_1, "Idle", 0x400);
        assertEquals(AnimationType.IDLE_1, playbackSlot(creature, AnimationType.IDLE_1, () -> true));
        animation(AnimationType.SWIPE, "Other", 0);
        for (int mask = 0x800; mask <= 0x8000; mask <<= 1) {
            animation(AnimationType.IDLE_1, "Idle", mask);
            assertEquals(AnimationType.IDLE_1, playbackSlot(creature, AnimationType.IDLE_1, () -> true));
        }
    }

    @Test
    void impAndDwarfDigWithTheirPrimarySwing() {
        animation(AnimationType.MELEE_ATTACK, "Dwarf-Melee", 0);
        assertEquals(AnimationType.MELEE_ATTACK, playbackSlot(creature, AnimationType.DIG, () -> true));
        animation(AnimationType.MELEE_ATTACK, "Imp_Dig", 0x8000);
        animation(AnimationType.DIG, "IMP-Dig2", 0);
        animation(AnimationType.SWIPE, "IMP-Idle4", 0);
        assertFalse(creature.hasFirstAlternative(AnimationType.MELEE_ATTACK));
        assertEquals(AnimationType.MELEE_ATTACK, playbackSlot(creature, AnimationType.DIG, () -> true));
        creature.getAnimations().remove(AnimationType.MELEE_ATTACK);
        assertEquals(AnimationType.DIG, playbackSlot(creature, AnimationType.DIG, () -> true));
    }

    @Test
    void combatUsesTheSwingAlreadySelectedByTheServer() {
        animation(AnimationType.MELEE_ATTACK, "Knight-Melee", 0x400);
        animation(AnimationType.SWIPE, "Knight-Melee2", 0);
        assertTrue(creature.hasFirstAlternative(AnimationType.MELEE_ATTACK));
        for (AnimationType swing : EnumSet.of(AnimationType.MELEE_ATTACK, AnimationType.SWIPE)) {
            assertEquals(swing, playbackSlot(creature, swing, () -> fail("Combat must not roll twice")));
        }
    }

    @Test
    void digClipsTakeTheirCatalogDuration() {
        CreatureSleepFixtures.setSwing(creature, AnimationType.MELEE_ATTACK, 15, 20, 0, 8);
        ArtResource imp = creature.getAnimation(AnimationType.MELEE_ATTACK);
        assertEquals(0.75, 0.5 / CreatureViewControl.digSpeed(imp, "Imp_Dig", 0.5), 1e-6);
        assertEquals(0.4, 0.23 / CreatureViewControl.digSpeed(imp, "End", 0.23), 1e-6);
        assertEquals(1f, CreatureViewControl.digSpeed(imp, "Start", 0.5));

        CreatureSleepFixtures.setSwing(creature, AnimationType.MELEE_ATTACK, 30, 30, 9, 10);
        ArtResource dwarf = creature.getAnimation(AnimationType.MELEE_ATTACK);
        assertEquals(0.3, 0.23 / CreatureViewControl.digSpeed(dwarf, "Start", 0.23), 1e-6);
        assertEquals(1.0, 0.77 / CreatureViewControl.digSpeed(dwarf, "Dwarf-Melee", 0.77), 1e-6);
    }

    private void animation(AnimationType slot, String name, int mask) {
        ArtResource resource = new ArtResource(name, ArtResourceType.ANIMATING_MESH);
        resource.getFlags().addAll(ConversionUtils.parseFlagValue(mask, ArtResourceFlag.class));
        creature.getAnimations().put(slot, resource);
    }
}
