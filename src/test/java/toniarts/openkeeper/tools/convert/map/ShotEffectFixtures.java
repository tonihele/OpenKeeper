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
package toniarts.openkeeper.tools.convert.map;

import java.util.EnumSet;
import java.util.List;

public final class ShotEffectFixtures {
    private ShotEffectFixtures() { }

    public static Effect emptyEffect() {
        Effect effect = new Effect();
        effect.setFlags(EnumSet.noneOf(Effect.EffectFlag.class));
        effect.setGenerateIds(java.util.List.of());
        return effect;
    }
    public static Effect cubePacket(List<Integer> slots, int count, int randomness,
            Effect.EffectFlag... flags) {
        Effect effect = emptyEffect();
        effect.setGenerationType(Effect.GenerationType.CUBE_GEN);
        effect.setFlags(java.util.EnumSet.of(Effect.EffectFlag.GENERATE_EFFECT_ELEMENTS, flags));
        effect.setElementsPerTurn((short) count);
        effect.setGenerateRandomness(randomness);
        effect.setGenerationSlots(slots);
        effect.setGenerateIds(slots.stream().filter(id -> id != 0).toList());
        return effect;
    }
    public static Effect timedCube(int hp) {
        Effect effect = cubePacket(List.of(), 0, 0);
        effect.setMinHp(hp);
        effect.setMaxHp(hp);
        return effect;
    }
    public static Effect litTimedCube(int hp, int nextId) {
        Effect effect = timedCube(hp);
        effect.setNextEffectId(nextId);
        Light light = new Light();
        light.setmKPos(0, 0, 0);
        light.setRadius(2f);
        light.setColor(255, 160, 80, 255);
        light.setFlags(EnumSet.noneOf(Light.LightFlag.class));
        effect.setLight(light);
        return effect;
    }
}
