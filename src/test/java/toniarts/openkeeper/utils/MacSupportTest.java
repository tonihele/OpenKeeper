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
package toniarts.openkeeper.utils;

import com.jme3.system.AppSettings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.Main;
import toniarts.openkeeper.game.data.Settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MacSupportTest {

    @Test
    void isMacMatchesOsNameProperty() {
        boolean expected = System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("mac");
        assertEquals(expected, Utils.isMac());
    }

    @Test
    void macRenderersAreRestrictedToCoreProfileUpToOpenGl41() {
        List<String> macRenderers = Settings.getRenderers(true);
        assertEquals(List.of(
                AppSettings.LWJGL_OPENGL32,
                AppSettings.LWJGL_OPENGL33,
                AppSettings.LWJGL_OPENGL40,
                AppSettings.LWJGL_OPENGL41), macRenderers);
        assertFalse(macRenderers.contains(AppSettings.LWJGL_OPENGL42));
        assertFalse(macRenderers.contains(AppSettings.LWJGL_OPENGL45));

        List<String> nonMacRenderers = Settings.getRenderers(false);
        assertTrue(nonMacRenderers.contains(AppSettings.LWJGL_OPENGL45));
    }

    @Test
    void macSettingsSkipWindowIcons() {
        if (!Utils.isMac()) {
            return;
        }
        assertNull(Settings.getInstance().getAppSettings().getIcons());
    }

    @Test
    void setupChildCommandExcludesHeadlessFirstThreadAndDebuggerArgs() {
        List<String> parentArgs = List.of(
                "-Xmx2g",
                "-XstartOnFirstThread",
                "-Djava.awt.headless=TRUE",
                "-Djava.awt.headless",
                "-agentlib:jdwp=transport=dt_socket,server=y,suspend=y,address=*:5005",
                "-Xrunjdwp:transport=dt_socket,server=y,suspend=n,address=5005",
                "-Xdebug",
                "-Duser.home=/tmp/ok-home");

        List<String> command = Main.buildSetupChildCommand("/opt/jdk25", parentArgs, "/app/openkeeper.jar");

        assertTrue(command.contains("-Xmx2g"));
        assertTrue(command.contains("-Duser.home=/tmp/ok-home"));
        assertTrue(command.contains("-Djava.awt.headless=false"));
        assertTrue(command.contains("-setuponly"));
        assertFalse(command.contains("-XstartOnFirstThread"));
        assertFalse(command.contains("-Djava.awt.headless=TRUE"));
        assertFalse(command.contains("-Djava.awt.headless"));
        assertFalse(command.contains("-Xdebug"));
        assertFalse(command.stream().anyMatch(arg -> arg.startsWith("-agentlib:jdwp") || arg.startsWith("-Xrunjdwp")));
    }

    @Test
    void clearJvmOptionEnvVarsRemovesOptionInjectionVarsOnly() {
        Map<String, String> env = new HashMap<>();
        env.put("PATH", "/usr/bin");
        env.put("JAVA_TOOL_OPTIONS", "-Djava.awt.headless=true");
        env.put("JDK_JAVA_OPTIONS", "-XstartOnFirstThread");
        env.put("_JAVA_OPTIONS", "-agentlib:jdwp=transport=dt_socket");

        Main.clearJvmOptionEnvVars(env);

        assertEquals("/usr/bin", env.get("PATH"));
        assertFalse(env.containsKey("JAVA_TOOL_OPTIONS"));
        assertFalse(env.containsKey("JDK_JAVA_OPTIONS"));
        assertFalse(env.containsKey("_JAVA_OPTIONS"));
    }

    @Test
    void movieMaterialDeclaresGlsl150CoreProfileSupport() throws IOException {
        String j3md = Files.readString(Path.of("assets/MatDefs/Video/MovieMaterial.j3md"));
        assertTrue(j3md.contains("VertexShader GLSL150"));
        assertTrue(j3md.contains("FragmentShader GLSL150"));

        String vert = Files.readString(Path.of("assets/Shaders/Video/MovieMaterial.vert"));
        String frag = Files.readString(Path.of("assets/Shaders/Video/MovieMaterial.frag"));
        assertTrue(vert.contains("GLSLCompat.glsllib"));
        assertTrue(frag.contains("GLSLCompat.glsllib"));
    }
}
