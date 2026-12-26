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
package toniarts.openkeeper.tools.convert.map;

import com.badlogic.gdx.ai.fsm.StateMachine;
import com.jme3.math.FastMath;
import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Damage;
import toniarts.openkeeper.game.component.Gold;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.Interaction;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Slapped;
import toniarts.openkeeper.game.component.Unconscious;
import toniarts.openkeeper.game.controller.GameWorldController;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.creature.ICreatureController;
import toniarts.openkeeper.game.controller.entity.EntityController;
import toniarts.openkeeper.game.controller.player.PlayerGoldControl;
import toniarts.openkeeper.game.controller.player.PlayerHandControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.HealthSystem;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static toniarts.openkeeper.tools.convert.map.TerrainFixtures.flags;

/**
 * A blow lands on the tick after it is dealt. DK II deals it at once and doesn't
 * let the hand pick up a dying creature, or hurt what the hand holds (DKII.EXE
 * 0x4B2CE0, 0x48E6A0), so nothing may die in the hand
 */
class DyingCreaturePickUpTest {

    private static final short KEEPER_ID = 3;
    private static final short ENEMY_ID = 4;
    private static final short PATH_ID = 0;
    private static final short IMP_ID = 1;
    private static final short GOBLIN_ID = 2;
    private static final short OBJECT_ID = 100;
    private static final int HEALTH = 50;
    private static final int SLAP_DAMAGE = 10;
    private static final Point TILE = new Point(1, 1);

    private final Terrain path = TerrainFixtures.terrain(PATH_ID, flags(Terrain.TerrainFlag.OWNABLE), 0, 10, 10, PATH_ID);
    private final GameObject object = GameObjectFixtures.gameObject("Object", OBJECT_ID, 0);
    private final Creature imp = creatureRecord(IMP_ID, EnumSet.noneOf(Creature.CreatureFlag.class));
    private final Creature goblin = creatureRecord(GOBLIN_ID, EnumSet.of(Creature.CreatureFlag.GENERATE_DEAD_BODY));
    private final Keeper keeper = new Keeper(false, KEEPER_ID);
    private final EntityData entityData = new DefaultEntityData();
    private final PlayerHandControl hand = new PlayerHandControl(keeper, 8, entityData);
    private final List<Integer> looseGold = new ArrayList<>();
    private final IKwdFile kwdFile = kwdFile();
    private final ILevelInfo levelInfo = proxy(ILevelInfo.class, (name, args) -> switch (name) {
        case "getLevelData" ->
            kwdFile;
        case "getPlayers" ->
            Map.of(KEEPER_ID, keeper);
        default ->
            keeper;
    });
    private final IEntityPositionLookup lookup = proxy(IEntityPositionLookup.class, (name, args) -> switch (name) {
        case "getEntityController" ->
            new EntityController((EntityId) args[0], entityData, proxy(IObjectsController.class, (method, gold) -> {
                looseGold.add((Integer) gold[2]);
                return null;
            }), proxy(IMapController.class, (method, ignored) -> null));
        case "getEntityLocation" ->
            null;
        default ->
            List.of();
    });
    private GameWorldController world = world();
    private final HealthSystem healthSystem = healthSystem();

    @ParameterizedTest
    @CsvSource({"1, 0", "1, 200", "2, 0", "2, 200"})
    void creatureWithItsKillingBlowOnTheWayCanNotBePickedUp(short creatureId, int gold) {
        EntityId held = object(false);
        world.pickUp(held, KEEPER_ID);
        EntityId dying = creature(creatureId, KEEPER_ID, gold);
        EntityController.setDamage(entityData, dying, HEALTH);

        world.pickUp(dying, KEEPER_ID);

        assertEquals(1, hand.getCount());
        assertNull(entityData.getComponent(dying, InHand.class));
        assertNotNull(entityData.getComponent(dying, Position.class));

        // It dies or falls on the map, as if nobody had tried
        healthSystem.processTick(0.25f);
        if (creatureId == IMP_ID) {
            assertNull(entityData.getComponent(dying, CreatureComponent.class));
            assertEquals(gold > 0 ? List.of(gold) : List.of(), looseGold);
        } else {
            assertNotNull(entityData.getComponent(dying, Unconscious.class));
        }

        // And the hand can let go of what it held before
        world.drop(held, TILE, new Vector2f(1, 1), null, 0, KEEPER_ID);
        assertEquals(0, hand.getCount());
        assertNotNull(entityData.getComponent(held, Position.class));
    }

    /**
     * The directions are DK II's, 2048 to the circle, 0 is map north and 512
     * east. They were measured in the original at 4 ticks a second: a Goblin
     * (turning rate 2048) and a Skeleton (1365) turn one tick towards north,
     * the Imp (4096) keeps the direction of the camera
     */
    @ParameterizedTest
    @CsvSource({"2, 2048, 256, 0", "2, 1365, 256, 0", "2, 2048, 768, 256", "2, 1365, 768, 427", "2, 2048, 1280, 1792",
        "2, 1365, 1280, 1621", "1, 4096, 256, 256", "1, 4096, 768, 768"})
    void droppedCreatureTurnsFromTheCamerasDirectionTowardsNorth(short creatureId, int turningRate, int camera, int facing) {
        (creatureId == IMP_ID ? imp : goblin).setTurningRate(turningRate);
        EntityId held = creature(creatureId, KEEPER_ID, 0);
        entityData.setComponent(held, new CreatureViewState(creatureId, 0, Creature.AnimationType.IDLE_1));
        world.pickUp(held, KEEPER_ID);

        world.drop(held, TILE, new Vector2f(1, 1), null, FastMath.PI - camera * FastMath.TWO_PI / 2048, KEEPER_ID);

        float rotation = entityData.getComponent(held, Position.class).rotation;
        assertEquals(facing, Math.floorMod(Math.round((FastMath.PI - rotation) * 2048 / FastMath.TWO_PI), 2048));
    }

    @Test
    void badlyHurtCreatureCanStillBeRescued() {
        EntityId hurt = creature(IMP_ID, KEEPER_ID, 200);
        EntityController.setDamage(entityData, hurt, HEALTH - 1);

        world.pickUp(hurt, KEEPER_ID);
        healthSystem.processTick(0.25f);

        // The blow was dealt before the hand came
        assertEquals(hurt, hand.peek());
        assertEquals(1, entityData.getComponent(hurt, Health.class).health);
    }

    @Test
    void nothingHurtsACreatureInTheHandButItCanBeHealed() {
        EntityId held = creature(IMP_ID, KEEPER_ID, 200);
        world.pickUp(held, KEEPER_ID);

        EntityController.setDamage(entityData, held, HEALTH);
        healthSystem.processTick(0.25f);
        assertEquals(held, hand.peek());
        assertEquals(HEALTH, entityData.getComponent(held, Health.class).health);

        EntityController.setDamage(entityData, held, -20);
        healthSystem.processTick(0.25f);
        assertEquals(HEALTH + 20, entityData.getComponent(held, Health.class).health);
    }

    @Test
    void slapThatKillsKeepsTheCreatureOutOfTheHand() {
        EntityId slapped = creature(IMP_ID, KEEPER_ID, 0);
        entityData.setComponent(slapped, new Health(SLAP_DAMAGE, 100));

        world.interact(slapped, KEEPER_ID);
        world.pickUp(slapped, KEEPER_ID);

        assertEquals(0, hand.getCount());
    }

    @Test
    void slapStillHurtsACreatureThatIsPickedUpRightAfter() {
        EntityId slapped = creature(IMP_ID, KEEPER_ID, 0);

        world.interact(slapped, KEEPER_ID);
        world.pickUp(slapped, KEEPER_ID);
        healthSystem.processTick(0.25f);

        assertEquals(slapped, hand.peek());
        assertEquals(HEALTH - SLAP_DAMAGE, entityData.getComponent(slapped, Health.class).health);
    }

    @Test
    void slapThatComesAfterThePickUpCountsButDoesNoDamage() {
        EntityId held = creature(IMP_ID, KEEPER_ID, 0);

        world.pickUp(held, KEEPER_ID);
        world.interact(held, KEEPER_ID);

        assertNotNull(entityData.getComponent(held, Slapped.class));
        assertNull(entityData.getComponent(held, Damage.class));
    }

    @Test
    void slappedChickenCanNotBePickedUp() {
        EntityId chicken = object(true);

        world.interact(chicken, KEEPER_ID);
        world.pickUp(chicken, KEEPER_ID);

        assertEquals(0, hand.getCount());
    }

    @Test
    void prisonersAndTortureVictimsCanStillBePickedUp() {
        EntityId prisoner = creature(GOBLIN_ID, ENEMY_ID, 0);
        entityData.setComponents(prisoner, new Owner(ENEMY_ID, KEEPER_ID), new CreatureImprisoned(0, 0));
        EntityId victim = creature(GOBLIN_ID, ENEMY_ID, 0);
        entityData.setComponents(victim, new Owner(ENEMY_ID, KEEPER_ID), new CreatureTortured(0, 0, 0, null));

        world.pickUp(prisoner, KEEPER_ID);
        world.pickUp(victim, KEEPER_ID);

        assertEquals(victim, hand.peek());
        assertEquals(prisoner, hand.peek(1));
    }

    @Test
    void unconsciousCreatureStaysOnTheGround() {
        EntityId unconscious = creature(GOBLIN_ID, KEEPER_ID, 0);
        entityData.setComponents(unconscious, new Health(0, 100), new Unconscious(0));

        world.pickUp(unconscious, KEEPER_ID);

        assertEquals(0, hand.getCount());
    }

    private EntityId creature(short creatureId, short ownerId, int gold) {
        EntityId creature = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = creatureId;
        entityData.setComponents(creature, creatureComponent, new Owner(ownerId, ownerId), new Health(HEALTH, 100),
                new Gold(gold, 1000), new Interaction(true, true, true, false, false), new Position(0, new Vector3f(1, 0, 1)));
        return creature;
    }

    private EntityId object(boolean dieWhenSlapped) {
        EntityId entity = entityData.createEntity();
        entityData.setComponents(entity, new ObjectComponent(OBJECT_ID, ObjectType.SPECIAL), new Owner(KEEPER_ID, KEEPER_ID),
                new Health(1, 1), new Interaction(true, true, true, false, dieWhenSlapped), new Position(0, new Vector3f(1, 0, 1)));
        return entity;
    }

    private static Creature creatureRecord(short creatureId, EnumSet<Creature.CreatureFlag> flags) {
        Creature creature = new Creature();
        creature.setCreatureId(creatureId);
        creature.setFlags(flags);
        creature.getAttributes().setSlapDamage(SLAP_DAMAGE);
        return creature;
    }

    private HealthSystem healthSystem() {
        StateMachine<?, ?> stateMachine = proxy(StateMachine.class, (name, args) -> null);
        ICreatureController creatureController = proxy(ICreatureController.class, (name, args) -> stateMachine);
        return new HealthSystem(entityData, lookup, Map.of(
                MiscType.CREATURE_DYING_STATE_DURATION_SECONDS, CreatureSleepFixtures.variable(MiscType.CREATURE_DYING_STATE_DURATION_SECONDS, 60),
                MiscType.PRISON_MODIFY_CREATURE_HEALTH_PER_SECOND, CreatureSleepFixtures.variable(MiscType.PRISON_MODIFY_CREATURE_HEALTH_PER_SECOND, -3),
                MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND, CreatureSleepFixtures.variable(MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND, 10)),
                proxy(ICreaturesController.class, (name, args) -> creatureController), levelInfo, List.of(), null, () -> 0.0,
                proxy(GameEventService.class, (name, args) -> null));
    }

    private IKwdFile kwdFile() {
        GameMap map = new GameMap(3, 3);
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                Tile tile = new Tile();
                tile.setTerrainId(PATH_ID);
                tile.setPlayerId(KEEPER_ID);
                map.getTiles()[x][y] = tile;
            }
        }
        GameLevel level = CreatureSleepFixtures.level(4);
        return proxy(IKwdFile.class, (name, args) -> switch (name) {
            case "getMap" ->
                map;
            case "getTerrain" ->
                path;
            case "getObject" ->
                object;
            case "getCreature" ->
                (Short) args[0] == IMP_ID ? imp : goblin;
            case "getGameLevel" ->
                level;
            case "getImp" ->
                imp;
            case "getPlayer" ->
                new Player();
            case "getThings", "getPlayers" ->
                List.of();
            default ->
                null;
        });
    }

    private GameWorldController world() {
        IGameController gameController = proxy(IGameController.class, (name, args) -> switch (name) {
            case "getEntityLookupService" ->
                lookup;
            case "getGameWorldController" ->
                world;
            default ->
                null;
        });
        PlayerGoldControl goldControl = new PlayerGoldControl(keeper);
        PlayerRoomControl roomControl = new PlayerRoomControl(keeper, List.of());
        GameWorldController gameWorld = new GameWorldController(gameController, levelInfo, entityData, Map.of(),
                Map.of(KEEPER_ID, proxy(IPlayerController.class, (name, args) -> switch (name) {
                    case "getRoomControl" ->
                        roomControl;
                    case "getGoldControl" ->
                        goldControl;
                    case "getHandControl" ->
                        hand;
                    default ->
                        null;
                })), () -> 0.0, proxy(GameEventService.class, (name, args) -> null));
        gameWorld.setEntityPositionLookup(lookup);
        return gameWorld;
    }

    @FunctionalInterface
    private interface Handler {

        Object handle(String name, Object[] args);
    }

    private static <T> T proxy(Class<T> type, Handler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> handler.handle(method.getName(), args)));
    }
}
