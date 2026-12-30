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
package toniarts.openkeeper.view.selection;

import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.Geometry;
import com.jme3.scene.Spatial;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.HeadlessApp;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.view.map.TerrainDeformer;

import static org.junit.jupiter.api.Assertions.*;

class SelectionHandlerTest {

    private static final class Handler extends SelectionHandler {

        boolean visible = true;
        Set<Point> blocks = Set.of();
        TerrainDeformer deformer;
        ColorIndicator indicator = ColorIndicator.BLUE;

        Handler(HeadlessApp headless) {
            super(headless.app());
        }

        @Override
        public boolean isVisible() {
            return visible;
        }

        @Override
        protected boolean isBlock(Point tile) {
            return blocks.contains(tile);
        }

        @Override
        protected TerrainDeformer getDeformer() {
            return deformer;
        }

        @Override
        protected ColorIndicator getColorIndicator() {
            return indicator;
        }
    }

    private HeadlessApp headless;
    private Handler handler;

    @BeforeEach
    void setUp() {
        headless = new HeadlessApp();
        Camera cam = headless.app().getCamera();
        cam.setLocation(new Vector3f(5f, 10f, 5f));
        cam.lookAt(new Vector3f(5f, 1f, 5f), Vector3f.UNIT_Z.negate());
        handler = new Handler(headless);
    }

    @AfterEach
    void tearDown() {
        headless.close();
    }

    private Vector2f centre() {
        Camera cam = headless.app().getCamera();
        return new Vector2f(cam.getWidth() / 2f, cam.getHeight() / 2f);
    }

    private Geometry outline() {
        return (Geometry) headless.app().getRootNode().getChild("wireBox");
    }

    @Test
    void theOutlineIsAttachedAndRemovedAgain() {
        assertNotNull(outline());

        handler.cleanup();

        assertNull(headless.app().getRootNode().getChild("wireBox"));
    }

    @Test
    void theColourIndicatorsAreTheOverlayColours() {
        for (SelectionHandler.ColorIndicator indicator : SelectionHandler.ColorIndicator.values()) {
            assertNotNull(indicator.getColor());
        }
        assertEquals(SelectionHandler.ColorIndicator.BLUE, handler.getSelectionColor());
    }

    @Test
    void updateFindsTheTileUnderTheCursorOnce() {
        assertTrue(handler.update(centre()));

        assertEquals(new Point(5, 5), handler.getPointedTileIndex());
        assertEquals(new Vector2f(5, 5), handler.getPointedTilePosition());
        assertEquals(5f, handler.getActualPointedPosition().x, 0.1f);
        assertEquals(5f, handler.getActualPointedPosition().y, 0.1f);
        // Same tile again
        assertFalse(handler.update(centre()));
    }

    @Test
    void blocksAreHitOnTheirTop() {
        handler.blocks = Set.of(new Point(5, 5));

        assertTrue(handler.update(centre()));

        assertEquals(new Point(5, 5), handler.getPointedTileIndex());
    }

    @Test
    void aCameraLookingUpPicksNothing() {
        headless.app().getCamera().lookAt(new Vector3f(5f, 20f, 5f), Vector3f.UNIT_Z.negate());

        assertFalse(handler.update(centre()));
        assertEquals(new Point(), handler.getPointedTileIndex());
    }

    @Test
    void thePositionAtHeightFollowsTheRay() {
        handler.update(centre());

        Vector2f atFloor = handler.getPointedPositionAtHeight(1f);

        assertEquals(5f, atFloor.x, 0.1f);
        assertEquals(5f, atFloor.y, 0.1f);
    }

    @Test
    void aHorizontalRayFallsBackToThePointedPosition() {
        Camera cam = headless.app().getCamera();
        handler.update(centre());
        cam.lookAt(new Vector3f(50f, 10f, 5f), Vector3f.UNIT_Y);
        handler.update(centre());

        assertSame(handler.getActualPointedPosition(), handler.getPointedPositionAtHeight(1f));
    }

    @Test
    void movingWithoutAnActiveSelectionMovesBothCorners() {
        handler.setPos(new Vector2f(2, 2));

        assertEquals(new Vector2f(2, 2), handler.getSelectionArea().getRealStart());
        assertEquals(new Vector2f(2, 2), handler.getSelectionArea().getRealEnd());
    }

    @Test
    void anActiveSelectionStretchesFromTheStart() {
        handler.setPos(new Vector2f(2, 2));
        handler.setActive(true);
        assertTrue(handler.isActive());

        handler.setPos(new Vector2f(4, 3));

        assertEquals(new Vector2f(2, 2), handler.getSelectionArea().getStart());
        assertEquals(new Vector2f(4, 3), handler.getSelectionArea().getEnd());
        handler.setActive(false);
        assertFalse(handler.isActive());
    }

    @Test
    void theOutlineCoversTheSelectedArea() {
        handler.setPos(new Vector2f(2, 2));
        handler.setActive(true);
        handler.setPos(new Vector2f(4, 3));

        var bound = outline().getMesh().getBound();
        assertEquals(3f, bound.getCenter().x, 0.01f);
        assertEquals(2.5f, bound.getCenter().z, 0.01f);
        assertEquals(Spatial.CullHint.Never, outline().getCullHint());
    }

    @Test
    void anInvisibleSelectionIsCulled() {
        handler.visible = false;

        handler.updateSelectionBox();

        assertEquals(Spatial.CullHint.Always, outline().getCullHint());
    }

    @Test
    void theColourFollowsTheIndicator() {
        handler.indicator = SelectionHandler.ColorIndicator.RED;

        handler.updateSelectionBox();

        assertEquals(SelectionHandler.ColorIndicator.RED, handler.getSelectionColor());
        ColorRGBA colour = (ColorRGBA) ((Material) outline().getMaterial()).getParam("Color").getValue();
        assertEquals(SelectionHandler.ColorIndicator.RED.getColor(), colour);
    }

    @Test
    void theDeformerBendsTheOutlineAndRebuildsItWhenItsVersionChanges() {
        float[] lean = {0.5f, 0.5f, 0.5f};
        boolean[] solid = {true};
        TerrainDeformer deformer = new TerrainDeformer(8, 8,
                (x, y) -> new TerrainDeformer.TileShape(solid[0], 0.25f, 0.125f, lean, lean)); // skipcq: JAVA-W1035 the shape follows solid[0], which the test changes
        handler.deformer = deformer;
        handler.setPos(new Vector2f(3, 3));
        handler.updateSelectionBox();
        int version = deformer.getVersion();

        solid[0] = false;
        deformer.invalidateAll();
        handler.update(centre());

        assertNotEquals(version, deformer.getVersion());
        assertNotNull(outline().getMesh().getBound());
    }
}
