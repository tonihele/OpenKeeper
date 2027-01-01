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
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.controller.CreaturesController;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.ServerGameEventService;
import toniarts.openkeeper.game.sound.GameEventSounds;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The sound of a new creature (DK II 0x4872A0): the server tells the creature's keeper when it creates one, but
 * not for the creatures the level starts with (game tick below 2). The Horned Reaper's goes to everyone, always.
 */
class CreatureArrivalEventTest {

    private static final short IMP_ID = 1;
    private static final short REAPER_ID = 27;
    private static final int TICKS_PER_SECOND = 4;

    private final EntityData entityData = new DefaultEntityData();
    private final Creature imp = CreatureGoldFixtures.goldCreature(IMP_ID, 0, (short) 0);
    private final Creature reaper = CreatureGoldFixtures.goldCreature(REAPER_ID, 0, (short) 0);
    private final List<Object[]> sent = new ArrayList<>();
    private double gameTime;
    private final IKwdFile kwdFile = stub(IKwdFile.class, (method, args) -> switch (method) {
        case "getCreature" ->
            ((Short) args[0]) == IMP_ID ? imp : reaper;
        case "getImp" ->
            imp;
        case "getThings" ->
            List.of();
        case "getGameLevel" ->
            CreatureSleepFixtures.level(TICKS_PER_SECOND);
        default ->
            null;
    });
    private final ServerGameEventService gameEventService = new ServerGameEventService(entityData,
            stub(PlayerService.class, (method, args) -> method.equals("sendEvent") ? sent.add(args) : null));
    private final CreaturesController controller = new CreaturesController(kwdFile, entityData, Collections.emptyMap(),
            () -> gameTime, stub(IGameController.class, (method, args) -> method.equals("getGameEventService") ? gameEventService : null), null, null);

    CreatureArrivalEventTest() {
        imp.setSoundCategory("IMP");
        reaper.setSoundCategory("REAPER");
        reaper.getFlags().add(Creature.CreatureFlag.IS_HORNY);
    }

    @Test
    void aNewHeroIsHeardWhereItAppears() {
        gameTime = 2.0 / TICKS_PER_SECOND;
        var entity = controller.spawnCreature(IMP_ID, Player.GOOD_PLAYER_ID, 1, new Vector2f(5, 6), ICreaturesController.SpawnType.PLACE);

        assertEquals(1, sent.size());
        assertArrayEquals(new Object[]{GameEventType.CREATURE_ARRIVED, GameEvent.ThingFlag.CREATURE, (int) IMP_ID, null, 0,
            entity, new Point(5, 6), null}, sent.get(0));
        assertEquals(List.of(new GameEventSounds.Sound("IMP", 0xE0, new Point(5, 6))), GameEventSounds.getSounds(
                new GameEvent(GameEventType.CREATURE_ARRIVED, GameEvent.ThingFlag.CREATURE, IMP_ID, null, 0, entity, new Point(5, 6)), kwdFile));
    }

    @Test
    void aKeepersNewCreatureIsSilentWhereItAppears() {
        gameTime = 2.0 / TICKS_PER_SECOND;
        controller.spawnCreature(IMP_ID, Player.KEEPER1_ID, 1, new Vector2f(5, 6), ICreaturesController.SpawnType.ENTRANCE);
        controller.spawnCreature(IMP_ID, Player.KEEPER1_ID, 1, new Vector2f(5, 6), ICreaturesController.SpawnType.CONJURE);

        assertTrue(sent.isEmpty());
    }

    @Test
    void theCreaturesOfTheLevelStartAreSilent() {
        controller.spawnCreature(CreatureGoldFixtures.placedKeeperCreature(IMP_ID, Player.GOOD_PLAYER_ID, 0), new Vector2f(5, 6));
        gameTime = 1.0 / TICKS_PER_SECOND;
        controller.spawnCreature(IMP_ID, Player.GOOD_PLAYER_ID, 1, new Vector2f(5, 6), ICreaturesController.SpawnType.PLACE);

        assertTrue(sent.isEmpty());
    }

    @Test
    void theHornedReaperIsHeardByEveryoneEvenAtTheStart() {
        var entity = controller.spawnCreature(CreatureGoldFixtures.placedKeeperCreature(REAPER_ID, Player.KEEPER1_ID, 0), new Vector2f(5, 6));

        assertEquals(1, sent.size());
        assertArrayEquals(new Object[]{GameEventType.CREATURE_ARRIVED, GameEvent.ThingFlag.CREATURE, (int) REAPER_ID, null, 0,
            entity, new Point(5, 6), null}, sent.get(0));
        assertEquals(List.of(new GameEventSounds.Sound("REAPER", 0xFB, new Point(5, 6))), GameEventSounds.getSounds(
                new GameEvent(GameEventType.CREATURE_ARRIVED, GameEvent.ThingFlag.CREATURE, REAPER_ID, null, 0, entity, new Point(5, 6)), kwdFile));
    }

    @SuppressWarnings("unchecked")
    private static <T> T stub(Class<T> type, java.util.function.BiFunction<String, Object[], Object> handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> handler.apply(method.getName(), args));
    }
}
