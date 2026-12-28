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
package toniarts.openkeeper.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jme3.math.Vector3f;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * The rules of the automatic camera, with a fake view and a clock that the test turns. A glide arrives at once.
 */
class AutoCameraTest {

    private long now = 1_000_000_000_000L;
    private final List<Vector3f> glides = new ArrayList<>();
    private final List<Vector3f> jumps = new ArrayList<>();
    private Vector3f shown = new Vector3f();
    private boolean cutscene;
    private boolean busy;
    private boolean broken;

    private final ClientCamera camera = new ClientCamera(Runnable::run, (ClientCamera.View) Proxy.newProxyInstance(
            getClass().getClassLoader(), new Class<?>[]{ClientCamera.View.class}, (proxy, method, args) -> switch (method.getName()) {
                case "read" -> new ClientCamera.Reading(shown, 11.5f, "GAME", cutscene);
                case "busy" -> busy;
                // Within three world units is well in view
                case "inView" -> shown.distance((Vector3f) args[0]) < 3;
                case "glideTo" -> {
                    if (broken) {
                        throw new IllegalStateException("no camera");
                    }
                    glides.add((Vector3f) args[0]);
                    shown = (Vector3f) args[0];
                    yield null;
                }
                case "lookAt" -> {
                    jumps.add((Vector3f) args[0]);
                    shown = (Vector3f) args[0];
                    yield null;
                }
                default -> null;
            }), 50, () -> now);

    {
        camera.auto(true);
    }

    private void after(double seconds) {
        now += (long) (seconds * 1e9);
        camera.update();
    }

    private static Vector3f at(int x, int y) {
        return WorldUtils.pointToVector3f(x, y);
    }

    @Test
    void itGlidesToTheNewestActionAndNotOftenerThanEveryFewSeconds() {
        camera.show(new Point(20, 20));
        after(0.1);
        assertEquals(List.of(at(20, 20)), glides);

        camera.show(new Point(40, 40));
        after(0.5);
        camera.show(new Point(60, 60));
        after(0.5);
        assertEquals(1, glides.size(), "too soon after the last move");
        after(ClientCamera.MOVE_EVERY_SECONDS);
        assertEquals(List.of(at(20, 20), at(60, 60)), glides, "only the newest place counts");
    }

    @Test
    void aPlaceThatIsWellInViewMovesNothing() {
        camera.show(new Point(1, 0));
        after(0.1);
        after(ClientCamera.MOVE_EVERY_SECONDS);
        assertTrue(glides.isEmpty());
    }

    @Test
    void aFightGoesFirstAndAfterItTheActionsCountAgain() {
        camera.fight(new Point(30, 30));
        camera.show(new Point(60, 60));
        after(0.1);
        assertEquals(List.of(at(30, 30)), glides);
        camera.show(new Point(60, 60));
        after(ClientCamera.MOVE_EVERY_SECONDS);
        assertEquals(1, glides.size(), "actions are no reason to leave a fight");

        after(ClientCamera.FIGHT_HOLD_SECONDS);
        camera.show(new Point(60, 60));
        after(0.1);
        assertEquals(List.of(at(30, 30), at(60, 60)), glides);
    }

    @Test
    void afterAManualMoveItWaits() {
        after(0.1);
        shown = new Vector3f(50, 0, 50);
        after(0.1);
        assertTrue(camera.autoPause() > 0);
        camera.show(new Point(20, 20));
        after(1);
        assertTrue(glides.isEmpty());

        after(ClientCamera.MANUAL_PAUSE_SECONDS);
        camera.show(new Point(20, 20));
        after(0.1);
        assertEquals(List.of(at(20, 20)), glides);
    }

    @Test
    void aJumpOfTheToolPausesItToo() {
        camera.lookAt(new Point(5, 5));
        camera.show(new Point(40, 40));
        after(0.1);
        assertTrue(glides.isEmpty());
        assertEquals(List.of(at(5, 5)), jumps);
        assertEquals(ClientCamera.MANUAL_PAUSE_SECONDS, camera.autoPause(), 1);
    }

    @Test
    void switchedOffCutsceneOrPossessionMoveNothing() {
        camera.auto(false);
        camera.show(new Point(20, 20));
        after(0.1);
        camera.auto(true);
        cutscene = true;
        camera.show(new Point(20, 20));
        after(0.1);
        cutscene = false;
        busy = true;
        camera.fight(new Point(20, 20));
        after(0.1);
        assertTrue(glides.isEmpty());
    }

    @Test
    void aFailingGlideBreaksNothing() {
        broken = true;
        camera.show(new Point(20, 20));
        after(0.1);
        assertTrue(glides.isEmpty());
    }
}
