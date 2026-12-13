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
package toniarts.openkeeper.utils.display;

import com.jme3.system.AppSettings;
import toniarts.openkeeper.setup.DKFolderSelector;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Maps OpenKeeper's graphics choices onto jMonkeyEngine and configures ANGLE
 * to use its Vulkan implementation when the Vulkan option is selected.
 */
public final class GraphicsBackend {

    private static final Logger logger = System.getLogger(DKFolderSelector.class.getName());

    private GraphicsBackend() {
    }

    /**
     * Lists the available OpenGL renderers and the Vulkan compatibility
     * renderer.
     *
     * @return an immutable list of renderer menu options
     */
    public static List<String> getRendererOptions() {
        List<String> renderers = new ArrayList<>();
        try {
            for (Field field : AppSettings.class.getFields()) {
                if (field.getName().startsWith("LWJGL_OPENGL")
                        && field.getType().equals(String.class)
                        && field.getAnnotation(Deprecated.class) == null
                ) {
                    renderers.add((String) field.get(null));
                }
            }
        } catch (IllegalAccessException | IllegalArgumentException | SecurityException ex) {
            logger.log(Level.WARNING, "Unable to enumerate jMonkeyEngine OpenGL renderers: " + ex.getMessage());
        }
        renderers.add(AppSettings.ANGLE_GLES3);

        return Collections.unmodifiableList(renderers);
    }

    /**
     * Converts a persisted jME renderer identifier to its graphics menu label.
     *
     * @param renderer the jME renderer identifier
     * @return the user-facing option
     */
    public static String toOption(String renderer) {
        return renderer;
    }

    /**
     * Converts a graphics menu choice to the renderer identifier expected by
     * jMonkeyEngine.
     *
     * @param option the selected menu option
     * @return the jME renderer identifier
     */
    public static String toRenderer(String option) {
        return option;
    }

}
