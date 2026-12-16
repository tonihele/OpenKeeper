/*
 * Copyright (C) 2014-2025 OpenKeeper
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
package toniarts.openkeeper.game.sound;

import com.jme3.math.Vector3f;
import java.util.Set;
import javax.annotation.Nullable;
import toniarts.openkeeper.game.controller.ObjectsController;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Shot;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Sounds of the things that come from the map data (creatures, objects, doors,
 * traps, shots, rooms, terrain and spells): the event ids the game code plays
 * on the sound category of the thing type.
 */
public final class ThingSounds {

    // Hand
    public static final int PICK_UP = 0xC3;
    public static final int DROP = 0xC4;
    public static final int SLAP = 0xC5;
    public static final int IN_HAND = 0xC9;

    // Creatures
    public static final int CREATURE_HAPPY = 0xCA;
    public static final int CREATURE_ANGRY = 0xCC;
    public static final int CREATURE_EAT = 0xCD;
    public static final int CREATURE_SLEEP = 0xCE;
    public static final int CREATURE_TORTURED = 0xCF; // on the Torture Wheel
    public static final int CREATURE_IMPRISONED = 0xD0;
    public static final int CREATURE_RESEARCH = 0xD1;
    public static final int CREATURE_MANUFACTURE = 0xD2;
    public static final int CREATURE_TRAIN = 0xD3;
    public static final int CREATURE_PRAY = 0xD4;
    public static final int CREATURE_MELEE = 0xD7;
    public static final int CREATURE_CAST = 0xD8;
    public static final int CREATURE_HIT = 0xDB;
    public static final int CREATURE_DIE = 0xDA;
    public static final int CREATURE_LAND = 0xF6;
    public static final int CREATURE_DIG_BLOCKED = 0x335;
    public static final int CREATURE_GAS_REACTION = 0x336;
    public static final int CREATURE_LEVEL_UP = 0x349; // level up
    public static final int CREATURE_SULK = 0xDE;
    public static final int CREATURE_ENTRANCE = 0xE0;
    public static final int CREATURE_HORNY_ARRIVAL = 0xFB; // the Horned Reaper, on its own category
    public static final int CREATURE_DRINK = 0xE1;
    public static final int CREATURE_SACRIFICE = 0xE2;
    public static final int CREATURE_FALL = 0xE6;
    public static final int CREATURE_DIG = 0x334;
    public static final int CREATURE_CLAIM = 0x10A; // claiming a tile, 0x109 sounds like digging
    public static final int CREATURE_STORE_ITEM = 0x326;
    public static final int CREATURE_REINFORCE = 0x33D; // reinforcing a wall, 0x10C is the repair
    public static final int CREATURE_ELECTROCUTED = 0x156; // on the Electric Chair
    public static final int CREATURE_ON_FIRE = 0x340;
    public static final int CREATURE_TORTURE_FIRE = 0x31B; // upside down over the coals, on a wheel on the wall
    public static final int CREATURE_TORTURE_WATER = 0x31C; // upside down over the water, on a wheel on the wall
    public static final int CREATURE_ARM_TRAP = 0x328;
    public static final int CREATURE_BUILD_DOOR = 0x327;

    // Hand
    public static final int TAG = 0xEC;

    // Cheat input, from the GUI_BUTTON_SIZE bank
    public static final int CHEAT_ENTER = 0x134;
    public static final int CHEAT_ACCEPTED = 0x133;
    public static final int CHEAT_REJECTED = 0x135;

    // Front end
    public static final int FRONT_END_HOVER = 0x30F;
    public static final int FRONT_END_OK = 0x30D;
    public static final int FRONT_END_BACK = 0x30E;
    public static final int AMBIENT_BED = 0x2EA;
    public static final int AMBIENT_BED_2 = 0x2EB;

    // Terrain
    public static final int TERRAIN_COMPLETE = 0x10C;

    // Shots
    public static final int SHOT_LOOP = 0xF2;

    // Rooms
    public static final int ROOM_LAY_TILE = 0x2F8;
    public static final int ROOM_SELL = 0xF5;
    public static final int ROOM_PORTAL_UNIQUE_ARRIVAL = 0x34B;
    public static final int ROOM_WORKSHOP_AIR = 0x2E8;
    public static final int ROOM_WORKSHOP_STEAM = 0x2E9;
    public static final int ROOM_LIBRARY_PAPER = 0x2FD;
    public static final int ROOM_HEART_BEAT = 0x150;
    public static final int ROOM_CASINO_DISCO_MUSIC = 0x316;
    public static final int ROOM_CASINO_DISCO_OVER = 0x33E; // the needle comes off the record
    public static final int FIREWORKS = 0x344; // in the global effects bank
    public static final String CATEGORY_WORKSHOP = "ROOM_WORKSHOP";
    public static final String CATEGORY_LIBRARY = "ROOM_LIBRARY";
    public static final String CATEGORY_DUNGEON_HEART = "ROOM_DUNGEON_HEART";

    // Doors
    public static final int DOOR_OPEN = 0xE7;
    public static final int DOOR_CLOSE = 0xE8;
    public static final int DOOR_LOCK = 0xE9;
    public static final int DOOR_UNLOCK = 0xEA;

    // Traps
    public static final int TRAP_TRIGGER = 0xEB;

    // Shots, spells
    public static final int SIGHT_OF_EVIL_CLOSE = 0xE8;
    public static final int SHOT_LAUNCH = 0xEF;
    public static final int SHOT_FLIGHT = 0xF2;

    // Objects, rooms, terrain
    public static final int OBJECT_CREATE = 0xF1;
    public static final int OBJECT_LOOP = 0xF2;
    public static final int OBJECT_SLAPPED = 0x111; // chicken squawk
    public static final int DESTROYED = 0xF4;
    public static final int ROOM_EVENT = 0xF5;
    public static final int MANUFACTURED = 0x10F;
    public static final int ELECTRIC_CHAIR_ZAP = 0xFB;

    private ThingSounds() {
        // Static helper
    }

    /**
     * Plays a sound of a thing type at a world position.
     *
     * @return the sound handle, {@link SoundEngine#NO_HANDLE} if nothing was played
     */
    public static int play(@Nullable String category, int eventId, Vector3f position) {
        return play(category, eventId, WorldUtils.vectorToPoint(position));
    }

    /**
     * Plays a sound of a thing type at a tile.
     *
     * @return the sound handle, {@link SoundEngine#NO_HANDLE} if nothing was played
     */
    public static int play(@Nullable String category, int eventId, Point position) {
        if (category == null || category.isEmpty()) {
            return SoundEngine.NO_HANDLE;
        }
        return SoundManager.playSound(category, eventId, position);
    }

    /**
     * Sound events requested by the native special activation handlers
     * (0x4A3FC0 and its callees). Resolve clips through the object's sound bank.
     *
     * @return the sound event, or -1 for an unsupported special
     */
    public static int getSpecialActivationEvent(int objectId) {
        return switch (objectId) {
            case ObjectsController.OBJECT_SPECIAL_INCREASE_LEVEL_ID -> 0x80;
            case ObjectsController.OBJECT_SPECIAL_REVEAL_MAP_ID -> 0x84;
            case ObjectsController.OBJECT_SPECIAL_MAKE_SAFE_ID -> 0x85;
            case ObjectsController.OBJECT_SPECIAL_DESTROY_WALLS_ID -> 0x86;
            case ObjectsController.OBJECT_SPECIAL_INCREASE_GOLD_ID -> 0x88;
            case ObjectsController.OBJECT_SPECIAL_MANA_BOOST_ID -> 0x89;
            case ObjectsController.OBJECT_SPECIAL_STUN_IMPS_ID -> 0x8A;
            case ObjectsController.OBJECT_SPECIAL_RECEIVE_IMPS_ID -> 0x8B;
            case ObjectsController.OBJECT_SPECIAL_MAKE_HAPPY_ID -> 0x8C;
            case ObjectsController.OBJECT_SPECIAL_MAKE_UNHAPPY_ID -> 0x8D;
            case ObjectsController.OBJECT_SPECIAL_KILL_CREATURES_ID -> 0x8E;
            case ObjectsController.OBJECT_SPECIAL_HEAL_ALL_ID -> 0x310;
            case ObjectsController.OBJECT_SPECIAL_LOCATE_HIDDEN_LAND_ID -> 0x8F;
            default -> -1;
        };
    }

    /**
     * The Create Imp spell's sound category, its cast sound is not tied to actually casting the spell, the free
     * imps and the Receive Imps special make it too.
     *
     * @return the sound category, {@code null} if there is no such spell
     */
    @Nullable
    public static String getCreateImpCategory(IKwdFile kwdFile) {
        for (KeeperSpell keeperSpell : kwdFile.getKeeperSpells()) {
            if (keeperSpell.getFlags().contains(KeeperSpell.KeeperSpellFlag.CREATE_WORKER)) {
                return keeperSpell.getSoundCategory();
            }
        }
        return null;
    }

    /** The sound bank authored for the Sight of Evil shot. */
    @Nullable
    public static String getSightOfEvilCategory(IKwdFile kwdFile) {
        for (Shot shot : kwdFile.getShots()) {
            if (shot.getProcessType() == Shot.ProcessType.SIGHT_OF_EVIL) {
                return shot.getSoundCategory();
            }
        }
        return null;
    }

    /**
     * @return the sound event that is played when a creature starts the
     * animation, {@code -1} if the animation has no sound
     */
    public static int getCreatureEvent(@Nullable Creature.AnimationType animation) {
        if (animation == null) {
            return -1;
        }
        return switch (animation) {
            case DIG ->
                CREATURE_DIG;
            case MELEE_ATTACK, SWIPE ->
                CREATURE_MELEE;
            case CAST_SPELL ->
                CREATURE_CAST;
            case SLEEPING ->
                CREATURE_SLEEP;
            case EATING ->
                CREATURE_EAT;
            case PRAYING ->
                CREATURE_PRAY;
            case RESEARCHING ->
                CREATURE_RESEARCH;
            case MANUFACTURING ->
                CREATURE_MANUFACTURE;
            case TRAINING ->
                CREATURE_TRAIN;
            case HAPPY ->
                CREATURE_HAPPY;
            case ANGRY ->
                CREATURE_ANGRY;
            case DRINKING ->
                CREATURE_DRINK;
            case RECOIL_FORWARDS, RECOIL_BACKWARDS ->
                CREATURE_HIT;
            case FALLBACK ->
                CREATURE_FALL;
            default ->
                -1;
        };
    }

    /**
     * Plays the sound of a creature that starts an animation.
     */
    public static int playCreature(Creature creature, Creature.AnimationType animation, Vector3f position) {
        int event = getCreatureEvent(animation);
        if (event < 0) {
            return SoundEngine.NO_HANDLE;
        }
        return play(creature.getSoundCategory(), event, position);
    }

    /**
     * The sound a new creature makes where it appears (DKII.EXE 0x4872A0). The Horned Reaper always makes it,
     * the others only for the local keeper's own creatures from game tick 2 on, so the creatures placed at the
     * start of the level stay silent. The original also wants a flag of the tile under the creature (the byte
     * at +9, bit 0x20), it is not known what it is and is left out. DK II also stays silent while loading a
     * save, OpenKeeper has no saves.
     *
     * @return the sound event, {@code -1} for no sound
     */
    public static int getArrivalEvent(Set<Creature.CreatureFlag> flags, boolean ownedByLocalKeeper, long gameTick) {
        if (flags.contains(Creature.CreatureFlag.IS_HORNY)) {
            return CREATURE_HORNY_ARRIVAL;
        }
        return ownedByLocalKeeper && gameTick >= 2 ? CREATURE_ENTRANCE : -1;
    }

    /**
     * Plays the arrival sound of a new creature.
     */
    public static int playArrival(Creature creature, boolean ownedByLocalKeeper, long gameTick, Vector3f position) {
        int event = getArrivalEvent(creature.getFlags(), ownedByLocalKeeper, gameTick);
        if (event < 0) {
            return SoundEngine.NO_HANDLE;
        }
        return play(creature.getSoundCategory(), event, position);
    }
}
