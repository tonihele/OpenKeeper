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

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import io.modelcontextprotocol.spec.McpSchema;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.Point;

/**
 * level_camera, and the automatic camera of the action tools, on a game that is a {@link Proxy}: no level, no
 * screen. The camera control records what it is told.
 */
class LevelCameraToolTest {

    /** The camera control that only writes down what it is asked to do */
    private static final class RecordingCamera implements CameraControl {

        final List<Point> jumps = new ArrayList<>();
        EntityId followed;
        boolean auto;
        /** What the render thread shows: a jump moves it, a test moves it for a creature that is followed */
        Point shown = new Point(0, 0);
        boolean cutscene;
        float height = 11.5f;
        String view = "GAME";
        final List<String> lens = new ArrayList<>();

        @Override
        public void zoom(int steps) {
            lens.add("zoom " + steps);
            height = Math.max(4f, Math.min(13f, height - steps));
        }

        @Override
        public void height(float height) {
            lens.add("height " + height);
            this.height = Math.max(4f, Math.min(13f, height));
        }

        @Override
        public void view(String view) {
            lens.add("view " + view);
            this.view = view;
        }

        @Override
        public void lookAt(Point tile) {
            jumps.add(tile);
            shown = tile;
            followed = null;
        }

        @Override
        public void follow(EntityId creature) {
            followed = creature;
        }

        @Override
        public EntityId following() {
            return followed;
        }

        @Override
        public boolean auto() {
            return auto;
        }

        @Override
        public void auto(boolean auto) {
            this.auto = auto;
        }

        @Override
        public State state() {
            return new State(shown, shown.x, shown.y, height, view, cutscene);
        }
    }

    private final EntityData data = new DefaultEntityData();
    private final EntityId creature = data.createEntity();
    private final RecordingCamera camera = new RecordingCamera();
    private final List<String> actions = new ArrayList<>();

    LevelCameraToolTest() {
        data.setComponent(creature, new CreatureComponent());
    }

    /** A game of 20 x 10 tiles whose keeper succeeds in everything, with or without a camera */
    private WorldTools tools(CameraControl withCamera) {
        InvocationHandler handler = (proxy, method, args) -> {
            switch (method.getName()) {
                case "camera":
                    return withCamera;
                case "width":
                    return 20;
                case "height":
                    return 10;
                case "entityData":
                    return data;
                case "level":
                    return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{IKwdFile.class}, (p, m, a) -> null);
                case "read":
                    return ((Supplier<?>) args[0]).get();
                case "tagTiles":
                    actions.add("tag");
                    return 1;
                case "drop":
                    actions.add("drop");
                    return null;
                default:
                    if (method.isDefault()) {
                        return InvocationHandler.invokeDefault(proxy, method, args);
                    }
                    throw new UnsupportedOperationException(method.getName());
            }
        };
        WorldSource source = (WorldSource) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{WorldSource.class}, handler);
        return WorldTools.forGame(McpWorldServer.jsonMapper(), () -> source);
    }

    private static McpSchema.CallToolResult call(WorldTools tools, String name, Object... keysAndValues) {
        Map<String, Object> arguments = new HashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            arguments.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return tools.call(name, arguments);
    }

    private static String text(McpSchema.CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }

    private static String error(WorldTools tools, String name, Object... keysAndValues) {
        McpSchema.CallToolResult result = call(tools, name, keysAndValues);
        assertTrue(result.isError(), () -> name + " should fail: " + text(result));
        return text(result);
    }

    private static String ok(WorldTools tools, String name, Object... keysAndValues) {
        McpSchema.CallToolResult result = call(tools, name, keysAndValues);
        assertFalse(result.isError(), () -> name + " failed: " + text(result));
        return text(result);
    }

    // ------------------------------------------------------------ relative moves
    @Test
    void dxAndDyMoveFromTheTileInTheMiddleAndTheAnswerNamesTheNewOne() {
        camera.shown = new Point(5, 5);
        String answer = ok(tools(camera), "level_camera", "dy", -3);
        assertTrue(answer.contains("\"lookingAt\":[5,2]"), answer);
        assertTrue(ok(tools(camera), "level_camera", "dx", 4, "dy", 1).contains("\"lookingAt\":[9,3]"));
        assertEquals(List.of(new Point(5, 2), new Point(9, 3)), camera.jumps);
    }

    @Test
    void aRelativeMoveStopsAtTheEdgeOfTheMap() {
        camera.shown = new Point(1, 8);
        assertTrue(ok(tools(camera), "level_camera", "dx", -5, "dy", 7).contains("\"lookingAt\":[0,9]"));
    }

    @Test
    void aRelativeMoveEndsFollowingAndSaysSo() {
        camera.followed = new EntityId(1);
        String answer = ok(tools(camera), "level_camera", "dx", 1);
        assertTrue(answer.contains("\"endedFollow\":1"), answer);
        assertNull(camera.followed);
    }

    @Test
    void aRelativeMoveDoesNotGoWithATileOrAFollow() {
        assertTrue(error(tools(camera), "level_camera", "dx", 1, "x", 2, "y", 3).contains("without 'x', 'y' and 'follow'"));
        assertTrue(error(tools(camera), "level_camera", "dy", 1, "follow", 1).contains("without 'x', 'y' and 'follow'"));
        assertTrue(camera.jumps.isEmpty());
    }

    @Test
    void aRelativeMoveGoesWithZoom() {
        camera.shown = new Point(5, 5);
        String answer = ok(tools(camera), "level_camera", "dx", 1, "zoom", -2);
        assertTrue(answer.contains("\"lookingAt\":[6,5]") && answer.contains("\"applied\":true"), answer);
        assertEquals(List.of("zoom -2"), camera.lens);
    }

    // ------------------------------------------------------------ arguments
    @Test
    void withoutArgumentsTheToolReadsTheCameraAndMovesNothing() {
        String answer = ok(tools(camera), "level_camera");

        assertTrue(answer.contains("\"tile\":[0,0]"), answer);
        assertTrue(answer.contains("\"height\":11.5"), answer);
        assertTrue(answer.contains("\"view\":\"GAME\""), answer);
        assertTrue(answer.contains("\"mode\":\"free\""), answer);
        assertTrue(answer.contains("\"cutscene\":false"), answer);
        assertTrue(camera.jumps.isEmpty());
        assertNull(camera.followed);
        assertFalse(camera.auto);
    }

    @Test
    void aTileNeedsBothCoordinates() {
        assertTrue(error(tools(camera), "level_camera", "x", 3).contains("both 'x' and 'y'"));
        assertTrue(error(tools(camera), "level_camera", "y", 3).contains("both 'x' and 'y'"));
    }

    @Test
    void aTileAndFollowDoNotGoTogether() {
        assertTrue(error(tools(camera), "level_camera", "x", 3, "y", 3, "follow", 1).contains("not both"));
        assertTrue(camera.jumps.isEmpty());
    }

    @Test
    void aTileOutsideTheMapIsRefused() {
        assertTrue(error(tools(camera), "level_camera", "x", 20, "y", 0).contains("'x' must be from 0 to 19"));
        assertTrue(error(tools(camera), "level_camera", "x", 0, "y", 10).contains("'y' must be from 0 to 9"));
        assertTrue(camera.jumps.isEmpty());
    }

    @Test
    void anUnknownCreatureCanNotBeFollowed() {
        assertTrue(error(tools(camera), "level_camera", "follow", 999).contains("no creature with id 999"));
        assertNull(camera.followed);
    }

    @Test
    void theArgumentsHaveTheRightTypes() {
        assertTrue(error(tools(camera), "level_camera", "auto", "yes").contains("true or false"));
        assertTrue(error(tools(camera), "level_camera", "follow", "bob").contains("whole number"));
        assertTrue(error(tools(camera), "level_camera", "zoom", "far").contains("whole number"));
        assertTrue(error(tools(camera), "level_camera", "height", "high").contains("must be a number"));
        assertTrue(camera.lens.isEmpty());
        assertTrue(error(tools(camera), "level_camera", "pitch", 1).contains("unknown argument 'pitch'"));
    }

    // ------------------------------------------------------------ zoom and view
    @Test
    void zoomGoesInStepsAndTheAnswerHasTheNewHeightAndView() {
        String answer = ok(tools(camera), "level_camera", "zoom", -3);

        assertEquals(List.of("zoom -3"), camera.lens);
        assertTrue(answer.contains("\"height\":13.0"), answer);
        assertTrue(answer.contains("\"view\":\"GAME\""), answer);
        assertTrue(answer.contains("\"applied\":true"), answer);
        assertTrue(camera.jumps.isEmpty());
    }

    @Test
    void zoomIsClampedByTheCameraAndTheToolLimitsTheSteps() {
        WorldTools tools = tools(camera);
        assertTrue(ok(tools, "level_camera", "zoom", 100).contains("\"height\":4.0"));
        assertTrue(error(tools, "level_camera", "zoom", 101).contains("'zoom' must be from -100 to 100"));
        assertEquals(List.of("zoom 100"), camera.lens);
    }

    @Test
    void aFixedHeightIsPassedOnAndClamped() {
        WorldTools tools = tools(camera);
        assertTrue(ok(tools, "level_camera", "height", 6.5).contains("\"height\":6.5"));
        assertTrue(ok(tools, "level_camera", "height", 50).contains("\"height\":13.0"));
        assertEquals(List.of("height 6.5", "height 50.0"), camera.lens);
        assertTrue(error(tools, "level_camera", "height", 0).contains("'height' must be from"));
        assertTrue(error(tools, "level_camera", "height", -2).contains("'height' must be from"));
    }

    @Test
    void zoomAndHeightDoNotGoTogether() {
        assertTrue(error(tools(camera), "level_camera", "zoom", 1, "height", 5).contains("not both"));
        assertTrue(camera.lens.isEmpty());
    }

    @Test
    void theViewSwitchesAndIsCaseInsensitive() {
        WorldTools tools = tools(camera);
        assertTrue(ok(tools, "level_camera", "view", "FAR").contains("\"view\":\"FAR\""));
        assertTrue(ok(tools, "level_camera", "view", "overhead").contains("\"view\":\"OVERHEAD\""));
        assertEquals(List.of("view FAR", "view OVERHEAD"), camera.lens);
    }

    @Test
    void anUnknownViewIsAnErrorWithTheReason() {
        String message = error(tools(camera), "level_camera", "view", "SIDE");
        assertTrue(message.contains("GAME, OVERHEAD or FAR"), message);
        assertTrue(message.contains("SIDE"), message);
        assertTrue(camera.lens.isEmpty());
    }

    @Test
    void viewZoomAndATileCanBeCombined() {
        String answer = ok(tools(camera), "level_camera", "view", "FAR", "zoom", -2, "x", 4, "y", 7);

        assertEquals(List.of("view FAR", "zoom -2"), camera.lens);
        assertEquals(List.of(new Point(4, 7)), camera.jumps);
        assertTrue(answer.contains("\"lookingAt\":[4,7]"), answer);
        assertTrue(answer.contains("\"view\":\"FAR\""), answer);
    }

    @Test
    void zoomGoesWithFollowAndAuto() {
        ok(tools(camera), "level_camera", "zoom", 1, "auto", true);
        assertTrue(camera.auto);
        ok(tools(camera), "level_camera", "zoom", 1, "follow", creature.getId());
        assertEquals(creature, camera.followed);
        assertEquals(List.of("zoom 1", "zoom 1"), camera.lens);
    }

    @Test
    void duringACutsceneZoomAndViewDoNothingAndSaySo() {
        camera.cutscene = true;
        String answer = ok(tools(camera), "level_camera", "zoom", -3, "view", "FAR");

        assertTrue(camera.lens.isEmpty());
        assertTrue(answer.contains("\"applied\":false"), answer);
        assertTrue(answer.contains("camera path plays"), answer);
        assertTrue(answer.contains("\"height\":11.5"), answer);
    }

    @Test
    void zoomWithoutACameraSaysSoClearly() {
        assertTrue(error(tools(null), "level_camera", "zoom", 1).contains("there is no camera"));
        assertTrue(error(tools(null), "level_camera", "view", "FAR").contains("there is no camera"));
    }

    // ------------------------------------------------------------ headless
    @Test
    void withoutACameraTheToolSaysSoClearly() {
        String message = error(tools(null), "level_camera", "x", 1, "y", 1);
        assertTrue(message.contains("there is no camera"), message);
        assertTrue(message.contains("headless"), message);
        assertTrue(error(tools(null), "level_camera", "auto", true).contains("there is no camera"));
    }

    @Test
    void readingWithoutACameraSaysSoClearly() {
        String message = error(tools(null), "level_camera");
        assertTrue(message.contains("there is no camera"), message);
        assertTrue(message.contains("headless"), message);
    }

    @Test
    void theHeadlessWorldServerHasTheToolAndAnswersWithTheError() {
        WorldTools headless = new WorldTools(McpWorldServer.jsonMapper());
        assertTrue(headless.definitions().stream().anyMatch(t -> t.name().equals("level_camera")));
        assertTrue(error(headless, "level_camera", "auto", true).contains("no level is loaded"));
        assertTrue(error(headless, "level_camera").contains("no level is loaded"));
    }

    // ------------------------------------------------------------ jump, follow
    @Test
    void aJumpGoesToTheTile() {
        String answer = ok(tools(camera), "level_camera", "x", 4, "y", 7);

        assertEquals(List.of(new Point(4, 7)), camera.jumps);
        assertTrue(answer.contains("\"lookingAt\":[4,7]"), answer);
    }

    @Test
    void theCameraFollowsACreatureAndNullEndsIt() {
        WorldTools tools = tools(camera);
        String answer = ok(tools, "level_camera", "follow", creature.getId());
        assertEquals(creature, camera.followed);
        assertTrue(answer.contains("\"following\":" + creature.getId()), answer);

        Map<String, Object> end = new HashMap<>();
        end.put("follow", null);
        McpSchema.CallToolResult ended = tools.call("level_camera", end);
        assertFalse(ended.isError(), () -> text(ended));
        assertNull(camera.followed);
        assertTrue(text(ended).contains("\"following\":null"), () -> text(ended));
    }

    @Test
    void aJumpEndsFollowing() {
        WorldTools tools = tools(camera);
        ok(tools, "level_camera", "follow", creature.getId());
        ok(tools, "level_camera", "x", 1, "y", 1);

        assertNull(camera.followed);
    }

    // ------------------------------------------------------------ the state that is read
    @Test
    void theStateAfterAJumpIsFreeAtThatTile() {
        WorldTools tools = tools(camera);
        ok(tools, "level_camera", "x", 4, "y", 7);

        String state = ok(tools, "level_camera");
        assertTrue(state.contains("\"tile\":[4,7]"), state);
        assertTrue(state.contains("\"mode\":\"free\""), state);
        assertTrue(state.contains("\"following\":null"), state);
    }

    @Test
    void theStateWhileFollowingNamesTheCreatureAndShowsWhereItIs() {
        WorldTools tools = tools(camera);
        ok(tools, "level_camera", "follow", creature.getId());
        camera.shown = new Point(9, 2);

        String state = ok(tools, "level_camera");
        assertTrue(state.contains("\"mode\":\"follow\""), state);
        assertTrue(state.contains("\"following\":" + creature.getId()), state);
        assertTrue(state.contains("\"tile\":[9,2]"), state);
    }

    @Test
    void theStateAfterFollowNullIsFreeAgain() {
        WorldTools tools = tools(camera);
        ok(tools, "level_camera", "follow", creature.getId());
        Map<String, Object> end = new HashMap<>();
        end.put("follow", null);
        tools.call("level_camera", end);

        String state = ok(tools, "level_camera");
        assertTrue(state.contains("\"mode\":\"free\""), state);
        assertTrue(state.contains("\"following\":null"), state);
    }

    @Test
    void theStateAfterAutoIsAutoAndAJumpDoesNotEndIt() {
        WorldTools tools = tools(camera);
        ok(tools, "level_camera", "auto", true);
        assertTrue(ok(tools, "level_camera").contains("\"mode\":\"auto\""));

        ok(tools, "level_tag_tiles", "x1", 2, "y1", 2, "x2", 6, "y2", 4);
        String state = ok(tools, "level_camera");
        assertTrue(state.contains("\"mode\":\"auto\""), state);
        assertTrue(state.contains("\"tile\":[4,3]"), state);

        ok(tools, "level_camera", "auto", false);
        assertTrue(ok(tools, "level_camera").contains("\"mode\":\"free\""));
    }

    @Test
    void theCutsceneFlagIsSetWhileATransitionRuns() {
        WorldTools tools = tools(camera);
        camera.cutscene = true;
        assertTrue(ok(tools, "level_camera").contains("\"cutscene\":true"));

        camera.cutscene = false;
        assertTrue(ok(tools, "level_camera").contains("\"cutscene\":false"));
    }

    // ------------------------------------------------------------ automatic
    @Test
    void autoCanBeSwitchedOnAndOffAndStandsAlone() {
        WorldTools tools = tools(camera);
        assertTrue(ok(tools, "level_camera", "auto", true).contains("\"auto\":true"));
        assertTrue(camera.auto);
        assertTrue(camera.jumps.isEmpty(), "auto alone does not move the camera");
        assertTrue(ok(tools, "level_camera", "auto", false).contains("\"auto\":false"));
        assertFalse(camera.auto);
    }

    @Test
    void autoGoesWithATile() {
        ok(tools(camera), "level_camera", "auto", true, "x", 2, "y", 3);

        assertTrue(camera.auto);
        assertEquals(List.of(new Point(2, 3)), camera.jumps);
    }

    @Test
    void withAutoTaggingJumpsToTheMiddleOfTheRectangle() {
        WorldTools tools = tools(camera);
        ok(tools, "level_camera", "auto", true);
        ok(tools, "level_tag_tiles", "x1", 2, "y1", 2, "x2", 6, "y2", 4);

        assertEquals(List.of("tag"), actions);
        assertEquals(List.of(new Point(4, 3)), camera.jumps);
    }

    @Test
    void withAutoADropJumpsToTheTile() {
        WorldTools tools = tools(camera);
        ok(tools, "level_camera", "auto", true);
        ok(tools, "level_drop", "id", creature.getId(), "x", 8, "y", 9);

        assertEquals(List.of("drop"), actions);
        assertEquals(List.of(new Point(8, 9)), camera.jumps);
    }

    @Test
    void withoutAutoActionsLeaveTheCameraAlone() {
        WorldTools tools = tools(camera);
        ok(tools, "level_tag_tiles", "x1", 2, "y1", 2, "x2", 6, "y2", 4);
        ok(tools, "level_drop", "id", creature.getId(), "x", 8, "y", 9);

        assertEquals(List.of("tag", "drop"), actions);
        assertTrue(camera.jumps.isEmpty());
    }

    @Test
    void anActionThatFailsDoesNotMoveTheCamera() {
        WorldTools tools = tools(camera);
        ok(tools, "level_camera", "auto", true);
        error(tools, "level_drop", "id", 999, "x", 8, "y", 9);
        error(tools, "level_tag_tiles", "x1", 2, "y1", 2, "x2", 60, "y2", 4);

        assertTrue(actions.isEmpty());
        assertTrue(camera.jumps.isEmpty());
    }

    @Test
    void actionsWorkWithoutACameraEvenIfNoneIsThere() {
        ok(tools(null), "level_tag_tiles", "x1", 2, "y1", 2, "x2", 6, "y2", 4);

        assertEquals(List.of("tag"), actions);
    }
}
