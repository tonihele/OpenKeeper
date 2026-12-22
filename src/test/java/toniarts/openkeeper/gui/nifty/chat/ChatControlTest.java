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
package toniarts.openkeeper.gui.nifty.chat;

import de.lessvoid.nifty.Nifty;
import de.lessvoid.nifty.nulldevice.NullSoundDevice;
import de.lessvoid.nifty.spi.input.InputSystem;
import de.lessvoid.nifty.spi.render.RenderDevice;
import de.lessvoid.nifty.spi.render.RenderFont;
import de.lessvoid.nifty.tools.resourceloader.FileSystemLocation;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests the chat box of the multiplayer lobby
 */
class ChatControlTest {

    private static final int CHARACTER_WIDTH = 10;

    @Test
    void aLongMessageTakesSeveralLines() throws Exception {
        Nifty nifty = new Nifty(stub(RenderDevice.class), new NullSoundDevice(), stub(InputSystem.class), () -> 10000L);
        nifty.getResourceLoader().addResourceLocation(new FileSystemLocation(new File("assets")));
        String xml = """
                <nifty>
                  <useStyles filename="nifty-default-styles.xml"/>
                  <useStyles filename="Interface/ScrollbarStyle.xml"/>
                  <useStyles filename="Interface/ChatStyle.xml"/>
                  <useControls filename="nifty-default-controls.xml"/>
                  <useControls filename="Interface/MyControls.xml"/>
                  <style id="menuTextSmall"><attributes font="Interface/Fonts/Frontend20.fnt"/></style>
                  <screen id="test"><layer childLayout="vertical">
                    <control id="chat" name="chat" width="300px" height="400px" lines="5"/>
                  </layer></screen>
                </nifty>
                """;
        nifty.fromXml("chat", new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), "test");
        nifty.update();
        Chat chat = nifty.getCurrentScreen().findNiftyControl("chat", Chat.class);

        chat.receivedChatLine("Keeper: hello", 1, (short) 3);
        assertEquals(List.of(new ChatEntry("Keeper: hello", 1, (short) 3)), chat.getLines());

        String text = "Keeper: this message is far too long for only one line of the chat box";
        chat.receivedChatLine(text, 2, (short) 4);

        List<ChatEntry> lines = chat.getLines().subList(1, chat.getLines().size());
        assertTrue(lines.size() > 1);
        assertEquals(text, String.join(" ", lines.stream().map(ChatEntry::label).toList()));
        for (ChatEntry line : lines) {
            assertTrue(line.label().length() * CHARACTER_WIDTH < 300, line.label());
            assertEquals(2, line.playerId());
            assertEquals(4, line.keeperId());
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            Class<?> result = method.getReturnType();
            if (result == boolean.class) {
                return false;
            }
            if (result == int.class) {
                if (type == RenderFont.class && method.getName().equals("getWidth")) {
                    return ((String) args[0]).length() * CHARACTER_WIDTH;
                }
                return type == RenderDevice.class ? 800 : 32;
            }
            if (result == float.class) {
                return 1f;
            }
            return result.isInterface() ? stub(result) : null;
        });
    }
}
