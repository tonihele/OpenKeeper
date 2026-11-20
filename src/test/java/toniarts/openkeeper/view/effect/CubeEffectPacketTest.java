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

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.map.ShotEffectFixtures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static toniarts.openkeeper.tools.convert.map.Effect.EffectFlag.*;

class CubeEffectPacketTest {
    @Test
    void fullListRepeatsAndKeepsDuplicateSlotsWithDensityScaling() {
        var effect = ShotEffectFixtures.cubePacket(List.of(426, 429, 426, 431, 0), 2, 3,
                UNIFORM_DISTRIBUTION, USE_GENERATION_SCALE);
        var ids = new ArrayList<Integer>();
        CubeEffectPacket.emit(effect, false, 255, bound -> 0, ids::add);
        assertEquals(List.of(431, 426, 429, 426, 431, 426, 429, 426), ids);
        ids.clear();
        CubeEffectPacket.emit(effect, false, 64, bound -> 0, ids::add);
        assertEquals(List.of(431, 426, 429, 426), ids);
    }

    @Test
    void failedGateSkipsPacketAndGeneratedEffectsBypassDensity() {
        var effect = ShotEffectFixtures.cubePacket(List.of(244), 1, 2, USE_GENERATION_SCALE);
        var ids = new ArrayList<Integer>();
        var calls = new AtomicInteger();
        CubeEffectPacket.emit(effect, true, 0, bound -> {
            assertEquals(3, bound);
            calls.incrementAndGet();
            return 1;
        }, ids::add);
        assertEquals(1, calls.get());
        assertEquals(List.of(), ids);
        CubeEffectPacket.emit(effect, true, 0, bound -> 0, ids::add);
        assertEquals(List.of(244), ids);
        ids.clear();
        CubeEffectPacket.emit(ShotEffectFixtures.cubePacket(List.of(432), 1, 0), false, 64,
                bound -> {
                    assertEquals(1, bound);
                    return 0;
                }, ids::add);
        assertEquals(List.of(432), ids);
    }

    @Test
    void randomDistributionSamplesAuthoredSlotsIncludingInteriorHoles() {
        var effect = ShotEffectFixtures.cubePacket(List.of(432, 0, 433, 0, 0), 2, 0, RANDOM_DISTRIBUTION);
        var ids = new ArrayList<Integer>();
        var draws = List.of(0, 1, 2).iterator();
        var bounds = new ArrayList<Integer>();
        CubeEffectPacket.emit(effect, false, 255, bound -> {
            bounds.add(bound);
            return draws.next();
        }, ids::add);
        assertEquals(List.of(1, 3, 3), bounds);
        assertEquals(List.of(433), ids);
    }

    @Test
    void onlyRandomSlotLaunchesAddParentHeading() {
        assertEquals(1028, CubeEffectPacket.launchAngle(255, false, 100, bound -> {
            assertEquals(2040, bound);
            return 0;
        }));
        assertEquals(1119, CubeEffectPacket.launchAngle(255, true, 100, bound -> bound - 1));
        assertEquals(100, CubeEffectPacket.launchAngle(0, true, 100, bound -> {
            throw new AssertionError("Zero spread does not consume an angle draw");
        }));
    }

    @Test
    void randomElementDistributionRejectsEmptyFirstSlot() {
        var effect = ShotEffectFixtures.cubePacket(
                List.of(0, 432, 0), 2, 0, RANDOM_DISTRIBUTION);

        var ids = new ArrayList<Integer>();

        CubeEffectPacket.emit(effect, false, 255, bound -> {
            assertEquals(1, bound, "Only the generation gate is evaluated");
            return 0;
        }, ids::add);

        assertEquals(List.of(), ids);
    }

    @Test
    void zeroAuthoredCountDoesNotEmitDespiteDensityMinimum() {
        var effect = ShotEffectFixtures.cubePacket(
                List.of(432), 0, 0, USE_GENERATION_SCALE);

        var ids = new ArrayList<Integer>();

        CubeEffectPacket.emit(effect, false, 64, bound -> 0, ids::add);

        assertEquals(List.of(), ids);
    }

}
