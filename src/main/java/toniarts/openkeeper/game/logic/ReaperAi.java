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
package toniarts.openkeeper.game.logic;

import com.badlogic.gdx.ai.fsm.StateMachine;
import com.badlogic.gdx.ai.pfa.GraphPath;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.filter.FieldFilter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.ChickenAi;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureMeleeAttack;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.Damage;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.DoorViewState;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.PortalGem;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.ReaperStamp;
import toniarts.openkeeper.game.component.SummonedReaper;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IDoorsController;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.ObjectsController;
import toniarts.openkeeper.game.controller.chicken.ChickenState;
import toniarts.openkeeper.game.controller.creature.CreatureController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.creature.DungeonHeartTarget;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEvent.ThingFlag;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.navigation.steering.SteeringUtils;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * What a summoned Horned Reaper does, as in DK II. Whenever he is free he
 * decides again. One time in three he roams about, checking for a nearby
 * chicken to stamp on half of those times. Otherwise he goes for the
 * nearest enemy creature he can reach. With no such creature he attacks the
 * nearest enemy Dungeon Heart he can get to, and with no heart either he has
 * nothing left to do and leaves (DKII.EXE 0x4748E0, the search at 0x45E1B0).
 * He has no needs, so he never looks for a lair, food or work. Sent for the
 * Portal Gem, he walks to it and picks it up, and that is the end of his job.
 * On that walk he destroys the traps, unlocks his keeper's doors and picks the
 * locks of the other keepers' doors on his tile and the four next to it
 * (0x474F80).
 */
final class ReaperAi implements SummonedReaperSystem.ReaperDecisions {

    private static final int WANDER_CHANCE = 3;
    private static final int[][] DIRECTIONS = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};

    private final EntityData entityData;
    private final Map<Short, Keeper> keepers;
    private final ICreaturesController creaturesController;
    private final IDoorsController doorsController;
    private final INavigationService navigationService;
    private final IEntityPositionLookup entityPositionLookup;
    private final IGameTimer gameTimer;
    private final GameEventService gameEventService;
    private final Random random;

    ReaperAi(EntityData entityData, Map<Short, Keeper> keepers, ICreaturesController creaturesController,
            IDoorsController doorsController, INavigationService navigationService, IEntityPositionLookup entityPositionLookup,
            IGameTimer gameTimer, GameEventService gameEventService, Random random) {
        this.entityData = entityData;
        this.keepers = keepers;
        this.creaturesController = creaturesController;
        this.doorsController = doorsController;
        this.navigationService = navigationService;
        this.entityPositionLookup = entityPositionLookup;
        this.gameTimer = gameTimer;
        this.gameEventService = gameEventService;
        this.random = random;
    }

    @Override
    public boolean think(EntityId reaper, short ownerId) {
        Keeper keeper = keepers.get(ownerId);
        ICreatureController reaperController = creaturesController.createController(reaper);
        ReaperStamp stamp = entityData.getComponent(reaper, ReaperStamp.class);
        if (stamp != null) {
            if (continueStamp(reaper, reaperController, stamp)) {
                return true;
            }
            entityData.removeComponent(reaper, ReaperStamp.class);
        }
        if (keeper == null || isBusy(reaper, reaperController, keeper)) {
            return true;
        }

        StateMachine<ICreatureController, CreatureState> stateMachine = reaperController.getStateMachine();
        if (random.nextInt(WANDER_CHANCE) == 0) {
            stateMachine.changeState(CreatureState.WANDER);
            if (random.nextInt(2) == 0 || !approachChicken(reaper, reaperController)) {
                reaperController.navigateToRandomPoint();
            }
            return true;
        }

        EntityId target = findNearestEnemy(reaper, reaperController, keeper);
        if (target != null) {
            entityData.setComponent(reaper, new AttackTarget(target));
            stateMachine.changeState(CreatureState.FIGHT);
            return true;
        }

        return attackNearestEnemyHeart(reaper, reaperController, keeper);
    }

    private boolean approachChicken(EntityId reaper, ICreatureController controller) {
        Point from = WorldUtils.vectorToPoint(entityData.getComponent(reaper, Position.class).position);
        Point tile = from;
        // DKII 0x453840 spirals clockwise, taking 1, 1, 2, 2, ... 7, 7 steps.
        for (int leg = 0; leg < 14; leg++) {
            int[] direction = DIRECTIONS[leg % DIRECTIONS.length];
            for (int step = 0; step <= leg / 2; step++) {
                tile = new Point(tile.x + direction[0], tile.y + direction[1]);
                for (EntityId chicken : entityPositionLookup.getEntitiesInLocation(tile)) {
                    if (!isChickenAt(chicken, tile) || entityData.findEntity(
                            new FieldFilter<>(ReaperStamp.class, "chicken", chicken), ReaperStamp.class) != null) {
                        continue;
                    }
                    GraphPath<IMapTileInformation> path = navigationService.findPath(from, tile, controller);
                    if (path == null || controller.getCreature().getAnimation(Creature.AnimationType.STAMP_ON_CHICKEN) == null) {
                        return false;
                    }
                    entityData.removeComponent(chicken, Navigation.class);
                    entityData.setComponent(chicken, new ChickenAi(gameTimer.getGameTime(), ChickenState.PECKING));
                    entityData.setComponent(reaper, new ReaperStamp(chicken, tile, 0));
                    entityData.setComponent(reaper, new Navigation(tile, null, SteeringUtils.pathToList(path)));
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isChickenAt(EntityId id, Point tile) {
        ObjectComponent object = entityData.getComponent(id, ObjectComponent.class);
        Position position = entityData.getComponent(id, Position.class);
        return object != null && object.objectId == ObjectsController.OBJECT_CHICKEN_ID
                && position != null && tile.equals(WorldUtils.vectorToPoint(position.position))
                && entityData.getComponent(id, InHand.class) == null;
    }

    private boolean continueStamp(EntityId reaper, ICreatureController controller, ReaperStamp stamp) {
        if (controller.getStateMachine().getCurrentState() != CreatureState.WANDER) {
            return false;
        }
        double now = gameTimer.getGameTime();
        if (stamp.isStamping()) {
            return now < stamp.endTime;
        }
        Navigation navigation = entityData.getComponent(reaper, Navigation.class);
        if (!isChickenAt(stamp.chicken, stamp.tile)) {
            if (navigation != null && stamp.tile.equals(navigation.target)) {
                entityData.removeComponent(reaper, Navigation.class);
            }
            return false;
        }
        if (navigation != null) {
            return stamp.tile.equals(navigation.target);
        }
        if (!stamp.tile.equals(WorldUtils.vectorToPoint(entityData.getComponent(reaper, Position.class).position))) {
            return false;
        }

        // Snapshot both sound categories before removing the chicken (DKII 0x474B6D).
        Creature creature = controller.getCreature();
        Position chicken = entityData.getComponent(stamp.chicken, Position.class);
        gameEventService.emitAt(GameEventType.REAPER_STAMPED_CHICKEN, ThingFlag.CREATURE,
                creature.getCreatureId(), stamp.chicken, chicken.position);
        entityPositionLookup.getEntityController(stamp.chicken).remove();
        double duration = CreatureController.getAnimationTime(creature, Creature.AnimationType.STAMP_ON_CHICKEN);
        entityData.setComponent(reaper, new ReaperStamp(stamp.chicken, stamp.tile, now + duration));
        return true;
    }

    @Override
    public void fetchPortalGem(EntityId reaper, EntityId gem) {
        Position gemPosition = entityData.getComponent(gem, Position.class);
        if (gemPosition == null || entityData.getComponent(reaper, PortalGem.class) != null) {
            return;
        }

        Point from = WorldUtils.vectorToPoint(entityData.getComponent(reaper, Position.class).position);
        Point gemTile = WorldUtils.vectorToPoint(gemPosition.position);
        ICreatureController reaperController = creaturesController.createController(reaper);
        if (from.equals(gemTile)) {
            pickUpPortalGem(reaper, reaperController, gem);
            return;
        }

        clearTheWay(reaper, from);

        // Keep him on his way, whatever else he might think of
        Navigation navigation = entityData.getComponent(reaper, Navigation.class);
        if (navigation != null && gemTile.equals(navigation.target)) {
            return;
        }
        GraphPath<IMapTileInformation> path = navigationService.findPath(from, gemTile, reaperController);
        if (path != null) {
            reaperController.getStateMachine().changeState(CreatureState.WANDER);
            entityData.setComponent(reaper, new Navigation(gemTile, null, SteeringUtils.pathToList(path)));
        }
    }

    /**
     * On each tick of his walk to the gem the Reaper clears his tile and the
     * four next to it, like DK II's state for that walk (0x474F80): a built
     * trap is destroyed, whoever owns it, a locked door of his own keeper is
     * unlocked, and the lock of another keeper's door is picked, so it stays
     * open for a while (0x4A6DF0). A blueprint is left alone.
     */
    private void clearTheWay(EntityId reaper, Point from) {
        short ownerId = entityData.getComponent(reaper, Owner.class).ownerId;
        for (Point tile : new Point[]{from, new Point(from.x - 1, from.y), new Point(from.x + 1, from.y),
            new Point(from.x, from.y - 1), new Point(from.x, from.y + 1)}) {
            for (EntityId entityId : entityPositionLookup.getEntitiesInLocation(tile)) {
                Health health = entityData.getComponent(entityId, Health.class);
                if (entityData.getComponent(entityId, TrapComponent.class) != null && health != null) {

                    // Once is enough, the trap goes when the damage is dealt
                    if (entityData.getComponent(entityId, Damage.class) == null) {
                        entityData.setComponent(entityId, new Damage(health.health));
                    }
                    continue;
                }
                DoorComponent door = entityData.getComponent(entityId, DoorComponent.class);
                if (door == null || door.blueprint) {
                    continue;
                }
                if (entityData.getComponent(entityId, Owner.class).ownerId != ownerId) {
                    doorsController.pickDoor(entityId);
                } else if (door.locked) {
                    entityData.setComponent(entityId, new DoorComponent(door.doorId, false, false));
                    DoorViewState viewState = entityData.getComponent(entityId, DoorViewState.class);
                    if (viewState != null) {
                        entityData.setComponent(entityId, new DoorViewState(viewState.doorId, false, viewState.blueprint, viewState.open));
                    }
                }
            }
        }
    }

    /**
     * The gem is gone from the floor, the Reaper holds it and stands still
     */
    private void pickUpPortalGem(EntityId reaper, ICreatureController reaperController, EntityId gem) {
        entityData.removeEntity(gem);
        entityData.setComponent(reaper, new PortalGem());
        reaperController.unassingCurrentTask();
        entityData.removeComponent(reaper, AttackTarget.class);
        entityData.removeComponent(reaper, CreatureAi.class);
        entityData.removeComponent(reaper, Navigation.class);
    }

    /**
     * He finishes what he is doing before he decides again
     */
    private boolean isBusy(EntityId reaper, ICreatureController reaperController, Keeper keeper) {
        CreatureState state = reaperController.getStateMachine().getCurrentState();
        if (state == null) {
            return true;
        }
        return switch (state) {
            case IDLE, WORK, FOLLOW, FLEE, SLEEPING, RECUPERATING, EATING ->
                false;
            case WANDER ->
                !reaperController.isStopped();
            case FIGHT -> {
                AttackTarget attackTarget = entityData.getComponent(reaper, AttackTarget.class);
                yield attackTarget != null && isEnemyToAttack(reaper, attackTarget.entityId, keeper);
            }
            default ->
                true;
        };
    }

    private EntityId findNearestEnemy(EntityId reaper, ICreatureController reaperController, Keeper keeper) {
        Vector3f reaperPosition = entityData.getComponent(reaper, Position.class).position;
        List<EntityId> enemies = new ArrayList<>();
        for (EntityId entityId : entityData.findEntities(null, CreatureComponent.class, Owner.class, Position.class, Health.class)) {
            if (isEnemyToAttack(reaper, entityId, keeper)) {
                enemies.add(entityId);
            }
        }
        enemies.sort(Comparator.comparingDouble(entityId -> entityData.getComponent(entityId, Position.class).position.distanceSquared(reaperPosition)));

        Point from = WorldUtils.vectorToPoint(reaperPosition);
        for (EntityId enemy : enemies) {
            Point to = WorldUtils.vectorToPoint(entityData.getComponent(enemy, Position.class).position);
            if (navigationService.isReachable(from, to, reaperController)) {
                return enemy;
            }
        }

        return null;
    }

    /**
     * Can the creature be attacked. Creatures that are out of the fight, or
     * held in a hand, or another Reaper on his way out, can't be.
     */
    private boolean isEnemyToAttack(EntityId reaper, EntityId entityId, Keeper keeper) {
        if (entityId.equals(reaper)) {
            return false;
        }
        Owner owner = entityData.getComponent(entityId, Owner.class);
        Health health = entityData.getComponent(entityId, Health.class);
        if (owner == null || health == null || health.health <= 0 || !keeper.isEnemy(owner.ownerId)
                || entityData.getComponent(entityId, Position.class) == null) {
            return false;
        }
        if (entityData.getComponent(entityId, Unconscious.class) != null
                || entityData.getComponent(entityId, InHand.class) != null
                || entityData.getComponent(entityId, CreatureImprisoned.class) != null
                || entityData.getComponent(entityId, CreatureTortured.class) != null) {
            return false;
        }
        SummonedReaper otherReaper = entityData.getComponent(entityId, SummonedReaper.class);
        return otherReaper == null || !otherReaper.isLeaving();
    }

    /**
     * DK II takes the heart object of a standing enemy Dungeon Heart as his
     * target, the same way as a creature, and the fight goes on from there. It
     * measures the way to a heart as dx * dx + 2 * dy in tiles, compared
     * unsigned, so a heart at a smaller y can count as far away (0x45E1B0).
     */
    private boolean attackNearestEnemyHeart(EntityId reaper, ICreatureController reaperController, Keeper keeper) {
        Point from = WorldUtils.vectorToPoint(entityData.getComponent(reaper, Position.class).position);
        List<EntityId> hearts = new ArrayList<>();
        for (EntityId entityId : entityData.findEntities(null, ObjectComponent.class, Owner.class, Position.class, Health.class)) {
            if (DungeonHeartTarget.isDungeonHeart(entityData, entityId) && entityData.getComponent(entityId, Health.class).health > 0
                    && keeper.isEnemy(entityData.getComponent(entityId, Owner.class).ownerId)) {
                hearts.add(entityId);
            }
        }
        hearts.sort((a, b) -> Integer.compareUnsigned(heartDistance(from, heartTile(a)), heartDistance(from, heartTile(b))));

        float meleeRange = entityData.getComponent(reaper, CreatureMeleeAttack.class).range;
        for (EntityId heart : hearts) {
            Point attackTile = DungeonHeartTarget.getAttackTile(from, heartTile(heart), meleeRange,
                    tile -> tile.equals(from) || navigationService.isReachable(from, tile, reaperController));
            if (attackTile != null) {
                entityData.setComponent(reaper, new AttackTarget(heart));
                reaperController.getStateMachine().changeState(CreatureState.FIGHT);
                return true;
            }
        }

        return false;
    }

    private Point heartTile(EntityId heart) {
        return WorldUtils.vectorToPoint(entityData.getComponent(heart, Position.class).position);
    }

    private static int heartDistance(Point from, Point heart) {
        int dx = heart.x - from.x;
        return dx * dx + 2 * (heart.y - from.y);
    }

}
