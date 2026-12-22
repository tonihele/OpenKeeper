/*
 * Copyright (C) 2014-2015 OpenKeeper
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
package toniarts.openkeeper.tools.convert.map;

import java.util.Map.Entry;
import toniarts.openkeeper.tools.convert.IValueEnum;

/**
 * This the actual trigger, all TriggerActions need to be owned (triggered) by
 * these
 *
 * @see TriggerAction
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class TriggerGeneric extends Trigger {

    public enum ComparisonType implements IValueEnum {

        NONE(0, null),
        LESS_THAN(1, "<"),
        LESS_OR_EQUAL_TO(2, "\u2264"),
        EQUAL_TO(3, "="),
        GREATER_THAN(4, ">"),
        GREATER_OR_EQUAL_TO(5, "\u2265"),
        NOT_EQUAL_TO(6, "!=");

        private ComparisonType(int id, String description) {
            this.id = id;
            this.description = description;
        }

        @Override
        public int getValue() {
            return id;
        }

        @Override
        public String toString() {
            return description;
        }
        private final int id;
        private final String description;
    }

    public enum TargetType implements IValueEnum {

        NONE(0),
        FLAG(1),
        TIMER(2),
        CREATURE_CREATED(3), // Event, This creature is
        CREATURE_KILLED(4), // Event, This creature is
        CREATURE_SLAPPED(5), // Event, This creature is
        CREATURE_ATTACKED(6), // Event, This creature is
        CREATURE_IMPRISONED(7), // Event, This creature is
        CREATURE_TORTURED(8), // Event, This creature is
        /**
         * Event: this creature completes an explicit conversion, such as being
         * converted to a keeper by torture. DK II emits from its torture-room
         * conversion routine after the new owner has been stored. This is not
         * a persistent test against the player who authored the creature script.
         * <p>
         * Generic ownership changes and recruiting a neutral creature do not
         * emit this event. DK II's explicit conversion routine emits even if
         * called with the creature already owned by that room's keeper; the
         * normal torture path only invokes conversion for a different owner.
         * <p>
         * Matching creature-root branches run at conversion time and their
         * nested conditions observe the new owner. Ordinary polling stays false,
         * and an event nested beneath another condition is not independently
         * dispatched. OpenKeeper delivers from its server-side conversion path
         * and retains its existing script repeat counters.
         * <p>
         * Example: when a scripted hero converts in a keeper's Torture Chamber,
         * play a message or advance an objective once. Merely loading that hero
         * with a different owner, or later polling it, does not count.
         */
        CREATURE_CONVERTED(9),
        CREATURE_CLAIMED(10), // Event, This creature is
        /**
         * Fires when a positive mood change moves this creature into the fully
         * angry state. Merely becoming unhappy does not fire it, and staying
         * angry does not repeatedly fire it. After recovery, becoming angry
         * again can fire another event, subject to the script's repeat limits.
         * <p>
         * This event runs its child actions and conditions immediately; it is
         * not a persistent test of the creature's current mood. Emotionless
         * creatures do not generate it. For example, it can warn the player
         * when a particular Warlock becomes fully angry for the first time.
         */
        CREATURE_ANGRY(11),
        /**
         * Fires when this creature passes a qualifying fear evaluation, before
         * the game attempts an escape. It is an immediate creature-script
         * event, not a poll of the current fleeing state. The event can occur
         * even when escape is subsequently suppressed or unavailable.
         * <p>
         * For example, a weak creature confronted by an overwhelming enemy
         * can trigger a warning or reinforcement script. Level4 contains
         * two uses of this event. An active escape suppresses further events;
         * later eligible fear checks can deliver it again, subject to the
         * branch's repeat limit.
         * <p>
         * DKII dispatches matching active root branches synchronously and
         * tests their child conditions at event time. The ordinary script
         * walk does not match this enum, and nested event conditions are not
         * searched recursively. OpenKeeper uses its existing fear evaluation;
         * this condition does not replace fear scoring or flee navigation.
         */
        CREATURE_AFRAID(12),
        CREATURE_STEALS(13), // Event, This creature is
        CREATURE_LEAVES(14), // Event, This creature is
        CREATURE_STUNNED(15), // Event, This creature is
        CREATURE_DYING(16), // Event, This creature is
        DOOR_DESTROYED(17), // Event, This door is
        OBJECT_CLAIMED(18), // Event, This object is
        PLAYER_CREATURES(19), // Player
        PLAYER_HAPPY_CREATURES(20), // Player
        /**
         * Compares the number of this player's fully angry non-worker creatures
         * with a fixed threshold. A creature type of zero includes all types;
         * otherwise only that type counts. An empty matching roster counts as zero.
         * <p>
         * Angry means mood state 2, beyond the unhappy state: merely unhappy
         * creatures do not count. Workers are excluded even with a type filter.
         * Ownership determines the player, rather than who controls a prisoner.
         * This is a current count, so recovery, conversion and death can reduce it.
         * For example, greater than or equal to 3 Warlocks requires three owned
         * Warlocks that are fully angry at the time of the check.
         */
        PLAYER_ANGRY_CREATURES(21),
        PLAYER_CREATURES_KILLED(22), // Player
        PLAYER_KILLS_CREATURES(23), // Player
        PLAYER_ROOM_SLABS(24), // Player
        PLAYER_ROOMS(25), // Player
        /**
         * Compares the tile count of this player's largest individual room with a
         * fixed threshold. The {@code roomId} filter selects one room type; zero
         * considers every type, including nonbuildable rooms. With no matching room,
         * the size is zero.
         * Separate rooms are not added together: two 9-tile rooms have a largest
         * size of 9, not 18. For example, a greater-or-equal comparison with value
         * 25 matches when the player owns a matching room of at least 25 tiles.
         * This measures room area, not its furniture count or creature capacity.
         */
        PLAYER_ROOM_SIZE(26),
        PLAYER_DOORS(27), // Player
        PLAYER_TRAPS(28), // Player
        PLAYER_KEEPER_SPELL(29), // Player
        PLAYER_GOLD(30), // Player
        PLAYER_GOLD_MINED(31), // Player
        PLAYER_MANA(32), // Player
        PLAYER_DESTROYS(33), // Player
        LEVEL_TIME(34), // Attribute, This level's...
        /**
         * Compares the number of living creatures on the whole map with the configured
         * threshold, across all owners, including heroes and neutral creatures.
         * The {@code creatureId} filter selects one creature type; zero counts all types.
         * Unconscious and imprisoned creatures still count; corpses do not.
         * For example, a less-than comparison with value 5 and a Goblin filter matches
         * when fewer than five living Goblins remain. A match enables the child actions.
         */
        LEVEL_CREATURES(35),
        CREATURE_HEALTH(36), // Attribute, This creature's...
        CREATURE_GOLD_HELD(37), // Attribute, This creature's...
        AP_CONGREGATE_IN(39), // Action point
        AP_CLAIM_PART_OF(40), // Action point
        AP_CLAIM_ALL_OF(41), // Action point
        AP_SLAB_TYPES(42), // Action point
        PARTY_CREATED(43), // Party
        PARTY_MEMBERS_KILLED(44), // Party
        PARTY_MEMBERS_CAPTURED(45), // Party
        LEVEL_PAY_DAY(46), // Event, This level's...
        PLAYER_KILLED(47), // Event, This player's...
        CREATURE_EXPERIENCE_LEVEL(49), // Attribute, This creature's...
        PLAYER_CREATURES_AT_LEVEL(52), // Player
        GUI_BUTTON_PRESSED(53), // GUI
        CREATURE_HUNGER_SATED(54), // Event, This creature is
        CREATURE_PICKS_UP_PORTAL_GEM(55), // Event, This creature is
        /**
         * Fires for the wall's owner when another player's tile work destroys
         * a solid, ownable, penetrable wall and changes its terrain type.
         * Delivered before PLAYER_ENEMY_BREACHED and terrain replacement.
         * Matching root branches run synchronously, ignore the authored
         * other-player selector, and are never latched by ordinary polling.
         * Level1 uses this event (trigger 80, Player 3).
         * The separate creature wall-attack source remains outside this path.
         */
        PLAYER_DUNGEON_BREACHED(56),
        /**
         * Fires for the player whose tile work destroys another owner's solid,
         * ownable wall and replaces its terrain type. Partial damage, breaking
         * one's own walls, digging unowned rock and attacking floors do not
         * produce this event. Ownership inequality, rather than alliance state,
         * determines eligibility.
         * <p>
         * For example, an Imp breaking a rival keeper's reinforced wall can
         * trigger a message or advance an objective. Matching player-root
         * branches and their child conditions run before terrain replacement;
         * this is an event, not a persistent record of a past breach. DKII's
         * dispatcher ignores the authored other-player filter for this event.
         * <p>
         * Pressure uses this event (trigger 3, Player 3).
         * This covers DKII's tile-damage event source. A separate native wall
         * attack caller emits additional events with different player routing;
         * OpenKeeper's missing creature wall-attack path does not reproduce it.
         */
        PLAYER_ENEMY_BREACHED(57),
        PLAYER_CREATURE_PICKED_UP(58), // Event, This player's...
        PLAYER_CREATURE_DROPPED(59), // Event, This player's...
        PLAYER_CREATURE_SLAPPED(60), // Event, This player's...
        PLAYER_CREATURE_SACKED(61), // Event, This player's...
        AP_TAG_PART_OF(62), // Action point
        CREATURE_SACKED(63), // Event, This creature is
        PARTY_MEMBERS_INCAPACITATED(64), // Party
        CREATURE_PICKED_UP(65), // Event, This creature is
        LEVEL_PLAYED(67), // Attribute, This level's...
        /**
         * Compares the sum of this player's owned room script counters with
         * the fixed numeric operand. Type 0 selects every room; a nonzero
         * selector restricts the room type. The value/player flag and other
         * player byte are ignored. Comparison NONE does not match.
         * <p>
         * The name is misleading: this reads DKII's room-specific capacity
         * counter, not a general tally of visible furniture or occupied slots.
         * Libraries, Training Rooms, Workshops and Casinos count objects whose
         * types match the room definition's first six object slots, adding one
         * per nonempty room. Torture Chambers use that object count directly.
         * Thus a Training Room with one matching object contributes 2. Level2
         * and Level3 use positive/zero checks to test room readiness.
         * <p>
         * Every Prison contributes 65535 (UINT16_MAX), regardless of its size,
         * gate state or occupancy. Two Prisons contribute 131070. Zero/nonzero
         * therefore tests Prison ownership, not usable cells or prisoner count.
         * This exposes the native generic counter's 0xFFFF value to scripts.
         * <p>
         * Portals contribute zero. Temples and Combat Pits count boundary
         * tiles; Graveyards count interior tiles without a crypt (object 75).
         * Other room types contribute their tile count. An interior tile has
         * all eight neighbors in the same room. Each room counter is unsigned
         * 16-bit; those counters are summed without a 16-bit clamp on the total.
         * OpenKeeper's visible furniture counts and gameplay capacities are
         * independent of this compatibility calculation.
         */
        PLAYER_ROOM_FURNITURE(68),
        AP_TAG_ALL_OF(69), // Action point
        AP_POSESSED_CREATURE_ENTERS(70), // Action point
        PLAYER_SLAPS(71), // Player
        GUI_TRANSITION_ENDS(72), // GUI
        PLAYER_CREATURES_GROUPED(73), // Player
        PLAYER_CREATURES_DYING(74);

        // Player
        private TargetType(int id) {
            this.id = id;
        }

        @Override
        public int getValue() {
            return id;
        }

        @Override
        public String toString() {
            String[] splitted = name().split("_");
            String result = "";
            for (String s : splitted) {
                result = result.concat(" ").concat(s.substring(0, 1).toUpperCase()).concat(s.substring(1).toLowerCase());
            }
            return result.trim();
        }
        private final int id;
    }

    public enum TargetValueType {

        VALUE,
        TERRAIN, // Slab types point to terrain ID
        DOOR,
        TRAP,
        KEEPER_SPELL,
        ROOM,
        CREATURE,
        BUTTON,
        FLAG,
        TIMER;
    }
    //    struct TriggerBlock {
    //        int x00;
    //        int x04;
    //        uint16_t x08;
    //        uint16_t x0a;
    //        uint16_t x0c;
    //        uint8_t x0e;
    //        uint8_t x0f;
    //        };
    private ComparisonType targetValueComparison; // Target comparison type
    private int targetValue; // Target value
    private TargetType target;

    public TriggerGeneric(IKwdFile kwdFile) {
        super(kwdFile);
    }

    public ComparisonType getTargetValueComparison() {
        return targetValueComparison;
    }

    protected void setTargetValueComparison(ComparisonType targetValueComparison) {
        this.targetValueComparison = targetValueComparison;
    }

    public int getTargetValue() {
        return targetValue;
    }

    protected void setTargetValue(int targetValue) {
        this.targetValue = targetValue;
    }

    public TargetType getType() {
        return target;
    }

    protected void setType(TargetType target) {
        this.target = target;
    }

    @Override
    public String toString() {
        String result = "When " + target;
        switch (target) {
            case FLAG:
            case TIMER:
                result += " " + ((Short) getUserData("targetId") + 1);
                break;
        }

        if (targetValueComparison != null) {
            result += " " + targetValueComparison;
        }

        result += " " + getUserData("value");

        if (data != null) {
            for (Entry<String, Number> entry : data.entrySet()) {
                String key = entry.getKey();
                Number value = entry.getValue();

                switch (key) {
                    case "playerId":
                        result += " [ " + (((Short) value == 0) ? "Any" : (kwdFile.getPlayer((short) ((Short) value)).getName())) + " ]";
                        break;

                    case "creatureId":
                        result += " [ " + (((Short) value == 0) ? "Any" : (kwdFile.getCreature((short) ((Short) value)).getName())) + " ]";
                        break;

                    case "roomId":
                        result += " [ " + (((Short) value == 0) ? "Any" : (kwdFile.getRoomById((short) ((Short) value)).getName())) + " ]";
                        break;

                    case "terrainId":
                        result += " [ " + (((Short) value == 0) ? "Any" : (kwdFile.getTerrain((short) ((Short) value)).getName())) + " ]";
                        //if (targetFlagId > 0 && terrain != null && terrain.getFlags().contains(Terrain.TerrainFlag.OWNABLE)) {
                        //    result += " [ " + kwdFile.getPlayer(targetFlagId) + " ]";
                        //}
                        break;
                }
            }
        }

        return result;
    }
}
