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
package toniarts.openkeeper.view.minimap;

import com.jme3.math.Vector3f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.VertexBuffer.Type;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.view.map.construction.SyntheticModels;

import static org.junit.jupiter.api.Assertions.*;

class MinimapViewTest {

    private final Node gui = new Node("gui");
    private final MinimapView view = new MinimapView(SyntheticModels.assets(), gui);

    private Spatial overlay() {
        return gui.getChild("MinimapOverlay");
    }

    private Geometry part(String name) {
        return (Geometry) ((Node) overlay()).getChild(name);
    }

    @Test
    void theOverlayIsHiddenUntilAttachedAndPlaced() {
        assertNull(overlay());

        view.attach();

        assertNotNull(overlay());
        assertEquals(Spatial.CullHint.Always, overlay().getCullHint());
        assertEquals(Spatial.CullHint.Always, part("MinimapFrustum").getCullHint());
        view.detach();
        assertNull(overlay());
    }

    @Test
    void theLayoutFollowsTheNiftyRectangleWithTheYAxisFlipped() {
        view.attach();

        view.updateLayout(10, 20, 100, 50, 600);

        assertEquals(new Vector3f(10, 530, 0), overlay().getLocalTranslation());
        assertEquals(new Vector3f(100, 50, 1), overlay().getLocalScale());
        assertNotEquals(Spatial.CullHint.Always, overlay().getCullHint());
        view.hide();
        assertEquals(Spatial.CullHint.Always, overlay().getCullHint());
    }

    @Test
    void theRasterIsUploadedToTheDiscTexture() {
        view.attach();
        byte[] raster = new byte[MinimapRasteriser.RASTER_SIZE * MinimapRasteriser.RASTER_SIZE * 3];
        raster[0] = 42;

        view.updateRaster(raster);

        var texture = part("MinimapDisc").getMaterial().getTextureParam("ColorMap").getTextureValue();
        assertEquals(42, texture.getImage().getData(0).get(0));
    }

    @Test
    void theNorthIndicatorOrbitsTheRimAndStaysUpright() {
        view.attach();
        float[] north = com.jme3.util.BufferUtils.getFloatArray(part("MinimapNorthIndicator").getMesh().getFloatBuffer(Type.Position));
        float northX = (north[0] + north[3]) / 2;
        float northY = (north[1] + north[7]) / 2;
        assertEquals(0.5f, northX, 1e-4f);
        assertTrue(northY > 0.5f);

        view.updateNorthIndicator((float) Math.PI / 2);

        float[] east = com.jme3.util.BufferUtils.getFloatArray(part("MinimapNorthIndicator").getMesh().getFloatBuffer(Type.Position));
        assertEquals((east[3] - east[0]), (north[3] - north[0]), 1e-5f);
        assertTrue((east[0] + east[3]) / 2 > 0.5f);
        assertEquals(0.5f, (east[1] + east[7]) / 2, 1e-4f);
    }

    @Test
    void theDiscTurnsWithTheYaw() {
        view.attach();
        float[] before = com.jme3.util.BufferUtils.getFloatArray(part("MinimapDisc").getMesh().getFloatBuffer(Type.TexCoord));

        view.updateYaw(1f);

        float[] after = com.jme3.util.BufferUtils.getFloatArray(part("MinimapDisc").getMesh().getFloatBuffer(Type.TexCoord));
        assertFalse(java.util.Arrays.equals(before, after));
    }

    @Test
    void theFrustumIsShownWhenAllCornersHitTheGround() {
        view.attach();
        view.updateLayout(0, 0, 100, 100, 100);
        Vector3f[] corners = {new Vector3f(10, 0, 10), new Vector3f(14, 0, 10), new Vector3f(14, 0, 14), new Vector3f(10, 0, 14)};

        view.updateFrustum(corners, 20, 20, 0f);

        assertNotEquals(Spatial.CullHint.Always, part("MinimapFrustum").getCullHint());
        assertTrue(part("MinimapFrustum").getMesh().getVertexCount() >= 4);
        view.hideFrustum();
        assertEquals(Spatial.CullHint.Always, part("MinimapFrustum").getCullHint());
    }

    @Test
    void theFrustumIsHiddenWhenACornerMissesTheGroundOrIsOutsideTheDisc() {
        view.attach();
        view.updateLayout(0, 0, 100, 100, 100);
        Vector3f[] corners = {new Vector3f(10, 0, 10), null, new Vector3f(14, 0, 14), new Vector3f(10, 0, 14)};
        view.updateFrustum(new Vector3f[]{new Vector3f(10, 0, 10), new Vector3f(14, 0, 10), new Vector3f(14, 0, 14), new Vector3f(10, 0, 14)}, 20, 20, 0.5f);
        assertNotEquals(Spatial.CullHint.Always, part("MinimapFrustum").getCullHint());

        view.updateFrustum(corners, 20, 20, 0f);
        assertEquals(Spatial.CullHint.Always, part("MinimapFrustum").getCullHint());

        // Far away from the map, nothing of the outline is inside the round minimap
        view.updateFrustum(new Vector3f[]{new Vector3f(900, 0, 900), new Vector3f(910, 0, 900),
            new Vector3f(910, 0, 910), new Vector3f(900, 0, 910)}, 20, 20, 0f);
        assertEquals(Spatial.CullHint.Always, part("MinimapFrustum").getCullHint());
    }
}
