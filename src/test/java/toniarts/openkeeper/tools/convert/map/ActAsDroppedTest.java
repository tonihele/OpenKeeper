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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.Peaceful;
import toniarts.openkeeper.game.controller.CreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.IObjectsController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.room.PrisonController;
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

    private static CreaturesController creaturesController(EntityData entityData) {
        Creature dwarf = ShotFixtures.creature(DWARF, EnumSet.noneOf(Creature.CreatureFlag.class), EnumSet.noneOf(Creature.CreatureFlag3.class));
        dwarf.setMeleeAttackType(Creature.AttackType.MELEE_BLUNT);
        dwarf.setSpells(List.of());
        IKwdFile kwdFile = stub(IKwdFile.class, (method, args) -> switch (method) {
            case "getThings" -> List.of();
            case "getGameLevel" -> new GameLevel();
            case "getCreature" -> dwarf;
            case "getImp" -> ShotFixtures.creature((short) 1, EnumSet.noneOf(Creature.CreatureFlag.class), EnumSet.noneOf(Creature.CreatureFlag3.class));
            default -> null;
        });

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
        PrisonController room = new PrisonController(entityData.createEntity(), entityData, null, prison, objectsController, null, null);
        room.construct();
        IMapController mapController = stub(IMapController.class, (method, args) -> room);
        IGameTimer gameTimer = stub(IGameTimer.class, (method, args) -> 0.0);

        return new CreaturesController(kwdFile, entityData, null, gameTimer, stub(IGameController.class, (method, args) -> null), mapController, null);
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, BiFunction<String, Object[], Object> handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> handler.apply(method.getName(), args));
    }
}
