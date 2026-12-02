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
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.ObjectsController;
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

class ChickenDeathSoundTest {
    private final DefaultEntityData entityData = new DefaultEntityData();
    private final List<GameEvent> killed = new ArrayList<>();
    private final IKwdFile level = proxy(IKwdFile.class, (name, args) -> switch (name) {
        case "getObject" -> SoundFixtures.object("CHICKEN_BANK");
        default -> null;
    });
    private final ServerGameEventService events = new ServerGameEventService(entityData,
            proxy(PlayerService.class, (name, args) -> {
                if (name.equals("sendEvent") && args[0] == GameEventType.CHICKEN_KILLED) {
                    assertNull(args[7]);
                    assertNotNull(entityData.getComponent((EntityId) args[5], ObjectComponent.class),
                            "Snapshot the event before the chicken is removed");
                    killed.add(new GameEvent((GameEventType) args[0], (GameEvent.ThingFlag) args[1], (int) args[2],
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
    void lethalDamageEmitsOneObjectCueThatSurvivesRemoval() {
        EntityId chicken = object(ObjectsController.OBJECT_CHICKEN_ID);
        entityData.setComponent(chicken, new Damage(10));
        system.processTick(0.25f);
        system.processTick(0.25f);
        assertNull(entityData.getComponent(chicken, ObjectComponent.class));
        assertEquals(1, killed.size());
        GameEvent event = killed.getFirst();
        assertEquals(GameEvent.ThingFlag.OBJECT, event.subjectKind);
        assertEquals(ObjectsController.OBJECT_CHICKEN_ID, event.subjectId);
        assertEquals(List.of(new GameEventSounds.Sound("CHICKEN_BANK", ThingSounds.DESTROYED, new Point(3, 4))),
                GameEventSounds.getSounds(event, level));
    }

    @Test
    void nonlethalDamageAndHealingDoNotPlayTheDeathCue() {
        EntityId chicken = object(ObjectsController.OBJECT_CHICKEN_ID);
        entityData.setComponent(chicken, new Damage(3));
        system.processTick(0.25f);
        assertEquals(7, entityData.getComponent(chicken, Health.class).health);
        entityData.setComponent(chicken, new Damage(-3));
        system.processTick(0.25f);
        assertEquals(10, entityData.getComponent(chicken, Health.class).health);
        assertTrue(killed.isEmpty());
    }

    @Test
    void ordinaryRemovalDoesNotPlayTheDeathCue() {
        EntityId chicken = object(ObjectsController.OBJECT_CHICKEN_ID);
        system.processTick(0.25f);
        entityData.removeEntity(chicken);
        system.processTick(0.25f);
        assertTrue(killed.isEmpty());
    }

    @Test
    void otherDestroyedObjectsDoNotBecomeChickenDeaths() {
        EntityId object = object((short) 4);
        entityData.setComponent(object, new Damage(10));
        system.processTick(0.25f);
        assertNull(entityData.getComponent(object, ObjectComponent.class));
        assertTrue(killed.isEmpty());
    }

    private EntityId object(short objectId) {
        EntityId id = entityData.createEntity();
        entityData.setComponents(id, new ObjectComponent(objectId, null), new Health(10, 10),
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
