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
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.tools.convert.map.Creature;

/**
 * How content one of the keeper's fighters is and why. The state is the game's own ({@link CreatureMood#getState}),
 * each anger is told as a percentage of the creature's unhappy threshold
 *
 * @param state 0 normal, 1 unhappy, 2 angry
 * @param anger the reasons at {@link #CLOSE_PERCENT} of the threshold or over, the biggest first
 */
record Satisfaction(int state, Map<String, Integer> anger) {

    /** From this share of the unhappy threshold on a reason is told */
    static final int CLOSE_PERCENT = 50;

    /** The names of the reasons, by their index in {@link CreatureMood} */
    private static final String[] REASONS = {"general", "hunger", "lair", "work", "pay", "other"};

    /**
     * @return the satisfaction of the creature, {@code null} if it is not one of the keeper's fighters or has no mood
     */
    static Satisfaction of(WorldSource w, EntityId id) {
        CreatureComponent creature = w.entityData().getComponent(id, CreatureComponent.class);
        CreatureMood mood = w.entityData().getComponent(id, CreatureMood.class);
        Creature type = creature == null ? null : w.level().getCreature(creature.creatureId);
        if (mood == null || type == null || creature.worker || w.ownerOf(id) != LevelWorld.KEEPER) {
            return null;
        }
        int threshold = CreatureMood.toRuntimeThreshold(type.getAttributes().getUnhappyThreshold());
        Map<String, Integer> percent = new LinkedHashMap<>();
        for (int reason = 0; reason < REASONS.length; reason++) {
            int value = (int) (mood.get(reason) * 100L / Math.max(1, threshold));
            if (value >= CLOSE_PERCENT) {
                percent.put(REASONS[reason], value);
            }
        }
        Map<String, Integer> sorted = new LinkedHashMap<>();
        percent.entrySet().stream().sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .forEach(entry -> sorted.put(entry.getKey(), entry.getValue()));
        return new Satisfaction(mood.getState(threshold), sorted);
    }

    String word() {
        return switch (state) {
            case 0 -> "normal";
            case 1 -> "unhappy";
            default -> "angry";
        };
    }

    /** Content, but on the way to being unhappy */
    boolean close() {
        return state == 0 && !anger.isEmpty();
    }

    boolean content() {
        return state == 0 && anger.isEmpty();
    }
}
