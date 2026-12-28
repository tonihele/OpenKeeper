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

import com.simsilica.es.EntityId;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.room.TempleController;
import toniarts.openkeeper.utils.WorldUtils;
import toniarts.openkeeper.game.controller.KeeperActions;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.RoomPlacementValidator;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Trap;
import toniarts.openkeeper.utils.Point;

/**
 * The action tools of a real level: level_tag_tiles, level_build_room, level_pick_up, level_drop, level_slap and
 * level_wait. They
 * work on a {@link WorldSource}, so the headless {@link LevelWorld} and the running game share them, with the same
 * names, arguments and answers, as they do the read tools ({@link LevelReadTools}).
 * <p>
 * The keeper is always {@value LevelWorld#KEEPER}. What the game does not allow is a tool error with the reason
 * (an {@code isError} answer, never an exception over MCP): not enough gold, not the keeper's own land, no such
 * creature and the like. A running game that is paused refuses every action and level_wait.
 */
final class LevelActionTools {

    /** The default wait of level_wait in a running game, in seconds, before it gives up */
    static final int DEFAULT_TIMEOUT_SECONDS = 60;
    static final int MAX_TIMEOUT_SECONDS = 600;

    /** The most tiles one relative move of the camera goes, more than any map is wide */
    static final int MAX_SHIFT = 1000;

    /** level_gather_fighters leaves fighters with this percent of their health or less where they are */
    static final int DEFAULT_MIN_HEALTH = 40;
    /** How near the Dungeon Heart an enemy comes for untilEnemyNearHeart, in tiles (diagonals count 1) */
    static final int DEFAULT_HEART_DISTANCE = 12;
    static final int MAX_HEART_DISTANCE = 200;

    private final Supplier<WorldSource> source;
    private final WaitInterrupt interrupt;

    /**
     * @param source the game, throws a {@link ToolException} that says so if there is none
     */
    LevelActionTools(Supplier<WorldSource> source) {
        this(source, WaitInterrupt.fromEnvironment());
    }

    LevelActionTools(Supplier<WorldSource> source, WaitInterrupt interrupt) {
        this.source = source;
        this.interrupt = interrupt;
    }

    private static Map<String, Object> x() {
        return Map.of("type", "integer", "minimum", 0, "description", "Tile column");
    }

    private static Map<String, Object> y() {
        return Map.of("type", "integer", "minimum", 0, "description", "Tile row");
    }

    private static Map<String, Object> id() {
        return Map.of("type", "integer", "minimum", 0, "description", "The entity id of a creature");
    }

    /** Registers the action tools, level_wait last: level_tag_tiles, level_build_room, level_pick_up, level_drop, level_move_creature, level_drop_gold, level_drop_chicken, level_drop_all, level_gather_fighters, level_dismiss, level_slap, level_camera, level_pause, level_resume, level_call_to_arms, level_cancel_call_to_arms and level_wait */
    static void register(ToolRegistry r) {
        define(r);
        camera(r);
        pause(r);
        callToArms(r);
        spells(r);
        placing(r);
        wait(r);
    }

    private static void define(ToolRegistry r) {
        r.tool("level_tag_tiles", "Tags (or untags) a rectangle of tiles for digging, as the keeper does with the dig tool. The corners are "
                + "inclusive. The imps dig tagged tiles when time runs. Returns tagged (how many tiles of the rectangle are tagged) and the rectangle",
                Map.of("x1", x(), "y1", y(), "x2", x(), "y2", y(), "tag", Map.of("type", "boolean", "description", "false untags, default true")),
                List.of("x1", "y1", "x2", "y2"), ToolRegistry.LEVEL, env -> env.actions()::tagTiles);
        r.tool("level_build_room", "Builds a room of the keeper on a rectangle of its own claimed floor, paid from its gold, through the "
                + "game's own build. Only a room level_available lists can be built. The corners are inclusive. Tiles that can't take the room are left out. The order is queued: the game builds "
                + "it tile by tile when time runs, and a tile that is blocked at its turn is skipped: check level_status (rooms) after time has run. To know when a "
                + "whole rectangle can be built use level_wait with untilBuildable. Returns room, tilesOrdered (the tiles queued, not built yet), "
                + "tilesLeftOut (only if not 0), cost (of the ordered tiles), gold (left) and a note",
                Map.of("type", Map.of("type", "string", "description", "Room type name, see load_level, spaces and case don't matter"),
                        "x1", x(), "y1", y(), "x2", x(), "y2", y()),
                List.of("type", "x1", "y1", "x2", "y2"), ToolRegistry.LEVEL, env -> env.actions()::buildRoom);
        r.tool("level_pick_up", "Picks a creature of the keeper, or a prisoner it holds, up with the keeper's hand, through the game's own "
                + "pickUp. The creature stays in the hand, also while time runs, until level_drop. Returns the creature as level_creatures lists it", Map.of("id", id()), List.of("id"), ToolRegistry.LEVEL, env -> env.actions()::pickUp);
        r.tool("level_drop", "Drops a creature from the keeper's hand on a tile, by the rules of the hand: own claimed land (workers also on "
                + "unclaimed floor), never on solid ground, water, lava, a door or (for a fighter) the middle 3x3 of the Dungeon Heart; only the creature on top of the hand can be dropped (last in, first out). "
                + "A prisoner is tortured when dropped in a Torture Chamber and held again on the cage tiles of the Prison, "
                + "anywhere else (but in the Combat Pit) it is free again. Refused where the creature would be gone for good (middle of the own Portal, Temple pool), see level_dismiss. A refusal names the reason and the nearest tile where it works. Returns the creature as level_creatures lists it", Map.of("id", id(), "x", x(), "y", y()),
                List.of("id", "x", "y"), ToolRegistry.LEVEL, env -> env.actions()::drop);
        r.tool("level_move_creature", "level_pick_up and level_drop in one call, by the same rules: moves a creature ('id') or several ('ids') "
                + "to tile x, y, one after the other. The tile is checked before the pick-up, so a refused creature stays where it is. "
                + "What is in the hand already stays there. Returns moved [{id, type, tile}] and, with 'ids', refused [{id, why, nowAt}] "
                + "(nowAt only if it was picked up and the drop failed: [x, y] back where it was, or 'hand'). A refused 'id' is a tool error",
                Map.of("id", id(), "ids", Map.of("type", "array", "items", Map.of("type", "integer", "minimum", 0), "description", "Several creatures instead of id"),
                        "x", x(), "y", y()),
                List.of("x", "y"), ToolRegistry.LEVEL, env -> env.actions()::moveCreature);
        LevelBoxTools.registerOpen(r);
        LevelGiftTools.register(r);
        r.tool("level_drop_all", "Drops everything in the keeper's hand, the top first (the order of the hand, see hand in level_status), on tile x, y. "
                + "A creature that can't go there (the middle of the Dungeon Heart for a fighter, a door, land that is not the keeper's) goes to the "
                + "nearest tile where a drop works, as the reason of level_drop names it. With 'fighters': true the workers (imps) and prisoners are not dropped; "
                + "the hand gives back last in, first out, so one of them on top of the hand stops the drops: the creatures below it stay in the hand too "
                + "and the answer says so. Only creatures are dropped, gold or an object on top stops it as well. "
                + "Returns dropped [{id, type, worker, tile [x, y] where it landed, moved (true if not on x, y)}], stopped (why it stopped early, null if the hand is empty now) "
                + "and hand (what is left, as in level_status)",
                Map.of("x", x(), "y", y(), "fighters", Map.of("type", "boolean", "description", "true drops fighters only: a worker or prisoner on top stays in the hand and stops the drops, default false")),
                List.of("x", "y"), ToolRegistry.LEVEL, env -> env.actions()::dropAll);
        r.tool("level_gather_fighters", "Picks up all fit fighters of the keeper and drops them on tile x, y, through the same pickUp and drop "
                + "as level_pick_up and level_drop, in as many rounds as the hand needs. Where they would be gone for good (see level_drop) they go to the nearest safe tile. Left out: imps (and other workers), fighters "
                + "at or below minHealth percent of their health, unconscious, captive, fighting or fleeing ones, what is in the hand "
                + "already (it stays there), and as a home guard the 'guard' fit fighters nearest to the Dungeon Heart. A drop the "
                + "game refuses is tried at the nearest tile where it works, then where the creature was picked up, and no further round "
                + "starts. Returns moved [{id, type, tile}], rounds, leftOut {reason: [ids]}, workers (how many imps), refused "
                + "[{id, type, why, nowAt: [x, y] or 'hand'}] and stopped (why it stopped early, null if all fit fighters were handled)",
                Map.of("x", x(), "y", y(),
                        "minHealth", Map.of("type", "integer", "minimum", 0, "maximum", 100,
                                "description", "Fighters with this percent of their health or less stay, default " + DEFAULT_MIN_HEALTH),
                        "guard", Map.of("type", "integer", "minimum", 0,
                                "description", "How many fit fighters nearest to the Dungeon Heart stay as a home guard, default 0")),
                List.of("x", "y"), ToolRegistry.LEVEL, env -> env.actions()::gatherFighters);
        r.tool("level_dismiss", "Gets rid of one creature for good, on purpose: drops it on the middle of an own Portal (it leaves the "
                + "dungeon) or, with where 'temple', into the pool of an own Temple (sacrifice). Takes one standing somewhere or on top "
                + "of the hand, the tool finds the tile. Own creatures (not an imp for the Portal), for the Temple also prisoners you "
                + "hold. Returns id, type, where, tile, note and for the Temple got (what appeared: creatures, objects, gold)",
                Map.of("id", id(), "where", Map.of("type", "string", "enum", List.of("portal", "temple"), "description", "Default portal")),
                List.of("id"), ToolRegistry.LEVEL, env -> env.actions()::dismiss);
        r.tool("level_slap", "Slaps a creature of the keeper with the keeper's hand, through the game's own slap, as a click of the player "
                + "does. Own creatures and prisoners the keeper holds only; not one in the hand, not one that is unconscious or still falling "
                + "after a drop. Each slap uses one of the slaps of the level (a limit that is used up is a tool error). The damage and the "
                + "anger come with the next ticks, see level_wait. Returns the creature as level_creatures lists it", Map.of("id", id()),
                List.of("id"), ToolRegistry.LEVEL, env -> env.actions()::slap);
    }

    /** Defines level_call_to_arms and level_cancel_call_to_arms */
    private static void callToArms(ToolRegistry r) {
        r.tool("level_call_to_arms", "Sets the keeper's Call to Arms banner on a tile, or moves it there if it is up already, "
                + "as casting the spell does (the same cast: mana is paid, the spell must be researched, recharged, and the tile walkable "
                + "ground that the spell's rule allows). The keeper's creatures that are free (not workers, not fighting, not in a "
                + "room's work) walk to the banner and stay there while it is up; the banner costs mana to keep. Returns tile, cost (mana "
                + "of the cast), mana (left), moved (the banner was up elsewhere) and note. level_status shows the banner as callToArms",
                Map.of("x", x(), "y", y()), List.of("x", "y"), ToolRegistry.LEVEL, env -> env.actions()::setCallToArms);
        r.tool("level_cancel_call_to_arms", "Takes the keeper's Call to Arms banner down, as the cancel button of the player does. "
                + "A tool error if none is up, or if it is still rising from the ground (try again in a moment). Returns cancelled and the tile it stood on",
                Map.of(), List.of(), ToolRegistry.LEVEL, env -> env.actions()::cancelCallToArms);
    }

    /** Defines level_cast_spell */
    private static void spells(ToolRegistry r) {
        r.tool("level_cast_spell", "Casts a spell of the keeper on a tile or on a creature, through the game's own cast, as a click of the player "
                + "with the spell in the hand does: any spell of the level but Call to Arms (that one has level_call_to_arms) and Possession (level_possess): Create Imp, "
                + "Thunderbolt, Heal, Chicken and the like. The game checks what it checks for a player: the spell must be researched, "
                + "recharged, paid with mana, and the ground or creature must fit its cast and target rule (a spell for creatures needs 'id', "
                + "one for land needs 'x' and 'y'). The effect comes with the next ticks, see level_wait. Some spells have no effect in "
                + "OpenKeeper yet, see docs/mcp-world.md. Returns spell, cost (mana of the cast), mana (left), tile, target and note",
                Map.of("spell", Map.of("type", "string", "description", "The name of the spell, spaces and case don't matter, e.g. 'Create Imp' or 'thunderbolt'"),
                        "x", x(), "y", y(), "id", Map.of("type", "integer", "minimum", 0, "description", "The entity id of the creature to cast it on, instead of x and y")),
                List.of("spell"), ToolRegistry.LEVEL, env -> env.actions()::castSpell);
    }

    /** Defines level_place_door, level_place_trap, level_sell, level_lock_door and level_prison_intake */
    private static void placing(ToolRegistry r) {
        r.tool("level_place_door", "Places a door of the keeper on a tile, as the keeper does with the door in the hand: it pays "
                + "the gold of the door and puts a blueprint down, which the keeper's Workshop makes into the door and the imps put up when "
                + "time runs. The door must be researched, the tile the keeper's own claimed floor outside of rooms "
                + "without a door or trap, with a wall on two opposite sides (a barricade needs none), and the gold enough. "
                + "Returns door, tile, cost, gold (left) and a note",
                Map.of("door", Map.of("type", "string", "description", "The name of the door, spaces and case don't matter, e.g. 'Wooden Door'"),
                        "x", x(), "y", y()), List.of("door", "x", "y"), ToolRegistry.LEVEL, env -> env.actions()::placeDoor);
        r.tool("level_place_trap", "Places a trap of the keeper on a tile, as the keeper does with the trap in the hand: it pays "
                + "the gold of the trap and puts a blueprint down, which the keeper's Workshop makes into the trap and the imps arm when time "
                + "runs. The trap must be researched, the keeper needs a Workshop, the tile must be its own claimed "
                + "floor outside of rooms without a door or trap, and the gold enough. Returns trap, tile, cost, gold (left) and a note",
                Map.of("trap", Map.of("type", "string", "description", "The name of the trap, spaces and case don't matter, e.g. 'Alarm Trap'"),
                        "x", x(), "y", y()), List.of("trap", "x", "y"), ToolRegistry.LEVEL, env -> env.actions()::placeTrap);
        r.tool("level_sell", "Sells what the keeper has on a rectangle of tiles, as the sell tool does, and gets part of the price "
                + "back. On one tile (x2 and y2 left out) a trap of the keeper is sold, else a door (also a blueprint), else the room tile; on "
                + "a larger rectangle the room tiles of the keeper that can be sold (every room but the Dungeon Heart and the Portal), a "
                + "trap or door is never sold with them. The room tiles are sold by the imps when time runs, a trap or door at once. "
                + "Returns sold (trap, door or room), tiles, the rectangle, gold (now) and a note",
                Map.of("x1", x(), "y1", y(), "x2", x(), "y2", y()), List.of("x1", "y1"), ToolRegistry.LEVEL, env -> env.actions()::sell);
        r.tool("level_lock_door", "Locks or unlocks a door of the keeper, as a click of the player on the door does. A locked door lets "
                + "nobody through, also not the keeper's own creatures and imps; enemies have to break it. 'locked' says the wanted state: "
                + "if the door has it already, nothing happens. Only a built door of the keeper: not a blueprint, and a barricade has no lock. "
                + "Returns door, tile, locked, changed and a note",
                Map.of("x", x(), "y", y(), "locked", Map.of("type", "boolean", "description", "true locks the door, false unlocks it")),
                List.of("x", "y", "locked"), ToolRegistry.LEVEL, env -> env.actions()::lockDoor);
        r.tool("level_prison_intake", "Opens or closes a Prison of the keeper, as a click of the player on its Door Bar does. A "
                + "closed Prison takes nobody in: knocked out enemies are not carried there. 'open' says the wanted state: if "
                + "the Prison has it already, nothing happens. 'x' and 'y' are any tile of the Prison. Returns tile, open, "
                + "changed and a note",
                Map.of("x", x(), "y", y(), "open", Map.of("type", "boolean", "description", "true opens the Prison, false closes it")),
                List.of("x", "y", "open"), ToolRegistry.LEVEL, env -> env.actions()::prisonIntake);
    }

    /** Defines level_camera. The headless world has no camera: the tool is there, and says so */
    private static void camera(ToolRegistry r) {
        r.tool("level_camera", "The camera of the player in the game that is shown. Without arguments it returns what it really "
                + "shows: 'tile' (the tile in the middle of the screen), 'lookX'/'lookY', 'height' as the zoom, 'view', the 'mode' "
                + "(free, follow or auto), and 'cutscene': true while a camera path plays, when the camera commands do nothing. "
                + "The camera follows your actions by itself ('auto', on by default): it glides to the place of every action of the "
                + "keeper and to a fight on attack, so you need not move it unless the user asks. It moves only if the place is not "
                + "well in view, at most every few seconds, and waits 10 seconds after somebody moved the camera "
                + "('autoPausedSeconds'); 'auto': false switches it off. "
                + "To move it, give 'x' and 'y' to jump to a tile, or 'dx' and/or 'dy' to move that many tiles from the middle of "
                + "the screen (map directions, not screen directions: dy -3 is 3 tiles north, at the map edge it stops; it ends "
                + "following and answers 'endedFollow'; not with 'x', 'y' or 'follow'), or 'follow' with a creature id to keep the "
                + "camera on that creature ('follow': null ends it). A jump ends following. "
                + "To zoom out, give only 'zoom' (whole steps, negative out, positive in) or 'height' (a fixed camera height, smaller "
                + "is closer), both clamped: that keeps the normal view (GAME). 'view' is something else, it changes the camera angle "
                + "(OVERHEAD straight down, FAR oblique) and stays until it is switched back: use it only when the user asks. They go "
                + "with a tile, 'dx'/'dy', 'follow' or 'auto' and are applied first; the answer then has 'height' and 'view'. They do "
                + "nothing while a camera path plays (the answer says 'applied': false). "
                + "The headless world has no camera and answers with an error. Returns the state of the camera",
                Map.of("x", x(), "y", y(),
                        "dx", Map.of("type", "integer", "minimum", -MAX_SHIFT, "maximum", MAX_SHIFT,
                                "description", "Move this many tiles east (negative: west) of the tile in the middle of the screen"),
                        "dy", Map.of("type", "integer", "minimum", -MAX_SHIFT, "maximum", MAX_SHIFT,
                                "description", "Move this many tiles south (negative: north) of the tile in the middle of the screen"),
                        "zoom", Map.of("type", "integer", "minimum", -100, "maximum", 100,
                                "description", "Zoom steps, negative out, positive in, clamped to the range of the camera mode"),
                        "height", Map.of("type", "number", "minimum", 0.01, "maximum", 1000,
                                "description", "A fixed camera height (smaller is closer), clamped to the range of the camera mode"),
                        "view", Map.of("type", "string", "enum", List.of("GAME", "OVERHEAD", "FAR"),
                                "description", "The camera mode of the game"),
                        "follow", Map.of("type", List.of("integer", "null"), "minimum", 0,
                                "description", "The entity id of a creature to follow, null to stop following"),
                        "auto", Map.of("type", "boolean", "description", "Jump to the target of every action of the keeper")),
                List.of(), ToolRegistry.LEVEL, env -> env.actions()::camera);
    }

    /** Defines level_pause and level_resume. The headless world has no pause: the tools are there, and say so */
    private static void pause(ToolRegistry r) {
        r.tool("level_pause", "Pauses the game that is shown, as the pause menu of the player does (the same pause, not a second one), "
                + "so that the game time stands still while you think or wait for the user. Actions and level_wait are refused while it is "
                + "paused, the read tools work. Pausing a paused game changes nothing. Returns 'paused'. The headless world only runs "
                + "when it is stepped, it has no pause and answers with an error", Map.of(), List.of(), ToolRegistry.LEVEL, env -> args -> env.actions().pause(true));
        r.tool("level_resume", "Resumes the game that is shown after level_pause, as closing the pause menu does. Resuming a game "
                + "that runs changes nothing. Returns 'paused'. The headless world has no pause and answers with an error",
                Map.of(), List.of(), ToolRegistry.LEVEL, env -> args -> env.actions().pause(false));
    }

    private Object pause(boolean paused) {
        WorldSource w = source.get();
        PauseControl control = w.pauseControl();
        if (control == null) {
            throw new ToolException("there is no pause: the headless world only runs when it is stepped, level_pause and level_resume work in the game that is shown (runWithMcp)");
        }
        control.request(paused);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("paused", w.paused());
        return result;
    }

    /** Defines level_wait */
    private static void wait(ToolRegistry r) {
        r.tool("level_wait", "Lets the game run for a number of ticks, or until a condition holds, and gives up after a timeout. "
                + "Give exactly one of 'ticks' or 'seconds' of game time (at most " + WorldTools.MAX_STEP_TICKS + " ticks a call, more is capped): that is how "
                + "long it waits, or at the most if there is a condition. A running game goes on by itself, this waits for it; the headless "
                + "world is stepped, its condition is checked every tick. Conditions, the wait ends when any of them holds: 'untilEvent' (a new event of these kinds, comma "
                + "separated, see level_events), 'untilGold' (the keeper has at least this much gold), 'untilUntagged' with the rectangle "
                + "x1, y1, x2, y2 (none of its tiles is tagged for digging any more, that is: it is dug; it is a tool error if none is tagged when the call starts), "
                + "'untilEnemyNearHeart': true (an enemy the keeper sees is within 'heartDistance' tiles of the Dungeon Heart, before it attacks; holds at once if "
                + "one is there already; the answer then has 'enemiesNearHeart' [{type, owner, count, distance (of the nearest)}]), "
                + "'untilBuildable' (a room type) with the same rectangle: every tile is claimed floor that takes the room (water or lava next to your land for a bridge) "
                + "and, unless 'waitForGold' is false, the gold for the whole rectangle is there. It only waits, it builds nothing. Every answer then has 'buildable' "
                + "{room, rectangle, tiles, cost, gold, ready, missing (what is still missing, e.g. '3 of 16 tiles not claimed yet', '400 gold missing'), "
                + "missingTiles [{why, tiles, rects}]}. If it can never hold (room type not available, a tile already a room, rock or gems that can't be dug, "
                + "solid and not tagged) the call is a tool error at once, and if that happens while waiting the reason is 'impossible'. "
                + "Give 'untilUntagged' or 'untilBuildable', not both: each reads the rectangle in its own way. Actions and this tool fail with a tool error while the game is paused. 'timeoutSeconds' (default "
                + DEFAULT_TIMEOUT_SECONDS + ", at most " + MAX_TIMEOUT_SECONDS + ") is real time and ends the wait of a running game that "
                + "does not tick; headless it is ignored, 'ticks' is the limit, and there is no interrupt file. EVERY wait also ends early, with reason 'attack' and 'attack' {why, where, attacked, attackers, heart}, when an enemy attacks the "
                + "Dungeon Heart, creatures, rooms or doors of the keeper or enemy fighters come onto its land (not for fights the keeper "
                + "takes on another keeper's land). One fight wakes once, and again for a new place, new kinds of or 3 more attackers, "
                + "an enemy going for the heart (before the first hit too), the heart losing a further quarter, or after 30 game seconds of quiet; 'wakeOnAttack': false switches it off. Returns how many ticks ran, why it ended ('ticks', 'condition', 'impossible', 'attack', 'timeout', 'paused' when the game was paused "
                + "while waiting, or 'stopped' when the game has ended (headless: the level is won or lost, 'levelEnd' says which); 'condition' with 'interrupted': true when the user's interrupt flag file was set, see docs/mcp-world.md), the game time and the new events "
                + "(the first " + LevelReadTools.MAX_STEP_EVENTS + ", see level_events for all)",
                Map.ofEntries(Map.entry("ticks", Map.of("type", "integer", "minimum", 1, "description", "Logic ticks to wait")),
                        Map.entry("seconds", Map.of("type", "number", "exclusiveMinimum", 0, "description", "Game seconds to wait")),
                        Map.entry("untilEvent", Map.of("type", "string", "description", "End when a new event of these kinds appears, comma separated")),
                        Map.entry("untilGold", Map.of("type", "integer", "minimum", 0, "description", "End when the keeper has at least this much gold")),
                        Map.entry("untilUntagged", Map.of("type", "boolean", "description", "End when no tile of the rectangle x1, y1, x2, y2 is tagged")),
                        Map.entry("untilEnemyNearHeart", Map.of("type", "boolean", "description", "End when an enemy the keeper sees is near the Dungeon Heart")),
                        Map.entry("heartDistance", Map.of("type", "integer", "minimum", 1, "maximum", MAX_HEART_DISTANCE,
                                "description", "With untilEnemyNearHeart: tiles from the heart, default " + DEFAULT_HEART_DISTANCE)),
                        Map.entry("untilBuildable", Map.of("type", "string", "description", "A room type: end when the whole rectangle x1, y1, x2, y2 can be built, see level_build_room")),
                        Map.entry("waitForGold", Map.of("type", "boolean", "description", "With untilBuildable: also wait for the gold of the whole rectangle, default true")),
                        Map.entry("x1", x()), Map.entry("y1", y()), Map.entry("x2", x()), Map.entry("y2", y()),
                        Map.entry("wakeOnAttack", Map.of("type", "boolean", "description", "End early with reason 'attack' when the keeper is attacked at home, default true")),
                        Map.entry("timeoutSeconds", Map.of("type", "integer", "minimum", 1, "maximum", MAX_TIMEOUT_SECONDS,
                                "description", "Real time before a running game that does not tick gives up, default " + DEFAULT_TIMEOUT_SECONDS))),
                List.of(), ToolRegistry.LEVEL, env -> env.actions()::waitFor);
    }

    // ---------------------------------------------------------------- helpers
    /** The game, if the keeper can act on it */
    private WorldSource acting() {
        WorldSource w = source.get();
        String refusal = w.refusal();
        if (refusal != null) {
            throw new ToolException(refusal);
        }
        return w;
    }

    /** Runs an action, a failure of the game logic to process it is a tool error */
    static <T> T act(Supplier<T> action) {
        try {
            return action.get();
        } catch (LevelWorld.LevelException e) {
            throw new ToolException(e.getMessage());
        }
    }

    private static EntityId creature(WorldSource w, ToolArgs args) {
        return creature(w, args, "id");
    }

    private static EntityId creature(WorldSource w, ToolArgs args, String name) {
        EntityId id = new EntityId(args.integer(name, 0, Long.MAX_VALUE));
        if (!w.read(() -> w.entityData().getComponent(id, CreatureComponent.class) != null)) {
            throw new ToolException("no creature with id " + id.getId() + ", see level_creatures");
        }
        return id;
    }

    // ---------------------------------------------------------------- the tools
    private Object tagTiles(ToolArgs args) {
        WorldSource w = acting();
        Point a = LevelReadTools.tile(w, args, "x1", "y1");
        Point b = LevelReadTools.tile(w, args, "x2", "y2");
        boolean tag = !args.has("tag") || args.bool("tag");
        int tagged = act(() -> w.tagTiles(a.x, a.y, b.x, b.y, tag));
        lookAtRectangle(w, a, b);
        return Map.of("tagged", tagged, "rectangle", List.of(Math.min(a.x, b.x), Math.min(a.y, b.y), Math.max(a.x, b.x), Math.max(a.y, b.y)));
    }

    private Object buildRoom(ToolArgs args) {
        WorldSource w = acting();
        Room room = room(w, args.string("type"));
        Point a = LevelReadTools.tile(w, args, "x1", "y1");
        Point b = LevelReadTools.tile(w, args, "x2", "y2");
        // The game's build does not ask this, only the room tab of a player does
        List<Room> available = w.read(() -> KeeperActions.availableRooms(w));
        if (!available.contains(room)) {
            throw new ToolException(Rejections.roomNotAvailable(room, available));
        }
        int goldBefore = gold(w);
        RoomPlacementValidator.Result placement = act(() -> w.buildRoom(room.getRoomId(), a.x, a.y, b.x, b.y));
        Rejections.requireRoomPlacement(placement.failure(), room, goldBefore);
        lookAtRectangle(w, a, b);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("room", room.getName());
        int ordered = placement.plots().size();
        int leftOut = (Math.abs(b.x - a.x) + 1) * (Math.abs(b.y - a.y) + 1) - ordered;
        result.put("tilesOrdered", ordered);
        if (leftOut > 0) {
            result.put("tilesLeftOut", leftOut);
        }
        result.put("cost", room.getCost() * ordered);
        result.put("gold", gold(w));
        result.put("note", "ordered, not built yet: the game builds the tiles when time runs and takes the gold tile by tile, "
                + "a tile that is blocked at its turn is skipped");
        return result;
    }

    /** The room type of a name, spaces and case don't matter */
    static Room room(WorldSource w, String wanted) {
        String name = wanted.replace(" ", "");
        return w.buildableRooms().stream().filter(r -> r.getName().replace(" ", "").equalsIgnoreCase(name)).findFirst()
                .orElseThrow(() -> new ToolException("unknown room type '" + wanted + "', the types are "
                + w.buildableRooms().stream().map(Room::getName).toList()));
    }

    private static int gold(WorldSource w) {
        return w.read(() -> keeper(w).getGold());
    }

    private static Keeper keeper(WorldSource w) {
        return w.game().getLevelInfo().getPlayer(LevelWorld.KEEPER);
    }

    private Object pickUp(ToolArgs args) {
        WorldSource w = acting();
        EntityId id = creature(w, args);
        Point from = w.read(() -> w.tileOf(id));
        String failure = act(() -> w.pickUp(id));
        if (failure != null) {
            throw new ToolException(failure);
        }
        if (from != null) {
            lookAt(w, from);
        }
        return w.read(() -> LevelReadTools.creatureInfo(w, id));
    }

    private Object drop(ToolArgs args) {
        WorldSource w = acting();
        EntityId id = creature(w, args);
        Point p = LevelReadTools.tile(w, args, "x", "y");
        String failure = act(() -> w.drop(id, p.x, p.y));
        if (failure != null) {
            throw new ToolException(failure);
        }
        lookAt(w, p);
        return w.read(() -> LevelReadTools.creatureInfo(w, id));
    }

    private Object moveCreature(ToolArgs args) {
        WorldSource w = acting();
        if (args.has("id") == args.has("ids")) {
            throw new ToolException("give either 'id' or 'ids'");
        }
        boolean single = args.has("id");
        List<Long> ids = single ? List.of(args.integer("id", 0, Long.MAX_VALUE)) : args.integers("ids").stream().distinct().toList();
        Point p = LevelReadTools.tile(w, args, "x", "y");
        List<Object> moved = new ArrayList<>();
        List<Object> refused = new ArrayList<>();
        for (long wanted : ids) {
            EntityId id = new EntityId(wanted);
            Map<String, Object> failure = move(w, id, p);
            if (failure == null) {
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("id", wanted);
                entry.put("type", w.read(() -> type(w, id)));
                entry.put("tile", tileList(w, id));
                moved.add(entry);
                continue;
            }
            if (single) {
                Object nowAt = failure.get("nowAt");
                throw new ToolException(failure.get("why") + (nowAt == null ? ""
                        : "hand".equals(nowAt) ? ". The creature is STILL IN THE HAND, put it down with level_drop"
                                : ". It was put back at " + nowAt));
            }
            refused.add(failure);
        }
        if (!moved.isEmpty()) {
            lookAt(w, p);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("moved", moved);
        if (!refused.isEmpty()) {
            result.put("refused", refused);
        }
        return result;
    }

    /** Picks one creature up and drops it on the tile; {@code null} if it is there now, else {id, why, nowAt} */
    private static Map<String, Object> move(WorldSource w, EntityId id, Point p) {
        Map<String, Object> failure = new LinkedHashMap<>();
        failure.put("id", id.getId());
        String why = w.read(() -> w.entityData().getComponent(id, CreatureComponent.class) == null)
                ? "no creature with id " + id.getId() + ", see level_creatures"
                : act(() -> w.pickUpRefusal(id));
        if (why == null && w.read(() -> handOf(w).isFull())) {
            why = "the hand is full, empty it with level_drop_all";
        }
        if (why == null) {
            why = act(() -> w.dropTileRefusal(id, p.x, p.y));
        }
        Point from = why == null ? w.read(() -> w.tileOf(id)) : null;
        if (why == null) {
            why = act(() -> w.pickUp(id));
        }
        if (why != null) {
            failure.put("why", why);
            return failure;
        }
        why = act(() -> w.drop(id, p.x, p.y));
        if (why == null) {
            return null;
        }
        boolean back = from != null && act(() -> w.drop(id, from.x, from.y)) == null;
        failure.put("why", why);
        failure.put("nowAt", back ? tileList(w, id) : "hand");
        return failure;
    }

    private Object dismiss(ToolArgs args) {
        WorldSource w = acting();
        EntityId id = creature(w, args);
        String place = args.has("where") ? args.string("where") : "portal";
        KeeperActions.Loss where = switch (place) {
            case "portal" -> KeeperActions.Loss.PORTAL;
            case "temple" -> KeeperActions.Loss.TEMPLE;
            default -> throw new ToolException("'where' is portal or temple");
        };
        String type = w.read(() -> type(w, id));
        Set<EntityId> creatures = w.read(() -> ownCreatures(w));
        Set<EntityId> objects = w.read(() -> templeObjects(w));
        int gold = gold(w);
        KeeperActions.Dismissal done = act(() -> w.dismiss(id, where));
        if (done.refusal() != null) {
            throw new ToolException(done.refusal());
        }
        lookAt(w, done.tile());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id.getId());
        result.put("type", type);
        result.put("where", place);
        result.put("tile", List.of(done.tile().x, done.tile().y));
        if (where == KeeperActions.Loss.PORTAL) {
            result.put("note", "it is falling through the Portal and leaves your dungeon for good, it is gone once time has run");
            return result;
        }
        Map<String, Object> got = new LinkedHashMap<>();
        w.read(() -> {
            List<Object> newCreatures = ownCreatures(w).stream().filter(c -> !creatures.contains(c))
                    .map(c -> (Object) Map.of("id", c.getId(), "type", type(w, c))).toList();
            List<Object> newObjects = templeObjects(w).stream().filter(o -> !objects.contains(o))
                    .map(o -> (Object) Map.of("id", o.getId(), "type", w.level().getObject(
                    w.entityData().getComponent(o, ObjectComponent.class).objectId).getName())).toList();
            if (!newCreatures.isEmpty()) {
                got.put("creatures", newCreatures);
            }
            if (!newObjects.isEmpty()) {
                got.put("objects", newObjects);
            }
            return null;
        });
        if (gold(w) > gold) {
            got.put("gold", gold(w) - gold);
        }
        result.put("got", got);
        result.put("note", "sacrificed, it is gone for good" + (got.isEmpty()
                ? ". Nothing has appeared; a reward of mana would show only in level_status" : ""));
        return result;
    }

    private static Set<EntityId> ownCreatures(WorldSource w) {
        Set<EntityId> result = new HashSet<>();
        for (EntityId id : w.creatures()) {
            if (w.ownerOf(id) == LevelWorld.KEEPER) {
                result.add(id);
            }
        }
        return result;
    }

    /** The objects lying in the keeper's Temples, where a sacrifice puts an object it gives */
    private static Set<EntityId> templeObjects(WorldSource w) {
        Set<EntityId> result = new HashSet<>();
        for (EntityId id : w.entityData().findEntities(null, ObjectComponent.class, Position.class)) {
            Point tile = WorldUtils.vectorToPoint(w.entityData().getComponent(id, Position.class).position);
            if (w.map().getRoomControllerByCoordinates(tile) instanceof TempleController temple
                    && temple.getRoomInstance().getOwnerId() == LevelWorld.KEEPER) {
                result.add(id);
            }
        }
        return result;
    }

    Object dropAll(ToolArgs args) {
        WorldSource w = acting();
        Point p = LevelReadTools.tile(w, args, "x", "y");
        boolean fightersOnly = args.has("fighters") && args.bool("fighters");
        List<Object> dropped = new ArrayList<>();
        KeeperActions.Loss avoided = null;
        String stopped = null;
        while (stopped == null) {
            List<Object> hand = w.read(() -> LevelReadTools.hand(w));
            if (hand.isEmpty()) {
                break;
            }
            Map<?, ?> top = (Map<?, ?>) hand.get(0);
            if (!"creature".equals(top.get("kind"))) {
                stopped = "the " + top.get("type") + " " + top.get("id") + " on top of the hand is not a creature, level_drop_all drops creatures only";
                break;
            }
            EntityId id = new EntityId(((Number) top.get("id")).longValue());
            // A prisoner in the hand is no fighter of the keeper: dropped on a battlefield it would be free again
            boolean prisoner = ((Number) top.get("owner")).shortValue() != LevelWorld.KEEPER;
            if (fightersOnly && (prisoner || Boolean.TRUE.equals(top.get("worker")))) {
                stopped = "the " + (prisoner ? "prisoner " : "worker ") + top.get("type") + " " + top.get("id")
                        + " is on top of the hand and stays in it (fighters: true), "
                        + "so the " + (hand.size() - 1) + " below it can't be dropped either: the hand gives back last in, first out. "
                        + "Drop it with level_drop or call again without fighters";
                break;
            }
            String failure = act(() -> w.drop(id, p.x, p.y));
            boolean moved = false;
            int[] near = failure == null ? null : Rejections.nearestTile(failure);
            if (near != null) {
                String nearFailure = act(() -> w.drop(id, near[0], near[1]));
                if (nearFailure == null && Rejections.isDropLoss(failure)) {
                    avoided = w.read(() -> KeeperActions.loss(w, id, p));
                }
                failure = nearFailure;
                moved = nearFailure == null;
            }
            if (failure != null) {
                stopped = "creature " + top.get("id") + " can't be dropped: " + failure;
                break;
            }
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id", id.getId());
            entry.put("type", top.get("type"));
            entry.put("worker", top.get("worker"));
            Point landed = w.read(() -> w.tileOf(id));
            entry.put("tile", landed == null ? null : List.of(landed.x, landed.y));
            entry.put("moved", moved);
            dropped.add(entry);
        }
        if (!dropped.isEmpty()) {
            lookAt(w, p);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("dropped", dropped);
        if (avoided != null) {
            result.put("note", safeTileNote(p, avoided));
        }
        result.put("stopped", stopped);
        result.put("hand", w.read(() -> LevelReadTools.hand(w)));
        return result;
    }

    private static String safeTileNote(Point p, KeeperActions.Loss loss) {
        return "not on [" + p.x + ", " + p.y + "], " + (loss == KeeperActions.Loss.PORTAL ? "the middle of your Portal" : "a Temple pool")
                + " where they would be gone for good: put on the nearest safe tile (level_dismiss does it on purpose)";
    }

    /** A creature that level_gather_fighters has in the hand, and where it took it from */
    private record Picked(EntityId id, String type, Point from) {
    }

    Object gatherFighters(ToolArgs args) {
        WorldSource w = acting();
        Point p = LevelReadTools.tile(w, args, "x", "y");
        int minHealth = (int) args.integer("minHealth", 0, 100, DEFAULT_MIN_HEALTH);
        int guard = (int) args.integer("guard", 0, Integer.MAX_VALUE, 0);
        Map<String, List<Object>> leftOut = new LinkedHashMap<>();
        int[] workers = {0};
        List<EntityId> fit = new ArrayList<>(w.read(() -> fit(w, minHealth, leftOut, workers)));
        homeGuard(w, fit, guard, leftOut);

        List<Object> moved = new ArrayList<>();
        KeeperActions.Loss avoided = null;
        List<Object> refused = new ArrayList<>();
        String stopped = null;
        int rounds = 0;
        while (!fit.isEmpty() && stopped == null) {
            List<Picked> picked = new ArrayList<>();
            while (!fit.isEmpty() && !w.read(() -> handOf(w).isFull())) {
                EntityId id = fit.remove(0);
                Picked creature = w.read(() -> new Picked(id, type(w, id), w.tileOf(id)));
                String failure = act(() -> w.pickUp(id));
                if (failure == null) {
                    picked.add(creature);
                } else {
                    leftOut.computeIfAbsent("notPickedUp", k -> new ArrayList<>()).add(Map.of("id", id.getId(), "why", failure));
                }
            }
            if (picked.isEmpty()) {
                if (!fit.isEmpty()) {
                    stopped = "the hand is full of other things, see hand in level_status and empty it with level_drop_all";
                }
                break;
            }
            rounds++;
            // The hand gives back last in, first out
            for (int i = picked.size() - 1; i >= 0; i--) {
                Picked creature = picked.get(i);
                EntityId id = creature.id();
                KeeperActions.Loss loss = w.read(() -> KeeperActions.loss(w, id, p));
                String failure = dropNear(w, id, p);
                if (failure == null) {
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("id", id.getId());
                    entry.put("type", creature.type());
                    entry.put("tile", tileList(w, id));
                    moved.add(entry);
                    avoided = loss != null ? loss : avoided;
                    continue;
                }
                stopped = "a drop on [" + p.x + ", " + p.y + "] was refused, see refused";
                boolean back = creature.from() != null && dropNear(w, id, creature.from()) == null;
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("id", id.getId());
                entry.put("type", creature.type());
                entry.put("why", failure);
                entry.put("nowAt", back ? tileList(w, id) : "hand");
                refused.add(entry);
            }
        }
        if (!fit.isEmpty()) {
            leftOut.put("notTried", new ArrayList<>(fit.stream().map(id -> (Object) id.getId()).toList()));
        }
        if (!moved.isEmpty()) {
            lookAt(w, p);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("moved", moved);
        if (avoided != null) {
            result.put("note", safeTileNote(p, avoided));
        }
        result.put("rounds", rounds);
        result.put("leftOut", leftOut);
        result.put("workers", workers[0]);
        result.put("refused", refused);
        result.put("stopped", stopped);
        return result;
    }

    /** The keeper's fighters that can go, by id; who can't is added to {@code leftOut} by reason. Read inside the source's read */
    private static List<EntityId> fit(WorldSource w, int minHealth, Map<String, List<Object>> leftOut, int[] workers) {
        List<EntityId> result = new ArrayList<>();
        for (EntityId id : w.creatures()) {
            Health health = w.entityData().getComponent(id, Health.class);
            if (w.ownerOf(id) != LevelWorld.KEEPER || health == null || w.entityData().getComponent(id, Death.class) != null) {
                continue;
            }
            if (!Vigil.fighter(w, id)) {
                workers[0]++;
                continue;
            }
            String doing = LevelSummary.doing(w, id);
            String why = switch (doing) {
                case "hand" -> "alreadyInHand";
                case "unconscious", "captive" -> doing;
                case "fighting", "fleeing" -> "fighting";
                default -> health.health * 100L <= (long) health.maxHealth * minHealth ? "injured" : null;
            };
            if (why == null) {
                result.add(id);
            } else {
                leftOut.computeIfAbsent(why, k -> new ArrayList<>()).add(id.getId());
            }
        }
        return result;
    }

    /** Takes the {@code guard} fighters nearest to the Dungeon Heart out of {@code fit} */
    private static void homeGuard(WorldSource w, List<EntityId> fit, int guard, Map<String, List<Object>> leftOut) {
        if (guard == 0) {
            return;
        }
        List<EntityId> nearest = w.read(() -> {
            EntityId heart = Attacks.heartOf(w, LevelWorld.KEEPER);
            Point at = heart == null ? null : w.tileOf(heart);
            if (at == null) {
                throw new ToolException("there is no Dungeon Heart to guard, leave 'guard' out");
            }
            return fit.stream().sorted(java.util.Comparator.comparingInt((EntityId id) -> Vigil.distance(w.tileOf(id), at)))
                    .limit(guard).toList();
        });
        fit.removeAll(nearest);
        if (!nearest.isEmpty()) {
            leftOut.put("homeGuard", new ArrayList<>(nearest.stream().map(id -> (Object) id.getId()).toList()));
        }
    }

    /** Drops on the tile, or else on the nearest one that the refusal names; {@code null} if one of them worked */
    private static String dropNear(WorldSource w, EntityId id, Point p) {
        String failure = act(() -> w.drop(id, p.x, p.y));
        int[] near = failure == null ? null : Rejections.nearestTile(failure);
        return near == null ? failure : act(() -> w.drop(id, near[0], near[1]));
    }

    private static toniarts.openkeeper.game.controller.player.PlayerHandControl handOf(WorldSource w) {
        return w.game().getPlayerController(LevelWorld.KEEPER).getHandControl();
    }

    private static String type(WorldSource w, EntityId id) {
        Creature type = w.level().getCreature(w.entityData().getComponent(id, CreatureComponent.class).creatureId);
        return type == null ? "unknown" : type.getName();
    }

    private static List<Integer> tileList(WorldSource w, EntityId id) {
        Point tile = w.read(() -> w.tileOf(id));
        return tile == null ? null : List.of(tile.x, tile.y);
    }

    private Object setCallToArms(ToolArgs args) {
        WorldSource w = acting();
        Point p = LevelReadTools.tile(w, args, "x", "y");
        boolean moved = w.read(() -> KeeperActions.callToArms(w) != null);
        int cost = w.read(() -> KeeperActions.callToArmsCost(w));
        String failure = act(() -> w.callToArms(p.x, p.y));
        if (failure != null) {
            throw new ToolException(failure);
        }
        lookAt(w, p);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("tile", List.of(p.x, p.y));
        result.put("cost", cost);
        result.put("mana", w.read(() -> keeper(w).getMana()));
        result.put("moved", moved);
        result.put("note", "the free creatures walk to the banner when time runs; level_cancel_call_to_arms takes it down");
        return result;
    }

    private Object cancelCallToArms(ToolArgs args) {
        WorldSource w = acting();
        KeeperActions.Banner banner = w.read(() -> KeeperActions.callToArms(w));
        String failure = act(w::cancelCallToArms);
        if (failure != null) {
            throw new ToolException(failure);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("cancelled", true);
        result.put("tile", banner == null || banner.tile() == null ? null : List.of(banner.tile().x, banner.tile().y));
        return result;
    }

    private Object castSpell(ToolArgs args) {
        WorldSource w = acting();
        String wanted = args.string("spell");
        String key = normalized(wanted);
        List<KeeperSpell> spells = w.read(() -> w.level().getKeeperSpells());
        KeeperSpell spell = spells.stream().filter(s -> normalized(s.getName()).equals(key)).findFirst()
                .orElseThrow(() -> new ToolException("unknown spell '" + wanted + "', the spells of this level are "
                + spells.stream().map(KeeperSpell::getName).toList()));
        if (spell.getId() == KeeperActions.CALL_TO_ARMS_SPELL_ID) {
            throw new ToolException("Call to Arms has its own tools: level_call_to_arms and level_cancel_call_to_arms");
        }
        if (spell.getTargetRule() == KeeperSpell.TargetRule.POSESSION) {
            throw new ToolException("Possession has its own tool, so that the creature can be steered: level_possess");
        }
        boolean creature = args.has("id");
        boolean tile = args.has("x") || args.has("y");
        if (creature && tile) {
            throw new ToolException("give a tile ('x' and 'y') or a creature ('id'), not both");
        }
        if (!creature && !(args.has("x") && args.has("y"))) {
            throw new ToolException("give the place of the cast: a tile ('x' and 'y') or a creature ('id')");
        }
        EntityId target = creature ? creature(w, args) : null;
        Point p = creature ? null : LevelReadTools.tile(w, args, "x", "y");
        int cost = w.read(() -> KeeperActions.castCost(w, spell.getId()));
        String failure = act(() -> w.castSpell(spell.getId(), target, creature ? 0 : p.x, creature ? 0 : p.y));
        if (failure != null) {
            throw new ToolException(failure);
        }
        Point at = creature ? w.read(() -> w.tileOf(target)) : p;
        if (at != null) {
            lookAt(w, at);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("spell", spell.getName());
        result.put("cost", cost);
        result.put("mana", w.read(() -> keeper(w).getMana()));
        result.put("tile", at == null ? null : List.of(at.x, at.y));
        result.put("target", creature ? target.getId() : null);
        result.put("note", "the effect comes when time runs, see level_wait");
        return result;
    }

    static String normalized(String name) {
        return name.replaceAll("[ _-]", "").toLowerCase(java.util.Locale.ROOT);
    }

    private Object placeDoor(ToolArgs args) {
        WorldSource w = acting();
        String wanted = args.string("door");
        List<Door> doors = w.read(() -> w.level().getDoors());
        Door door = doors.stream().filter(d -> normalized(d.getName()).equals(normalized(wanted))).findFirst()
                .orElseThrow(() -> new ToolException("unknown door '" + wanted + "', the doors of this level are "
                + doors.stream().map(Door::getName).toList()));
        Point p = LevelReadTools.tile(w, args, "x", "y");
        String failure = act(() -> w.placeDoor(door.getDoorId(), p.x, p.y));
        if (failure != null) {
            throw new ToolException(failure);
        }
        lookAt(w, p);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("door", door.getName());
        result.put("tile", List.of(p.x, p.y));
        result.put("cost", door.getGoldCost());
        result.put("gold", gold(w));
        result.put("note", "a blueprint: the Workshop makes the door and the imps put it up when time runs");
        return result;
    }

    private Object placeTrap(ToolArgs args) {
        WorldSource w = acting();
        String wanted = args.string("trap");
        List<Trap> traps = w.read(() -> w.level().getTraps());
        Trap trap = traps.stream().filter(t -> normalized(t.getName()).equals(normalized(wanted))).findFirst()
                .orElseThrow(() -> new ToolException("unknown trap '" + wanted + "', the traps of this level are "
                + traps.stream().map(Trap::getName).toList()));
        Point p = LevelReadTools.tile(w, args, "x", "y");
        String failure = act(() -> w.placeTrap(trap.getTrapId(), p.x, p.y));
        if (failure != null) {
            throw new ToolException(failure);
        }
        lookAt(w, p);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("trap", trap.getName());
        result.put("tile", List.of(p.x, p.y));
        result.put("cost", trap.getGoldCost());
        result.put("gold", gold(w));
        result.put("note", "a blueprint: the Workshop makes the trap and the imps arm it when time runs");
        return result;
    }

    private Object lockDoor(ToolArgs args) {
        WorldSource w = acting();
        Point p = LevelReadTools.tile(w, args, "x", "y");
        boolean locked = args.bool("locked");
        KeeperActions.Lock lock = act(() -> w.lockDoor(p.x, p.y, locked));
        if (lock.refusal() != null) {
            throw new ToolException(lock.refusal());
        }
        if (lock.changed()) {
            lookAt(w, p);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("door", lock.door());
        result.put("tile", List.of(p.x, p.y));
        result.put("locked", locked);
        result.put("changed", lock.changed());
        result.put("note", lock.changed() ? (locked ? "locked: nobody walks through, enemies have to break it" : "unlocked")
                : "nothing changed, the door was " + (locked ? "locked" : "unlocked") + " already");
        return result;
    }

    private Object prisonIntake(ToolArgs args) {
        WorldSource w = acting();
        Point p = LevelReadTools.tile(w, args, "x", "y");
        boolean open = args.bool("open");
        KeeperActions.Intake intake = act(() -> w.prisonIntake(p.x, p.y, open));
        if (intake.refusal() != null) {
            // A Prison of another keeper that the keeper has not seen must not show up
            if (intake.foreign()) {
                Vigil vigil = w instanceof Vigil.Watched watched ? watched.vigil() : new Vigil(w);
                if (!w.read(() -> vigil.sees(p))) {
                    throw new ToolException("there is no Prison on this tile");
                }
            }
            throw new ToolException(intake.refusal());
        }
        if (intake.changed()) {
            lookAt(w, p);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("tile", List.of(p.x, p.y));
        result.put("open", open);
        result.put("changed", intake.changed());
        result.put("note", intake.changed() ? (open ? "open: knocked out enemies are carried in" : "closed: the Prison takes nobody in")
                : "nothing changed, the Prison was " + (open ? "open" : "closed") + " already");
        return result;
    }

    private Object sell(ToolArgs args) {
        WorldSource w = acting();
        if (args.has("x2") != args.has("y2")) {
            throw new ToolException("give both 'x2' and 'y2', or neither for a single tile");
        }
        Point a = LevelReadTools.tile(w, args, "x1", "y1");
        Point b = args.has("x2") ? LevelReadTools.tile(w, args, "x2", "y2") : a;
        KeeperActions.Sale sale = act(() -> w.sell(a.x, a.y, b.x, b.y));
        if (sale.refusal() != null) {
            throw new ToolException(sale.refusal());
        }
        lookAtRectangle(w, a, b);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sold", sale.kind());
        result.put("tiles", sale.tiles());
        result.put("rectangle", List.of(Math.min(a.x, b.x), Math.min(a.y, b.y), Math.max(a.x, b.x), Math.max(a.y, b.y)));
        result.put("gold", gold(w));
        result.put("note", "room".equals(sale.kind()) ? "the imps sell the room tiles when time runs, and the money comes with it"
                : "sold at once, the money goes to the treasury");
        return result;
    }

    private Object slap(ToolArgs args) {
        WorldSource w = acting();
        EntityId id = creature(w, args);
        String failure = act(() -> w.slap(id));
        if (failure != null) {
            throw new ToolException(failure);
        }
        Point at = w.read(() -> w.tileOf(id));
        if (at != null) {
            lookAt(w, at);
        }
        return w.read(() -> LevelReadTools.creatureInfo(w, id));
    }

    /** With the automatic camera on, looks at the target of an action that went through */
    static void lookAt(WorldSource w, Point tile) {
        CameraControl camera = w.camera();
        if (camera != null && camera.auto()) {
            camera.show(tile);
        }
    }

    private static void lookAtRectangle(WorldSource w, Point a, Point b) {
        lookAt(w, new Point((a.x + b.x) / 2, (a.y + b.y) / 2));
    }

    private Object camera(ToolArgs args) {
        boolean tile = args.has("x") || args.has("y");
        boolean shift = args.has("dx") || args.has("dy");
        boolean follow = args.given("follow");
        boolean zoom = args.has("zoom");
        boolean height = args.has("height");
        boolean view = args.has("view");
        boolean lens = zoom || height || view;
        boolean read = !tile && !shift && !follow && !args.has("auto") && !lens;
        if (shift && (tile || follow)) {
            throw new ToolException("'dx' and 'dy' move from where the camera looks: give them without 'x', 'y' and 'follow'");
        }
        int dx = args.has("dx") ? (int) args.integer("dx", -MAX_SHIFT, MAX_SHIFT) : 0;
        int dy = args.has("dy") ? (int) args.integer("dy", -MAX_SHIFT, MAX_SHIFT) : 0;
        if (zoom && height) {
            throw new ToolException("give 'zoom' or 'height', not both");
        }
        int steps = zoom ? (int) args.integer("zoom", -100, 100) : 0;
        float fixedHeight = height ? (float) args.number("height", 0.01, 1000) : 0f;
        String viewName = null;
        if (view) {
            viewName = args.string("view").toUpperCase(java.util.Locale.ROOT);
            if (!List.of("GAME", "OVERHEAD", "FAR").contains(viewName)) {
                throw new ToolException("'view' must be GAME, OVERHEAD or FAR, was '" + args.string("view") + "'");
            }
        }
        if (tile && !(args.has("x") && args.has("y"))) {
            throw new ToolException("give both 'x' and 'y'");
        }
        if (tile && follow) {
            throw new ToolException("give a tile ('x' and 'y') or 'follow', not both");
        }
        boolean auto = args.has("auto") && args.bool("auto");
        WorldSource w = source.get();
        CameraControl camera = w.camera();
        if (camera == null) {
            throw new ToolException("there is no camera: the headless world has none, level_camera works in the game that is shown (runWithMcp)");
        }
        if (read) {
            return cameraState(camera);
        }
        Point target = tile ? LevelReadTools.tile(w, args, "x", "y") : null;
        EntityId followed = follow && args.has("follow") ? creature(w, args, "follow") : null;
        boolean cutscene = lens && camera.state().cutscene();
        if (lens && !cutscene) {
            if (view) {
                camera.view(viewName);
            }
            if (zoom) {
                camera.zoom(steps);
            } else if (height) {
                camera.height(fixedHeight);
            }
        }
        if (args.has("auto")) {
            camera.auto(auto);
        }
        EntityId ended = shift ? camera.following() : null;
        if (shift) {
            Point centre = camera.state().tile();
            target = new Point(Math.clamp(centre.x + dx, 0, w.width() - 1), Math.clamp(centre.y + dy, 0, w.height() - 1));
        }
        if (target != null) {
            camera.lookAt(target);
        } else if (follow) {
            camera.follow(followed);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("auto", camera.auto());
        EntityId current = camera.following();
        result.put("following", current == null ? null : current.getId());
        if (target != null) {
            result.put("lookingAt", List.of(target.x, target.y));
        }
        if (ended != null) {
            result.put("endedFollow", ended.getId());
        }
        putAutoPause(camera, result);
        if (lens) {
            CameraControl.State state = camera.state();
            result.put("height", Math.round(state.height() * 100) / 100.0);
            result.put("view", state.view());
            result.put("applied", !cutscene);
            if (cutscene) {
                result.put("note", "a camera path plays (cutscene): zoom, height and view do nothing until it ends");
            }
        }
        return result;
    }

    /** How long the automatic camera still waits because somebody moved the camera, only if it does */
    private static void putAutoPause(CameraControl camera, Map<String, Object> into) {
        double paused = camera.autoPause();
        if (camera.auto() && paused > 0) {
            into.put("autoPausedSeconds", Math.round(paused * 10) / 10.0);
        }
    }

    /** The camera as the render thread reports it, plus the mode that the tools set (free, follow, auto) */
    private static Map<String, Object> cameraState(CameraControl camera) {
        CameraControl.State state = camera.state();
        EntityId followed = camera.following();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("tile", List.of(state.tile().x, state.tile().y));
        result.put("lookX", Math.round(state.lookX() * 100) / 100.0);
        result.put("lookY", Math.round(state.lookZ() * 100) / 100.0);
        result.put("height", Math.round(state.height() * 100) / 100.0);
        result.put("view", state.view());
        result.put("mode", followed != null ? "follow" : camera.auto() ? "auto" : "free");
        result.put("following", followed == null ? null : followed.getId());
        result.put("auto", camera.auto());
        result.put("cutscene", state.cutscene());
        putAutoPause(camera, result);
        return result;
    }

    Object waitFor(ToolArgs args) {
        if (args.has("ticks") && args.has("seconds")) {
            throw new ToolException("give either 'ticks' or 'seconds', not both");
        }
        if (!args.has("ticks") && !args.has("seconds")) {
            throw new ToolException("give how long to wait: 'ticks' or 'seconds'");
        }
        WorldSource w = acting();
        long ticks;
        if (args.has("seconds")) {
            ticks = Math.max(1, Math.round(args.number("seconds", 0, Double.MAX_VALUE) * w.level().getGameLevel().getTicksPerSec()));
        } else {
            ticks = args.integer("ticks", 1, Long.MAX_VALUE);
        }
        boolean capped = ticks > WorldTools.MAX_STEP_TICKS;
        ticks = Math.min(ticks, WorldTools.MAX_STEP_TICKS);
        long timeout = args.integer("timeoutSeconds", 1, MAX_TIMEOUT_SECONDS, DEFAULT_TIMEOUT_SECONDS) * 1000;
        long lastEvent = w.lastEvent();
        Set<String> kinds = null;
        if (args.has("untilEvent")) {
            kinds = new HashSet<>();
            for (String kind : args.string("untilEvent").split(",")) {
                kinds.add(kind.trim());
            }
        }
        RoomWait buildable = buildable(w, args);
        List<Object> nearHeart = new ArrayList<>();
        BooleanSupplier other = any(condition(w, args, kinds, lastEvent), enemyNearHeart(w, args, nearHeart));
        boolean waitForGold = !args.has("waitForGold") || args.bool("waitForGold");
        boolean[] hopeless = {false};
        BooleanSupplier until = buildable == null ? other : () -> {
            if (other.getAsBoolean()) {
                return true;
            }
            RoomWait.State state = buildable.check();
            hopeless[0] = state.hopeless();
            return state.hopeless() || state.holds(waitForGold);
        };
        boolean wake = !args.has("wakeOnAttack") || args.bool("wakeOnAttack");
        Vigil vigil = wake && w instanceof Vigil.Watched watched ? watched.vigil() : null;
        Map<?, ?>[] alarm = {null};
        BooleanSupplier attacked = () -> {
            if (alarm[0] == null && vigil != null) {
                alarm[0] = vigil.check();
            }
            return alarm[0] != null;
        };
        // The headless world is stepped by this call. Nobody watches it, and it must not eat the interrupt meant for
        // the game on screen. A running game ends a wait by itself when its level ends, the headless one goes on
        LevelWorld headless = w instanceof LevelWorld world ? world : null;
        boolean[] interrupted = {false};
        BooleanSupplier watch = () -> false;
        if (headless == null) {
            interrupt.clear();
            watch = interrupt.watcher(interrupted);
        }
        BooleanSupplier userInterrupt = watch;
        // Like level_step, a stepped world tells the errors of this call only
        Set<String> oldErrors = headless != null ? new HashSet<>(headless.errors().keySet()) : Set.of();
        boolean[] held = {false};
        WorldSource.Advanced advanced = w.advance(ticks, () -> {
            held[0] = userInterrupt.getAsBoolean() | attacked.getAsBoolean() | until.getAsBoolean();
            return held[0] || headless != null && headless.levelResult() != null;
        }, timeout);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ticks", advanced.ticks());
        if (interrupted[0]) {
            result.put("interrupted", true);
        }
        if (capped) {
            result.put("capped", true);
        }
        String reason = advanced.reason();
        if (reason.equals(WorldSource.Advanced.CONDITION)) {
            if (!held[0]) {
                // Only the end of the level ended the wait
                reason = WorldSource.Advanced.STOPPED;
            } else if (hopeless[0] && !interrupted[0]) {
                reason = "impossible";
            }
        }
        result.put("reason", alarm[0] == null ? reason : "attack");
        if (alarm[0] != null) {
            result.put("attack", alarm[0]);
        }
        if (!nearHeart.isEmpty()) {
            result.put("enemiesNearHeart", nearHeart);
        }
        if (headless != null && headless.levelResult() != null) {
            result.put("levelEnd", headless.levelResult());
        }
        result.put("time", w.read(w::time));
        if (buildable != null) {
            result.put("buildable", w.read(buildable::report));
        }
        List<LevelWorld.Event> events = w.read(() -> w.events(lastEvent, null));
        result.put("newEvents", events.size());
        result.put("events", events.stream().limit(LevelReadTools.MAX_STEP_EVENTS).map(LevelReadTools::describe).toList());
        Map<String, String> errors = new LinkedHashMap<>(w.read(w::errors));
        errors.keySet().removeAll(oldErrors);
        if (!errors.isEmpty()) {
            result.put("errors", errors);
        }
        return result;
    }

    /** The condition untilBuildable, {@code null} without it. A tool error if it can never hold */
    private static RoomWait buildable(WorldSource w, ToolArgs args) {
        boolean untagged = args.has("untilUntagged") && args.bool("untilUntagged");
        if (!args.has("untilBuildable")) {
            if (args.has("waitForGold")) {
                throw new ToolException("'waitForGold' belongs to 'untilBuildable' (a room type, with x1, y1, x2, y2)");
            }
            if (!untagged && (args.has("x1") || args.has("y1") || args.has("x2") || args.has("y2"))) {
                throw new ToolException("x1, y1, x2, y2 are the rectangle of 'untilBuildable' or 'untilUntagged', give one of them or leave the rectangle out");
            }
            return null;
        }
        if (untagged) {
            throw new ToolException("give 'untilBuildable' or 'untilUntagged', not both: they share the rectangle x1, y1, x2, y2 and a dug tile is not yet a claimed one");
        }
        Room room = room(w, args.string("untilBuildable"));
        if (!(args.has("x1") && args.has("y1") && args.has("x2") && args.has("y2"))) {
            throw new ToolException("'untilBuildable' needs the rectangle of the room: x1, y1, x2 and y2");
        }
        RoomWait wait = new RoomWait(w, room, LevelReadTools.tile(w, args, "x1", "y1"), LevelReadTools.tile(w, args, "x2", "y2"),
                !args.has("waitForGold") || args.bool("waitForGold"));
        String refusal = w.read(() -> {
            RoomWait.State state = wait.check();
            return state.hopeless() ? wait.refusal(state) : null;
        });
        if (refusal != null) {
            throw new ToolException(refusal);
        }
        return wait;
    }

    private static BooleanSupplier any(BooleanSupplier a, BooleanSupplier b) {
        return () -> a.getAsBoolean() | b.getAsBoolean();
    }

    /**
     * The condition untilEnemyNearHeart, never holds without it. {@code found} gets the enemies when it holds. A tool
     * error without a Dungeon Heart. To be read inside the source's read, like the other conditions
     */
    private static BooleanSupplier enemyNearHeart(WorldSource w, ToolArgs args, List<Object> found) {
        if (!args.declares("untilEnemyNearHeart")) {
            return () -> false;
        }
        if (!args.has("untilEnemyNearHeart") || !args.bool("untilEnemyNearHeart")) {
            if (args.has("heartDistance")) {
                throw new ToolException("'heartDistance' belongs to 'untilEnemyNearHeart': true");
            }
            return () -> false;
        }
        int distance = (int) args.integer("heartDistance", 1, MAX_HEART_DISTANCE, DEFAULT_HEART_DISTANCE);
        Vigil vigil = w instanceof Vigil.Watched watched ? watched.vigil() : new Vigil(w);
        Point heart = w.read(() -> {
            EntityId id = Attacks.heartOf(w, LevelWorld.KEEPER);
            return id == null ? null : w.tileOf(id);
        });
        if (heart == null) {
            throw new ToolException("there is no Dungeon Heart to watch");
        }
        return () -> {
            found.clear();
            found.addAll(LevelSummary.enemiesWithin(w, vigil, heart, distance));
            return !found.isEmpty();
        };
    }

    /** The conditions the call asked for, any of them ends the wait, none never does. Read inside the source's read */
    private static BooleanSupplier condition(WorldSource w, ToolArgs args, Set<String> kinds, long lastEvent) {
        Long gold = args.has("untilGold") ? args.integer("untilGold", 0, Integer.MAX_VALUE) : null;
        int[] rectangle = null;
        if (args.has("untilUntagged") && args.bool("untilUntagged")) {
            Point a = LevelReadTools.tile(w, args, "x1", "y1");
            Point b = LevelReadTools.tile(w, args, "x2", "y2");
            rectangle = new int[]{Math.min(a.x, b.x), Math.min(a.y, b.y), Math.max(a.x, b.x), Math.max(a.y, b.y)};
            int[] checked = rectangle;
            if (w.read(() -> untagged(w, checked))) {
                // Nothing to wait for: the rectangle was never tagged (rock, or no tag_tiles yet), it is not "dug"
                throw new ToolException("nothing is tagged in the rectangle, so there is nothing to wait for: tag it with level_tag_tiles first");
            }
        }
        int[] area = rectangle;
        return () -> (kinds != null && !w.events(lastEvent, kinds).isEmpty())
                || (gold != null && keeper(w).getGold() >= gold)
                || (area != null && untagged(w, area));
    }

    private static boolean untagged(WorldSource w, int[] area) {
        return KeeperActions.countTagged(w, area[0], area[1], area[2], area[3]) == 0;
    }
}
