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

import toniarts.openkeeper.game.controller.DoorPlacementValidator;
import toniarts.openkeeper.game.controller.DropValidator;
import toniarts.openkeeper.game.controller.RoomPlacementValidator;
import toniarts.openkeeper.game.controller.TrapPlacementValidator;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.Trap;
import toniarts.openkeeper.tools.convert.map.Room;

/**
 * The words of the tools for the reasons the game gives for refusing an action. The game decides: the checks are the
 * game's own validators ({@link RoomPlacementValidator}, {@code KeeperSpellCastValidator}, the drop rules of the hand),
 * called by {@link toniarts.openkeeper.game.controller.KeeperActions} (and the synthetic world) before an action is
 * sent, since the game drops a failing action without a word. This class only turns what a validator says into a
 * message for the caller, so that a tool of either world words it the same way, and builds no check of its own.
 */
public final class Rejections {

    private Rejections() {
    }

    /**
     * The reason a room can't be placed
     *
     * @param failure what {@link RoomPlacementValidator} said
     * @param room the room that was asked for, for its cost
     * @param gold the gold of the keeper
     * @return the message, {@code null} if the placement is valid
     */
    public static String roomPlacement(RoomPlacementValidator.Failure failure, Room room, int gold) {
        return switch (failure) {
            case NONE ->
                null;
            case INVALID_TERRAIN ->
                "can't build there: every tile must be the keeper's own claimed floor without a room";
            case BLOCKED_BY_ENTITY ->
                "can't build there: a door, trap or obstacle stands on the rectangle";
            case NOT_ENOUGH_GOLD ->
                "not enough gold: " + room.getCost() + " a tile, the keeper has " + gold;
            default ->
                "can't build there: " + failure;
        };
    }

    /**
     * Throws the reason a room can't be placed as a tool error, does nothing if it can
     *
     * @see #roomPlacement
     */
    static void requireRoomPlacement(RoomPlacementValidator.Failure failure, Room room, int gold) {
        String reason = roomPlacement(failure, room, gold);
        if (reason != null) {
            throw new ToolException(reason);
        }
    }

    /**
     * The reason a door can't be placed
     *
     * @param failure what {@link DoorPlacementValidator} said
     * @param door the door that was asked for
     * @param gold the gold of the keeper
     * @return the message, {@code null} if the placement is valid
     */
    public static String doorPlacement(DoorPlacementValidator.Failure failure, Door door, int gold) {
        return switch (failure) {
            case NONE ->
                null;
            case INVALID_DOOR ->
                "no such door";
            case OUT_OF_BOUNDS ->
                "the tile is outside the map";
            case INVALID_TERRAIN ->
                "can't place a door there: it goes on the keeper's own claimed floor, outside of rooms";
            case OCCUPIED ->
                "can't place a door there: a door or a trap stands on the tile already";
            case NOT_BETWEEN_WALLS ->
                "can't place a door there: it needs a wall on two opposite sides (north and south, or east and west), only a barricade stands on its own";
            case NOT_ENOUGH_GOLD ->
                "not enough gold: " + door.getName() + " costs " + door.getGoldCost() + ", the keeper has " + gold;
        };
    }

    /**
     * The reason a trap can't be placed
     *
     * @param failure what {@link TrapPlacementValidator} said
     * @param trap the trap that was asked for
     * @param gold the gold of the keeper
     * @return the message, {@code null} if the placement is valid
     */
    public static String trapPlacement(TrapPlacementValidator.Failure failure, Trap trap, int gold) {
        return switch (failure) {
            case NONE ->
                null;
            case INVALID_TRAP ->
                "no such trap";
            case NO_WORKSHOP ->
                "can't place a trap: the keeper needs a Workshop of its own";
            case OUT_OF_BOUNDS ->
                "the tile is outside the map";
            case INVALID_TERRAIN ->
                "can't place a trap there: it goes on the keeper's own claimed floor, outside of rooms";
            case OCCUPIED ->
                "can't place a trap there: a door or a trap stands on the tile already";
            case NOT_ENOUGH_GOLD ->
                "not enough gold: " + trap.getName() + " costs " + trap.getGoldCost() + ", the keeper has " + gold;
        };
    }

    /**
     * The reason the land of a tile does not take a drop
     *
     * @param refusal what {@link DropValidator#landRefusal} said
     * @return the message, {@code null} if the land takes the thing
     */
    public static String dropLand(DropValidator.LandRefusal refusal) {
        return switch (refusal) {
            case NONE ->
                null;
            case UNKNOWN ->
                "the keeper can't drop there: no such tile or thing";
            case SOLID ->
                "the keeper can't drop there: the tile is solid (rock or wall)";
            case LIQUID ->
                "the keeper can't drop there: water or lava";
            case OTHER_OWNER ->
                "the keeper can't drop there: the land belongs to another keeper, own claimed land only (workers also on unclaimed floor)";
            case UNCLAIMED ->
                "the keeper can't drop there: the land is not claimed, only a worker (imp) is dropped on unclaimed land, claim it first";
            case NOT_OWNABLE ->
                "the keeper can't drop there: this ground can't be claimed, only a worker (imp) is dropped there";
        };
    }

    /**
     * The reason something on a tile blocks a drop
     *
     * @param blocker what {@link DropValidator#blockRefusal} said
     * @return the message, {@code null} if nothing blocks
     */
    public static String dropBlocker(DropValidator.BlockRefusal blocker) {
        return switch (blocker) {
            case NONE ->
                null;
            case DOOR ->
                "something on the tile blocks the drop: a door stands on it";
            case HEART_MIDDLE ->
                "something on the tile blocks the drop: it is in the middle 3x3 of the Dungeon Heart, only a worker (imp) is dropped there, a fighter goes on the ring around it";
        };
    }

    /**
     * The reason a drop is ignored because another creature is on top of the hand: the hand gives the creatures back
     * last in, first out
     *
     * @param top the id of the creature on top of the hand, {@code null} for an empty hand
     */
    public static String dropNotOnTop(Object top) {
        return top == null ? "the creature is not in the hand, pick it up first"
                : "the creature is not on top of the hand: the hand drops the last picked up creature first, the top is creature "
                + top + ", drop that one first";
    }

    /**
     * The tile a refusal named as the nearest where the drop works, see {@link #withNearby}
     *
     * @return {@code [x, y]}, {@code null} if the reason names none
     */
    public static int[] nearestTile(String reason) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("Nearest tile where it works: x (\\d+), y (\\d+)").matcher(reason);
        return m.find() ? new int[]{Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2))} : null;
    }

    /** What marks a {@link #dropLoss} refusal */
    private static final String ON_PURPOSE = "To do that on purpose use level_dismiss";

    /** Why the hand does not drop a creature where it would be gone for good */
    public static String dropLoss(toniarts.openkeeper.game.controller.KeeperActions.Loss loss) {
        return (switch (loss) {
            case PORTAL -> "this is the middle of your Portal: the creature would fall through and leave your dungeon for good. ";
            case TEMPLE -> "this is the pool of a Temple: the creature would be sacrificed and be gone for good. ";
        }) + ON_PURPOSE;
    }

    /** Whether the reason is a {@link #dropLoss} */
    public static boolean isDropLoss(String reason) {
        return reason.contains(ON_PURPOSE);
    }

    /** Adds the nearest tile where the drop works to a refusal, if there is one */
    public static String withNearby(String reason, int x, int y) {
        return reason + ". Nearest tile where it works: x " + x + ", y " + y;
    }

    /** A room type the keeper does not have (yet), and the ones it has */
    static String roomNotAvailable(toniarts.openkeeper.tools.convert.map.Room room,
            java.util.List<toniarts.openkeeper.tools.convert.map.Room> available) {
        return "the " + room.getName() + " is not available to the keeper yet, available rooms now: "
                + (available.isEmpty() ? "none" : available.stream().map(toniarts.openkeeper.tools.convert.map.Room::getName)
                .collect(java.util.stream.Collectors.joining(", ")))
                + " (more can come during the level, see level_available)";
    }
}
