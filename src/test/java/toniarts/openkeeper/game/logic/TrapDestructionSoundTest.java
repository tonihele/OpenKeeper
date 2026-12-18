package toniarts.openkeeper.game.logic;

import com.jme3.math.Vector3f;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.Damage;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.TrapComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.entity.IEntityController;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.ServerGameEventService;
import toniarts.openkeeper.game.sound.GameEventSounds;
import toniarts.openkeeper.game.sound.ThingSounds;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.SoundFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.*;

class TrapDestructionSoundTest {
    private final DefaultEntityData entityData = new DefaultEntityData();
    private final List<GameEvent> destroyed = new ArrayList<>();
    private final IKwdFile level = proxy(IKwdFile.class, (name, args) -> switch (name) {
        case "getTrapById" -> SoundFixtures.trap("TRAP_BANK");
        default -> null;
    });
    private final ServerGameEventService events = new ServerGameEventService(entityData,
            proxy(PlayerService.class, (name, args) -> {
                if (name.equals("sendEvent") && args[0] == GameEventType.TRAP_DESTROYED) {
                    assertNull(args[7]);
                    assertNotNull(entityData.getComponent((EntityId) args[5], TrapComponent.class),
                            "Snapshot the event before the trap is removed");
                    destroyed.add(new GameEvent((GameEventType) args[0], (GameEvent.ThingFlag) args[1], (int) args[2],
                            (GameEvent.ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]));
                }
                return null;
            }));
    private final HealthSystem system = new HealthSystem(entityData,
            proxy(IEntityPositionLookup.class, (name, args) -> name.equals("getEntityController")
                    ? proxy(IEntityController.class, (method, values) -> {
                        if (method.equals("remove")) entityData.removeEntity((EntityId) args[0]);
                        return null;
                    }) : null),
            Map.of(MiscType.CREATURE_DYING_STATE_DURATION_SECONDS, variable(MiscType.CREATURE_DYING_STATE_DURATION_SECONDS),
                    MiscType.PRISON_MODIFY_CREATURE_HEALTH_PER_SECOND, variable(MiscType.PRISON_MODIFY_CREATURE_HEALTH_PER_SECOND),
                    MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND, variable(MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND)),
            null, null, proxy(ILevelInfo.class, (name, args) -> name.equals("getLevelData") ? level : null),
            List.of(), null, () -> 0, events);

    @AfterEach
    void close() {
        system.stop();
        entityData.close();
    }

    @Test
    void lethalDamageEmitsOneTrapCueThatSurvivesRemoval() {
        EntityId trap = trap((short) 1);
        entityData.setComponent(trap, new Damage(10));
        system.processTick(0.25f);
        system.processTick(0.25f);
        assertNull(entityData.getComponent(trap, TrapComponent.class));
        assertEquals(1, destroyed.size());
        GameEvent event = destroyed.getFirst();
        assertEquals(GameEvent.ThingFlag.TRAP, event.subjectKind);
        assertEquals((short) 1, event.subjectId);
        assertEquals(List.of(new GameEventSounds.Sound("TRAP_BANK", ThingSounds.DESTROYED, new Point(3, 4))),
                GameEventSounds.getSounds(event, level));
    }

    @Test
    void nonlethalDamageAndHealingDoNotPlayTheDeathCue() {
        EntityId trap = trap((short) 1);
        entityData.setComponent(trap, new Damage(3));
        system.processTick(0.25f);
        assertEquals(7, entityData.getComponent(trap, Health.class).health);
        entityData.setComponent(trap, new Damage(-3));
        system.processTick(0.25f);
        assertEquals(10, entityData.getComponent(trap, Health.class).health);
        assertTrue(destroyed.isEmpty());
    }

    @Test
    void ordinaryRemovalDoesNotPlayTheDeathCue() {
        EntityId trap = trap((short) 1);
        system.processTick(0.25f);
        entityData.removeEntity(trap);
        system.processTick(0.25f);
        assertTrue(destroyed.isEmpty());
    }

    @Test
    void blueprintRemovalHasNoDestructionCue() {
        EntityId blueprint = entityData.createEntity();
        entityData.setComponents(blueprint, new TrapComponent((short) 1),
                new Position(0, new Vector3f(3, 1, 4)));
        system.processTick(0.25f);
        entityData.removeEntity(blueprint);
        system.processTick(0.25f);
        assertTrue(destroyed.isEmpty());
    }

    private EntityId trap(short trapId) {
        EntityId id = entityData.createEntity();
        entityData.setComponents(id, new TrapComponent(trapId), new Health(10, 10),
                new Position(0, new Vector3f(3, 1, 4)));
        return id;
    }

    private static toniarts.openkeeper.tools.convert.map.Variable.MiscVariable variable(MiscType type) {
        return CreatureSleepFixtures.variable(type, 1);
    }

    private interface Call { Object invoke(String name, Object[] args); }
    private static <T> T proxy(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> call.invoke(method.getName(), args)));
    }
}
