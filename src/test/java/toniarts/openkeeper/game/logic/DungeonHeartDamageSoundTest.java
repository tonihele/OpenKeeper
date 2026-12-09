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
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.Damage;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.ILevelInfo;
import toniarts.openkeeper.game.controller.entity.IEntityController;
import toniarts.openkeeper.game.controller.room.FiveByFiveRotatedController;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEvent.ThingFlag;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.ServerGameEventService;
import toniarts.openkeeper.game.sound.GameEventSounds;
import toniarts.openkeeper.game.state.session.PlayerService;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.Room;
import toniarts.openkeeper.tools.convert.map.SoundFixtures;
import toniarts.openkeeper.tools.convert.map.Variable.MiscVariable.MiscType;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.*;

class DungeonHeartDamageSoundTest {

    private final DefaultEntityData entityData = new DefaultEntityData();
    private final List<GameEvent> sent = new ArrayList<>();
    private double gameTime = 10;
    private Room heartDefinition = SoundFixtures.room("HEART_ROOM_BANK");
    private final IKwdFile level = proxy(IKwdFile.class, (name, args) -> switch (name) {
        case "getDungeonHeart" -> heartDefinition;
        case "getObject" -> SoundFixtures.object("OBJECT_BANK");
        case "getCreature" -> CreatureSleepFixtures.sleeper(0);
        default -> null;
    });
    private final ServerGameEventService events = new ServerGameEventService(entityData,
            proxy(PlayerService.class, (name, args) -> {
                if (name.equals("sendEvent")) {
                    assertNull(args[7], "The damage sound is positional and sent to everyone");
                    sent.add(new GameEvent((GameEventType) args[0], (ThingFlag) args[1], (int) args[2],
                            (ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]));
                }
                return null;
            }));
    private final HealthSystem system = new HealthSystem(entityData,
            proxy(IEntityPositionLookup.class, (name, args) -> name.equals("getEntityController")
                    ? proxy(IEntityController.class, (method, values) -> {
                        if (method.equals("remove")) entityData.removeEntity((EntityId) args[0]);
                        return null;
                    }) : null),
            Map.of(MiscType.CREATURE_DYING_STATE_DURATION_SECONDS, CreatureSleepFixtures.variable(MiscType.CREATURE_DYING_STATE_DURATION_SECONDS, 1),
                    MiscType.PRISON_MODIFY_CREATURE_HEALTH_PER_SECOND, CreatureSleepFixtures.variable(MiscType.PRISON_MODIFY_CREATURE_HEALTH_PER_SECOND, 1),
                    MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND, CreatureSleepFixtures.variable(MiscType.MODIFY_HEALTH_OF_CREATURE_IN_LAIR_PER_SECOND, 1)),
            null, null, proxy(ILevelInfo.class, (name, args) -> name.equals("getLevelData") ? level : null),
            List.of(), null, () -> gameTime, events);

    @AfterEach
    void close() {
        system.stop();
        entityData.close();
    }

    @Test
    void heartDamageUsesItsRoomBankAndPositionOncePerDamageApplication() {
        EntityId heart = object(FiveByFiveRotatedController.OBJECT_HEART_ID);
        entityData.setComponent(heart, new Damage(4));
        system.processTick(0.25f);
        system.processTick(0.25f);

        assertEquals(96, entityData.getComponent(heart, Health.class).health);
        assertEquals(1, sent.size());
        GameEvent event = sent.getFirst();
        assertEquals(GameEventType.CREATURE_HURT, event.type);
        assertEquals(ThingFlag.OBJECT, event.subjectKind);
        assertEquals(heart, event.entity);
        assertEquals(List.of(new GameEventSounds.Sound("HEART_ROOM_BANK", 0x329, new Point(4, 7))),
                GameEventSounds.getSounds(event, level));
        assertTrue(GameEventSounds.isExclusive(event.type), "Repeated hits retain the existing per-Heart voice policy");
    }

    @Test
    void healingZeroDamageAndInitialHealthDoNotRequestDamageAudio() {
        EntityId heart = object(FiveByFiveRotatedController.OBJECT_HEART_ID);
        entityData.setComponent(heart, new Health(80, 100));
        system.processTick(0.25f);
        entityData.setComponent(heart, new Damage(-10));
        system.processTick(0.25f);
        entityData.setComponent(heart, new Damage(0));
        system.processTick(0.25f);

        assertEquals(90, entityData.getComponent(heart, Health.class).health);
        assertTrue(sent.isEmpty());
    }

    @Test
    void gameTimeZeroSuppressesTheHeartSoundWithoutDiscardingItsDamage() {
        gameTime = 0;
        EntityId heart = object(FiveByFiveRotatedController.OBJECT_HEART_ID);
        entityData.setComponent(heart, new Damage(10));
        system.processTick(0.25f);
        assertEquals(90, entityData.getComponent(heart, Health.class).health);
        assertTrue(sent.isEmpty());

        gameTime = 1;
        entityData.setComponent(heart, new Damage(10));
        system.processTick(0.25f);
        assertEquals(80, entityData.getComponent(heart, Health.class).health);
        assertEquals(1, sent.size());
    }

    @Test
    void otherObjectsAndCreaturesKeepTheirHurtEventsAtGameTimeZero() {
        gameTime = 0;
        EntityId other = object((short) 1);
        EntityId creature = entityData.createEntity();
        CreatureComponent creatureType = new CreatureComponent();
        creatureType.creatureId = 13; // A creature type can share the Heart object's numeric ID.
        entityData.setComponents(creature, creatureType, new Health(100, 100),
                new Position(0, new Vector3f(2, 0, 3)));
        entityData.setComponent(other, new Damage(1));
        entityData.setComponent(creature, new Damage(1));
        system.processTick(0.25f);

        assertEquals(2, sent.size());
        GameEvent objectEvent = sent.stream().filter(event -> other.equals(event.entity)).findFirst().orElseThrow();
        GameEvent creatureEvent = sent.stream().filter(event -> creature.equals(event.entity)).findFirst().orElseThrow();
        assertEquals(ThingFlag.CREATURE, creatureEvent.subjectKind);
        assertEquals(GameEventType.CREATURE_HURT, creatureEvent.type);
        assertTrue(GameEventSounds.getSounds(creatureEvent, level).isEmpty(), "A creature must not use the Heart room bank");
        assertEquals(List.of(new GameEventSounds.Sound("OBJECT_BANK", 0xDB, new Point(4, 7))),
                GameEventSounds.getSounds(objectEvent, level));
    }

    @Test
    void aMissingHeartDefinitionDoesNotFallBackToTheObjectOrCreatureCue() {
        heartDefinition = null;
        EntityId heart = object(FiveByFiveRotatedController.OBJECT_HEART_ID);
        entityData.setComponent(heart, new Damage(1));
        system.processTick(0.25f);

        assertEquals(1, sent.size());
        assertTrue(GameEventSounds.getSounds(sent.getFirst(), level).isEmpty());
    }

    @Test
    void finalHitKeepsItsDamageCueAfterTheCoreIsRemoved() {
        EntityId heart = object(FiveByFiveRotatedController.OBJECT_HEART_ID);
        entityData.setComponent(heart, new Damage(100));
        system.processTick(0.25f);
        system.processTick(0.25f);

        assertNull(entityData.getComponent(heart, ObjectComponent.class));
        assertEquals(1, sent.size());
        assertEquals(List.of(new GameEventSounds.Sound("HEART_ROOM_BANK", 0x329, new Point(4, 7))),
                GameEventSounds.getSounds(sent.getFirst(), level));
    }

    private EntityId object(short id) {
        EntityId entity = entityData.createEntity();
        entityData.setComponents(entity, new ObjectComponent(id, null), new Health(100, 100),
                new Position(0, new Vector3f(4, 1, 7)));
        return entity;
    }

    private interface Answer {
        Object call(String name, Object[] args);
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, Answer answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> answer.call(method.getName(), args));
    }
}
