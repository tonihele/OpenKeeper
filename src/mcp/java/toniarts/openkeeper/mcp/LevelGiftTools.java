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

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureHunger;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.CreaturePay;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.ObjectsController;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.utils.Point;

/**
 * level_drop_gold and level_drop_chicken: the keeper's hand puts gold or a chicken on a creature or on the ground.
 * The rules and the clicks are in {@link toniarts.openkeeper.game.controller.KeeperActions}
 */
final class LevelGiftTools {

    private static final int MAX_CHICKENS = 16;

    private final Supplier<WorldSource> source;

    private LevelGiftTools(Supplier<WorldSource> source) {
        this.source = source;
    }

    static void register(ToolRegistry r) {
        r.tool("level_drop_gold", "Takes gold from the keeper's treasury into the hand and drops it, as a player does. On a creature "
                + "('id') it is its pay: any amount clears everything it is owed and its anger about pay, the default is its "
                + "pay. 'all': true pays every own creature that is owed or angry about pay, where it stands. On a tile ('x', "
                + "'y') it needs 'amount' and becomes a loose pile, on a Treasury or the Heart it is stored again. The drop rules "
                + "of the hand hold (own claimed land, not on water, lava or a door), they are checked before gold is taken. "
                + "For a creature returns paid [{id, type, tile, cost}], skipped [{id, why}] (only with 'all'), cost, gold (left) "
                + "and stillOwed [{id, unpaid}]; for a tile tile, amount, stored and gold",
                arguments(Map.of("amount", Map.of("type", "integer", "minimum", 1, "description", "Gold to take, default the creature's pay"),
                        "all", Map.of("type", "boolean", "description", "Pay every creature that is owed or angry about pay"))),
                List.of(), ToolRegistry.LEVEL, env -> new LevelGiftTools(env.source())::gold);
        r.tool("level_drop_chicken", "Takes a chicken out of an own Hatchery into the hand (or uses the one on top of the hand) and drops "
                + "it, as a player does. On a creature ('id', own or a prisoner you hold) it eats it; 'all': true gives one "
                + "chicken to every hungry one (a very hungry one needs more: wait, then call again). On a tile ('x', 'y', "
                + "'count') it is put down alive: it stays yours, hungry creatures of yours that can walk there fetch it, on the "
                + "cage of a Prison the prisoners eat it. The drop rules of the hand hold, they are checked before a chicken is "
                + "taken. For a creature returns fed [{id, type, tile}], skipped [{id, why}] (only with 'all') and chickens (left in "
                + "the Hatcheries); for a tile tile, dropped, stopped and chickens",
                arguments(Map.of("all", Map.of("type", "boolean", "description", "Feed every hungry creature"),
                        "count", Map.of("type", "integer", "minimum", 1, "maximum", MAX_CHICKENS, "description", "Chickens for a tile, default 1"))),
                List.of(), ToolRegistry.LEVEL, env -> new LevelGiftTools(env.source())::chicken);
    }

    private static Map<String, Object> arguments(Map<String, Object> more) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", Map.of("type", "integer", "minimum", 0, "description", "The entity id of a creature"));
        result.put("x", Map.of("type", "integer", "minimum", 0, "description", "Tile column, instead of a creature"));
        result.put("y", Map.of("type", "integer", "minimum", 0, "description", "Tile row"));
        result.putAll(more);
        return result;
    }

    private WorldSource acting() {
        WorldSource w = source.get();
        String refusal = w.refusal();
        if (refusal != null) {
            throw new ToolException(refusal);
        }
        return w;
    }

    /** The tile of the call, {@code null} for a call on creatures; a tool error unless exactly one of the three is given */
    private static Point target(WorldSource w, ToolArgs args) {
        boolean tile = args.has("x") || args.has("y");
        int given = (args.has("id") ? 1 : 0) + (args.has("all") && args.bool("all") ? 1 : 0) + (tile ? 1 : 0);
        if (given != 1) {
            throw new ToolException("give exactly one target: a creature ('id'), 'all': true, or a tile ('x' and 'y')");
        }
        return tile ? LevelReadTools.tile(w, args, "x", "y") : null;
    }

    private Object gold(ToolArgs args) {
        WorldSource w = acting();
        Point at = target(w, args);
        int amount = args.has("amount") ? (int) args.integer("amount", 1, Integer.MAX_VALUE) : 0;
        if (at != null) {
            int before = gold(w);
            int moved = amount != 0 ? amount : w.read(() -> heldGold(w));
            require(LevelActionTools.act(() -> w.dropGold(null, at, amount)));
            LevelActionTools.lookAt(w, at);
            int after = gold(w);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("tile", List.of(at.x, at.y));
            result.put("amount", moved);
            result.put("stored", Math.max(0, after - (before - amount)));
            result.put("gold", after);
            return result;
        }
        List<Object> paid = new ArrayList<>();
        List<Object> skipped = new ArrayList<>();
        int before = gold(w);
        for (EntityId id : targets(w, args, creature -> owed(w, creature))) {
            int pay = w.read(() -> {
                CreatureComponent creature = w.entityData().getComponent(id, CreatureComponent.class);
                return creature == null ? 0 : creature.pay;
            });
            int had = gold(w);
            // 1 for a creature that takes no pay, so that the refusal says that and not that the amount is missing
            String failure = LevelActionTools.act(() -> w.dropGold(id, null, amount != 0 ? amount : Math.max(1, pay)));
            if (failure != null) {
                skipped.add(refusal(args, id, failure));
                continue;
            }
            Map<String, Object> entry = entry(w, id);
            entry.put("cost", had - gold(w));
            paid.add(entry);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("paid", paid);
        if (args.has("all")) {
            result.put("skipped", skipped);
        }
        result.put("cost", before - gold(w));
        result.put("gold", gold(w));
        result.put("stillOwed", w.read(() -> stillOwed(w)));
        return result;
    }

    private Object chicken(ToolArgs args) {
        WorldSource w = acting();
        Point at = target(w, args);
        if (at == null && args.has("count")) {
            throw new ToolException("'count' is for a tile ('x' and 'y')");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        if (at != null) {
            int count = (int) args.integer("count", 1, MAX_CHICKENS, 1);
            int dropped = 0;
            String stopped = null;
            while (dropped < count && stopped == null) {
                stopped = LevelActionTools.act(() -> w.dropChicken(null, at));
                if (stopped == null) {
                    dropped++;
                } else if (dropped == 0) {
                    throw new ToolException(stopped);
                }
            }
            LevelActionTools.lookAt(w, at);
            result.put("tile", List.of(at.x, at.y));
            result.put("dropped", dropped);
            result.put("stopped", stopped);
        } else {
            List<Object> fed = new ArrayList<>();
            List<Object> skipped = new ArrayList<>();
            for (EntityId id : targets(w, args, creature -> hungry(w, creature))) {
                String failure = LevelActionTools.act(() -> w.dropChicken(id, null));
                if (failure != null) {
                    skipped.add(refusal(args, id, failure));
                    continue;
                }
                fed.add(entry(w, id));
            }
            result.put("fed", fed);
            if (args.has("all")) {
                result.put("skipped", skipped);
            }
        }
        result.put("chickens", w.read(() -> chickens(w)));
        return result;
    }

    /** The creature of 'id', or with 'all' every creature that {@code wanted} takes */
    private static List<EntityId> targets(WorldSource w, ToolArgs args, Predicate<EntityId> wanted) {
        if (args.has("id")) {
            EntityId id = new EntityId(args.integer("id", 0, Long.MAX_VALUE));
            if (!w.read(() -> w.entityData().getComponent(id, CreatureComponent.class) != null)) {
                throw new ToolException("no creature with id " + id.getId() + ", see level_creatures");
            }
            return List.of(id);
        }
        return w.read(() -> w.creatures().stream().filter(wanted).toList());
    }

    /** With one creature a refusal is a tool error, with 'all' it goes into the list */
    private static Object refusal(ToolArgs args, EntityId id, String why) {
        require(args.has("id") ? why : null);
        return Map.of("id", id.getId(), "why", why);
    }

    private static void require(String failure) {
        if (failure != null) {
            throw new ToolException(failure);
        }
    }

    private static boolean own(WorldSource w, EntityId id) {
        return w.ownerOf(id) == LevelWorld.KEEPER;
    }

    private static int unpaid(WorldSource w, EntityId id) {
        CreaturePay pay = w.entityData().getComponent(id, CreaturePay.class);
        return pay == null ? 0 : pay.unpaid;
    }

    private static boolean owed(WorldSource w, EntityId id) {
        CreatureComponent creature = w.entityData().getComponent(id, CreatureComponent.class);
        CreatureMood mood = w.entityData().getComponent(id, CreatureMood.class);
        return creature != null && creature.pay > 0 && own(w, id)
                && (unpaid(w, id) > 0 || mood != null && mood.get(CreatureMood.REASON_NO_PAY) > 0);
    }

    private static boolean hungry(WorldSource w, EntityId id) {
        CreatureComponent creature = w.entityData().getComponent(id, CreatureComponent.class);
        CreatureHunger hunger = w.entityData().getComponent(id, CreatureHunger.class);
        Owner owner = w.entityData().getComponent(id, Owner.class);
        return creature != null && creature.hungerFill > 0 && hunger != null && hunger.amountNeeded > 0
                && owner != null && (owner.ownerId == LevelWorld.KEEPER || owner.controlId == LevelWorld.KEEPER);
    }

    private static List<Object> stillOwed(WorldSource w) {
        List<Object> result = new ArrayList<>();
        for (EntityId id : w.creatures()) {
            if (own(w, id) && unpaid(w, id) > 0) {
                result.add(Map.of("id", id.getId(), "unpaid", unpaid(w, id)));
            }
        }
        return result;
    }

    private static Map<String, Object> entry(WorldSource w, EntityId id) {
        return w.read(() -> {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id", id.getId());
            CreatureComponent creature = w.entityData().getComponent(id, CreatureComponent.class);
            Creature type = creature == null ? null : w.level().getCreature(creature.creatureId);
            entry.put("type", type == null ? null : type.getName());
            Point tile = w.tileOf(id);
            entry.put("tile", tile == null ? null : List.of(tile.x, tile.y));
            return entry;
        });
    }

    private static int gold(WorldSource w) {
        return w.read(() -> w.game().getLevelInfo().getPlayer(LevelWorld.KEEPER).getGold());
    }

    private static int heldGold(WorldSource w) {
        EntityId top = w.game().getPlayerController(LevelWorld.KEEPER).getHandControl().peek();
        toniarts.openkeeper.game.component.Gold gold = top == null ? null
                : w.entityData().getComponent(top, toniarts.openkeeper.game.component.Gold.class);
        return gold == null ? 0 : gold.gold;
    }

    /** The chickens of the keeper's Hatcheries */
    private static int chickens(WorldSource w) {
        EntityData data = w.entityData();
        return (int) data.findEntities(null, ObjectComponent.class, Stored.class, Owner.class).stream()
                .filter(id -> data.getComponent(id, ObjectComponent.class).objectId == ObjectsController.OBJECT_CHICKEN_ID
                && data.getComponent(id, Owner.class).ownerId == LevelWorld.KEEPER)
                .count();
    }
}
