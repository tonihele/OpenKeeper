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
package toniarts.openkeeper.tools.convert.map;

public final class TriggerFixtures {

    private TriggerFixtures() {
    }

    public static TriggerGeneric generic(int id, TriggerGeneric.TargetType type) {
        TriggerGeneric trigger = new TriggerGeneric(null);
        trigger.setId(id);
        trigger.setType(type);
        return trigger;
    }

    /**
     * A script condition record, as the level file has them
     *
     * @param id the record id
     * @param type what the condition looks at
     * @param comparison how the target is compared to the value
     * @param child the first child record, 0 for none
     * @param next the next sibling record, 0 for none
     * @param repeats repeat count, 255 = always
     * @param userData alternating keys and numbers
     * @return the record
     */
    public static TriggerGeneric condition(int id, TriggerGeneric.TargetType type, TriggerGeneric.ComparisonType comparison,
            int child, int next, int repeats, Object... userData) {
        TriggerGeneric trigger = generic(id, type);
        trigger.setTargetValueComparison(comparison);
        trigger.setIdChild(child);
        trigger.setIdNext(next);
        trigger.setRepeatTimes((short) repeats);
        setUserData(trigger, userData);
        return trigger;
    }

    /**
     * A script action record
     *
     * @param id the record id
     * @param type the action
     * @param next the next sibling record, 0 for none
     * @param userData alternating keys and numbers
     * @return the record
     */
    public static TriggerAction action(int id, TriggerAction.ActionType type, int next, Object... userData) {
        TriggerAction action = new TriggerAction(null);
        action.setId(id);
        action.setIdNext(next);
        action.setType(type);
        setUserData(action, userData);
        return action;
    }

    /**
     * Gives an action point thing a script
     *
     * @param actionPoint the action point
     * @param triggerId the script root
     * @return the same action point
     */
    public static Thing.ActionPoint withTrigger(Thing.ActionPoint actionPoint, int triggerId) {
        actionPoint.setTriggerId(triggerId);
        return actionPoint;
    }

    public static Player withTrigger(Player player, int triggerId) {
        player.setTriggerId(triggerId);
        return player;
    }

    public static Thing.GoodCreature withTrigger(Thing.GoodCreature creature, int triggerId) {
        creature.setTriggerId(triggerId);
        return creature;
    }

    public static Thing.KeeperCreature withTrigger(Thing.KeeperCreature creature, short playerId, int triggerId) {
        creature.setTriggerId(triggerId);
        creature.setPlayerId(playerId);
        return creature;
    }

    public static Thing.NeutralCreature withTrigger(Thing.NeutralCreature creature, int triggerId) {
        creature.setTriggerId(triggerId);
        return creature;
    }

    public static Thing.Door withTrigger(Thing.Door door, short playerId, int triggerId) {
        door.setTriggerId(triggerId);
        door.setPlayerId(playerId);
        return door;
    }

    public static Thing.Object withTrigger(Thing.Object object, short playerId, int triggerId) {
        object.setTriggerId(triggerId);
        object.setPlayerId(playerId);
        return object;
    }

    private static void setUserData(Trigger trigger, Object... userData) {
        for (int i = 0; i < userData.length; i += 2) {
            trigger.setUserData((String) userData[i], (Number) userData[i + 1]);
        }
    }
}
