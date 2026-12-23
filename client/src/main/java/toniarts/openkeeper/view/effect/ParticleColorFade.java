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
    // The channel value drawn at full brightness
    private final float full;
    private final boolean fade;
    private final Map<Particle, State> states = new IdentityHashMap<>();

    /**
     * Colour drawn as it is, for additive particles.
     *
     * @param color the colour
     * @param fade whether the element fades
     */
    ParticleColorFade(ColorRGBA color, boolean fade) {
        this(Math.round(color.r * 255f), Math.round(color.g * 255f), Math.round(color.b * 255f), 255, fade);
    }

    /**
     * @param red authored red, 0-255
     * @param green authored green, 0-255
     * @param blue authored blue, 0-255
     * @param full the channel value drawn at full brightness
     * @param fade whether the element fades
     */
    ParticleColorFade(int red, int green, int blue, int full, boolean fade) {
        this.red = red;
        this.green = green;
        this.blue = blue;
        this.full = full;
        this.fade = fade;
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
        particle.color.set(state.red / full, state.green / full, state.blue / full, 1f);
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
