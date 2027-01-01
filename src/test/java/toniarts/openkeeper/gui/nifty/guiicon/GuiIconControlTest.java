/*
 * Copyright (C) 2014-2019 OpenKeeper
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
package toniarts.openkeeper.gui.nifty.guiicon;

import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.effects.EffectEventId;
import de.lessvoid.nifty.effects.EffectImpl;
import de.lessvoid.nifty.effects.impl.Hint;
import de.lessvoid.nifty.elements.Element;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.spi.time.impl.AccurateTimeProvider;
import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.gui.nifty.effect.SimpleHintEx;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GuiIconControlTest {

    @Test
    void newTextsReplaceTheOldOnesOnTheSameIcon() {
        Nifty nifty = new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class), new AccurateTimeProvider());
        String xml = """
                <nifty>
                  <registerEffect name="hint" class="de.lessvoid.nifty.effects.impl.Hint"/>
                  <registerEffect name="simpleHintEx" class="toniarts.openkeeper.gui.nifty.effect.SimpleHintEx"/>
                  <controlDefinition name="guiIcon" controller="toniarts.openkeeper.gui.nifty.guiicon.GuiIconControl">
                    <panel id="$id" width="64px" height="64px">
                      <effect>
                        <onHover name="hint" hintText="$hint"/>
                        <onHover name="simpleHintEx" hintText="$tooltip" targetElement="tooltip"/>
                        <onEndHover name="simpleHintEx" hintText="" targetElement="tooltip"/>
                      </effect>
                    </panel>
                  </controlDefinition>
                  <screen id="hud"><layer id="layer" childLayout="center"/></screen>
                </nifty>
                """;
        nifty.fromXml("screens", new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), "hud");
        nifty.update();
        Element icon = new GuiIconBuilder("spell_2", "", "", "", "1500 mana", "Create Imp: 1500", "")
                .build(nifty.getScreen("hud").findElementById("layer"));
        assertEquals("1500 mana", getText(icon, EffectEventId.onHover, Hint.class));

        icon.getControl(GuiIconControl.class).setTexts("3000 mana", "Create Imp: 3000");

        assertEquals("3000 mana", getText(icon, EffectEventId.onHover, Hint.class));
        assertEquals("Create Imp: 3000", getText(icon, EffectEventId.onHover, SimpleHintEx.class));
        assertEquals("", getText(icon, EffectEventId.onEndHover, SimpleHintEx.class));
    }

    private static String getText(Element icon, EffectEventId event, Class<? extends EffectImpl> type) {
        return icon.getEffects(event, type).getFirst().getParameters().getProperty("hintText");
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            if (method.getReturnType() == boolean.class) {
                return false;
            }
            if (method.getReturnType() == int.class) {
                return method.getName().equals("getWidth") ? 800 : method.getName().equals("getHeight") ? 600 : 0;
            }
            return method.getReturnType().isInterface() ? stub(method.getReturnType()) : null;
        });
    }
}
