/*
 * Copyright (C) 2026 OpenKeeper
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
package toniarts.openkeeper.game.controller.creature;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Fearless;
import toniarts.openkeeper.game.component.GamblingFearless;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Possessed;
import toniarts.openkeeper.game.component.Threat;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IGameController;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.data.Keeper;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.ServerGameEventService;
import toniarts.openkeeper.game.logic.IEntityPositionLookup;
import toniarts.openkeeper.game.logic.PossessedSystem;
import toniarts.openkeeper.game.sound.GameEventSounds;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Player;
import toniarts.openkeeper.tools.convert.map.SoundFixtures;
import toniarts.openkeeper.tools.convert.map.Trap;
import toniarts.openkeeper.tools.convert.map.TrapFiringFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PossessionFearTest {

    private static final short OWNER = Player.KEEPER1_ID;
    private static final short ENEMY = Player.GOOD_PLAYER_ID;
    private final EntityData data = new DefaultEntityData();
    private final EntityId creature = data.createEntity();
    private final EntityId trap = data.createEntity();
    private final List<GameEvent> events = new ArrayList<>();
    private short shot = 25;
    private String bank = "GOBLIN";
    private CreatureController controller;
    private IKwdFile level;

    @BeforeEach
    void setUp() {
        CreatureComponent stats = new CreatureComponent();
        stats.creatureId = 7;
        stats.fear = 100;
        data.setComponents(creature, stats, new Owner(OWNER, OWNER), new Health(10, 10),
                new Position(0, new Vector3f(2, 0, 3)), new Possessed(0, 0, true, 0));
        data.setComponents(trap, new TrapComponent((short) 1), new Health(1, 1),
                new Owner(ENEMY, ENEMY), new Threat(101));
        level = stub(IKwdFile.class, (name, args) -> switch (name) {
            case "getTrapById" -> TrapFiringFixtures.trap((short) 1, Trap.TriggerType.LINE_OF_SIGHT, 3, 6, shot);
            case "getCreature" -> SoundFixtures.creature(bank);
            default -> null;
        });
        ILevelInfo info = stub(ILevelInfo.class, (name, args) -> switch (name) {
            case "getLevelData" -> level;
            case "getPlayer" -> new Keeper(false, OWNER);
            default -> null;
        });
        PlayerService players = stub(PlayerService.class, (name, args) -> {
            assertEquals("sendEvent", name);
            assertNotNull(data.getComponent(creature, Possessed.class));
            events.add(new GameEvent((GameEventType) args[0], (GameEvent.ThingFlag) args[1], (int) args[2],
                    null, 0, (EntityId) args[5], (Point) args[6]));
            return null;
        });
        controller = new CreatureController(creature, data, SoundFixtures.creature(bank), null, null, () -> 5,
                Map.of(), null, stub(IEntityPositionLookup.class, (name, args) -> Set.of(trap)), null,
                info, null, null, new ServerGameEventService(data, players));
    }

    @Test
    void fearBreaksPossessionBeforeTheHeldAttackAndRequestsOnePositionalHeartbeat() {
        PossessedSystem system = new PossessedSystem(List.of(), data, stub(IGameController.class, (name, args) -> null),
                stub(ICreaturesController.class, (name, args) -> controller));
        system.processTick(0.1f);
        system.processTick(0.1f);
        system.stop();

        assertNull(data.getComponent(creature, Possessed.class));
        assertEquals(1, events.size());
        GameEvent event = events.getFirst();
        assertEquals(GameEventType.POSSESSION_BROKEN_BY_FEAR, event.type);
        assertEquals(7, event.subjectId);
        assertTrue(GameEventSounds.isExclusive(event.type));
        assertEquals(List.of(new GameEventSounds.Sound(bank, 791, new Point(2, 3))), GameEventSounds.getSounds(event, level));
    }

    @Test
    void missingBankDoesNotPreventRelease() {
        bank = null;
        controller.checkPossessionFear();
        assertNull(data.getComponent(creature, Possessed.class));
        assertTrue(GameEventSounds.getSounds(events.getFirst(), level).isEmpty());
    }

    @Test
    void requiresLiveHostileFearTrapWithActiveThreatAboveFear() {
        data.setComponent(trap, new Threat(100));
        assertUnaffected();
        data.removeComponent(trap, Threat.class);
        assertUnaffected();
        data.setComponent(trap, new Threat(101));
        data.removeComponent(trap, TrapComponent.class);
        assertUnaffected();
        data.setComponent(trap, new TrapComponent((short) 1));
        shot = 24;
        assertUnaffected();
        shot = 25;
        data.setComponent(trap, new Owner(OWNER, OWNER));
        assertUnaffected();
        data.setComponent(trap, new Owner(ENEMY, ENEMY));
        data.setComponent(trap, new Health(0, 1));
        assertUnaffected();
    }

    @Test
    void permanentAndTemporaryFearlessnessProtectUntilTheyEnd() {
        data.setComponent(creature, new Fearless());
        assertUnaffected();
        data.removeComponent(creature, Fearless.class);
        data.setComponent(creature, new GamblingFearless(0, false, 6));
        assertUnaffected();
        data.setComponent(creature, new GamblingFearless(0, false, 5));
        controller.checkPossessionFear();
        assertNull(data.getComponent(creature, Possessed.class));
    }

    private void assertUnaffected() {
        controller.checkPossessionFear();
        assertNotNull(data.getComponent(creature, Possessed.class));
        assertTrue(events.isEmpty());
    }

    private static <T> T stub(Class<T> type, BiFunction<String, Object[], Object> answer) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> answer.apply(method.getName(), args)));
    }
}
