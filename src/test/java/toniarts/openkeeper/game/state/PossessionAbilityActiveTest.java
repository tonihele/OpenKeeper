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

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.WatchedEntity;
import com.simsilica.es.base.DefaultEntityData;
import com.simsilica.es.filter.FieldFilter;
import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.builder.LayerBuilder;
import de.lessvoid.nifty.builder.ScreenBuilder;
import de.lessvoid.nifty.effects.EffectEventId;
import de.lessvoid.nifty.effects.impl.ImageOverlay;
import de.lessvoid.nifty.elements.Element;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.screen.Screen;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.spi.time.impl.AccurateTimeProvider;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Disguised;
import toniarts.openkeeper.game.component.Hypnotised;
import toniarts.openkeeper.game.component.PossessedAbility;
import toniarts.openkeeper.tools.convert.map.Creature.SpecialAbility;
import toniarts.openkeeper.view.ClientEntityData;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The possession HUD marks the abilities that are on
 */
public class PossessionAbilityActiveTest {

    private final PlayerScreenController controller = new PlayerScreenController(null, null);
    private final EntityData data = new DefaultEntityData();

    /**
     * Asks the way the HUD does, through the client's entity data, which
     * refuses single lookups
     */
    private boolean isActive(EntityId creature, SpecialAbility ability) {
        EntityData client = new ClientEntityData(data);
        WatchedEntity watched = client.watchEntity(creature, PossessedAbility.class, Disguised.class);
        EntitySet hypnotised = client.getEntities(new FieldFilter<>(Hypnotised.class, "entity", creature), Hypnotised.class);
        try {
            return controller.isPossessionAbilityActive(watched, hypnotised, ability);
        } finally {
            hypnotised.release();
            watched.release();
        }
    }

    @Test
    public void nothingIsActiveByDefault() {
        EntityId creature = data.createEntity();

        for (SpecialAbility ability : SpecialAbility.values()) {
            assertFalse(isActive(creature, ability));
        }
    }

    @Test
    public void toggledAbilityIsActiveOnlyForItself() {
        EntityId creature = data.createEntity();
        data.setComponent(creature, new PossessedAbility(SpecialAbility.PRAY, 0));

        assertTrue(isActive(creature, SpecialAbility.PRAY));
        assertFalse(isActive(creature, SpecialAbility.TURN_TO_BAT));
    }

    @Test
    public void disguiseIsActiveWhileDisguised() {
        EntityId creature = data.createEntity();
        data.setComponent(creature, new Disguised((short) 3));

        assertTrue(isActive(creature, SpecialAbility.DISGUISE_N_STEAL));
    }

    @Test
    public void hypnotiseIsActiveWhileACreatureIsHeld() {
        EntityId creature = data.createEntity();
        EntityId other = data.createEntity();
        data.setComponent(other, new Hypnotised(creature, (short) 4));

        assertTrue(isActive(creature, SpecialAbility.HYPNOTISE));
        assertFalse(isActive(other, SpecialAbility.HYPNOTISE));
    }

    @Test
    public void iconIsFramedWhileItsAbilityIsOn() {
        Nifty nifty = new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class),
                new AccurateTimeProvider());
        Screen screen = new ScreenBuilder("possession") {{
            layer(new LayerBuilder("layer") {{
                childLayoutHorizontal();
                image(controller.createCreatureAbilityIcon("GUI/Icons/fly", 1));
            }});
        }}.build(nifty);
        controller.bind(nifty, screen);
        Element icon = screen.findElementById("creature-ability_1");

        controller.updatePossessionAbilityActive(1, true);
        assertTrue(isFramed(icon));

        controller.updatePossessionAbilityActive(1, false);
        assertFalse(isFramed(icon));
    }

    private static boolean isFramed(Element icon) {
        return icon.getEffects(EffectEventId.onCustom, ImageOverlay.class).stream()
                .anyMatch(effect -> effect.customKeyMatches("active") && effect.isActive());
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            Class<?> result = method.getReturnType();
            if (result == boolean.class) {
                return false;
            }
            if (result == int.class) {
                return 800;
            }
            return result.isInterface() ? stub(result) : null;
        });
    }
}
