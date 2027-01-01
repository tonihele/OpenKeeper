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

import com.badlogic.gdx.ai.pfa.GraphPath;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import toniarts.openkeeper.game.component.AttackTarget;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.Damage;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.DoorViewState;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.PortalGem;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IDoorsController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.game.navigation.INavigationService;
import toniarts.openkeeper.game.navigation.steering.SteeringUtils;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * The summoned Horned Reaper's walk to the Portal Gem at the end of a won
 * level. He walks to it and picks it up, and that is the end of his job. On
 * that walk he destroys the traps, unlocks his keeper's doors and picks the
 * locks of the other keepers' doors on his tile and the four next to it
 * (DKII.EXE 0x474F80).
 */
final class ReaperGemWalk implements SummonedReaperSystem.PortalGemFetch {

    private final EntityData entityData;
    private final ICreaturesController creaturesController;
    private final IDoorsController doorsController;
    private final INavigationService navigationService;
    private final IEntityPositionLookup entityPositionLookup;

    ReaperGemWalk(EntityData entityData, ICreaturesController creaturesController, IDoorsController doorsController,
            INavigationService navigationService, IEntityPositionLookup entityPositionLookup) {
        this.entityData = entityData;
        this.creaturesController = creaturesController;
        this.doorsController = doorsController;
        this.navigationService = navigationService;
        this.entityPositionLookup = entityPositionLookup;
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

        // He is on his way to the gem now and hunts no more, also while he finds no way to it (DK II states 0xE8 and
        // 0xEA, 0x474430 and 0x474F80)
        if (reaperController.getStateMachine().getCurrentState() != CreatureState.REAPER_FETCH_GEM) {
            reaperController.getStateMachine().changeState(CreatureState.REAPER_FETCH_GEM);
        }
        clearTheWay(reaper, from);

        // Keep him on his way, whatever else he might think of
        Navigation navigation = entityData.getComponent(reaper, Navigation.class);
        if (navigation != null && gemTile.equals(navigation.target)) {
            return;
        }
        GraphPath<IMapTileInformation> path = navigationService.findPath(from, gemTile, reaperController);
        if (path != null) {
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
                DoorComponent door = entityData.getComponent(entityId, DoorComponent.class);

                // A Magic Door shoots like a trap, but it is a door to him
                if (door == null && entityData.getComponent(entityId, TrapComponent.class) != null && health != null) {

                    // Once is enough, the trap goes when the damage is dealt
                    if (entityData.getComponent(entityId, Damage.class) == null) {
                        entityData.setComponent(entityId, new Damage(health.health));
                    }
                    continue;
                }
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

}
