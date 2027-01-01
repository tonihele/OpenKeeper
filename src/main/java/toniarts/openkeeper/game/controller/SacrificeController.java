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
package toniarts.openkeeper.game.controller;

import com.jme3.math.FastMath;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureExperience;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.room.SacrificeHistory;
import toniarts.openkeeper.game.controller.room.TempleController;
import toniarts.openkeeper.game.event.GameEvent.ThingFlag;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.tools.convert.map.Variable.SacrificeType;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Sacrifices creatures dropped into a Temple's pool. The creature is gone for
 * good, and when the latest sacrifices match one of the level's recipes the
 * temple's owner gets the recipe's reward, like in DK II:
 * <ul>
 * <li>a creature, at the average level of the sacrificed creatures</li>
 * <li>an object, such as a trap crate or a special</li>
 * <li>gold or mana</li>
 * </ul>
 * Rewards appear on a random floor tile of the temple, in the room's first
 * effect. The creature cries out as it goes, and the mentor tells the owner
 * the recipe's speech, or that the sacrifice completed nothing.
 */
public final class SacrificeController {

    private static final Logger logger = System.getLogger(SacrificeController.class.getName());

    /**
     * Which of the Temple's effects is the one of something dropped into the
     * pool, the bubbles
     */
    private static final int POOL_EFFECT = 4;

    private final EntityData entityData;
    private final List<Variable.Sacrifice> recipes;
    private final ICreaturesController creaturesController;
    private final IObjectsController objectsController;
    private final IGameWorldController gameWorldController;
    private final Map<Short, IPlayerController> playerControllers;
    private final GameEventService gameEventService;

    public SacrificeController(EntityData entityData, List<Variable.Sacrifice> recipes,
            ICreaturesController creaturesController, IObjectsController objectsController,
            IGameWorldController gameWorldController, Map<Short, IPlayerController> playerControllers,
            GameEventService gameEventService) {
        this.entityData = entityData;
        this.recipes = recipes;
        this.creaturesController = creaturesController;
        this.objectsController = objectsController;
        this.gameWorldController = gameWorldController;
        this.playerControllers = playerControllers;
        this.gameEventService = gameEventService;
    }

    /**
     * A creature dropped into a temple's pool goes under. Like in DK II
     * (0x4F1940), the temple's bubbles rise where it went in and the creature
     * cries out
     *
     * @param creature the sinking creature
     */
    public void sink(EntityId creature) {
        Vector3f position = entityData.getComponent(creature, Position.class).position.clone().setY(WorldUtils.FLOOR_HEIGHT);
        TempleController temple = getPool(position);
        if (temple != null) {
            List<Integer> effects = temple.getRoomInstance().getRoom().getEffects();
            if (effects.size() > POOL_EFFECT && effects.get(POOL_EFFECT) != 0) {
                gameEventService.emitEffect(effects.get(POOL_EFFECT), position, 0);
            }
            gameEventService.emit(GameEventType.CREATURE_SACRIFICED, creature, position);
        }
    }

    /**
     * Sacrifices a creature that reached the bottom of a temple's pool
     *
     * @param creature the creature
     * @return false if there is no pool where the creature is, it is not
     * sacrificed then
     */
    public boolean sacrificeCreature(EntityId creature) {
        TempleController temple = getPool(entityData.getComponent(creature, Position.class).position);
        if (temple != null) {
            sacrificeCreature(temple, creature);
        }
        return temple != null;
    }

    private TempleController getPool(Vector3f position) {
        Point tile = WorldUtils.vectorToPoint(position);
        return gameWorldController.getMapController().getRoomControllerByCoordinates(tile) instanceof TempleController temple
                && temple.isSacrificePool(tile) ? temple : null;
    }

    /**
     * Sacrifices a creature in a temple
     *
     * @param temple the temple
     * @param creature the creature dropped into the pool
     * @return the matched recipe, or {@code null} if the sacrifice didn't
     * complete any
     */
    public SacrificeHistory.Match sacrificeCreature(TempleController temple, EntityId creature) {
        CreatureComponent creatureComponent = entityData.getComponent(creature, CreatureComponent.class);
        CreatureExperience experience = entityData.getComponent(creature, CreatureExperience.class);
        int level = experience != null ? experience.level : 1;

        // It cried out when it went under. DK II calls for the cry here again (0x472930), but a sound that still
        // plays on the creature isn't started again (0x608C20)
        creaturesController.createController(creature).remove();

        SacrificeHistory.Match match = temple.getSacrificeHistory().offer(SacrificeType.CREATURE, creatureComponent.creatureId, level, recipes);
        int speechId = 1; // The mentor's reply to a sacrifice that completed nothing
        if (match != null) {
            reward(temple, match);
            speechId = match.recipe().getSpeechId();
        }
        if (speechId != 0) {
            gameEventService.emitToPlayer(GameEventType.SACRIFICE_SPEECH, speechId, temple.getOwnerId());
        }

        return match;
    }

    private void reward(TempleController temple, SacrificeHistory.Match match) {
        short ownerId = temple.getOwnerId();
        int value = match.recipe().getRewardValue();
        Point p = getRewardLocation(temple);
        switch (match.recipe().getRewardType()) {
            case CREATURE -> {
                creaturesController.spawnCreature((short) value, ownerId, match.level(),
                        WorldUtils.pointToVector2f(p), ICreaturesController.SpawnType.PLACE);
            }
            case OBJECT -> {
                objectsController.loadObject((short) value, ownerId, p.x, p.y);
            }
            case GOLD -> {
                gameWorldController.addGold(ownerId, value);
            }
            case MANA -> {
                IPlayerController playerController = playerControllers.get(ownerId);
                if (playerController != null && playerController.getManaControl() != null) {
                    playerController.getManaControl().addMana(value);
                }
            }
            default -> {

                // The original has no reward for these either
                logger.log(Level.DEBUG, "No sacrifice reward for {0}", match.recipe());
            }
        }
        gameEventService.emit(GameEventType.SACRIFICE_REWARD, ThingFlag.ROOM, temple.getRoomInstance().getRoom().getRoomId(), p);
    }

    private static Point getRewardLocation(TempleController temple) {
        List<Point> floor = new ArrayList<>(temple.getRoomInstance().getCoordinates());
        floor.removeIf(temple::isSacrificePool);
        return floor.get(FastMath.rand.nextInt(floor.size()));
    }

}
