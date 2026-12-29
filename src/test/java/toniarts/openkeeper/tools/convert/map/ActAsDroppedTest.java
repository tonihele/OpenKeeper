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

import com.jme3.math.Vector2f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
import java.util.function.BiFunction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.DroppedJob;
import toniarts.openkeeper.game.component.JailBreaker;
import toniarts.openkeeper.game.component.Peaceful;
import toniarts.openkeeper.game.component.ReturnToHeroLair;
import toniarts.openkeeper.game.controller.CreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.PrisonController;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.logic.CreatureFallSystem;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * A creature placed in the level editor on a prison of another player is a
 * prisoner only when it is set to act as dropped. On level8 the heroes standing
 * in Keeper Dante's ruined prison are not, the neutral creatures there are.
 * And a creature placed without "will fight" won't fight.
 */
class ActAsDroppedTest {

    private static final short DWARF = 14;

    @ParameterizedTest
    @CsvSource({"false, IDLE", "true, IMPRISONED"})
    void onlyACreatureActingAsDroppedStartsImprisoned(boolean actAsDropped, CreatureState state) {
        EntityData entityData = new DefaultEntityData();
        Thing.GoodCreature hero = new Thing.GoodCreature();
        hero.setCreatureId(DWARF);
        hero.setLevel((short) 1);
        hero.setInitialHealth(100);
        hero.setFlags(actAsDropped ? EnumSet.of(Thing.Creature.CreatureFlag.ACT_AS_DROPPED)
                : EnumSet.of(Thing.Creature.CreatureFlag.WILL_FIGHT));

        EntityId entityId = creaturesController(entityData).spawnCreature(hero, new Vector2f(3, 3));

        assertEquals(state, entityData.getComponent(entityId, CreatureAi.class).getCreatureState());
    }

    /**
     * Level 10 sets hero archers on hero Guard Rooms as their posts, acting as
     * dropped: they stand guard like a creature dropped there from the hand
     * (DKII.EXE 0x50B5B0, 0x46EAB0, 0x4E8DA0)
     */
    @ParameterizedTest
    @CsvSource({"true, 9, 1, GUARD", "true, 6, 1, RESEARCH", "false, 9, 1,", "true, 9, 3,", "true, , ,"})
    void aCreatureActingAsDroppedTakesOnTheJobOfTheRoomItStandsIn(boolean actAsDropped, Integer roomId, Short roomOwner, Creature.JobType job) {
        EntityData entityData = new DefaultEntityData();
        Thing.GoodCreature hero = new Thing.GoodCreature();
        hero.setCreatureId(DWARF);
        hero.setLevel((short) 1);
        hero.setInitialHealth(100);
        hero.setFlags(EnumSet.of(actAsDropped ? Thing.Creature.CreatureFlag.ACT_AS_DROPPED : Thing.Creature.CreatureFlag.WILL_FIGHT));
        IRoomController room = roomId == null ? null : stub(IRoomController.class, (method, args) -> switch (method) {
            case "getRoom" -> DroppedJobFixtures.room(roomId);
            case "getRoomInstance" -> {
                RoomInstance instance = new RoomInstance(DroppedJobFixtures.room(roomId));
                instance.setOwnerId(roomOwner);
                yield instance;
            }
            case "hasObjectControl" -> false;
            default -> null;
        });

        EntityId entityId = creaturesController(entityData, room).spawnCreature(hero, new Vector2f(3, 3));

        DroppedJob droppedJob = entityData.getComponent(entityId, DroppedJob.class);
        assertEquals(job, droppedJob != null ? droppedJob.jobType : null);
    }

    @ParameterizedTest
    @CsvSource({"true, false", "false, true"})
    void aCreaturePlacedWithoutWillFightIsPeaceful(boolean willFight, boolean peaceful) {
        EntityData entityData = new DefaultEntityData();
        Thing.GoodCreature hero = new Thing.GoodCreature();
        hero.setCreatureId(DWARF);
        hero.setLevel((short) 1);
        hero.setInitialHealth(100);
        hero.setFlags(willFight ? EnumSet.of(Thing.Creature.CreatureFlag.WILL_FIGHT)
                : EnumSet.of(Thing.Creature.CreatureFlag.WILL_BE_ATTACKED));

        EntityId entityId = creaturesController(entityData).spawnCreature(hero, new Vector2f(3, 3));

        assertEquals(peaceful, entityData.getComponent(entityId, Peaceful.class) != null);
    }

    /**
     * Outside a prison or a torture chamber the creature acting as dropped
     * starts the way a creature dropped from the hand lands: it is on the
     * ground already, so its first tick leaves it stunned (DKII.EXE 0x46EAB0,
     * 0x4810E0)
     */
    @ParameterizedTest
    @CsvSource({"false, IDLE", "true, FALLEN"})
    void aCreatureActingAsDroppedOnOrdinaryGroundLandsStunned(boolean actAsDropped, CreatureState state) {
        EntityData entityData = new DefaultEntityData();

        EntityId entityId = creaturesController(entityData).spawnCreature(DWARF, Player.GOOD_PLAYER_ID, 1, new Vector2f(8, 8),
                EnumSet.of(actAsDropped ? Thing.Creature.CreatureFlag.ACT_AS_DROPPED : Thing.Creature.CreatureFlag.WILL_FIGHT), false);
        new CreatureFallSystem(entityData, () -> 0, stub(GameEventService.class, (method, args) -> null), null).processTick(0.25f);

        assertEquals(state, entityData.getComponent(entityId, CreatureAi.class).getCreatureState());
    }

    /**
     * A creature the level script creates takes the flags of the action, the
     * same way as a placed creature takes its own (DKII.EXE 0x518AD0)
     */
    @Test
    void aCreatureCreatedByTheScriptTakesTheFlagsOfItsAction() {
        EntityData entityData = new DefaultEntityData();
        CreaturesController controller = creaturesController(entityData);

        EntityId fighter = controller.spawnCreature(DWARF, Player.GOOD_PLAYER_ID, 1, new Vector2f(3, 3),
                EnumSet.of(Thing.Creature.CreatureFlag.WILL_FIGHT, Thing.Creature.CreatureFlag.RETURN_TO_HERO_LAIR,
                        Thing.Creature.CreatureFlag.FREE_FRIENDS_ON_JAIL_BREAK), true);
        EntityId dropped = controller.spawnCreature(DWARF, Player.GOOD_PLAYER_ID, 1, new Vector2f(3, 3),
                EnumSet.of(Thing.Creature.CreatureFlag.ACT_AS_DROPPED), false);

        assertEquals(CreatureState.IDLE, entityData.getComponent(fighter, CreatureAi.class).getCreatureState());
        assertEquals(false, entityData.getComponent(fighter, Peaceful.class) != null);
        assertEquals(true, entityData.getComponent(fighter, ReturnToHeroLair.class) != null);
        assertEquals(true, entityData.getComponent(fighter, JailBreaker.class) != null);
        assertEquals(true, entityData.getComponent(fighter, CreatureComponent.class).diesInstantly);

        assertEquals(CreatureState.IMPRISONED, entityData.getComponent(dropped, CreatureAi.class).getCreatureState());
        assertEquals(true, entityData.getComponent(dropped, Peaceful.class) != null);
        assertEquals(false, entityData.getComponent(dropped, ReturnToHeroLair.class) != null);
        assertEquals(false, entityData.getComponent(dropped, JailBreaker.class) != null);
        assertEquals(false, entityData.getComponent(dropped, CreatureComponent.class).diesInstantly);
    }

    private static CreaturesController creaturesController(EntityData entityData) {
        return creaturesController(entityData, prison(entityData));
    }

    private static CreaturesController creaturesController(EntityData entityData, IRoomController room) {
        Creature dwarf = ShotFixtures.creature(DWARF, EnumSet.noneOf(Creature.CreatureFlag.class), EnumSet.noneOf(Creature.CreatureFlag3.class));
        dwarf.setMeleeAttackType(Creature.AttackType.MELEE_BLUNT);
        dwarf.setSpells(List.of());
        dwarf.getAttributes().setStunDuration(2);
        IKwdFile kwdFile = stub(IKwdFile.class, (method, args) -> switch (method) {
            case "getThings" -> List.of();
            case "getGameLevel" -> new GameLevel();
            case "getCreature" -> dwarf;
            case "getImp" -> ShotFixtures.creature((short) 1, EnumSet.noneOf(Creature.CreatureFlag.class), EnumSet.noneOf(Creature.CreatureFlag3.class));
            default -> null;
        });
        // Only the prison's own tiles belong to the prison
        IMapController mapController = stub(IMapController.class,
                (method, args) -> room instanceof PrisonController prison
                        && !prison.getRoomInstance().hasCoordinate((Point) args[0]) ? null : room);
        IGameTimer gameTimer = stub(IGameTimer.class, (method, args) -> 0.0);

        return new CreaturesController(kwdFile, entityData, null, gameTimer, stub(IGameController.class, (method, args) -> null), mapController, null);
    }

    private static PrisonController prison(EntityData entityData) {

        // The neutral prison of a ruined dungeon, the creature stands inside its cage
        RoomInstance prison = new RoomInstance(RoomFixtures.room((short) 11,
                List.of((short) 49, (short) 50, (short) 51, (short) 0, (short) 0, (short) 0)));
        prison.setOwnerId(Player.NEUTRAL_PLAYER_ID);
        for (int x = 1; x <= 5; x++) {
            for (int y = 1; y <= 5; y++) {
                prison.addCoordinate(new Point(x, y));
            }
        }
        IObjectsController objectsController = stub(IObjectsController.class,
                (method, args) -> method.equals("loadObject") ? entityData.createEntity() : null);
        PrisonController room = new PrisonController(entityData.createEntity(), entityData, null, prison, objectsController, null);
        room.construct();
        return room;
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, BiFunction<String, Object[], Object> handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> handler.apply(method.getName(), args));
    }
}
