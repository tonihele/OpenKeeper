package toniarts.openkeeper.view.control;

import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Quad;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UnitFlowerControlTest {

    @Test
    void fullHealthShowsAllSegments() {
        assertEquals(0, UnitFlowerControl.getHealthIndex(500, 500));
    }

    @Test
    void healthOnSegmentBoundaryIsNotRoundedUp() {

        // An imp has 500 health and takes 100 damage per slap
        assertEquals(1, UnitFlowerControl.getHealthIndex(400, 500));
        assertEquals(2, UnitFlowerControl.getHealthIndex(300, 500));
        assertEquals(3, UnitFlowerControl.getHealthIndex(200, 500));
        assertEquals(4, UnitFlowerControl.getHealthIndex(100, 500));
    }

    @Test
    void partialSegmentStillShowsTheSegment() {
        assertEquals(0, UnitFlowerControl.getHealthIndex(499, 500));
        assertEquals(4, UnitFlowerControl.getHealthIndex(1, 500));
    }

    @Test
    void noHealthShowsNoSegments() {
        assertEquals(5, UnitFlowerControl.getHealthIndex(0, 500));
        assertEquals(5, UnitFlowerControl.getHealthIndex(-10, 500));
    }

    @Test
    void healthAboveMaximumShowsAllSegments() {
        assertEquals(0, UnitFlowerControl.getHealthIndex(600, 500));
    }

    @Test
    void invalidMaximumShowsNoSegments() {
        assertEquals(5, UnitFlowerControl.getHealthIndex(100, 0));
    }

    @Test
    void flowerSizeIsIndependentOfUnitScale() {
        Node unit = new Node();
        Geometry flower = new Geometry("Health indicator", new Quad(0.5f, 0.5f));
        unit.attachChild(flower);

        for (float scale : new float[]{0.5f, 1f, 1.5f, 2f}) {
            unit.setLocalScale(scale);
            UnitFlowerControl.updateFlowerScale(unit, flower);
            unit.updateGeometricState();

            assertEquals(1f, flower.getWorldScale().x, 0.00001f);
            assertEquals(1f, flower.getWorldScale().y, 0.00001f);
            assertEquals(1f, flower.getWorldScale().z, 0.00001f);
        }
    }

    @Test
    void flowerScaleIsRestoredWhenUnitReturnsToNormalSize() {
        Node unit = new Node();
        Geometry flower = new Geometry("Health indicator", new Quad(0.5f, 0.5f));
        unit.attachChild(flower);

        unit.setLocalScale(2f);
        UnitFlowerControl.updateFlowerScale(unit, flower);
        assertEquals(0.5f, flower.getLocalScale().x);

        unit.setLocalScale(1f);
        UnitFlowerControl.updateFlowerScale(unit, flower);
        assertEquals(1f, flower.getLocalScale().x);
    }

}
