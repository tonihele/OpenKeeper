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

import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.builder.ControlBuilder;
import de.lessvoid.nifty.builder.LayerBuilder;
import de.lessvoid.nifty.builder.ScreenBuilder;
import de.lessvoid.nifty.effects.EffectEventId;
import de.lessvoid.nifty.effects.impl.ImageOverlayPulsate;
import de.lessvoid.nifty.elements.Element;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.spi.time.impl.AccurateTimeProvider;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.ListResourceBundle;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.gui.nifty.flowlayout.FlowLayoutControl;
import toniarts.openkeeper.tools.convert.map.TriggerAction;
import toniarts.openkeeper.view.PlayerInteractionState.InteractionState;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The texts and the buttons of the HUD
 */
public class PlayerScreenControllerTest {

    /**
     * The HUD is taken down when the level ends, but the level still runs and
     * its speeches still show their texts
     */
    @Test
    public void levelTextsStayAfterTheHudIsTakenDown() {
        Nifty nifty = new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class),
                new AccurateTimeProvider());
        nifty.addResourceBundle("level", new ListResourceBundle() {
            @Override
            protected Object[][] getContents() {
                return new Object[][]{{"7", "Sweet victory is yours"}};
            }
        });

        new PlayerScreenController(null, nifty).cleanup();

        assertEquals("Sweet victory is yours", nifty.specialValuesReplace("${level.7}"));
    }

    /**
     * With the pick up low or high level creature key held, a click on a
     * creature's icon takes the one of the lowest or the highest level, and of
     * several of that level the one that joined last
     */
    @Test
    public void picksTheCreatureOfTheLowestOrHighestLevelThatJoinedLast() {
        EntityData entityData = new DefaultEntityData();
        List<Entity> creatures = new ArrayList<>();
        for (int level : new int[]{3, 1, 8, 1, 8, 4}) {
            EntityId id = entityData.createEntity();
            entityData.setComponent(id, new CreatureExperience(level, 0, 0, 0, 0));
            creatures.add(entityData.getEntity(id, CreatureExperience.class));
        }

        assertSame(creatures.get(3), PlayerScreenController.getCreatureByLevel(creatures, false));
        assertSame(creatures.get(4), PlayerScreenController.getCreatureByLevel(creatures, true));
        assertNull(PlayerScreenController.getCreatureByLevel(List.of(), true));
    }

    /**
     * The game validates the file when it starts, and stops if it isn't valid
     */
    @Test
    public void hudFileIsValid() {
        assertDoesNotThrow(() -> new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class),
                new AccurateTimeProvider()).validateXml(PlayerScreenController.class.getResourceAsStream("/Interface/GameHUD.xml")));
    }

    @Test
    public void iconKeepsItsFlashAndItsFrameWhenTheSelectionChanges() {
        Nifty nifty = createHud();
        PlayerScreenController controller = new PlayerScreenController(null, nifty);
        FlowLayoutControl rooms = nifty.getCurrentScreen().findControl("tab-room-content", FlowLayoutControl.class);
        Element icon = rooms.addElement(controller.createIcon(2, "room", "lair", null, null, true, false));
        Element other = rooms.addElement(controller.createIcon(3, "room", "hatchery", null, null, true, false));
        controller.flashButton(TriggerAction.MakeType.ROOM, (short) 2, null, true, 0);
        controller.update(0.1f);
        assertTrue(isFlashing(icon));

        controller.updateSelectedItem(new InteractionState(InteractionState.Type.ROOM, 2));
        assertTrue(isFlashing(icon));
        assertTrue(isFramed(icon));

        controller.updateSelectedItem(new InteractionState(InteractionState.Type.ROOM, 3));
        assertTrue(isFlashing(icon));
        assertFalse(isFramed(icon));
        assertTrue(isFramed(other));

        controller.flashButton(TriggerAction.MakeType.ROOM, (short) 3, null, true, 0);
        controller.update(0.1f);
        assertTrue(isFlashing(other));
        assertTrue(isFramed(other));
    }

    @Test
    public void iconBuiltAgainGetsItsFlashAndItsFrameBack() {
        Nifty nifty = createHud();
        PlayerScreenController controller = new PlayerScreenController(null, nifty);
        FlowLayoutControl spells = nifty.getCurrentScreen().findControl("tab-spell-content", FlowLayoutControl.class);
        InteractionState createImp = new InteractionState(InteractionState.Type.SPELL, 2);
        spells.addElement(controller.createIcon(2, "spell", "create-imp", null, null, true, false));
        controller.updateSelectedItem(createImp);
        controller.flashButton(TriggerAction.MakeType.KEEPER_SPELL, (short) 2, null, true, 0);
        controller.update(0.1f);

        // Nifty removes the old icon at the end of the frame
        spells.removeAll();
        Element icon = spells.addElement(controller.createIcon(2, "spell", "create-imp", null, null, true, false));
        controller.updateSelectedItem(createImp);
        controller.update(HudButtonFlasher.REAPPLY_INTERVAL);

        assertTrue(isFlashing(icon));
        assertTrue(isFramed(icon));
    }

    private static boolean isFlashing(Element icon) {
        return icon.getEffects(EffectEventId.onCustom, ImageOverlayPulsate.class).getFirst().isActive();
    }

    private static boolean isFramed(Element icon) {
        return icon.findElementById("#selector").isVisible();
    }

    private static Nifty createHud() {
        Nifty nifty = new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class),
                new AccurateTimeProvider());
        nifty.loadControlFile("Interface/MyControls.xml");
        new ScreenBuilder(PlayerScreenController.SCREEN_HUD_ID) {
            {
                layer(new LayerBuilder("layer") {
                    {
                        childLayoutVertical();
                        for (String tab : List.of("tab-room-content", "tab-spell-content", "tab-workshop-content")) {
                            control(new ControlBuilder(tab, "flowLayout") {
                                {
                                    parameter("maxRows", "2");
                                }
                            });
                        }
                    }
                });
            }
        }.build(nifty);
        nifty.gotoScreen(PlayerScreenController.SCREEN_HUD_ID);
        nifty.update();
        return nifty;
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            Class<?> returnType = method.getReturnType();
            if (returnType == boolean.class) {
                return false;
            }
            if (returnType == int.class) {
                return method.getName().equals("getHeight") ? 600 : method.getName().equals("getWidth") ? 800 : 0;
            }
            if (returnType.isInterface()) {
                return stub(returnType);
            }
            return null;
        });
    }
}
