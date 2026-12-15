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
package toniarts.openkeeper.video;

import com.jme3.app.Application;
import com.jme3.asset.AssetManager;
import com.jme3.asset.DesktopAssetManager;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector2f;
import com.jme3.system.AppSettings;
import com.jme3.system.JmeContext;
import java.lang.reflect.Proxy;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.video.tgq.TgqFrame;

import static org.junit.jupiter.api.Assertions.*;
import static toniarts.openkeeper.video.tgq.TgqFixture.macroblock;
import static toniarts.openkeeper.video.tgq.TgqFixture.videoFrame;

class MovieMaterialTest {

    private static Application app() {
        AssetManager assets = new DesktopAssetManager(true);
        JmeContext context = (JmeContext) Proxy.newProxyInstance(JmeContext.class.getClassLoader(), new Class<?>[]{JmeContext.class},
                (proxy, method, args) -> method.getName().equals("getSettings") ? new AppSettings(true) : null);
        return (Application) Proxy.newProxyInstance(Application.class.getClassLoader(), new Class<?>[]{Application.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getAssetManager" ->
                        assets;
                    case "getContext" ->
                        context;
                    default ->
                        null;
                });
    }

    private static TgqFrame frame(int width, int height) {
        String mb = macroblock(50, "");
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < (width + 15) / 16 * ((height + 15) / 16); i++) {
            all.append(i == 0 ? mb : macroblock(0, ""));
        }
        return new TgqFrame(videoFrame(width, height, 10, all.toString()), 0);
    }

    @Test
    void createsTheMaterialWithDefaultParameters() {
        MovieMaterial movie = new MovieMaterial(app(), true);

        Material material = movie.getMaterial();

        assertSame(material, movie.getMaterial());
        assertEquals(Boolean.TRUE, material.getParam("NoFrame").getValue());
        assertEquals(new Vector2f(1, 1), material.getParam("AspectValues").getValue());
        assertNotNull(material.getParam("LetterboxColor"));
        assertNotNull(material.getTextureParam("TexLuma"));
        assertEquals(1f, movie.getAspectRatio());
    }

    @Test
    void newFrameUpdatesAspectAndTextures() {
        MovieMaterial movie = new MovieMaterial(app(), true);
        Material material = movie.getMaterial();

        movie.videoFrameUpdated(frame(32, 16));
        movie.update(0.1f);

        assertEquals(2f, movie.getAspectRatio());
        assertEquals(Boolean.FALSE, material.getParam("NoFrame").getValue());
        assertEquals(new Vector2f(1, 2), material.getParam("AspectValues").getValue());
        assertEquals(new Vector2f(1, 1), material.getParam("ValidRange").getValue());
        assertEquals(32, material.getTextureParam("TexLuma").getTextureValue().getImage().getWidth());
        assertEquals(16, material.getTextureParam("TexCb").getTextureValue().getImage().getWidth());

        // The same frame again, and a second frame of the same size reuse the textures
        movie.update(0.1f);
        movie.videoFrameUpdated(frame(32, 16));
        movie.update(0.1f);
    }

    @Test
    void partialFramesProduceAValidRange() {
        MovieMaterial movie = new MovieMaterial(app(), false);
        Material material = movie.getMaterial();

        movie.videoFrameUpdated(frame(20, 18));
        movie.update(0.1f);

        Vector2f range = (Vector2f) material.getParam("ValidRange").getValue();
        assertEquals(20f / 32f, range.x, 0.0001f);
        assertEquals(18f / 32f, range.y, 0.0001f);
        assertEquals(new Vector2f(1, 1), material.getParam("AspectValues").getValue());
    }

    @Test
    void letterboxColourIsAppliedOnlyWhenLetterboxing() {
        MovieMaterial boxed = new MovieMaterial(app(), true);
        boxed.setLetterboxColor(ColorRGBA.Black); // before the material exists
        Material material = boxed.getMaterial();
        assertEquals(ColorRGBA.Black, material.getParam("LetterboxColor").getValue());
        boxed.setLetterboxColor(ColorRGBA.Blue);
        assertEquals(ColorRGBA.Blue, material.getParam("LetterboxColor").getValue());

        MovieMaterial plain = new MovieMaterial(app(), false);
        Material plainMaterial = plain.getMaterial();
        plain.setLetterboxColor(ColorRGBA.Blue);
        assertNull(plainMaterial.getParam("LetterboxColor"));
    }

    @Test
    void disposedMaterialIgnoresFrames() {
        MovieMaterial movie = new MovieMaterial(app(), true);
        Material material = movie.getMaterial();

        movie.dispose();
        movie.videoFrameUpdated(frame(16, 16));
        movie.update(0.1f);

        assertEquals(Boolean.TRUE, material.getParam("NoFrame").getValue());
    }

    @Test
    void brokenFramesAreSwallowed() {
        MovieMaterial movie = new MovieMaterial(app(), true);
        movie.getMaterial();

        movie.videoFrameUpdated(null);
        movie.update(0.1f);
    }
}
