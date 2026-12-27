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

import com.jme3.asset.DesktopAssetManager;
import com.jme3.scene.Node;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.view.effect.EffectManagerState;
import toniarts.openkeeper.view.effect.VisualEffect;
import toniarts.openkeeper.view.lighting.LightRules;
import toniarts.openkeeper.view.lighting.LightSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The light of an effect grows and shrinks as the effect's data says.
 */
class EffectLightTest {

    // 20 effect ticks, twenty a second
    private static final int FADE_DURATION = 20;
    private static final float HALF_THE_FADE = 0.51f;

    private final LightRules lightRules = new LightRules();

    @Test
    void fadesInOverTheFadeDuration() {
        LightSource light = light(Effect.EffectFlag.FADE_IN);

        assertRed(0, light);
        assertRed(100, light);
        assertRed(200, light);
        assertRed(200, light);
    }

    @Test
    void fadesOutAndStaysOut() {
        LightSource light = light(Effect.EffectFlag.FADE_OUT);

        assertRed(200, light);
        assertRed(100, light);
        assertRed(0, light);
        assertRed(0, light);
    }

    @Test
    void fadesInAndOutInHalfTheTimeEach() {
        LightSource light = light(Effect.EffectFlag.FADE_IN_OUT);

        assertRed(0, light);
        assertRed(200, light);
        lightRules.update(HALF_THE_FADE, null);
        assertRed(0, light);
    }

    @Test
    void lightThatPulsesDoesNotFade() {
        LightSource light = light(Effect.EffectFlag.FADE_OUT, Light.LightFlag.PULSE);

        lightRules.update(2, null);
        assertTrue(light.getRed() >= 200);
    }

    @Test
    void reachesAModelByItsCentre() {
        assertTrue(light(Effect.EffectFlag.FADE_OUT).isEffectLight());
    }

    /**
     * Checks the light and lets half the fade pass
     */
    private void assertRed(int expected, LightSource light) {
        assertEquals(expected, light.getRed(), 10);
        lightRules.update(HALF_THE_FADE, null);
    }

    private LightSource light(Effect.EffectFlag fade, Light.LightFlag... lightFlags) {
        var light = new Light();
        light.setmKPos(0, 0, 0);
        light.setRadius(1);
        light.setFlags(lightFlags.length == 0 ? EnumSet.noneOf(Light.LightFlag.class) : EnumSet.copyOf(List.of(lightFlags)));
        light.setColor(200, 100, 0, 0);
        var definition = new Effect();
        definition.setFlags(EnumSet.of(fade));
        definition.setGenerateIds(List.of());
        definition.setFadeDuration(FADE_DURATION);
        definition.setLight(light);
        var data = (IKwdFile) Proxy.newProxyInstance(IKwdFile.class.getClassLoader(),
                new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getEffect" -> definition;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        var effects = new EffectManagerState(data, new DesktopAssetManager());
        effects.setLightRulesSupplier(() -> lightRules);
        VisualEffect effect = effects.load(new Node(), null, 1, false);
        return lightRules.getThingLight(effect);
    }
}
