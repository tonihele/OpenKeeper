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
package toniarts.openkeeper.game.state;

import toniarts.openkeeper.game.sound.GlobalCategory;
import toniarts.openkeeper.game.sound.GlobalType;
import toniarts.openkeeper.game.sound.SoundEngine;
import toniarts.openkeeper.game.sound.SoundManager;

/**
 * DK II requests the alarm in alternate 150 ms windows. Play once per
 * window unless the previous alarm is still playing. Skip missed windows.
 */
final class BattleAlarm {

    private static final float HALF_PERIOD = 0.15f;
    private float elapsed;
    private int voice = SoundEngine.NO_HANDLE;

    void update(float tpf, boolean active) {
        if (!active) {
            stop();
            return;
        }
        if (pulse(tpf) && !SoundManager.isPlaying(voice)) {
            voice = SoundManager.playSound(GlobalCategory.GUI_BUTTON_TAB_NEW_COMBAT,
                    GlobalType.GUI_BUTTON_COMBATALARM);
        }
    }

    boolean pulse(float tpf) {
        boolean wasOn = elapsed >= HALF_PERIOD;
        elapsed += tpf;
        if (elapsed >= 2 * HALF_PERIOD) {
            elapsed %= 2 * HALF_PERIOD;
            wasOn = false;
        }
        return !wasOn && elapsed >= HALF_PERIOD;
    }

    void stop() {
        elapsed = 0;
        if (voice != SoundEngine.NO_HANDLE) {
            SoundManager.stopSound(voice);
            voice = SoundEngine.NO_HANDLE;
        }
    }
}
