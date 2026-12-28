package toniarts.openkeeper.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.utils.Point;

/**
 * The way of level_dig_path over drawn grids: {@code o} our floor, {@code .} floor to claim, {@code #} diggable,
 * {@code X} rock, {@code ~} water, {@code !} lava, {@code D} a door, {@code ?} unexplored
 */
class DigPathPlannerTest {

    private static DigPathPlanner.Ground grid(String... rows) {
        return (x, y) -> switch (rows[y].charAt(x)) {
            case 'o' -> DigPathPlanner.Cell.OWN;
            case '.' -> DigPathPlanner.Cell.CLAIM;
            case '#' -> DigPathPlanner.Cell.DIG;
            case 'X' -> DigPathPlanner.Cell.ROCK;
            case '~' -> DigPathPlanner.Cell.WATER;
            case '!' -> DigPathPlanner.Cell.LAVA;
            case 'D' -> DigPathPlanner.Cell.DOOR;
            default -> DigPathPlanner.Cell.UNSEEN;
        };
    }

    /** The answer of the tool for the way from our floor at 0,0 to x, y */
    private static Map<String, Object> to(int x, int y, String... rows) {
        DigPathPlanner.Ground ground = grid(rows);
        List<Point> way = DigPathPlanner.path(rows[0].length(), rows.length, ground, List.of(new Point(0, 0)), false, new Point(x, y));
        return LevelPathTools.describe(way, ground, new Point(x, y));
    }

    @Test
    void aWayAroundRockIsTakenWithoutDigging() {
        Map<String, Object> answer = to(4, 0,
                "o#X#.",
                "..X..",
                ".....");

        assertEquals(true, answer.get("reachable"), answer::toString);
        assertEquals(0L, answer.get("digTiles"), answer::toString);
        assertEquals(List.of(), answer.get("tag"));
    }

    @Test
    void throughRockTheFewestTilesAreDugAsRectangles() {
        Map<String, Object> answer = to(5, 0,
                "o##..#",
                "XXXXXX");

        assertEquals(true, answer.get("reachable"), answer::toString);
        assertEquals(3L, answer.get("digTiles"));
        assertEquals(2L, answer.get("claimTiles"));
        assertEquals(List.of(List.of(1, 0, 2, 0), List.of(5, 0, 5, 0)), answer.get("tag"));
        assertEquals(List.of(Map.of("dig", List.of(1, 0, 2, 0)), Map.of("claim", List.of(3, 0, 4, 0)),
                Map.of("dig", List.of(5, 0, 5, 0))), answer.get("path"));
    }

    @Test
    void aTurnStartsANewRectangleThatCoversOnlyTilesOfTheWay() {
        Map<String, Object> answer = to(2, 2,
                "o##",
                "XX#",
                "XX#");

        assertEquals(List.of(List.of(1, 0, 2, 0), List.of(2, 1, 2, 2)), answer.get("tag"), answer::toString);
    }

    @Test
    void aLongWalkIsBetterThanDigging() {
        Map<String, Object> answer = to(2, 0,
                "o#.",
                ".X.",
                "...");

        assertEquals(0L, answer.get("digTiles"), answer::toString);
    }

    @Test
    void waterAloneInTheWayIsSaidAndWhere() {
        Map<String, Object> answer = to(3, 0,
                "o~.#",
                "X~XX");

        assertEquals(false, answer.get("reachable"), answer::toString);
        assertEquals(List.of(Map.of("why", "water", "rect", List.of(1, 0, 1, 0))), answer.get("blocked"));
        assertEquals("water or lava alone blocks the way: it needs a bridge, which is not planned here", answer.get("reason"));
        assertEquals(null, answer.get("tag"));
    }

    @Test
    void lavaIsNamedToo() {
        Map<String, Object> answer = to(2, 0, "o!.");

        assertEquals(List.of(Map.of("why", "lava", "rect", List.of(1, 0, 1, 0))), answer.get("blocked"), answer::toString);
    }

    @Test
    void waterIsPreferredOverRockOnlyToSayWhatBlocks() {
        Map<String, Object> answer = to(4, 0,
                "oX...",
                "~~...");

        assertEquals(List.of(Map.of("why", "water", "rect", List.of(0, 1, 1, 1))), answer.get("blocked"), answer::toString);
    }

    @Test
    void noRouteSaysWhatIsInTheWay() {
        Map<String, Object> answer = to(2, 0,
                "oX.",
                "XX.");

        assertEquals(false, answer.get("reachable"), answer::toString);
        assertEquals(List.of(Map.of("why", "rock, gems or a wall that cannot be dug", "rect", List.of(1, 0, 1, 0))), answer.get("blocked"));
    }

    @Test
    void doorsAndUnexploredGroundAreInTheWay() {
        assertEquals("a door that is locked or not ours", why(to(2, 0, "oD.")));
        assertEquals("not explored", why(to(2, 0, "o?.")));
    }

    @SuppressWarnings("unchecked")
    private static Object why(Map<String, Object> answer) {
        return ((List<Map<String, Object>>) answer.get("blocked")).get(0).get("why");
    }

    // ------------------------------------------------------------ bridges
    private static final DigPathPlanner.Bridge WOOD = new DigPathPlanner.Bridge("Wooden Bridge", 50, 0);
    private static final DigPathPlanner.Bridge BURNING = new DigPathPlanner.Bridge("Wooden Bridge", 50, 30);

    /** The answer with bridges true, from our floor at 0,0: the bridges there are for water and lava */
    private static Map<String, Object> over(DigPathPlanner.Bridge water, DigPathPlanner.Bridge lava, int gold, int x, int y,
            String... rows) {
        DigPathPlanner.Ground ground = grid(rows);
        DigPathPlanner.Crossings crossings = cell -> cell == DigPathPlanner.Cell.WATER ? water : lava;
        List<Point> way = DigPathPlanner.path(rows[0].length(), rows.length, ground, List.of(new Point(0, 0)), false,
                new Point(x, y), crossings);
        return LevelPathTools.describeBridges(way, ground, new Point(x, y), crossings, gold);
    }

    private static Map<String, Object> bridge(int x1, int y1, int x2, int y2, int gold) {
        return Map.of("bridge", List.of(x1, y1, x2, y2), "type", "Wooden Bridge", "gold", gold);
    }

    @Test
    void theStepsOverWaterAreInOrderWithTheirPrice() {
        Map<String, Object> answer = over(WOOD, null, 1000, 5, 0, "o~~.#.");

        assertEquals(true, answer.get("reachable"), answer::toString);
        assertEquals(List.of(bridge(1, 0, 2, 0, 100), Map.of("claim", List.of(3, 0, 3, 0)), Map.of("dig", List.of(4, 0, 4, 0)),
                Map.of("claim", List.of(5, 0, 5, 0))), answer.get("path"));
        assertEquals(2L, answer.get("bridgeTiles"));
        assertEquals(100L, answer.get("bridgeGold"));
        assertEquals(1000, answer.get("gold"));
        assertEquals(null, answer.get("warnings"));
    }

    @Test
    void aBridgeRoundACornerIsOneOrderPerStraightPiece() {
        Map<String, Object> answer = over(WOOD, null, 1000, 2, 2,
                "o~~",
                "XX~",
                "XX.");

        assertEquals(List.of(bridge(1, 0, 2, 0, 100), bridge(2, 1, 2, 1, 50), Map.of("claim", List.of(2, 2, 2, 2))),
                answer.get("path"), answer::toString);
    }

    @Test
    void aShortDryWayIsTakenInsteadOfABridge() {
        Map<String, Object> answer = over(WOOD, null, 1000, 2, 0,
                "o~.",
                "#..");

        assertEquals(0L, answer.get("bridgeTiles"), answer::toString);
        assertEquals(1L, answer.get("digTiles"));
    }

    @Test
    void aBurningBridgeIsWarnedOfAndAvoidedForWater() {
        Map<String, Object> over = over(WOOD, BURNING, 0, 2, 0, "o!.");
        Map<String, Object> around = over(WOOD, BURNING, 0, 2, 0,
                "o!.",
                "~~~");

        assertEquals(true, over.get("reachable"), over::toString);
        assertEquals(List.of("a Wooden Bridge on lava burns after about 30 seconds: cross and claim at once, there is no way back over it",
                "the bridges cost 50 more gold than you have"), over.get("warnings"));
        assertEquals(3L, around.get("bridgeTiles"), around::toString);
    }

    @Test
    void aBridgeCanNotStartAtFloorThatIsNeverOurs() {
        DigPathPlanner.Ground ground = (x, y) -> new DigPathPlanner.Cell[]{DigPathPlanner.Cell.OWN, DigPathPlanner.Cell.FLOOR,
            DigPathPlanner.Cell.WATER, DigPathPlanner.Cell.CLAIM}[x];
        List<Point> way = DigPathPlanner.path(4, 1, ground, List.of(new Point(0, 0)), false, new Point(3, 0), cell -> WOOD);

        Map<String, Object> answer = LevelPathTools.describeBridges(way, ground, new Point(3, 0), cell -> WOOD, 1000);

        assertEquals(false, answer.get("reachable"), answer::toString);
        assertEquals(List.of(Map.of("why", "water that no bridge can reach from your land", "rect", List.of(2, 0, 2, 0))),
                answer.get("blocked"));
    }

    @Test
    void aMissingBridgeAndADoorAreInTheWay() {
        assertEquals("lava, and you have no bridge for it", why(over(WOOD, null, 0, 2, 0, "o!.")));

        Map<String, Object> door = over(WOOD, null, 1000, 4, 0, "o~.D.");
        assertEquals("a door that is locked or not ours", why(door));
        assertEquals(1L, door.get("bridgeTiles"), "the rest of the way is planned: " + door);
    }

    @Test
    void liquidInTheWayPointsToTheBridges() {
        assertEquals("call again with bridges true for a way over bridges", to(2, 0, "o~.").get("hint"));
    }
}
