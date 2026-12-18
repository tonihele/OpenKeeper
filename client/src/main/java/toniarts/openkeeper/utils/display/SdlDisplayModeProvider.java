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

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Enumerates the primary display modes through the SDL3 API used by jME 3.10.
 */
final class SdlDisplayModeProvider extends DefaultDisplayModeProvider {

    private final Method wasInit;
    private final Method initSubSystem;
    private final Method quitSubSystem;
    private final Field initVideoVal;
    private final Method getPrimaryDisplay;
    private final Method getFullscreenDisplayModes;
    private final Method getCurrentDisplayMode;
    private final Method createDisplayMode;
    private final Method w;
    private final Method h;
    private final Method format;
    private final Method refreshRate;
    private final Method bitsPerPixel;
    private final Method free;
    private final Method hasRemaining;
    private final Method get;
    private final Method address;

    public SdlDisplayModeProvider() {
        try {
            Class<?> sdlInitClass = Class.forName("org.lwjgl.sdl.SDLInit");
            wasInit = sdlInitClass.getDeclaredMethod("SDL_WasInit", int.class);
            initSubSystem = sdlInitClass.getDeclaredMethod("SDL_InitSubSystem", int.class);
            quitSubSystem = sdlInitClass.getDeclaredMethod("SDL_QuitSubSystem", int.class);
            initVideoVal = sdlInitClass.getDeclaredField("SDL_INIT_VIDEO");

            Class<?> vidModeClass = Class.forName("org.lwjgl.sdl.SDLVideo");
            getPrimaryDisplay = vidModeClass.getDeclaredMethod("SDL_GetPrimaryDisplay");
            getFullscreenDisplayModes = vidModeClass.getDeclaredMethod("SDL_GetFullscreenDisplayModes", int.class);
            getCurrentDisplayMode = vidModeClass.getDeclaredMethod("SDL_GetCurrentDisplayMode", int.class);

            Class<?> displayModeClass = Class.forName("org.lwjgl.sdl.SDL_DisplayMode");
            createDisplayMode = displayModeClass.getDeclaredMethod("create", long.class);
            w = displayModeClass.getDeclaredMethod("w");
            h = displayModeClass.getDeclaredMethod("h");
            format = displayModeClass.getDeclaredMethod("format");
            refreshRate = displayModeClass.getDeclaredMethod("refresh_rate");

            Class<?> pixelsClass = Class.forName("org.lwjgl.sdl.SDLPixels");
            bitsPerPixel = pixelsClass.getDeclaredMethod("SDL_BITSPERPIXEL", int.class);

            Class<?> freeFuncClass = Class.forName("org.lwjgl.sdl.SDL_free_func");
            free = freeFuncClass.getMethod("free", long.class);

            Class<?> pointBufferClass = Class.forName("org.lwjgl.PointerBuffer");
            hasRemaining = pointBufferClass.getMethod("hasRemaining");
            get = pointBufferClass.getDeclaredMethod("get");
            address = pointBufferClass.getMethod("address");
        } catch (ClassNotFoundException | NoSuchMethodException | SecurityException | NoSuchFieldException ex) {
            throw new RuntimeException("Failed to instantiate SDL display mode provider. Has API been changed?", ex);
        }
    }

    @Override
    public List<DisplayMode> getDisplayModes() {
        try {
        boolean initializeVideo = ((int) wasInit.invoke(null, initVideoVal.getInt(null)) & initVideoVal.getInt(null)) == 0;
        if (initializeVideo && !(boolean) initSubSystem.invoke(null, initVideoVal.getInt(null))) {
            return Collections.emptyList();
        }

        try {
            int displayId = (int) getPrimaryDisplay.invoke(null);
            if (displayId == 0) {
                return Collections.emptyList();
            }

            List<DisplayMode> displayModes = new ArrayList<>();
            Object modes = getFullscreenDisplayModes.invoke(null, displayId);
            if (modes != null) {
                try {
                    while ((boolean) hasRemaining.invoke(modes)) {
                        addDisplayMode(displayModes, toDisplayMode(createDisplayMode.invoke(null, (long) get.invoke(modes))));
                    }
                } finally {
                    free.invoke(null, (long) address.invoke(modes));
                }
            }

            if (displayModes.isEmpty()) {
                Object currentMode = getCurrentDisplayMode.invoke(null, displayId);
                if (currentMode != null) {
                    addDisplayMode(displayModes, toDisplayMode(currentMode));
                }
            }

            return displayModes;
        } finally {
            if (initializeVideo) {
                quitSubSystem.invoke(null, initVideoVal.getInt(null));
            }
        }
        } catch (IllegalAccessException | InvocationTargetException ex) {
            throw new RuntimeException("Failed to get display modes from SDL", ex);
        }
    }

    private DisplayMode toDisplayMode(Object mode) throws InvocationTargetException, IllegalAccessException {
        DisplayMode displayMode = new DisplayMode((int) w.invoke(mode), (int) h.invoke(mode));
        displayMode.addBitDepth((Integer) bitsPerPixel.invoke(null, (int) format.invoke(mode)));
        displayMode.addRefreshRate(Math.round((float) refreshRate.invoke(mode)));
        return displayMode;
    }

    @Override
    public boolean isFullScreenSupported() {
        return true;
    }

    @Override
    public boolean isBorderlessFullScreenSupported() {
        return true;
    }
}
