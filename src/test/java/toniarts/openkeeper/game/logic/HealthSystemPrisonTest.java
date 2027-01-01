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
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IPlayerController;
import toniarts.openkeeper.game.controller.player.PlayerCreatureControl;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.map.IMapTileInformation;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.RoomFixtures;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A prisoner that dies in the Prison rises as a Skeleton, and the mentor tells
 * the keeper of the Prison (DKII.EXE CRoom_sub_4E30F0, message 0x41). The
 * Prison takes four seconds' worth of health every 17 ticks (0x47B7C0)
 */
class HealthSystemPrisonTest {

    private static final short KEEPER = 3;
    private static final short HERO = 1;
    private static final short PRISONER_ID = 13;
    private static final short SKELETON_ID = 9;

    private final EntityData entityData = new DefaultEntityData();
    private final List<Short> skeletonsFor = new ArrayList<>();
    private final List<List<Object>> effects = new ArrayList<>();
    private final List<List<Object>> playerEvents = new ArrayList<>();

    @Test
    void prisonerThatRisesAsASkeletonIsToldToTheKeeperOfThePrison() {
        EntityId prisoner = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = PRISONER_ID;
        creatureComponent.hungerFill = 2;
        entityData.setComponents(prisoner, creatureComponent, new Owner(HERO, KEEPER), new Health(1, 100),
                new CreatureImprisoned(0, 0), new Position(2, new Vector3f(3, 1, 4)));
        HealthSystem healthSystem = createHealthSystem();

        // The Prison takes its health every 4 seconds and a tick
        for (int tick = 0; tick < 17; tick++) {
            healthSystem.processTick(0.25f);
        }

        assertEquals(List.of(KEEPER), skeletonsFor);
        assertEquals(List.of(List.of(324, new Vector3f(3, 1, 4), 2f)), effects);
        assertEquals(List.of(List.of(GameEventType.PRISON_SKELETON_RISEN, KEEPER)), playerEvents);
    }

    @Test
    void prisonTakesFourSecondsOfHealthEverySeventeenTicks() {
        EntityId prisoner = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = PRISONER_ID;
        creatureComponent.hungerFill = 2;
        entityData.setComponents(prisoner, creatureComponent, new Owner(HERO, KEEPER), new Health(500, 1000),
                new CreatureImprisoned(0, 0), new Position(0, new Vector3f()));
        HealthSystem healthSystem = createHealthSystem();

        // DK II counts the 16 ticks of 4 seconds down to 0 before it takes the health, a step is 17 ticks
        // (DKII.EXE 0x47B7C0)
        for (int tick = 0; tick < 16; tick++) {
            healthSystem.processTick(0.25f);
        }
        assertEquals(500, entityData.getComponent(prisoner, Health.class).health);

        healthSystem.processTick(0.25f);
        assertEquals(480, entityData.getComponent(prisoner, Health.class).health);

        for (int tick = 0; tick < 17; tick++) {
            healthSystem.processTick(0.25f);
        }
        assertEquals(460, entityData.getComponent(prisoner, Health.class).health);
    }

    /**
     * DKII.EXE 0x47B7C0: the step that takes the health adds the hated
     * company anger to the general anger of the prisoner
     */
    @Test
    void prisonAngersThePrisonerWithEachHealthStep() {
        EntityId prisoner = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = PRISONER_ID;
        creatureComponent.hungerFill = 2;
        entityData.setComponents(prisoner, creatureComponent, new Owner(HERO, KEEPER), new Health(500, 1000),
                new CreatureImprisoned(0, 0), new Position(0, new Vector3f()), new CreatureMood());
        HealthSystem healthSystem = createHealthSystem();

        for (int tick = 0; tick < 16; tick++) {
            healthSystem.processTick(0.25f);
        }
        assertEquals(0, entityData.getComponent(prisoner, CreatureMood.class).general);

        healthSystem.processTick(0.25f);
        CreatureMood mood = entityData.getComponent(prisoner, CreatureMood.class);
        assertEquals(150, mood.general);
        assertEquals(0, mood.other);
    }

    /**
     * DKII.EXE 0x47B7C0 does nothing to a creature whose hunger fill is 0
     */
    @Test
    void prisonLeavesACreatureThatDoesNotEatAlone() {
        EntityId prisoner = entityData.createEntity();
        CreatureComponent creatureComponent = new CreatureComponent();
        creatureComponent.creatureId = PRISONER_ID;
        entityData.setComponents(prisoner, creatureComponent, new Owner(HERO, KEEPER), new Health(500, 1000),
                new CreatureImprisoned(0, 0), new Position(0, new Vector3f()), new CreatureMood());
        HealthSystem healthSystem = createHealthSystem();

        for (int tick = 0; tick < 40; tick++) {
            healthSystem.processTick(0.25f);
        }

        assertEquals(500, entityData.getComponent(prisoner, Health.class).health);
        assertEquals(0, entityData.getComponent(prisoner, CreatureMood.class).general);
    }

    private HealthSystem createHealthSystem() {
        Creature prisoner = ShotFixtures.creature(PRISONER_ID, EnumSet.of(Creature.CreatureFlag.GENERATE_DEAD_BODY),
                EnumSet.noneOf(Creature.CreatureFlag3.class));
        IKwdFile kwdFile = proxy(IKwdFile.class, (method, args) -> switch (method) {
            case "getCreature" -> prisoner;
            case "getGameLevel" -> CreatureSleepFixtures.level(4);
            default -> null;
        });
        ILevelInfo levelInfo = proxy(ILevelInfo.class, (method, args) -> method.equals("getLevelData") ? kwdFile : null);
        IMapTileInformation tile = proxy(IMapTileInformation.class, (method, args) -> switch (method) {
            case "getLocation" -> new Point(0, 0);
            case "getTerrainId" -> (short) 0;
            default -> null;
        });
        IEntityPositionLookup positionLookup = proxy(IEntityPositionLookup.class,
                (method, args) -> method.equals("getEntityLocation") ? tile : null);
        IRoomController prison = proxy(IRoomController.class,
                (method, args) -> method.equals("getRoom") ? RoomFixtures.roomCreating(SKELETON_ID) : null);
        IMapController mapController = proxy(IMapController.class, (method, args) -> switch (method) {
            case "getRoomControllerByCoordinates" -> prison;
            case "getPlayerSkeletonCapacity" -> 1;
            default -> null;
        });
        ICreaturesController creaturesController = proxy(ICreaturesController.class, (method, args) -> {
            if (method.equals("turnCreatureIntoAnother")) {
                entityData.removeEntity((EntityId) args[0]);
                skeletonsFor.add((Short) args[1]);
            }
            return null;
        });
        Keeper keeper = new Keeper(false, KEEPER);
        PlayerCreatureControl creatureControl = new PlayerCreatureControl(keeper, null, List.of());
        IPlayerController player = proxy(IPlayerController.class, (method, args) -> switch (method) {
            case "getKeeper" -> keeper;
            case "getCreatureControl" -> creatureControl;
            default -> null;
        });
        GameEventService gameEventService = proxy(GameEventService.class, (method, args) -> {
            if (method.equals("emitToPlayer")) {
                playerEvents.add(List.of(args));
            }
            if (method.equals("emitEffect")) {
                effects.add(List.of(args));
            }
            return null;
        });

        return new HealthSystem(entityData, positionLookup,
                Map.of(MiscType.CREATURE_DYING_STATE_DURATION_SECONDS, CreatureSleepFixtures.variable(MiscType.CREATURE_DYING_STATE_DURATION_SECONDS, 10),
                        MiscType.PRISON_MODIFY_CREATURE_HEALTH_PER_SECOND, CreatureSleepFixtures.variable(MiscType.PRISON_MODIFY_CREATURE_HEALTH_PER_SECOND, -5),
                        MiscType.MODIFY_ANGER_IN_COMPANY_OF_HATED_CREATURES_PER_SECOND, CreatureSleepFixtures.variable(MiscType.MODIFY_ANGER_IN_COMPANY_OF_HATED_CREATURES_PER_SECOND, 150),
                        MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND, CreatureSleepFixtures.variable(MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND, 10)),
                creaturesController, levelInfo, List.of(player), mapController, () -> 0.0, gameEventService);
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Answer answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> answer.answer(method.getName(), args));
    }

    private interface Answer {

        Object answer(String method, Object[] args);
    }
}
