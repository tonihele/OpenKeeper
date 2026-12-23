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
package toniarts.openkeeper.view.lighting;

import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * What the scene lights hand to the shaders: the lights near the camera in the
 * light data, at most as many as fit, and the light of a flat thing sampled at
 * one point
 */
class SceneLightsTest {

    private static LightSource light(LightSource.Kind kind, Vector3f position, float radius) {
        return new LightSource(kind, null, position, 255, 0, 0, 1f, radius);
    }

    private static float red(Vector3f at, LightSource... lights) {
        return SceneLights.computeFlatLight(at, List.of(lights)).r;
    }

    private static int uploadedLights(SceneLights scene) throws ReflectiveOperationException {
        return (int) ((FloatBuffer) HeadlessApp.get(scene, "lightFloats")).get(0);
    }

    @Test
    void onlyTheLightsNearTheCameraAreUploaded() throws ReflectiveOperationException {
        Camera camera = new Camera(800, 600);
        camera.setFrustumPerspective(45f, 800f / 600f, 1f, 100f);
        camera.setLocation(new Vector3f(0, 20, 0));
        camera.lookAtDirection(new Vector3f(0, -1, 0), Vector3f.UNIT_Z);
        SceneLights scene = new SceneLights();
        scene.setGlobalAmbient(new ColorRGBA(0.2f, 0.3f, 0.4f, 1f));

        scene.update(List.of(light(LightSource.Kind.THING, new Vector3f(0, 0, 0), 2f),
                light(LightSource.Kind.THING, new Vector3f(1000, 0, 1000), 2f)), camera);

        assertEquals(1, uploadedLights(scene));
        assertEquals(0.3f, ((FloatBuffer) HeadlessApp.get(scene, "lightFloats")).get(2), 0.0001f);
    }

    @Test
    void lightsBeyondWhatTheTextureHoldsAreDropped() throws ReflectiveOperationException {
        List<LightSource> lights = new ArrayList<>();
        for (int i = 0; i <= SceneLights.MAX_LIGHTS; i++) {
            lights.add(light(LightSource.Kind.THING, new Vector3f(i, 0, 0), 1f));
        }
        SceneLights scene = new SceneLights();

        scene.update(lights, null);
        assertEquals(SceneLights.MAX_LIGHTS, uploadedLights(scene));
        assertTrue((boolean) HeadlessApp.get(scene, "warnedAboutLightCount"));

        // Warned only once
        scene.update(lights, null);
        assertEquals(SceneLights.MAX_LIGHTS, uploadedLights(scene));
    }

    @Test
    void tilesOutsideTheAmbientMapAreIgnored() {
        SceneLights scene = new SceneLights();
        scene.setTileAmbient(0, 0, ColorRGBA.White, true);

        scene.initAmbientMap(2, 2);
        scene.setTileAmbient(-1, 0, ColorRGBA.White, true);
        scene.setTileAmbient(0, -1, ColorRGBA.White, true);
        scene.setTileAmbient(2, 0, ColorRGBA.White, true);
        scene.setTileAmbient(0, 2, ColorRGBA.White, true);
        scene.setTileAmbient(1, 1, ColorRGBA.White, true);

        assertEquals(ColorRGBA.Black, scene.getGlobalAmbient());
    }

    @Test
    void aFlatThingIsLitFullyAtTheLightAndLessFurtherAway() {
        LightSource lamp = light(LightSource.Kind.THING, new Vector3f(0, 0, 0), 2f);

        assertEquals(1f, red(new Vector3f(0, 0, 0), lamp), 0.0001f);
        float r2 = 2.01f * 2.01f;
        assertEquals((r2 - 1f) * 1.25f / r2, red(new Vector3f(1, 0, 0), lamp), 0.001f);
        assertEquals(0f, red(new Vector3f(3, 0, 0), lamp), "Out of its reach");
    }

    @Test
    void terrainDisabledAndIgnoredObjectLightsDoNotLightAFlatThing() {
        LightSource terrain = light(LightSource.Kind.TERRAIN, new Vector3f(0, 0, 0), 2f);
        LightSource off = light(LightSource.Kind.THING, new Vector3f(0, 0, 0), 2f);
        off.setEnabled(false);
        LightSource object = light(LightSource.Kind.THING, new Vector3f(0, 0, 0), 2f);
        object.setObjectLight(true);
        LightSource none = light(LightSource.Kind.THING, new Vector3f(0, 0, 0), 0f);
        none.setRadius(-LightConstants.SOFT_FALLOFF_TAIL_TILES);

        assertEquals(0f, red(Vector3f.ZERO, terrain, off, none));
        assertEquals(1f, red(Vector3f.ZERO, object));
        assertEquals(0f, SceneLights.computeFlatLight(Vector3f.ZERO, List.of(object), true).r);
    }

    @Test
    void theCursorLightFadesWhereOtherLightsComeBackBright() {
        LightSource lamp = light(LightSource.Kind.THING, new Vector3f(0, 0, 0), LightConstants.MAX_LIGHT_RADIUS_TILES);
        LightSource cursor = light(LightSource.Kind.CURSOR, new Vector3f(0, 0, 0), LightConstants.MAX_LIGHT_RADIUS_TILES);

        // Beyond four tiles the original's distance table saturates again
        Vector3f far = new Vector3f(4.25f, 0, 0);
        assertEquals(1f, red(far, lamp), 0.0001f);
        float radius = LightConstants.MAX_LIGHT_RADIUS_TILES + LightConstants.SOFT_FALLOFF_TAIL_TILES;
        float r2 = radius * radius;
        float d2 = 4.25f * 4.25f;
        assertEquals((r2 - d2) * (0.25f + 16f / 289f) / r2, red(far, cursor), 0.001f);

        // Exactly four tiles away is its dark gap
        assertEquals(0f, red(new Vector3f(4, 0, 0), lamp));

        // And the cursor is at its brightest under the hand
        assertEquals(1f, red(Vector3f.ZERO, cursor), 0.0001f);
    }
}
