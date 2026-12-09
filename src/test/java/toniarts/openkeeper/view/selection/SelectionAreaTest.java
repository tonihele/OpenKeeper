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

import com.jme3.math.Vector2f;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.*;

class SelectionAreaTest {

    private static Set<Point> collect(SelectionArea area, int expected) {
        Set<Point> points = new HashSet<>();
        int count = 0;
        for (List<Point> diagonal : area) {
            for (Point point : diagonal) {
                assertTrue(points.add(point), "visited twice: " + point);
                count++;
            }
            assertTrue(count <= expected, "iteration does not stop");
        }
        return points;
    }

    @Test
    void startAndEndAreNormalisedButTheRealOnesKeepTheClickOrder() {
        SelectionArea area = new SelectionArea(new Vector2f(5, 1), new Vector2f(2, 4));

        assertEquals(new Vector2f(2, 1), area.getStart());
        assertEquals(new Vector2f(5, 4), area.getEnd());
        assertEquals(new Vector2f(5, 1), area.getRealStart());
        assertEquals(new Vector2f(2, 4), area.getRealEnd());
        assertEquals(new Vector2f(3.5f, 2.5f), area.getCenter());
    }

    @Test
    void settersMoveTheCorners() {
        SelectionArea area = new SelectionArea(2f);

        area.setStart(new Vector2f(3, 3));
        assertEquals(new Vector2f(3, 3), area.getRealEnd());
        area.setEnd(new Vector2f(5, 4));
        assertEquals(2f, area.getScale());
        assertEquals(1.5f, area.getDeltaX());
        assertEquals(1f, area.getDeltaY());
        area.setScale(1f);
        assertEquals(3f, area.getDeltaX());
        assertEquals(2f, area.getDeltaY());
    }

    @Test
    void scaledConstructorWithCorners() {
        SelectionArea area = new SelectionArea(4f, new Vector2f(1, 1), new Vector2f(1, 1));

        assertEquals(4f, area.getScale());
        assertEquals(0.25f, area.getDeltaX());
    }

    @Test
    void iteratesEveryTileOnceWithoutOverrun() {
        for (int[] size : new int[][]{{1, 1}, {3, 1}, {1, 3}, {3, 2}, {2, 3}, {4, 4}, {5, 2}}) {
            SelectionArea area = new SelectionArea(new Vector2f(2, 3), new Vector2f(2 + size[0] - 1, 3 + size[1] - 1));

            Set<Point> points = collect(area, size[0] * size[1]);

            assertEquals(size[0] * size[1], points.size(), size[0] + "x" + size[1]);
            for (Point point : points) {
                assertTrue(point.x >= 2 && point.x < 2 + size[0] && point.y >= 3 && point.y < 3 + size[1]);
            }
        }
    }

    @Test
    void anAreaDrawnBackwardsIteratesTheSameTiles() {
        Set<Point> forward = collect(new SelectionArea(new Vector2f(1, 1), new Vector2f(3, 2)), 6);
        Set<Point> backward = collect(new SelectionArea(new Vector2f(3, 2), new Vector2f(1, 1)), 6);

        assertEquals(forward, backward);
    }

    @Test
    void theIteratorCanNotRemoveOrBeDrainedAtOnce() {
        var iterator = new SelectionArea(new Vector2f(0, 0), new Vector2f(0, 0)).iterator();

        assertThrows(UnsupportedOperationException.class, iterator::remove);
        assertThrows(UnsupportedOperationException.class, () -> iterator.forEachRemaining(list -> { }));
        assertTrue(iterator.hasNext());
        assertEquals(List.of(new Point(0, 0)), iterator.next());
        assertFalse(iterator.hasNext());
    }
}
