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
import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.simsilica.es.EntityComponent;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.Damage;
import toniarts.openkeeper.game.component.DoorComponent;
import toniarts.openkeeper.game.component.DoorPicked;
import toniarts.openkeeper.game.component.DoorViewState;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Navigation;
import toniarts.openkeeper.game.component.ObjectComponent;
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
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SuppressWarnings("unchecked")
class ReaperGemWalkTest {

    private static final short PLAYER_ID = 3;
    private static final short ENEMY_ID = 4;
    private static final Point REAPER_TILE = new Point(10, 10);

    private final EntityData entityData = new DefaultEntityData();
    private final Set<Point> unreachableTiles = new HashSet<>();
    private final EntityId reaper = entityData.createEntity();
    private CreatureState state = CreatureState.IDLE;

    ReaperGemWalkTest() {
        entityData.setComponent(reaper, new Owner(PLAYER_ID, PLAYER_ID));
        entityData.setComponent(reaper, new Position(0, WorldUtils.pointToVector3f(REAPER_TILE)));
    }

    @Test
    void walksToThePortalGem() {
        Point gemTile = new Point(20, 14);
        EntityId gem = addGem(gemTile);

        walk().fetchPortalGem(reaper, gem);

        Navigation navigation = entityData.getComponent(reaper, Navigation.class);
        assertNotNull(navigation);
        assertEquals(gemTile, navigation.target);
        assertEquals(CreatureState.REAPER_FETCH_GEM, state);
    }

    @Test
    void goesBackToTheGemIfHeWandersOff() {
        Point gemTile = new Point(20, 14);
        EntityId gem = addGem(gemTile);
        entityData.setComponent(reaper, new Navigation(new Point(2, 2), null, null));

        walk().fetchPortalGem(reaper, gem);

        assertEquals(gemTile, entityData.getComponent(reaper, Navigation.class).target);
    }

    @Test
    void picksUpThePortalGemOnItsTile() {
        EntityId gem = addGem(REAPER_TILE);
        entityData.setComponent(reaper, new CreatureAi(0, CreatureState.WANDER, (short) 27));
        entityData.setComponent(reaper, new Navigation(REAPER_TILE, null, null));

        walk().fetchPortalGem(reaper, gem);

        assertNotNull(entityData.getComponent(reaper, PortalGem.class));
        assertNull(entityData.getComponent(gem, ObjectComponent.class));
        assertNull(entityData.getComponent(gem, Position.class));

        // With the gem in his hands he has done his job
        assertNull(entityData.getComponent(reaper, CreatureAi.class));
        assertNull(entityData.getComponent(reaper, Navigation.class));
    }

    @Test
    void destroysTheBuiltTrapsOnAndNextToHisTileOnHisWayToTheGem() {
        EntityId gem = addGem(new Point(20, 14));
        EntityId under = addThing(new TrapComponent((short) 1), ENEMY_ID, REAPER_TILE, 50);
        EntityId own = addThing(new TrapComponent((short) 1), PLAYER_ID, new Point(REAPER_TILE.x, REAPER_TILE.y + 1), 70);
        EntityId blueprint = addThing(new TrapComponent((short) 1), ENEMY_ID, new Point(REAPER_TILE.x - 1, REAPER_TILE.y), 0);
        EntityId diagonal = addThing(new TrapComponent((short) 1), ENEMY_ID, new Point(REAPER_TILE.x + 1, REAPER_TILE.y + 1), 50);
        EntityId far = addThing(new TrapComponent((short) 1), ENEMY_ID, new Point(REAPER_TILE.x + 2, REAPER_TILE.y), 50);

        walk().fetchPortalGem(reaper, gem);

        // DK II asks no owner, the whole health is the damage
        assertEquals(50, entityData.getComponent(under, Damage.class).damage);
        assertEquals(70, entityData.getComponent(own, Damage.class).damage);
        assertNull(entityData.getComponent(blueprint, Damage.class));
        assertNull(entityData.getComponent(diagonal, Damage.class));
        assertNull(entityData.getComponent(far, Damage.class));
    }

    @Test
    void trapThatIsAboutToBeDestroyedIsNotDamagedAgain() {
        EntityId gem = addGem(new Point(20, 14));
        EntityId trap = addThing(new TrapComponent((short) 1), ENEMY_ID, REAPER_TILE, 50);
        entityData.setComponent(trap, new Damage(20));

        walk().fetchPortalGem(reaper, gem);

        assertEquals(20, entityData.getComponent(trap, Damage.class).damage);
    }

    @Test
    void magicDoorIsADoorAndNoTrap() {
        EntityId gem = addGem(new Point(20, 14));
        EntityId magicDoor = addThing(new DoorComponent((short) 1, true, false), PLAYER_ID, new Point(REAPER_TILE.x + 1, REAPER_TILE.y), 100);
        entityData.setComponent(magicDoor, new TrapComponent((short) 1));

        walk().fetchPortalGem(reaper, gem);

        assertNull(entityData.getComponent(magicDoor, Damage.class));
        assertFalse(entityData.getComponent(magicDoor, DoorComponent.class).locked);
    }

    @Test
    void unlocksHisKeepersLockedDoorNextToHimOnHisWayToTheGem() {
        EntityId gem = addGem(new Point(20, 14));
        EntityId own = addThing(new DoorComponent((short) 1, true, false), PLAYER_ID, new Point(REAPER_TILE.x + 1, REAPER_TILE.y), 100);
        EntityId enemy = addThing(new DoorComponent((short) 1, true, false), ENEMY_ID, new Point(REAPER_TILE.x, REAPER_TILE.y - 1), 100);
        EntityId blueprint = addThing(new DoorComponent((short) 1, true, true), PLAYER_ID, new Point(REAPER_TILE.x - 1, REAPER_TILE.y), 0);

        walk().fetchPortalGem(reaper, gem);

        assertFalse(entityData.getComponent(own, DoorComponent.class).locked);
        assertTrue(entityData.getComponent(enemy, DoorComponent.class).locked);
        assertTrue(entityData.getComponent(blueprint, DoorComponent.class).locked);

        // The other keeper's door has its lock picked, his own and the blueprint don't
        assertNotNull(entityData.getComponent(enemy, DoorPicked.class));
        assertNull(entityData.getComponent(own, DoorPicked.class));
        assertNull(entityData.getComponent(blueprint, DoorPicked.class));
        for (EntityId door : List.of(own, enemy, blueprint)) {
            assertNull(entityData.getComponent(door, Damage.class));
        }
    }

    @Test
    void doesNothingWhenTheGemIsGone() {
        EntityId gem = entityData.createEntity();

        walk().fetchPortalGem(reaper, gem);

        assertNull(entityData.getComponent(reaper, Navigation.class));
        assertEquals(CreatureState.IDLE, state);
    }

    @Test
    void doesNothingWhenHeHoldsTheGemAlready() {
        EntityId gem = addGem(new Point(20, 14));
        entityData.setComponent(reaper, new PortalGem());

        walk().fetchPortalGem(reaper, gem);

        assertNull(entityData.getComponent(reaper, Navigation.class));
        assertEquals(CreatureState.IDLE, state);
    }

    @Test
    void staysOnHisWayWhileHeIsWalkingToTheGem() {
        Point gemTile = new Point(20, 14);
        EntityId gem = addGem(gemTile);
        Navigation navigation = new Navigation(gemTile, null, null);
        entityData.setComponent(reaper, navigation);

        walk().fetchPortalGem(reaper, gem);

        // Not set again, his path is left alone
        assertSame(navigation, entityData.getComponent(reaper, Navigation.class));
        assertEquals(CreatureState.REAPER_FETCH_GEM, state);
    }

    @Test
    void staysWhereHeIsWhenThereIsNoWayToTheGem() {
        Point gemTile = new Point(20, 14);
        EntityId gem = addGem(gemTile);
        unreachableTiles.add(gemTile);

        walk().fetchPortalGem(reaper, gem);

        assertNull(entityData.getComponent(reaper, Navigation.class));
        assertEquals(CreatureState.REAPER_FETCH_GEM, state);
    }

    @Test
    void unlockingAnOwnDoorUnlocksItsViewToo() {
        EntityId gem = addGem(new Point(20, 14));
        EntityId own = addThing(new DoorComponent((short) 1, true, false), PLAYER_ID, new Point(REAPER_TILE.x + 1, REAPER_TILE.y), 100);
        entityData.setComponent(own, new DoorViewState((short) 1, true, false, true));

        walk().fetchPortalGem(reaper, gem);

        DoorViewState viewState = entityData.getComponent(own, DoorViewState.class);
        assertFalse(viewState.locked);
        assertTrue(viewState.open);
    }

    @Test
    void leavesAnOwnDoorThatIsNotLockedAlone() {
        EntityId gem = addGem(new Point(20, 14));
        DoorComponent door = new DoorComponent((short) 1, false, false);
        EntityId own = addThing(door, PLAYER_ID, new Point(REAPER_TILE.x + 1, REAPER_TILE.y), 100);

        walk().fetchPortalGem(reaper, gem);

        assertSame(door, entityData.getComponent(own, DoorComponent.class));
        assertNull(entityData.getComponent(own, DoorPicked.class));
    }

    /**
     * A trap or a door, without health when it is a blueprint
     */
    private EntityId addThing(EntityComponent component, short ownerId, Point tile, int health) {
        EntityId entityId = entityData.createEntity();
        entityData.setComponents(entityId, component, new Owner(ownerId, ownerId), new Position(0, WorldUtils.pointToVector3f(tile)));
        if (health > 0) {
            entityData.setComponent(entityId, new Health(health, health));
        }
        return entityId;
    }

    private EntityId addGem(Point tile) {
        EntityId gem = entityData.createEntity();
        entityData.setComponent(gem, new ObjectComponent((short) 28, null));
        entityData.setComponent(gem, new Position(0, WorldUtils.pointToVector3f(tile)));
        return gem;
    }

    private ReaperGemWalk walk() {
        IEntityPositionLookup entityPositionLookup = (IEntityPositionLookup) Proxy.newProxyInstance(IEntityPositionLookup.class.getClassLoader(),
                new Class<?>[]{IEntityPositionLookup.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("getEntitiesInLocation")) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    return entityData.findEntities(null, Position.class).stream().filter(entityId
                            -> args[0].equals(WorldUtils.vectorToPoint(entityData.getComponent(entityId, Position.class).position))).toList();
                });
        return new ReaperGemWalk(entityData, creaturesController(), doorsController(), navigationService(), entityPositionLookup);
    }

    private IDoorsController doorsController() {
        return (IDoorsController) Proxy.newProxyInstance(IDoorsController.class.getClassLoader(),
                new Class<?>[]{IDoorsController.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("pickDoor")) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    entityData.setComponent((EntityId) args[0], new DoorPicked(5));
                    return null;
                });
    }

    private ICreaturesController creaturesController() {
        StateMachine<ICreatureController, CreatureState> stateMachine = (StateMachine<ICreatureController, CreatureState>) Proxy.newProxyInstance(
                StateMachine.class.getClassLoader(), new Class<?>[]{StateMachine.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "changeState" -> {
                        state = (CreatureState) args[0];
                        yield null;
                    }
                    case "getCurrentState" -> state;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        ICreatureController reaperController = (ICreatureController) Proxy.newProxyInstance(
                ICreatureController.class.getClassLoader(), new Class<?>[]{ICreatureController.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getStateMachine" -> stateMachine;
                    case "getEntityId" -> reaper;
                    case "unassingCurrentTask" -> null;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        return (ICreaturesController) Proxy.newProxyInstance(ICreaturesController.class.getClassLoader(),
                new Class<?>[]{ICreaturesController.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("createController") || !reaper.equals(args[0])) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    return reaperController;
                });
    }

    private INavigationService navigationService() {
        return (INavigationService) Proxy.newProxyInstance(INavigationService.class.getClassLoader(),
                new Class<?>[]{INavigationService.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "findPath" -> {
                        Point end = (Point) args[1];
                        if (unreachableTiles.contains(end)) {
                            yield null;
                        }
                        DefaultGraphPath<IMapTileInformation> path = new DefaultGraphPath<>();
                        path.add(tile((Point) args[0]));
                        path.add(tile(end));
                        yield path;
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static IMapTileInformation tile(Point location) {
        return (IMapTileInformation) Proxy.newProxyInstance(IMapTileInformation.class.getClassLoader(),
                new Class<?>[]{IMapTileInformation.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("getLocation")) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    return location;
                });
    }

}
