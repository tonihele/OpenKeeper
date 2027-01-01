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
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.KeeperActions;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.ObjectsController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.utils.Point;

/**
 * level_boxes and level_open_box: the mystery boxes ("specials"). Only boxes on tiles the keeper sees exist for both
 * tools, whatever the fog switch says: a player sees the box and reads its tooltip, never one in the dark.
 */
final class LevelBoxTools {

    private static final String UNSEEN_NOTE = "Only boxes on tiles you can see are listed, there may be others out of sight";

    private final Supplier<WorldSource> source;

    LevelBoxTools(Supplier<WorldSource> source) {
        this.source = source;
    }

    static void register(ToolRegistry r) {
        r.tool("level_boxes", "The mystery boxes (specials) you can see, those in your hand too: a player reads the effect in "
                + "the tooltip. Returns boxes [{id, kind, effect, tile [x, y] (null in the hand), usable (level_open_box works "
                + "now), why (if not usable)}] and a note. " + UNSEEN_NOTE + ". It changes nothing",
                Map.of(), List.of(), ToolRegistry.LEVEL_READ, env -> new LevelBoxTools(env.source())::boxes);
    }

    static void registerOpen(ToolRegistry r) {
        r.tool("level_open_box", "Opens a mystery box, as the player's click does: its tile must be your own claimed land, the "
                + "effect works at once and the box is gone. Kill Creatures and Transfer Creature are used on a creature: give "
                + "'target', the box is picked up and dropped on that creature (an enemy or neutral one for Kill Creatures, one "
                + "of yours for Transfer Creature); it must stand on a tile the hand can drop the box on. Ids from level_boxes. "
                + "Returns opened (the kind), effect, tile and target",
                Map.of("id", Map.of("type", "integer", "minimum", 0, "description", "The box, from level_boxes"),
                        "target", Map.of("type", "integer", "minimum", 0,
                                "description", "Kill Creatures and Transfer Creature only: the creature to use it on")),
                List.of("id"), ToolRegistry.LEVEL, env -> new LevelBoxTools(env.source())::open);
    }

    /** What a box is called and does, in short */
    private record Kind(String name, String effect) {
    }

    private static Kind kind(WorldSource w, short objectId) {
        return switch (objectId) {
            case ObjectsController.OBJECT_SPECIAL_INCREASE_LEVEL_ID ->
                new Kind("Increase Level", "all your creatures gain a level and are healed");
            case ObjectsController.OBJECT_SPECIAL_REVEAL_MAP_ID ->
                new Kind("Reveal Map", "removes the fog of war");
            case ObjectsController.OBJECT_SPECIAL_MAKE_SAFE_ID ->
                new Kind("Make Safe", "reinforces the walls around your land and repairs your own");
            case ObjectsController.OBJECT_SPECIAL_DESTROY_WALLS_ID ->
                new Kind("Destroy Walls", "turns the reinforced walls of the other players into plain rock");
            case ObjectsController.OBJECT_SPECIAL_INCREASE_GOLD_ID ->
                new Kind("Increase Gold", "gives you gold, what the Treasury can't hold lies on the floor");
            case ObjectsController.OBJECT_SPECIAL_MANA_BOOST_ID ->
                new Kind("Mana Boost", "gives you mana");
            case ObjectsController.OBJECT_SPECIAL_STUN_IMPS_ID ->
                new Kind("Stun Imps", "the imps of the other players stand still for a while");
            case ObjectsController.OBJECT_SPECIAL_RECEIVE_IMPS_ID ->
                new Kind("Receive Imps", "gives you imps at your Dungeon Heart");
            case ObjectsController.OBJECT_SPECIAL_MAKE_HAPPY_ID ->
                new Kind("Make Happy", "all your creatures stop being angry");
            case ObjectsController.OBJECT_SPECIAL_MAKE_UNHAPPY_ID ->
                new Kind("Make Unhappy", "the creatures of the other players get angry for a while");
            case ObjectsController.OBJECT_SPECIAL_KILL_CREATURES_ID ->
                new Kind("Kill Creatures", "kills the enemy creature it is dropped on");
            case ObjectsController.OBJECT_SPECIAL_HEAL_ALL_ID ->
                new Kind("Heal All", "heals all your creatures, also the unconscious ones");
            case ObjectsController.OBJECT_SPECIAL_LOCATE_HIDDEN_LAND_ID ->
                new Kind("Locate Hidden Land", "finds the hidden land of the campaign");
            case ObjectsController.OBJECT_SPECIAL_TRANSFER_CREATURE_ID ->
                new Kind("Transfer Creature", "removes your creature it is dropped on from this level; "
                        + "if you win a campaign level, it starts the next one at your heart, else it is lost");
            default ->
                new Kind(w.level().getObject(objectId).getName(), "unknown effect");
        };
    }

    /** A box the keeper knows of: on a tile it sees, or in its hand ({@code tile} null) */
    private record Box(EntityId id, short objectId, Point tile) {
    }

    /** To be read inside {@link WorldSource#read} */
    private static List<Box> known(WorldSource w, Predicate<Point> seen) {
        EntityData data = w.entityData();
        List<EntityId> objects = new ArrayList<>(data.findEntities(null, ObjectComponent.class));
        objects.sort(Comparator.comparingLong(EntityId::getId));
        List<Box> result = new ArrayList<>();
        for (EntityId id : objects) {
            ObjectComponent object = data.getComponent(id, ObjectComponent.class);
            if (object.objectType != ObjectType.SPECIAL) {
                continue;
            }
            if (data.getComponent(id, InHand.class) != null) {
                if (inOwnHand(w, id)) {
                    result.add(new Box(id, object.objectId, null));
                }
            } else if (data.getComponent(id, Position.class) != null && seen.test(w.tileOf(id))) {
                result.add(new Box(id, object.objectId, w.tileOf(id)));
            }
        }
        return result;
    }

    private static boolean inOwnHand(WorldSource w, EntityId id) {
        var hand = w.game().getPlayerController(LevelWorld.KEEPER).getHandControl();
        for (int i = 0; i < hand.getCount(); i++) {
            if (id.equals(hand.peek(i))) {
                return true;
            }
        }
        return false;
    }

    Object boxes(ToolArgs args) {
        WorldSource w = source.get();
        Predicate<Point> seen = LevelLooseGoldTools.sight(w);
        return w.read(() -> {
            List<Object> boxes = new ArrayList<>();
            for (Box box : known(w, seen)) {
                Kind kind = kind(w, box.objectId());
                String why = KeeperActions.boxRefusal(w, box.id());
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("id", box.id().getId());
                entry.put("kind", kind.name());
                entry.put("effect", kind.effect());
                entry.put("tile", box.tile() == null ? null : List.of(box.tile().x, box.tile().y));
                entry.put("usable", why == null);
                if (why != null) {
                    entry.put("why", why);
                } else if (KeeperActions.isHandBox(box.objectId())) {
                    entry.put("needsTarget", true);
                }
                boxes.add(entry);
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("boxes", boxes);
            result.put("note", UNSEEN_NOTE);
            return result;
        });
    }

    Object open(ToolArgs args) {
        WorldSource w = source.get();
        if (w.refusal() != null) {
            throw new ToolException(w.refusal());
        }
        EntityId id = new EntityId(args.integer("id", 0, Long.MAX_VALUE));
        EntityId target = args.has("target") ? new EntityId(args.integer("target", 0, Long.MAX_VALUE)) : null;
        Predicate<Point> seen = LevelLooseGoldTools.sight(w);
        // One answer for no such box and a box in the dark, a hidden box is not given away
        Box box = w.read(() -> known(w, seen).stream().filter(b -> b.id().equals(id)).findFirst().orElse(null));
        if (box == null) {
            throw new ToolException("no box with id " + id.getId() + " that you can see, see level_boxes");
        }
        Kind kind = w.read(() -> kind(w, box.objectId()));
        boolean handBox = KeeperActions.isHandBox(box.objectId());
        if (!handBox && target != null) {
            throw new ToolException(kind.name() + " works at once, call without 'target'");
        }
        String refusal = w.read(() -> KeeperActions.boxRefusal(w, id));
        if (refusal != null) {
            throw new ToolException(refusal);
        }
        if (handBox && target == null) {
            throw new ToolException(kind.name() + " is used on a creature: call level_open_box with id " + id.getId()
                    + " and 'target', the id of " + (box.objectId() == ObjectsController.OBJECT_SPECIAL_KILL_CREATURES_ID
                    ? "an enemy creature" : "one of your creatures") + " (level_creatures)");
        }
        Point targetTile = target == null ? null : w.read(() -> w.tileOf(target));
        if (target != null && (targetTile == null || !seen.test(targetTile))) {
            throw new ToolException("no creature with id " + target.getId() + " that you can see, see level_creatures");
        }

        String failure = LevelActionTools.act(() -> handBox ? w.useBox(id, target) : w.openBox(id));
        if (failure != null) {
            throw new ToolException(failure);
        }
        Point tile = handBox ? targetTile : box.tile();
        LevelActionTools.lookAt(w, tile);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("opened", kind.name());
        result.put("effect", kind.effect());
        result.put("tile", List.of(tile.x, tile.y));
        if (target != null) {
            result.put("target", target.getId());
        }
        return result;
    }
}
