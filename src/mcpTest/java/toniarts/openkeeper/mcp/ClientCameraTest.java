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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * The camera of the GUI game without a screen: the view is a {@link Proxy}, the render thread is a queue that the
 * test runs by hand, so that it can be seen what happens on which thread.
 */
class ClientCameraTest {

    private final List<Runnable> renderThread = new ArrayList<>();
    private final List<Vector3f> looked = new ArrayList<>();
    private final Map<Long, Vector3f> positions = new HashMap<>();
    /** The point in the middle of the screen, as the fake view moves it */
    private Vector3f shown = new Vector3f();
    private final List<String> lens = new ArrayList<>();
    private boolean cutscene;
    private boolean noCamera;
    /** Runs a task at once, as if the test were the render thread */
    private boolean immediate;
    private final ClientCamera camera = new ClientCamera(task -> {
        if (immediate) {
            task.run();
        } else {
            renderThread.add(task);
        }
    }, view(), 50);

    private ClientCamera.View view() {
        return (ClientCamera.View) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{ClientCamera.View.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("lookAt")) {
                        looked.add((Vector3f) args[0]);
                        shown = (Vector3f) args[0];
                        return null;
                    }
                    if (method.getName().equals("zoom") || method.getName().equals("height") || method.getName().equals("view")) {
                        lens.add(method.getName() + " " + args[0]);
                        return null;
                    }
                    if (method.getName().equals("read")) {
                        return noCamera ? null : new ClientCamera.Reading(shown, 11.5f, "GAME", cutscene);
                    }
                    return positions.get(((EntityId) args[0]).getId());
                });
    }

    private void frame() {
        List<Runnable> tasks = new ArrayList<>(renderThread);
        renderThread.clear();
        tasks.forEach(Runnable::run);
        camera.update();
    }

    @Test
    void aJumpIsDoneOnTheRenderThreadNotOnTheCaller() {
        camera.lookAt(new Point(3, 5));

        assertTrue(looked.isEmpty(), "nothing moved before the render thread ran");
        assertEquals(1, renderThread.size());
        frame();
        assertEquals(List.of(WorldUtils.pointToVector3f(3, 5)), looked);
    }

    @Test
    void zoomHeightAndViewAreDoneOnTheRenderThread() {
        immediate = false;
        camera.zoom(-2);
        camera.height(7f);
        camera.view("FAR");

        assertTrue(lens.isEmpty(), "nothing moved before the render thread ran");
        assertEquals(3, renderThread.size());
        frame();
        assertEquals(List.of("zoom -2", "height 7.0", "view FAR"), lens);
    }

    @Test
    void followingLooksAtTheCreatureOnEveryFrame() {
        positions.put(7L, new Vector3f(1, 0, 2));
        camera.follow(new EntityId(7));
        assertEquals(new EntityId(7), camera.following());

        frame();
        positions.put(7L, new Vector3f(4, 0, 6));
        frame();

        assertEquals(List.of(new Vector3f(1, 0, 2), new Vector3f(4, 0, 6)), looked);
    }

    @Test
    void aCreatureWithoutAPlaceIsKeptButNotLookedAt() {
        camera.follow(new EntityId(8));
        frame();
        assertTrue(looked.isEmpty());
        assertEquals(new EntityId(8), camera.following());

        positions.put(8L, new Vector3f(2, 0, 2));
        frame();
        assertEquals(1, looked.size());
    }

    @Test
    void followingNullEndsIt() {
        positions.put(7L, new Vector3f(1, 0, 2));
        camera.follow(new EntityId(7));
        camera.follow(null);
        frame();

        assertNull(camera.following());
        assertTrue(looked.isEmpty());
    }

    @Test
    void aJumpEndsFollowing() {
        positions.put(7L, new Vector3f(1, 0, 2));
        camera.follow(new EntityId(7));
        camera.lookAt(new Point(0, 0));
        frame();

        assertNull(camera.following());
        assertEquals(List.of(WorldUtils.pointToVector3f(0, 0)), looked, "the creature was not looked at after the jump");
    }

    // ------------------------------------------------------------ the state that is read
    @Test
    void theStateIsReadOnTheRenderThreadNotOnTheCaller() {
        List<String> order = new ArrayList<>();
        ClientCamera slow = new ClientCamera(task -> {
            order.add("queued");
            task.run();
        }, view(), 50);

        CameraControl.State state = slow.state();

        assertEquals(List.of("queued"), order);
        assertEquals(11.5f, state.height());
        assertEquals("GAME", state.view());
    }

    @Test
    void theStateAfterAJumpIsTheTileOfTheJump() {
        immediate = true;
        camera.lookAt(new Point(3, 5));

        CameraControl.State state = camera.state();

        assertEquals(new Point(3, 5), state.tile());
        assertEquals(3f, state.lookX());
        assertEquals(5f, state.lookZ());
        assertFalse(state.cutscene());
    }

    @Test
    void theStateIsWhatTheCameraShowsNotWhatTheLastCommandAsked() {
        immediate = true;
        camera.lookAt(new Point(3, 5));
        shown = new Vector3f(20.4f, 0, 7.6f);

        assertEquals(new Point(20, 8), camera.state().tile());
    }

    @Test
    void theStateWhileFollowingIsTheTileOfTheCreatureAndItFollowsOn() {
        immediate = true;
        positions.put(7L, new Vector3f(4, 0, 6));
        camera.follow(new EntityId(7));
        camera.update();
        assertEquals(new Point(4, 6), camera.state().tile());

        positions.put(7L, new Vector3f(9, 0, 2));
        camera.update();
        assertEquals(new Point(9, 2), camera.state().tile());
    }

    @Test
    void theStateAfterFollowingNullStaysWhereTheCameraWas() {
        immediate = true;
        positions.put(7L, new Vector3f(4, 0, 6));
        camera.follow(new EntityId(7));
        camera.update();
        camera.follow(null);
        positions.put(7L, new Vector3f(9, 0, 2));
        camera.update();

        assertNull(camera.following());
        assertEquals(new Point(4, 6), camera.state().tile());
    }

    @Test
    void theStateAfterAutoIsOnlyTheFlagTheCameraStaysWhereItIs() {
        immediate = true;
        camera.lookAt(new Point(3, 5));
        camera.auto(true);

        assertTrue(camera.auto());
        assertEquals(new Point(3, 5), camera.state().tile());
    }

    @Test
    void theCutsceneFlagIsSetWhileTheViewSaysSo() {
        immediate = true;
        assertFalse(camera.state().cutscene());
        cutscene = true;
        assertTrue(camera.state().cutscene());
        cutscene = false;
        assertFalse(camera.state().cutscene());
    }

    @Test
    void aRenderThreadThatDoesNotAnswerIsAToolErrorNotAHang() {
        ToolException e = org.junit.jupiter.api.Assertions.assertThrows(ToolException.class, camera::state);

        assertTrue(e.getMessage().contains("render thread did not answer"), e.getMessage());
    }

    @Test
    void noCameraYetIsAToolError() {
        immediate = true;
        noCamera = true;

        ToolException e = org.junit.jupiter.api.Assertions.assertThrows(ToolException.class, camera::state);
        assertTrue(e.getMessage().contains("not there yet"), e.getMessage());
    }

    @Test
    void autoIsOffUntilItIsSet() {
        assertFalse(camera.auto());
        camera.auto(true);
        assertTrue(camera.auto());
        camera.auto(false);
        assertFalse(camera.auto());
    }
}
