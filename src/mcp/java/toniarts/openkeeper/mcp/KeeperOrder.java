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
import java.util.LinkedHashMap;
import java.util.Map;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Position;
import com.jme3.math.Vector2f;
import toniarts.openkeeper.game.controller.GameWorldController;
import toniarts.openkeeper.game.controller.KeeperActions;
import toniarts.openkeeper.game.controller.KeeperSpellCastValidator;
import toniarts.openkeeper.game.controller.LevelWorld;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.KeeperSpell;
import toniarts.openkeeper.utils.Point;

/**
 * A standing order of the keeper that works on the game side, one step each logic tick (see
 * {@link WorldSource#eachTick}), so that "cast, wait, cast again" needs no tool call per cast and blocks no thread.
 * <p>
 * The order runs on the thread of the game logic: a step reads the game directly and must not call
 * {@link WorldSource#read}. Every other thread reads or changes an order only inside {@link WorldSource#read}, which
 * holds the game loops. A cast goes to the same method the server calls for the click of a player, after the same
 * checks ({@link KeeperActions#castRefusal}), so it is paid, recharges and can be refused like any cast. An order
 * belongs to one game: when the level is left or a game is loaded, its ticks stop with that game.
 */
abstract class KeeperOrder {

    protected final WorldSource world;
    private final double started;
    private long ticks;
    private int casts;
    private int manaSpent;
    private String stopped;
    private double ended;
    /** Why nothing was cast on the last step, {@code null} if something was */
    protected String waiting;

    KeeperOrder(WorldSource world) {
        this.world = world;
        this.started = world.time();
    }

    /** Runs one step, returns whether the order goes on */
    final boolean tick() {
        if (done()) {
            return false;
        }
        ticks++;
        try {
            step();
        } catch (RuntimeException e) {
            finish("failed: " + e);
        }
        return !done();
    }

    /** One tick of work, {@link #finish} ends the order */
    protected abstract void step();

    /** What the order has done so far, for the answer of a tool. Read inside the source's read */
    abstract Map<String, Object> report();

    final boolean done() {
        return stopped != null;
    }

    /** Ends the order, the first reason counts */
    void finish(String why) {
        if (stopped == null) {
            stopped = why;
            ended = world.time();
            waiting = null;
        }
    }

    /** The steps so far */
    protected final long ticks() {
        return ticks;
    }

    protected final int casts() {
        return casts;
    }

    protected final int manaSpent() {
        return manaSpent;
    }

    /** The game seconds the order has been running */
    protected final double seconds() {
        return (done() ? ended : world.time()) - started;
    }

    /** The mana the keeper can spend now, as the cast checks it */
    protected final int freeMana() {
        Keeper keeper = keeper();
        return keeper.getMana() - keeper.getManaLoose();
    }

    private Keeper keeper() {
        return world.game().getLevelInfo().getPlayer(LevelWorld.KEEPER);
    }

    /** Whether a cast of this cost would leave less mana than the reserve */
    protected final boolean belowReserve(int cost, int reserve) {
        return freeMana() - cost < reserve;
    }

    /** The spell of the level if the keeper has it, else {@code null} */
    protected final KeeperSpell availableSpell(short id) {
        KeeperSpell spell = world.level().getKeeperSpellById(id);
        return spell != null && world.game().getPlayerController(LevelWorld.KEEPER).getSpellControl().isAvailable(spell) ? spell : null;
    }

    protected final int cost(KeeperSpell spell) {
        return KeeperActions.castCost(world, spell.getId());
    }

    protected final boolean recharged(KeeperSpell spell) {
        return KeeperSpellCastValidator.isRecharged(spell, world.entityData(), LevelWorld.KEEPER, world.game().getGameTimer().getGameTime());
    }

    protected final GameWorldController controller() {
        return (GameWorldController) world.game().getGameWorldController();
    }

    /**
     * Casts a spell on a creature, if the game allows it now
     *
     * @return why it was not cast, {@code null} if it was
     */
    protected final String cast(KeeperSpell spell, EntityId target) {
        if (world.inHand(target)) {
            return "it is in the hand";
        }
        Point tile = world.tileOf(target);
        Position position = world.entityData().getComponent(target, Position.class);
        if (tile == null || position == null) {
            return "it has no place on the map";
        }
        String refusal = KeeperActions.castRefusal(world, spell.getId(), spell.getName(), tile, target,
                s -> "the game's rules refuse it here (cast rule " + s.getCastRule() + ", target rule " + s.getTargetRule() + ")");
        if (refusal != null) {
            return refusal;
        }
        int cost = cost(spell);
        int before = keeper().getMana();
        controller().castKeeperSpell(spell.getId(), target, tile, new Vector2f(position.position.x, position.position.z), LevelWorld.KEEPER);
        if (cost > 0 && keeper().getMana() >= before) {
            return "the game did not take the cast";
        }
        casts++;
        manaSpent += cost;
        waiting = null;
        return null;
    }

    /** id, type and health of a creature, only the id if it is gone */
    protected final Map<String, Object> creature(EntityId id) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("id", id.getId());
        entry.put("type", typeName(id));
        Health health = health(id);
        if (health != null) {
            entry.put("health", health.health);
            entry.put("maxHealth", health.maxHealth);
        }
        return entry;
    }

    protected final Health health(EntityId id) {
        return world.entityData().getComponent(id, Health.class);
    }

    protected final Creature type(EntityId id) {
        CreatureComponent creature = world.entityData().getComponent(id, CreatureComponent.class);
        return creature == null ? null : world.level().getCreature(creature.creatureId);
    }

    protected final String typeName(EntityId id) {
        Creature type = type(id);
        return type == null ? "unknown" : type.getName();
    }

    /** The common part of a report */
    protected final Map<String, Object> progress() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("state", done() ? "done" : "running");
        if (done()) {
            result.put("stopped", stopped);
        } else if (waiting != null) {
            result.put("waiting", waiting);
        }
        result.put("casts", casts);
        result.put("manaSpent", manaSpent);
        result.put("mana", keeper().getMana());
        result.put("seconds", Math.round(seconds() * 100) / 100.0);
        return result;
    }
}
