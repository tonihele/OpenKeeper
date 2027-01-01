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
package toniarts.openkeeper.game.controller.room;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.List;
import toniarts.openkeeper.game.component.TempleOfferings;
import toniarts.openkeeper.tools.convert.ConversionUtils;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.tools.convert.map.Variable.SacrificeType;

/**
 * The sacrifices made in one temple. Like in DK II, the temple remembers the
 * last three things sacrificed to it. After each sacrifice the recipes are
 * tried in the level's order, and a recipe matches when its items are the
 * latest sacrifices in the same order. A match starts the sacrifices over;
 * anything else is kept for a later recipe.
 */
public final class SacrificeHistory {

    public static final int MAX_ITEMS = 3;

    private final EntityData entityData;
    private final EntityId temple;

    /**
     * A matched recipe
     *
     * @param recipe the recipe
     * @param level the level a rewarded creature gets: the average level of the
     * sacrificed creatures
     */
    public record Match(Variable.Sacrifice recipe, int level) {

    }

    private record Offering(SacrificeType type, short id, int level) {

    }

    /**
     * The sacrifices of a temple, its entity has them
     *
     * @param entityData the entity data
     * @param temple the temple
     */
    public SacrificeHistory(EntityData entityData, EntityId temple) {
        this.entityData = entityData;
        this.temple = temple;
    }

    /**
     * Makes a sacrifice
     *
     * @param type what is sacrificed
     * @param id the creature, object or keeper spell ID
     * @param level the creature level, if a creature
     * @param recipes the level's sacrifice recipes, in their original order
     * @return the matched recipe, or {@code null} if none matched
     */
    public Match offer(SacrificeType type, short id, int level, List<Variable.Sacrifice> recipes) {
        List<Offering> offerings = getOfferings();
        if (offerings.size() == MAX_ITEMS) {
            offerings.removeFirst();
        }
        offerings.add(new Offering(type, id, level));

        for (Variable.Sacrifice recipe : recipes) {
            Match match = match(recipe, offerings);
            if (match != null) {
                entityData.removeComponent(temple, TempleOfferings.class);
                return match;
            }
        }
        setOfferings(offerings);

        return null;
    }

    /**
     * Get the number of sacrifices remembered
     *
     * @return the sacrifice count
     */
    public int size() {
        return getOfferings().size();
    }

    private List<Offering> getOfferings() {
        List<Offering> offerings = new ArrayList<>(MAX_ITEMS);
        TempleOfferings made = entityData.getComponent(temple, TempleOfferings.class);
        for (int i = 0; made != null && i < made.ids.length; i++) {
            offerings.add(new Offering(ConversionUtils.parseEnum(made.types[i], SacrificeType.class), made.ids[i], made.levels[i]));
        }
        return offerings;
    }

    private void setOfferings(List<Offering> offerings) {
        TempleOfferings made = new TempleOfferings(new int[offerings.size()], new short[offerings.size()], new int[offerings.size()]);
        for (int i = 0; i < offerings.size(); i++) {
            Offering offering = offerings.get(i);
            made.types[i] = offering.type().getValue();
            made.ids[i] = offering.id();
            made.levels[i] = offering.level();
        }
        entityData.setComponent(temple, made);
    }

    private static Match match(Variable.Sacrifice recipe, List<Offering> offerings) {
        List<Offering> items = getItems(recipe);
        if (items.isEmpty() || items.size() > offerings.size()) {
            return null;
        }

        int start = offerings.size() - items.size();
        int creatures = 0;
        int levels = 0;
        for (int i = 0; i < items.size(); i++) {
            Offering item = items.get(i);
            Offering offering = offerings.get(start + i);
            if (item.type() != offering.type() || item.id() != offering.id()) {
                return null;
            }
            if (offering.type() == SacrificeType.CREATURE) {
                creatures++;
                levels += offering.level();
            }
        }

        return new Match(recipe, creatures > 0 ? Math.max(1, levels / creatures) : 1);
    }

    private static List<Offering> getItems(Variable.Sacrifice recipe) {
        List<Offering> items = new ArrayList<>(MAX_ITEMS);
        addItem(items, recipe.getType1(), recipe.getId1());
        addItem(items, recipe.getType2(), recipe.getId2());
        addItem(items, recipe.getType3(), recipe.getId3());
        return items;
    }

    private static void addItem(List<Offering> items, SacrificeType type, short id) {
        if (type != null && type != SacrificeType.NONE) {
            items.add(new Offering(type, id, 0));
        }
    }

}
