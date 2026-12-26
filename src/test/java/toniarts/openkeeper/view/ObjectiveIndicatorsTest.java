/*
 * Copyright (C) 2026 OpenKeeper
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
package toniarts.openkeeper.view;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.asset.TextureKey;
import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Node;
import com.jme3.texture.Texture;
import com.jme3.texture.Texture2D;
import com.simsilica.es.base.DefaultEntityData;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.PlayerObjective;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.data.ObjectiveType;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.fogofwar.IFogOfWarInformation;
import static org.junit.jupiter.api.Assertions.*;

class ObjectiveIndicatorsTest {

    private static Camera camera() {
        Camera camera = new Camera(1000, 800);
        camera.setLocation(new Vector3f(50, 20, 50));
        camera.lookAtDirection(new Vector3f(0, -1, 0), new Vector3f(0, 0, -1));
        camera.setParallelProjection(true);
        camera.setFrustum(1, 100, -10, 10, 8, -8);
        camera.update();
        return camera;
    }

    @Test
    void clipsOffscreenTargetsAroundTheHud() {
        Camera camera = camera();
        Vector3f result = new Vector3f();
        assertFalse(ObjectiveIndicators.project(camera, new Vector3f(50, 1, 50), result));
        assertTrue(ObjectiveIndicators.project(camera, new Vector3f(90, 1, 50), result));
        assertEquals(979, result.x, 0.01f);
        assertEquals(-FastMath.HALF_PI, result.z, 0.01f);
        assertTrue(ObjectiveIndicators.project(camera, new Vector3f(50, 1, 10), result));
        assertEquals(707, result.y, 0.01f);
        assertEquals(0, result.z, 0.01f);
        assertTrue(ObjectiveIndicators.project(camera, new Vector3f(10, 1, 70), result));
        assertEquals(241, result.y, 0.01f);
    }

    @Test
    void targetBehindPerspectiveCameraStillPointsDown() {
        Camera camera = camera();
        camera.setParallelProjection(false);
        camera.setFrustumPerspective(60, 1.25f, 0.1f, 100);
        camera.lookAt(new Vector3f(50, 1, 30), Vector3f.UNIT_Y);
        camera.update();
        Vector3f result = new Vector3f();
        assertTrue(ObjectiveIndicators.project(camera, new Vector3f(50, 1, 90), result));
        assertEquals(500, result.x, 0.01f);
        assertEquals(177, result.y, 0.01f);
    }

    @Test
    void tracksThreeIndependentObjectivesAndForgetsClearedTargets() {
        var data = new DefaultEntityData();
        var assets = new DesktopAssetManager(true) {
            @Override
            public Texture loadTexture(TextureKey key) {
                return new Texture2D();
            }
        };
        Node gui = new Node();
        Camera camera = camera();
        var fog = new IFogOfWarInformation() {
            @Override public boolean isExplored(Point p) { return true; }
            @Override public boolean isPermanentlyExplored(Point p) { return p.x == 70; }
            @Override public boolean isVisible(Point p) { return true; }
            @Override public boolean isPerceived(Point p) { return true; }
            @Override public boolean isHighlightable(Point p) { return false; }
            @Override public boolean isPendingTagged(Point p) { return false; }
        };
        try (var indicators = new ObjectiveIndicators(data, assets, gui)) {
            Node root = (Node) gui.getChild(0);
            var prince = data.createEntity();
            data.setComponents(prince, new Health(100, 100), new PlayerObjective(ObjectiveType.CONVERT),
                    new Position(0, new Vector3f(80, 1, 50)));
            indicators.update(camera, fog, true);
            assertEquals(0, root.getQuantity());
            data.setComponent(prince, new Position(0, new Vector3f(70, 1, 50)));
            indicators.update(camera, fog, true);
            assertEquals(1, root.getQuantity());
            assertNotNull(root.getChild("arrow"));
            assertNotNull(root.getChild("Objective"));
            data.setComponent(prince, new Position(0, new Vector3f(80, 1, 50)));
            var second = data.createEntity();
            var third = data.createEntity();
            for (var id : java.util.List.of(second, third)) {
                data.setComponents(id, new Health(100, 100), new PlayerObjective(ObjectiveType.CONVERT),
                        new Position(0, new Vector3f(70, 1, id.equals(second) ? 20 : 80)));
            }
            indicators.update(camera, fog, false);
            assertEquals(0, root.getQuantity());
            indicators.update(camera, fog, true);
            assertEquals(3, root.getQuantity());
            data.removeComponent(prince, PlayerObjective.class);
            indicators.update(camera, fog, true);
            assertEquals(2, root.getQuantity());
            data.setComponent(prince, new PlayerObjective(ObjectiveType.KILL));
            indicators.update(camera, fog, true);
            assertEquals(2, root.getQuantity());
            data.removeComponent(second, Health.class);
            indicators.update(camera, fog, true);
            assertEquals(1, root.getQuantity());
        } finally {
            data.close();
        }
        assertEquals(0, gui.getQuantity());
    }
}
