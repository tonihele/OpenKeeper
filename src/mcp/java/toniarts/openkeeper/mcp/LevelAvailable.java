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
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.Crate;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.component.TrapViewState;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.KeeperActions;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.controller.TrapPlacementValidator;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.data.ResearchableType;
import toniarts.openkeeper.tools.convert.map.Door;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.Shot;
import toniarts.openkeeper.tools.convert.map.Trap;

/**
 * level_available: what the keeper can build and cast now, as the build and spell tabs of a player offer it. A type
 * that is locked or still to be researched is not named, a player sees only an unknown icon or nothing for it.
 */
final class LevelAvailable {

    /** The one shot Horned Reaper, the spell tab of a player leaves it out */
    private static final short ONE_SHOT_REAPER_SPELL_ID = 14;

    private final Supplier<WorldSource> source;

    private LevelAvailable(Supplier<WorldSource> source) {
        this.source = source;
    }

    static void register(ToolRegistry r) {
        r.tool("level_available", "What can I build or cast now? As the build menu of a player: only what you have, locked "
                + "and unresearched types are not named. It changes during the level (level script, research, a captured room), "
                + "so ask again after a speech, a new objective or finished research. Returns gold, mana, workshop (you have a "
                + "Workshop), rooms [{name, goldPerTile, tiles (your gold pays for that many)}], doors and traps [{name, gold "
                + "(paid when the blueprint is placed), affordable, stock (finished crates no blueprint waits for; with 0 your "
                + "Workshop must make it first)}] (a trap can only be placed with a Workshop) and spells [{name, mana (of one "
                + "cast), affordable, damage or damagePerTick or healing (only if it hurts or heals creatures, at your level "
                + "of the spell)}]. Changes nothing", Map.of(), List.of(), ToolRegistry.LEVEL_READ,
                env -> args -> new LevelAvailable(env.source()).answer());
    }

    private Object answer() {
        WorldSource w = source.get();
        return w.read(() -> {
            IPlayerController player = w.game().getPlayerController(LevelWorld.KEEPER);
            Keeper keeper = w.game().getLevelInfo().getPlayer(LevelWorld.KEEPER);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("gold", keeper.getGold());
            result.put("mana", keeper.getMana());
            result.put("workshop", player.getRoomControl()
                    .getTypeCount(w.level().getRoomById(TrapPlacementValidator.WORKSHOP_ROOM_ID)) > 0);
            result.put("rooms", rooms(w, keeper));
            result.put("doors", doors(w, player, keeper));
            result.put("traps", traps(w, player, keeper));
            result.put("spells", spells(w, player, keeper));
            return result;
        });
    }

    private static List<Object> rooms(WorldSource w, Keeper keeper) {
        List<Object> result = new ArrayList<>();
        for (Room room : KeeperActions.availableRooms(w)) {
            Map<String, Object> entry = named(room.getName());
            entry.put("goldPerTile", room.getCost());
            if (room.getCost() > 0) {
                entry.put("tiles", keeper.getGold() / room.getCost());
            }
            result.add(entry);
        }
        return result;
    }

    private static List<Object> doors(WorldSource w, IPlayerController player, Keeper keeper) {
        List<Object> result = new ArrayList<>();
        for (Door door : player.getDoorControl().getTypesAvailable()) {
            if (player.getDoorControl().getTypes().get(door).isDiscovered()) {
                result.add(placeable(door.getName(), door.getGoldCost(), keeper,
                        stock(w, ResearchableType.DOOR, door.getDoorId())));
            }
        }
        return result;
    }

    private static List<Object> traps(WorldSource w, IPlayerController player, Keeper keeper) {
        List<Object> result = new ArrayList<>();
        for (Trap trap : player.getTrapControl().getTypesAvailable()) {
            // The traps that only doors fire are not built on their own, the build tab leaves them out
            if (player.getTrapControl().getTypes().get(trap).isDiscovered() && !trap.getFlags().contains(Trap.TrapFlag.DOOR_TRAP)) {
                result.add(placeable(trap.getName(), trap.getGoldCost(), keeper,
                        stock(w, ResearchableType.TRAP, trap.getTrapId())));
            }
        }
        return result;
    }

    private static List<Object> spells(WorldSource w, IPlayerController player, Keeper keeper) {
        List<Object> result = new ArrayList<>();
        for (KeeperSpell spell : player.getSpellControl().getTypesAvailable()) {
            if (player.getSpellControl().isAvailable(spell) && spell.getKeeperSpellId() != ONE_SHOT_REAPER_SPELL_ID) {
                int cost = KeeperActions.castCost(w, spell.getKeeperSpellId());
                Map<String, Object> entry = named(spell.getName());
                entry.put("mana", cost);
                // As the cast checks it, see KeeperActions.castRefusal
                entry.put("affordable", cost <= keeper.getMana() - keeper.getManaLoose());
                effect(w, player, spell, entry);
                result.add(entry);
            }
        }
        return result;
    }

    /**
     * The damage or healing of a spell, at the keeper's level of it: the first value of the shot, as the cast passes it
     * on (GameWorldController.castKeeperSpell). Only the kinds of shot that hurt or heal creatures: Thunderbolt, Inferno
     * (per game tick in the fire) and Heal. Tremor hurts walls only.
     */
    private static void effect(WorldSource w, IPlayerController player, KeeperSpell spell, Map<String, Object> entry) {
        boolean upgraded = player.getSpellControl().getTypes().get(spell).isUpgraded();
        int value = upgraded ? spell.getBonusShotData1() : spell.getShotData1();
        Shot shot = w.level().getShotById(spell.getShotTypeId());
        if (upgraded && w.level().getShotById(spell.getBonusShotTypeId()) != null) {
            shot = w.level().getShotById(spell.getBonusShotTypeId());
        }
        if (shot == null || value <= 0) {
            return;
        }
        switch (shot.getProcessType()) {
            case LIGHTNING -> entry.put("damage", value);
            case INFERNO -> entry.put("damagePerTick", value);
            case MODIFY_HEALTH -> entry.put("healing", value);
            default -> {
                // Neither hurts nor heals a creature
            }
        }
    }

    private static Map<String, Object> named(String name) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("name", name);
        return entry;
    }

    private static Map<String, Object> placeable(String name, int cost, Keeper keeper, int stock) {
        Map<String, Object> entry = named(name);
        entry.put("gold", cost);
        entry.put("affordable", cost <= keeper.getGold());
        entry.put("stock", stock);
        return entry;
    }

    /**
     * The keeper's crates of a door or trap that no blueprint of that type waits for: the next blueprint takes one of
     * them, the Workshop manufactures only for blueprints without a crate (ManufactureOrders)
     */
    private static int stock(WorldSource w, ResearchableType type, short typeId) {
        EntityData data = w.entityData();
        int crates = 0;
        for (EntityId id : data.findEntities(null, Crate.class, Owner.class)) {
            Crate crate = data.getComponent(id, Crate.class);
            if (crate.type == type && crate.typeId == typeId && isOwn(data, id)) {
                crates++;
            }
        }
        if (type == ResearchableType.DOOR) {
            for (EntityId id : data.findEntities(null, DoorComponent.class, Owner.class)) {
                DoorComponent door = data.getComponent(id, DoorComponent.class);
                if (door.blueprint && door.doorId == typeId && isOwn(data, id)) {
                    crates--;
                }
            }
        } else {
            for (EntityId id : data.findEntities(null, TrapComponent.class, TrapViewState.class, Owner.class)) {
                if (data.getComponent(id, TrapViewState.class).blueprint
                        && data.getComponent(id, TrapComponent.class).trapId == typeId && isOwn(data, id)) {
                    crates--;
                }
            }
        }
        return Math.max(0, crates);
    }

    private static boolean isOwn(EntityData data, EntityId id) {
        return data.getComponent(id, Owner.class).ownerId == LevelWorld.KEEPER;
    }
}
