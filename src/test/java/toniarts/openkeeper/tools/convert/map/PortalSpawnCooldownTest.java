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

import com.simsilica.es.base.DefaultEntityData;
import com.simsilica.es.EntityId;
import com.jme3.network.serializing.Serializer;
import com.jme3.network.serializing.serializers.FieldSerializer;
import java.nio.ByteBuffer;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.CreatureGenerator;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureTypeAttraction;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.PortalCreatureLimit;
import toniarts.openkeeper.game.event.GameEventType;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.controller.GameTimeController;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.trigger.TriggerActionData;
import toniarts.openkeeper.game.trigger.player.PlayerTriggerControl;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.player.PlayerCreatureControl;
import toniarts.openkeeper.game.controller.player.PlayerRoomControl;
import toniarts.openkeeper.game.controller.room.LairController;
import toniarts.openkeeper.game.controller.room.ICreatureEntrance;
import toniarts.openkeeper.game.controller.room.ThreeByThreeController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.listener.RoomListener;
import toniarts.openkeeper.game.logic.CreatureSpawnSystem;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;


/** Tests live spawn decisions; this package also permits parser-only fixture setters. */
class PortalSpawnCooldownTest {

    @Test
    void uniqueArrivalAnnouncesOnlySuccessfulSecretLayoutSpawn() {
        Fixture f = new Fixture(0);
        f.enableUniqueLayout(true, true);
        f.tick(15);
        assertTrue(f.uniqueArrivals.isEmpty(), "Preparation alone must not announce an arrival");
        f.tick(3);
        assertEquals(List.of((short) 32), f.spawned);
        assertEquals(1, f.uniqueArrivals.size());
        Object[] event = f.uniqueArrivals.getFirst();
        assertEquals(toniarts.openkeeper.game.event.GameEvent.ThingFlag.ROOM, event[1]);
        assertEquals(3, event[2]);
        assertEquals(null, event[3], "The native announcement is non-positional");
        f.tick(.25f);
        assertEquals(1, f.uniqueArrivals.size());
        f.tick(18.75f);
        assertEquals(List.of((short) 32, (short) 7), f.spawned);
        assertEquals(1, f.uniqueArrivals.size(), "Ordinary arrivals must not replay the unique announcement");
    }

    @Test
    void ordinaryCampaignIncompleteClosedAndFailedUniqueSpawnsStaySilent() {
        for (int scenario = 0; scenario < 4; scenario++) {
            Fixture f = new Fixture(0);
            f.enableUniqueLayout(scenario != 1, scenario != 0);
            if (scenario == 2) {
                f.rooms.setPortalsOpen(false);
            }
            f.failSpawn = scenario == 3;
            f.tick(18);
            assertTrue(f.uniqueArrivals.isEmpty(), "No unique announcement for scenario " + scenario);
            assertEquals(scenario == 2 ? List.of() : List.of(scenario == 3 ? (short) 32 : (short) 7), f.spawned);
        }
    }

    /** A type that became attractable just before the save must still be favoured on the next generation. */
    @Test
    void loadedGameDoesNotNoteTheAttractableTypesAgain() {
        Fixture f = new Fixture(0);
        f.gameLevel.setLvlFlags(java.util.EnumSet.noneOf(GameLevel.LevFlag.class));
        f.newSystem.get().start();
        assertTrue(f.entities.findEntities(null, CreatureTypeAttraction.class).isEmpty());

        f.system.start();
        assertEquals(1, f.entities.findEntities(null, CreatureTypeAttraction.class).size());
    }

    @Test
    void latePortalWaitsFullCooldownBeforeAttractingCreature() {
        Fixture fixture = new Fixture(109.5f);
        var timer = fixture.timer;
        var system = fixture.system;
        var spawned = fixture.spawned;

        // The tutorial's scripted Goblin is generated at 12 seconds after capture.
        timer.processTick(12);
        system.processTick(12);
        assertEquals(List.of(), spawned);
        timer.processTick(5.75f);
        system.processTick(5.75f);
        assertEquals(List.of(), spawned);
        timer.processTick(0.25f);
        system.processTick(0.25f);
        assertEquals(List.of((short) 7), spawned);
    }

    @Test
    void closedPortalMatchesNativeLevelOneGenerationChecks() {
        Fixture f = new Fixture(0);
        f.rooms.setPortalsOpen(false);
        f.tick(12);
        // The scripted Goblin increases the interval from 18 to 19 seconds, preserving the clock.
        f.generateScriptedGoblin();
        f.spawned.clear();
        assertEquals(0, f.portal.getLastSpawnTime());
        assertEquals(1, f.portal.getGeneratedCount());
        f.tick(7);
        assertEquals(19, f.portal.getLastSpawnTime());
        f.tick(19);
        assertEquals(38, f.portal.getLastSpawnTime());
        assertEquals(1, f.portal.getGeneratedCount());
        assertEquals(List.of(), f.spawned);

        f.tick(2.25f);
        f.rooms.setPortalsOpen(true);
        f.tick(0.25f);
        assertEquals(List.of(), f.spawned);
        f.tick(16.25f);
        assertEquals(List.of(), f.spawned);
        f.tick(0.25f);
        assertEquals(List.of((short) 7), f.spawned);
        assertEquals(57, f.portal.getLastSpawnTime());
        assertEquals(2, f.portal.getGeneratedCount());
    }

    @Test
    void successfulArrivalsUsePerPortalCountEvenWhenPlayerCountDoesNotChange() {
        Fixture f = new Fixture(0);
        f.tick(18);
        assertEquals(1, f.spawned.size());
        f.tick(18.75f);
        assertEquals(1, f.spawned.size());
        f.tick(0.25f);
        assertEquals(2, f.spawned.size());
        f.tick(21.75f);
        assertEquals(2, f.spawned.size());
        f.tick(0.25f);
        assertEquals(3, f.spawned.size());
    }

    @Test
    void poolCountsOnlyCreaturesThatCameThroughAPortal() {
        Fixture f = new Fixture(0);
        f.pool.setValue(1);

        // A Goblin the keeper got otherwise, in the level from the start, doesn't use the pool
        Creature goblin = f.player.getCreatureControl().getTypesAvailable().iterator().next();
        f.player.getCreatureControl().onCreatureAdded(f.entities.createEntity(), goblin);
        f.tick(18);
        assertEquals(1, f.spawned.size());

        // The one that came through the Portal emptied it
        f.tick(19);
        f.tick(19);
        assertEquals(1, f.spawned.size());

        // Losing that Goblin puts it back
        f.entities.setComponent(f.attracted.get(0), new Death(0));
        f.tick(19);
        assertEquals(2, f.spawned.size());
    }

    @Test
    void loadedGameKeepsItsPortalLimitEntity() {
        Fixture f = new Fixture(0);
        f.newSystem.get();
        assertEquals(1, f.entities.findEntities(null, PortalCreatureLimit.class).size());
    }

    @Test
    void captureResetsGeneratedCountAlongWithClock() {
        Fixture f = new Fixture(0);
        f.tick(18);
        assertEquals(1, f.portal.getGeneratedCount());
        f.portal.captured((short) 3);
        assertEquals(0, f.portal.getGeneratedCount());
        f.tick(18);
        assertEquals(2, f.spawned.size());
    }

    @Test
    void emptyPoolAdvancesClockWithoutIncreasingCount() {
        Fixture f = new Fixture(0);
        f.pool.setValue(0);
        f.tick(18);
        assertEquals(18, f.portal.getLastSpawnTime());
        assertEquals(0, f.portal.getGeneratedCount());
        f.pool.setValue(10);
        f.tick(0.25f);
        assertEquals(List.of(), f.spawned);
        f.tick(17.75f);
        assertEquals(List.of((short) 7), f.spawned);
    }

    @Test
    void failedScriptedCreationDoesNotCountOrRestartClock() {
        Fixture f = new Fixture(0);
        f.failSpawn = true;
        f.tick(12);
        f.generateScriptedGoblin();
        assertEquals(0, f.portal.getGeneratedCount());
        assertEquals(0, f.portal.getLastSpawnTime());
    }

    @Test
    void failedAutomaticCreationStillAdvancesClockWithoutCounting() {
        Fixture f = new Fixture(0);
        f.failSpawn = true;
        f.tick(18);
        assertEquals(0, f.portal.getGeneratedCount());
        assertEquals(18, f.portal.getLastSpawnTime());
    }

    @Test
    void buildupOccursOnceThreeSecondsBeforeGeneration() {
        Fixture f = new Fixture(0);
        f.tick(14.75f);
        assertEquals(0, f.preparations.size());
        f.tick(0.25f);
        assertEquals(1, f.preparations.size());
        assertEquals(f.portalId, f.preparations.getFirst()[3]);
        assertEquals(3, f.preparations.getFirst()[2]);
        assertEquals(toniarts.openkeeper.utils.WorldUtils.pointToVector3f(f.portal.getEntranceCoordinate()),
                f.preparations.getFirst()[4]);
        assertEquals(List.of(), f.spawned);
        assertTrue(f.entities.findEntities(null, toniarts.openkeeper.game.component.CreatureTypeAttraction.class).isEmpty(),
                "Preparation must not consume attraction state");
        f.tick(0.25f);
        assertEquals(1, f.preparations.size(), "Emit preparation only once per cycle");
        f.tick(2.75f);
        assertEquals(List.of((short) 7), f.spawned);
        f.tick(16);
        assertEquals(2, f.preparations.size());
        f.portal.captured((short) 3);
        f.tick(15);
        assertEquals(3, f.preparations.size());
    }

    @Test
    void restoredGeneratorDoesNotReplayPreparationWhenControllerIsRebuilt() throws Exception {
        Fixture f = new Fixture(0);
        f.tick(18);
        f.tick(16);
        CreatureGenerator saved = f.entities.getComponent(f.portalId, CreatureGenerator.class);
        // Initialize the base registry before constructing a FieldSerializer.
        Serializer.initialize();
        Serializer.registerClass(Point.class, new FieldSerializer());
        Serializer.registerClass(CreatureGenerator.class, new FieldSerializer());
        ByteBuffer buffer = ByteBuffer.allocate(256);
        Serializer.writeClassAndObject(buffer, saved);
        buffer.flip();
        CreatureGenerator restored = (CreatureGenerator) Serializer.readClassAndObject(buffer);

        // Reconstruct with restored entity state, as opposed to a new Portal clock.
        DefaultEntityData loadedEntities = new DefaultEntityData();
        EntityId loadedId = loadedEntities.createEntity();
        loadedEntities.setComponent(loadedId, restored);
        ThreeByThreeController loaded = new ThreeByThreeController(loadedId, loadedEntities,
                f.level, f.portal.getRoomInstance(), null, f.timer);
        assertEquals(18, loaded.getLastSpawnTime());
        assertEquals(1, loaded.getGeneratedCount());
        assertEquals(new Point(5, 5), loaded.getEntranceCoordinate());
        assertFalse(loaded.onPrepareSpawn(34), "A restored cycle must not replay its build-up");

        loaded.onGenerationCycle(37);
        assertEquals(34, loadedEntities.getComponent(loadedId, CreatureGenerator.class).lastPreparationTime);
        loaded.onSpawn(37, loadedEntities.createEntity());
        assertEquals(2, loaded.getGeneratedCount());
        assertEquals(37, loaded.getLastSpawnTime());
        assertFalse(loaded.onPrepareSpawn(34), "Clock and count updates must preserve the marker");
        assertTrue(loaded.onPrepareSpawn(56), "The next cycle can prepare normally");
        assertFalse(loaded.onPrepareSpawn(56));
        loaded.captured((short) 3);
        assertEquals(-1, loadedEntities.getComponent(loadedId, CreatureGenerator.class).lastPreparationTime);
        assertEquals(0, loaded.getGeneratedCount());
        assertEquals(34, loaded.getLastSpawnTime());
        assertTrue(loaded.onPrepareSpawn(56), "Capture starts a fresh preparation history");
    }

    @Test
    void ineligiblePortalDoesNotBuildUp() {
        Fixture f = new Fixture(0);
        f.pool.setValue(0);
        f.tick(15);
        assertEquals(0, f.preparations.size());
    }

    @Test
    void keeperInTheGameGetsAFreeImp() {
        assertEquals(1, freeImps(false));
    }

    @Test
    void defeatedKeeperGetsNoFreeImp() {
        assertEquals(0, freeImps(true));
    }

    private static int freeImps(boolean defeated) {
        DefaultEntityData entities = new DefaultEntityData();
        GameTimeController timer = new GameTimeController();
        Keeper keeper = new Keeper(false, (short) 4);
        if (defeated) {
            keeper.setDestroyed((short) 0);
        }
        Creature imp = new Creature();
        IPlayerController player = stub(IPlayerController.class, (method, args) -> switch (method) {
            case "getKeeper" -> keeper;
            case "getRoomControl" -> new PlayerRoomControl(keeper, List.of());
            case "getCreatureControl" -> new PlayerCreatureControl(keeper, imp, List.of(imp));
            default -> throw new AssertionError(method);
        });
        List<RoomListener> listeners = new ArrayList<>();
        IMapController map = stub(IMapController.class, (method, args) -> listeners.add((RoomListener) args[1]));
        List<Short> spawned = new ArrayList<>();
        ICreaturesController spawner = stub(ICreaturesController.class, (method, args) -> {
            spawned.add((Short) args[0]);
            return entities.createEntity();
        });
        Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> settings =
                new EnumMap<>(Variable.MiscVariable.MiscType.class);
        setting(settings, Variable.MiscVariable.MiscType.ENTRANCE_GENERATION_SPEED_SECONDS, 18);
        setting(settings, Variable.MiscVariable.MiscType.MINIMUM_IMP_THRESHOLD, 4);
        setting(settings, Variable.MiscVariable.MiscType.CREATURES_SUPPORTED_BY_FIRST_PORTAL, 10);
        setting(settings, Variable.MiscVariable.MiscType.CREATURES_SUPPORTED_PER_ADDITIONAL_PORTAL, 5);
        setting(settings, Variable.MiscVariable.MiscType.TIME_BEFORE_FREE_IMP_GENERATED_SECONDS, 5);
        CreatureSpawnSystem system = new CreatureSpawnSystem(entities, spawner, List.of(player), settings,
                stub(ILevelInfo.class, (method, args) -> stub(IKwdFile.class, (m, a) -> m.equals("getImp") ? imp : null)), map,
                stub(GameEventService.class, (method, args) -> null));
        listeners.get(0).onBuild(stub(ICreatureEntrance.class, (method, args) -> switch (method) {
            case "isDungeonHeart" -> true;
            case "isDestroyed" -> false;
            case "getLastSpawnTime" -> 0.0;
            case "getOwnerId" -> keeper.getId();
            case "getEntranceCoordinate" -> new Point(1, 1);
            default -> null;
        }));
        timer.processTick(6);
        system.processTick(6);
        return spawned.size();
    }

    private static final class Fixture {
        final DefaultEntityData entities;
        final GameTimeController timer;
        final PlayerRoomControl rooms;
        final List<Short> spawned;
        final List<EntityId> attracted = new ArrayList<>();
        final ICreaturesController spawner;
        final Supplier<CreatureSpawnSystem> newSystem;
        final CreatureSpawnSystem system;
        final ThreeByThreeController portal;
        final EntityId portalId;
        final Variable.CreaturePool pool;
        final IKwdFile level;
        final IPlayerController player;
        final GameLevel gameLevel = new GameLevel();
        boolean failSpawn;
        final List<Object[]> preparations = new ArrayList<>();
        final List<Object[]> uniqueArrivals = new ArrayList<>();

        Fixture(float initialTime) {
            entities = new DefaultEntityData();
            timer = new GameTimeController();
            Keeper keeper = new Keeper(false, (short) 3);
            Creature goblin = new Creature();
            goblin.setCreatureId((short) 7);
            goblin.setFlags(java.util.EnumSet.of(Creature.CreatureFlag.AVAILABLE_VIA_PORTAL));
            Creature.Attraction lairRequirement = new Creature.Attraction();
            lairRequirement.setRoomId(2);
            lairRequirement.setType(Creature.AttractionType.ROOM);
            goblin.setAttractions(new Creature.Attraction[]{lairRequirement});
            Creature imp = new Creature();
            imp.setCreatureId((short) 1);
            Creature uniqueFirefly = new Creature();
            uniqueFirefly.setCreatureId((short) 32);
            Room portalDefinition = new Room();
            portalDefinition.setRoomId((short) 3);
            Room lairDefinition = new Room();
            lairDefinition.setRoomId((short) 2);
            rooms = new PlayerRoomControl(keeper, List.of(portalDefinition, lairDefinition));
            PlayerCreatureControl creatures = new PlayerCreatureControl(keeper, imp, List.of(goblin, imp));
            creatures.setTypeAvailable(goblin, true);
            player = stub(IPlayerController.class, (method, args) -> switch (method) {
                case "getKeeper" -> keeper;
                case "getRoomControl" -> rooms;
                case "getCreatureControl" -> creatures;
                default -> throw new AssertionError(method);
            });
            pool = new Variable.CreaturePool();
            pool.setValue(10);
            level = stub(IKwdFile.class, (method, args) -> switch (method) {
                case "getTriggers" -> Map.of(1, new TriggerGeneric(null));
                case "getCreaturePool" -> Map.of(7, pool);
                case "getPortal" -> portalDefinition;
                case "getRoomById" -> lairDefinition;
                case "getCreature" -> uniqueFirefly;
                case "getGameLevel" -> gameLevel;
                default -> throw new AssertionError(method);
            });
            RoomInstance lair = new RoomInstance(lairDefinition);
            lair.setOwnerId((short) 3);
            lair.addCoordinate(new Point(1, 1));
            rooms.onBuild(new LairController(entities.createEntity(), entities, level, lair, null, timer));
            List<RoomListener> listeners = new ArrayList<>();
            IMapController map = stub(IMapController.class, (method, args) -> {
                if (!method.equals("addListener")) {
                    throw new AssertionError(method);
                }
                listeners.add((RoomListener) args[1]);
                return null;
            });
            spawned = new ArrayList<>();
            spawner = stub(ICreaturesController.class, (method, args) -> {
                if (!method.equals("spawnCreature")) {
                    throw new AssertionError(method);
                }
                spawned.add((Short) args[0]);
                if (failSpawn) {
                    return null;
                }
                EntityId id = entities.createEntity();
                CreatureComponent creature = new CreatureComponent();
                creature.creatureId = (Short) args[0];
                entities.setComponents(id, creature, new Owner((short) 3, (short) 3), new Health(100, 100));
                attracted.add(id);
                return id;
            });
            Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> settings =
                    new EnumMap<>(Variable.MiscVariable.MiscType.class);
            setting(settings, Variable.MiscVariable.MiscType.ENTRANCE_GENERATION_SPEED_SECONDS, 18);
            setting(settings, Variable.MiscVariable.MiscType.MINIMUM_IMP_THRESHOLD, 0);
            setting(settings, Variable.MiscVariable.MiscType.CREATURES_SUPPORTED_BY_FIRST_PORTAL, 10);
            setting(settings, Variable.MiscVariable.MiscType.CREATURES_SUPPORTED_PER_ADDITIONAL_PORTAL, 5);
            setting(settings, Variable.MiscVariable.MiscType.TIME_BEFORE_FREE_IMP_GENERATED_SECONDS, 30);
            newSystem = () -> new CreatureSpawnSystem(entities, spawner, List.of(player), settings,
                    stub(ILevelInfo.class, (method, args) -> level), map,
                    stub(GameEventService.class, (method, args) -> {
                        if (args[0] == GameEventType.PORTAL_PREPARING) {
                            assertEquals("emitAt", method);
                            preparations.add(args);
                        }
                        if (args[0] == GameEventType.PORTAL_UNIQUE_ARRIVED) {
                            assertEquals("emit", method);
                            uniqueArrivals.add(args);
                        }
                        return null;
                    }));
            system = newSystem.get();
            timer.processTick(initialTime);
            system.processTick(initialTime);
            RoomInstance room = new RoomInstance(portalDefinition);
            room.setOwnerId((short) 3);
            room.addCoordinate(new Point(5, 5));
            portalId = entities.createEntity();
            portal = new ThreeByThreeController(
                    portalId, entities, level, room, null, timer);
            rooms.onBuild(portal);
            listeners.forEach(listener -> listener.onBuild(portal));
        }

        void enableUniqueLayout(boolean complete, boolean skirmish) {
            gameLevel.setLvlFlags(skirmish ? java.util.EnumSet.of(GameLevel.LevFlag.IS_SKIRMISH_LEVEL)
                    : java.util.EnumSet.noneOf(GameLevel.LevFlag.class));
            Room lair = level.getRoomById(2);
            for (Point corner : List.of(new Point(10, 10), new Point(12, 10), new Point(10, 12), new Point(12, 12))) {
                RoomInstance room = new RoomInstance(lair);
                room.setOwnerId((short) 3);
                room.addCoordinate(corner);
                rooms.onBuild(new LairController(entities.createEntity(), entities, level, room, null, timer));
            }
            Room hatchery = new Room();
            hatchery.setRoomId((short) 4);
            RoomInstance cross = new RoomInstance(hatchery);
            cross.setOwnerId((short) 3);
            for (Point tile : List.of(new Point(11, 10), new Point(10, 11), new Point(11, 11), new Point(12, 11))) {
                cross.addCoordinate(tile);
            }
            if (complete) {
                cross.addCoordinate(new Point(11, 12));
            }
            rooms.onBuild(stub(toniarts.openkeeper.game.controller.room.IRoomController.class, (method, args) -> switch (method) {
                case "getRoom" -> hatchery;
                case "getRoomInstance" -> cross;
                case "isDungeonHeart" -> false;
                case "getEntityId" -> new EntityId(999);
                case "getMaxCapacity", "getUsedCapacity" -> 0;
                default -> throw new AssertionError(method);
            }));
            system.start();
        }

        void generateScriptedGoblin() {
            IGameController game = stub(IGameController.class, (method, args) -> player);
            new PlayerTriggerControl(game, stub(ILevelInfo.class, (method, args) -> level),
                    timer, null, spawner, 1, (short) 3, null) {
                void generate() {
                    TriggerActionData action = new TriggerActionData(2, null, TriggerAction.ActionType.GENERATE_CREATURE);
                    action.setUserData("creatureId", (short) 7);
                    action.setUserData("level", (short) 1);
                    doAction(action);
                }
            }.generate();
        }

        void tick(float seconds) {
            timer.processTick(seconds);
            system.processTick(seconds);
        }
    }

    private static void setting(Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> settings,
            Variable.MiscVariable.MiscType type, int value) {
        Variable.MiscVariable setting = new Variable.MiscVariable();
        setting.setVariableId(type);
        setting.setValue(value);
        settings.put(type, setting);
    }

    private interface Calls {
        Object call(String method, Object[] args);
    }

    private static <T> T stub(Class<T> type, Calls calls) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> {
                    if (method.getDeclaringClass() == Object.class) {
                        return switch (method.getName()) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            default -> type.getSimpleName();
                        };
                    }
                    return calls.call(method.getName(), args);
                }));
    }
}
