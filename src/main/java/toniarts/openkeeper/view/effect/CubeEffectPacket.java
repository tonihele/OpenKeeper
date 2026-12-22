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
package toniarts.openkeeper.view.effect;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntUnaryOperator;
import toniarts.openkeeper.tools.convert.map.Effect;
import toniarts.openkeeper.tools.convert.map.Effect.EffectFlag;

/** CUBE_GEN slot selection and count scaling (DKII 0x4386F0). */
final class CubeEffectPacket {
    // OpenKeeper has no particle density setting. Match DKII at full density.
    static final int FULL_DENSITY = 255;

    private CubeEffectPacket() {
    }

    static void emit(Effect effect, boolean generatesEffects, int density, IntUnaryOperator randomBelow,
            IntConsumer attempt) {
        if (randomBelow.applyAsInt(effect.getGenerateRandomness() + 1) != 0) {
            return;
        }
        int count = effect.getElementsPerTurn();
        if (!generatesEffects && effect.getFlags().contains(EffectFlag.USE_GENERATION_SCALE) && count > 0) {
            count = Math.max(1, count * density / FULL_DENSITY);
        }
        List<Integer> slots = effect.getGenerationSlots();
        if (effect.getFlags().contains(EffectFlag.RANDOM_DISTRIBUTION)) {
            int occupiedRange = slots.size();
            while (occupiedRange > 0 && slots.get(occupiedRange - 1) == 0) {
                occupiedRange--;
            }
            if (occupiedRange == 0 || (!generatesEffects && slots.getFirst() == 0)) {
                return;
            }
            for (int i = 0; i < count; i++) {
                int id = slots.get(randomBelow.applyAsInt(occupiedRange));
                if (id != 0) {
                    attempt.accept(id);
                }
            }
        } else {
            for (int i = 0; i < count; i++) {
                for (int slot = slots.size() - 1; slot >= 0; slot--) {
                    int id = slots.get(slot);
                    if (id != 0) {
                        attempt.accept(id);
                    }
                }
            }
        }
    }

    static int launchAngle(int spread, boolean relative, int parentAngle, IntUnaryOperator randomBelow) {
        int angle = spread == 0 ? 0 : randomBelow.applyAsInt(spread * 8) - spread * 4;
        return (angle + (relative ? parentAngle : 0)) & 2047;
    }
}
