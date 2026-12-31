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

import com.jme3.effect.Particle;
import com.jme3.math.ColorRGBA;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Native colour stepping of an effect element. With FADE, DK II fades the
 * colour channels to black once the remaining life is at or under the
 * brightest channel (0x436430). The alpha fade is separate, see
 * {@link EffectParticleEmitter#setAlphaFade(int)}.
 */
final class ParticleColorFade {
    private final int red;
    private final int green;
    private final int blue;
    private final boolean fade;
    private final boolean glowing;
    private final Map<Particle, State> states = new IdentityHashMap<>();

    /**
     * @param color the colour
     * @param fade whether the element fades
     * @param glowing whether the colour is one of the screen, which the scene's light doesn't change
     */
    ParticleColorFade(ColorRGBA color, boolean fade, boolean glowing) {
        red = Math.round(color.r * 255f);
        green = Math.round(color.g * 255f);
        blue = Math.round(color.b * 255f);
        this.fade = fade;
        this.glowing = glowing;
    }

    void update(Particle particle, boolean justSpawned) {
        State state = states.get(particle);
        if (state == null || justSpawned) {
            state = new State(red, green, blue);
            states.put(particle, state);
        }
        // Native generators/particles update on 50 ms boundaries. A delayed
        // update decrements life by all elapsed steps but fades RGB only once.
        int step = (int) Math.floor((particle.startlife - particle.life) * 20f + 0.0001f);
        if (step > state.step) {
            int remaining = Math.round(particle.startlife * 20f) - step;
            if (fade && remaining > 0 && Math.max(state.red, Math.max(state.green, state.blue)) >= remaining) {
                // Exact integer-channel recurrence from 0x43652a..0x436563.
                state.red = state.red * (remaining - 1) / remaining;
                state.green = state.green * (remaining - 1) / remaining;
                state.blue = state.blue * (remaining - 1) / remaining;
            }
            state.step = step;
        }
        if (glowing) {
            // DK II multiplies and adds the bytes of the screen, and we draw in linear light
            particle.color.setAsSrgb(state.red / 255f, state.green / 255f, state.blue / 255f, 1f);
        } else {
            particle.color.set(state.red / 255f, state.green / 255f, state.blue / 255f, 1f);
        }
    }

    private static final class State {
        int red;
        int green;
        int blue;
        int step;

        State(int red, int green, int blue) {
            this.red = red;
            this.green = green;
            this.blue = blue;
        }
    }
}
