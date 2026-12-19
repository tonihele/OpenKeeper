/*
 * Copyright (C) 2014-2019 OpenKeeper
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
package toniarts.openkeeper.game.component;

import com.simsilica.es.EntityComponent;
import toniarts.openkeeper.utils.Point;

/**
 * What a computer player is doing. One entity per computer player carries
 * this, so the computer player itself holds no state.
 */
public final class KeeperAi implements EntityComponent {

    /**
     * The steps of the computer player's main task
     */
    public enum Task {

        /**
         * Decide what to do next
         */
        PLAN,
        /**
         * Look for a place for the room
         */
        FIND_ROOM_SITE,
        /**
         * Tag the place of the room for digging
         */
        TAG_ROOM,
        /**
         * Place the room on the tiles the imps have dug out and claimed
         */
        BUILD_ROOM,
        /**
         * The job is done
         */
        FINISH,
        /**
         * Head for the nearest gold
         */
        GO_TO_GOLD,
        /**
         * Tag the gold around the place the path was dug to
         */
        TAG_GOLD,
        /**
         * Dig a path tile by tile, then carry on with the next task
         */
        DIG_PATH
    }

    /**
     * The messages its inbox takes, as DK II's computer player reads them
     * (0x4FA400)
     */
    public enum Message {

        /**
         * A creature asked for a room its keeper has none of, DK II's 0x29
         */
        ROOM_WANTED,
        /**
         * A creature found the rooms of a kind full, 0x2A
         */
        ROOM_TOO_SMALL,
        /**
         * The Dungeon Heart was hit, 1
         */
        HEART_ATTACKED,
        /**
         * A creature started a fight, 6
         */
        CREATURE_FIGHTING,
        /**
         * An enemy claims its land, 0x0C
         */
        LAND_CLAIMED,
        /**
         * An enemy claims one of its rooms, 0x22
         */
        ROOM_CLAIMED,
        /**
         * One of its Alarm Traps went off, 0x2F
         */
        ALARM,
        /**
         * A creature turned unhappy, 0x11
         */
        UNHAPPY,
        /**
         * A creature turned angry, 0x12
         */
        ANGRY,
        /**
         * It took a room from another keeper, 0x20
         */
        ROOM_TAKEN,
        /**
         * Another keeper took one of its rooms, 0x23
         */
        ROOM_LOST
    }

    public short playerId;
    public Task task = Task.PLAN;
    public Task nextTask = Task.PLAN;

    /**
     * Game ticks spent on the task
     */
    public int taskTicks;

    /**
     * Game ticks until the tagged gold is let go, 0 when not counting
     */
    public int untagTicks;

    /**
     * The gold tiles it tagged, the newest first, as many as the spiral
     * round a seam has. DK II keeps its dig orders in the order it gave them
     */
    public Point[] goldTags = new Point[49];

    /**
     * The room being built
     */
    public short roomId;

    /**
     * The room it plans next, when one is picked. DK II picks a room and
     * lines the Portal up for the plan after it
     */
    public short wantedRoomId;
    public boolean roomWanted;

    /**
     * Set once it found no room left to build or research and planned a
     * Portal instead, never cleared. DK II's AllRoomsBuilt bit
     */
    public boolean allRoomsBuilt;

    /**
     * Whether the room it plans next is to be grown rather than built anew
     */
    public boolean wantedRoomExpand;

    /**
     * Its inbox, the first come first, ending with null. DK II keeps a
     * message, seen to or not, until it runs out, and while it is there no
     * other message like it comes in
     */
    public Message[] messages = new Message[64];

    /**
     * For each message its room, or the id of its creature
     */
    public long[] messageValues = new long[64];

    /**
     * For each message the tile of the attack
     */
    public Point[] messageTiles = new Point[64];

    /**
     * For each message the game ticks until it runs out
     */
    public int[] messageTicks = new int[64];

    /**
     * For each message whether it is seen to. One that isn't is tried again
     * each turn
     */
    public boolean[] messagesHandled = new boolean[64];

    /**
     * Whether it has been asked for a Graveyard, which DK II asks only once
     * a game (0x4C5530, 0x4C5650, CPlayer+0xF4E)
     */
    public boolean graveyardAsked;

    /**
     * The direction the room site is looked for in
     */
    public int direction;

    /**
     * The tile being worked on
     */
    public Point current;

    /**
     * Whether the room was built on the current tile of the site with the
     * gold for it on the last action. The tile is built on the next tick, so
     * a tile still free then was refused
     */
    public boolean roomTileSent;

    /**
     * Where the path being dug leads
     */
    public Point target;

    /**
     * Whether the path being dug follows the edge of rock that can't be
     * dug, with the rock on its left hand or on its right, and the way it
     * is heading: 0 north, 1 east, 2 south, 3 west
     */
    public boolean wallFollowing;
    public boolean wallOnLeft;
    public int wallHeading;

    /**
     * Where the path met the rock, and the tile behind the rock where it
     * goes straight on again
     */
    public Point wallStart;
    public Point wallExit;

    /**
     * The room site, from its first tile to the opposite corner
     */
    public Point corner;
    public Point oppositeCorner;

    /**
     * How many tiles around the gold have been looked at
     */
    public int goldTiles;

    /** The last gold seam it tagged, and the remaining work it saw there. */
    public Point goldAttemptTarget;
    public int goldAttemptWorkAtStart;
    public boolean goldAttemptLooked;

    /**
     * The middles of the gold seams nearest to its rooms when it last
     * looked, the nearest first. DK II heads for the seam of its last look
     * and then looks again
     */
    public Point[] goldDeposits = new Point[4];

    /**
     * Whether it is in a fight, so it sees to the fight rather than its imps.
     * Each attack message puts it in one, and seeing to the fight takes it
     * out unless one of its creatures fights (DK II's state bit 3)
     */
    public boolean fighting;

    /**
     * Whether its Call to Arms flag is up, and where
     */
    public boolean callToArms;
    public Point callToArmsTile;

    /**
     * Game ticks until the Call to Arms flag has been up for its time
     */
    public int callToArmsTicks;

    /**
     * Game ticks until it may call its creatures to arms again
     */
    public int cannotAttackTicks;

    /**
     * The attacks it still has to answer, up to three, as a ring: how many,
     * and which one is first
     */
    public int attacks;
    public int firstAttack;

    /**
     * For each attack the threat it still wants to drop there, or when
     * below zero the threat it still wants to carry away from there
     */
    public int[] attackNeeds = new int[3];

    /**
     * For each attack the tile it drops its creatures on, or the tile it
     * carries them away from
     */
    public Point[] attackTiles = new Point[3];

    /**
     * The player that attacked it last, 0 for none
     */
    public short attackerId;

    /**
     * The enemy the last tunnel went to, 0 for none. Any path stops at an
     * enemy's land while it is set, and that spot is kept to break through
     * to this enemy. It stays set when a path ends, as in DK II
     */
    public short invasionTargetId;

    /**
     * Where it calls its creatures to arms on the way to an enemy
     */
    public Point rallyTile;

    /**
     * The targets of the last paths it could not dig to the end, and for
     * each the game ticks until it may pick that neutral room or gold seam
     * again. DK II keeps no such list and picks the same one each time
     */
    public Point[] failedTargets = new Point[4];
    public int[] failedTargetTicks = new int[4];

    /**
     * How many times in a row the search for a room site gave up. For each
     * the next search is for a room a tile shorter each way, down to 3 by 3.
     * DK II keeps looking for a room of the default size
     */
    public int roomSitesNotFound;

    public KeeperAi() {
        // For serialization
    }

    public KeeperAi(short playerId) {
        this.playerId = playerId;
    }

    public KeeperAi(KeeperAi keeperAi) {
        this.playerId = keeperAi.playerId;
        this.task = keeperAi.task;
        this.nextTask = keeperAi.nextTask;
        this.taskTicks = keeperAi.taskTicks;
        this.untagTicks = keeperAi.untagTicks;
        this.goldTags = keeperAi.goldTags.clone();
        this.roomId = keeperAi.roomId;
        this.wantedRoomId = keeperAi.wantedRoomId;
        this.roomWanted = keeperAi.roomWanted;
        this.allRoomsBuilt = keeperAi.allRoomsBuilt;
        this.wantedRoomExpand = keeperAi.wantedRoomExpand;
        this.messages = keeperAi.messages.clone();
        this.messageValues = keeperAi.messageValues.clone();
        this.messageTiles = keeperAi.messageTiles.clone();
        this.messageTicks = keeperAi.messageTicks.clone();
        this.messagesHandled = keeperAi.messagesHandled.clone();
        this.graveyardAsked = keeperAi.graveyardAsked;
        this.direction = keeperAi.direction;
        this.current = keeperAi.current;
        this.roomTileSent = keeperAi.roomTileSent;
        this.target = keeperAi.target;
        this.wallFollowing = keeperAi.wallFollowing;
        this.wallOnLeft = keeperAi.wallOnLeft;
        this.wallHeading = keeperAi.wallHeading;
        this.wallStart = keeperAi.wallStart;
        this.wallExit = keeperAi.wallExit;
        this.corner = keeperAi.corner;
        this.oppositeCorner = keeperAi.oppositeCorner;
        this.goldTiles = keeperAi.goldTiles;
        this.goldAttemptTarget = keeperAi.goldAttemptTarget;
        this.goldAttemptWorkAtStart = keeperAi.goldAttemptWorkAtStart;
        this.goldAttemptLooked = keeperAi.goldAttemptLooked;
        this.goldDeposits = keeperAi.goldDeposits.clone();
        this.fighting = keeperAi.fighting;
        this.callToArms = keeperAi.callToArms;
        this.callToArmsTile = keeperAi.callToArmsTile;
        this.callToArmsTicks = keeperAi.callToArmsTicks;
        this.cannotAttackTicks = keeperAi.cannotAttackTicks;
        this.attacks = keeperAi.attacks;
        this.firstAttack = keeperAi.firstAttack;
        this.attackNeeds = keeperAi.attackNeeds.clone();
        this.attackTiles = keeperAi.attackTiles.clone();
        this.attackerId = keeperAi.attackerId;
        this.invasionTargetId = keeperAi.invasionTargetId;
        this.rallyTile = keeperAi.rallyTile;
        this.failedTargets = keeperAi.failedTargets.clone();
        this.failedTargetTicks = keeperAi.failedTargetTicks.clone();
        this.roomSitesNotFound = keeperAi.roomSitesNotFound;
    }

}
