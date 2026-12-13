package toniarts.openkeeper.game.sound;

import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.ServerGameEventService;
import toniarts.openkeeper.game.state.session.PlayerService;
import java.util.ArrayList;
import toniarts.openkeeper.game.controller.room.AbstractRoomController;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.event.GameEvent.ThingFlag;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.CreatureSpell;
import toniarts.openkeeper.tools.convert.map.Shot;
import toniarts.openkeeper.tools.convert.map.ShotFixtures;
import toniarts.openkeeper.tools.convert.map.SoundFixtures;
import toniarts.openkeeper.utils.Point;

import com.jme3.math.Vector3f;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The game logic only creates {@link GameEvent}s, what the client makes of them
 * is the client's matter.
 */
class GameEventTest {

        private EntityData entityData;
        private ServerGameEventService service;
        private final List<Object[]> sent = new ArrayList<>();

        @Test
        void creatureReleaseWithMissingDataOrZeroEventStaysSilent() {
                CreatureSpell[] spells = { ShotFixtures.withSoundEvent(ShotFixtures.creatureSpell((short) 1,
                                EnumSet.noneOf(CreatureSpell.CreatureSpellFlag.class),
                                CreatureSpell.AlternativeShot.NONE, (short) 1, 0), 0x115) };
                Shot[] shots = { ShotFixtures.withSoundCategory(ShotFixtures.fireball(), "SHOT_BANK") };
                IKwdFile level = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[] { IKwdFile.class }, (proxy, method, args) -> switch (method.getName()) {
                                        case "getCreatureSpellById" -> spells[0];
                                        case "getShotById" -> shots[0];
                                        default -> null;
                                });
                GameEvent event = new GameEvent(GameEventType.SHOT_LAUNCH, ThingFlag.CREATURE_SPELL, 1,
                                null, 0, null, new Point(2, 3));
                assertEquals(List.of(new GameEventSounds.Sound("SHOT_BANK", 0x115, new Point(2, 3))),
                                GameEventSounds.getSounds(event, level));
                CreatureSpell definition = spells[0];
                spells[0] = null;
                assertTrue(GameEventSounds.getSounds(event, level).isEmpty());
                spells[0] = definition;
                Shot shot = shots[0];
                shots[0] = null;
                assertTrue(GameEventSounds.getSounds(event, level).isEmpty());
                shots[0] = shot;
                ShotFixtures.withSoundEvent(spells[0], 0);
                assertTrue(GameEventSounds.getSounds(event, level).isEmpty());
        }

        @Test
        void aGenericShotLaunchStillUsesItsOrdinaryLaunchEvent() {
                IKwdFile level = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[] { IKwdFile.class },
                                (proxy, method, args) -> method.getName().equals("getShotById")
                                                ? ShotFixtures.withSoundCategory(ShotFixtures.fireball(), "SHOT_BANK")
                                                : null);
                GameEvent event = new GameEvent(GameEventType.SHOT_LAUNCH, ThingFlag.SHOT, 1,
                                null, 0, null, new Point(2, 3));
                assertEquals(List.of(new GameEventSounds.Sound("SHOT_BANK", 0xEF, new Point(2, 3))),
                                GameEventSounds.getSounds(event, level));
        }

        @BeforeEach
        void setUp() {
                entityData = new DefaultEntityData();
                PlayerService playerService = (PlayerService) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[] { PlayerService.class }, (proxy, method, args) -> {
                                        if (method.getName().equals("sendEvent")) {
                                                sent.add(args);
                                        }
                                        return null;
                                });
                service = new ServerGameEventService(entityData, playerService);
        }

        @Test
        void uniquePortalArrivalUsesTheAuthoredPortalBankForEveryoneWithoutAPosition() {
                service.emit(GameEventType.PORTAL_UNIQUE_ARRIVED, ThingFlag.ROOM, 25, (Point) null);
                assertEquals(1, sent.size());
                Object[] args = sent.getFirst();
                assertNull(args[7], "The native request has no owner-only audience gate");
                GameEvent event = new GameEvent((GameEventType) args[0], (ThingFlag) args[1], (int) args[2],
                                (ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]);
                IKwdFile level = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[] { IKwdFile.class },
                                (proxy, method, values) -> method.getName().equals("getRoomById")
                                                && (int) values[0] == 25
                                                                ? SoundFixtures.room("CUSTOM_PORTAL")
                                                                : null);
                assertEquals(List.of(new GameEventSounds.Sound("CUSTOM_PORTAL", 0x34B, null)),
                                GameEventSounds.getSounds(event, level));
                IKwdFile missing = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[] { IKwdFile.class }, (proxy, method, values) -> null);
                assertTrue(GameEventSounds.getSounds(event, missing).isEmpty());
        }

        @Test
        void collectedPayPlaysGoldThenCreatureFeedbackAndWinningsOnlyTheCreature() {
                Point tile = new Point(4, 7);
                IKwdFile level = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[] { IKwdFile.class }, (proxy, method, args) -> switch (method.getName()) {
                                        case "getCreature" -> SoundFixtures.creature("PAID_CREATURE");
                                        case "getObject" ->
                                                (int) args[0] == 1 ? SoundFixtures.object("AUTHORED_GOLD") : null;
                                        default -> throw new AssertionError(method.getName());
                                });
                for (GameEventType type : List.of(GameEventType.CREATURE_COLLECTED_PAY,
                                GameEventType.CREATURE_COLLECTED_WINNINGS)) {
                        service.emit(type, ThingFlag.CREATURE, 7, tile);
                        Object[] args = sent.getLast();
                        assertNull(args[7], "Collection feedback is positional and broadcast");
                        GameEvent event = new GameEvent((GameEventType) args[0], (ThingFlag) args[1], (int) args[2],
                                        (ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]);
                        var happy = new GameEventSounds.Sound("PAID_CREATURE", ThingSounds.CREATURE_HAPPY, tile);
                        assertEquals(type == GameEventType.CREATURE_COLLECTED_PAY
                                        ? List.of(new GameEventSounds.Sound("AUTHORED_GOLD", ThingSounds.PICK_UP, tile),
                                                        happy)
                                        : List.of(happy), GameEventSounds.getSounds(event, level));
                }
        }

        @Test
        void activatedSpecialSoundSurvivesRemovalOfTheCrate() {
                EntityId special = entityData.createEntity();
                entityData.setComponents(special,
                                new ObjectComponent((short) 117, AbstractRoomController.ObjectType.SPECIAL),
                                new Position(0, new Vector3f(2, 1, 3)));
                service.emit(GameEventType.SPECIAL_ACTIVATED, special);
                entityData.removeEntity(special);

                IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[] { IKwdFile.class },
                                (proxy, method, args) -> method.getName().equals("getObject")
                                                ? SoundFixtures.object("CUSTOM_SPECIAL")
                                                : null);
                assertEquals(1, sent.size());
                Object[] args = sent.get(0);
                GameEvent event = new GameEvent((GameEventType) args[0], (ThingFlag) args[1], (int) args[2],
                                (ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]);
                assertEquals(List.of(new GameEventSounds.Sound("CUSTOM_SPECIAL", 0x80, new Point(2, 3))),
                                GameEventSounds.getSounds(event, kwdFile));
                assertEquals(0x84, ThingSounds.getSpecialActivationEvent(118));
                assertEquals(0x310, ThingSounds.getSpecialActivationEvent(128));
                assertEquals(-1, ThingSounds.getSpecialActivationEvent(1));
        }

        @Test
        void terrainCompletionRoutesTheOriginalTerrainBankAtTheWorkedTile() {
                Point tile = new Point(5, 7);
                service.emit(GameEventType.TERRAIN_CONVERTED, ThingFlag.TERRAIN, 2, tile);
                Object[] args = sent.getFirst();
                GameEvent event = new GameEvent((GameEventType) args[0], (ThingFlag) args[1], (int) args[2],
                                (ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]);
                IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[] { IKwdFile.class },
                                (proxy, method, values) -> method.getName().equals("getTerrain")
                                                ? SoundFixtures.terrain((short) values[0] == 2 ? "ORIGINAL_TERRAIN"
                                                                : "FINISHED_WALL")
                                                : null);
                assertEquals(List.of(new GameEventSounds.Sound("ORIGINAL_TERRAIN", ThingSounds.TERRAIN_COMPLETE, tile)),
                                GameEventSounds.getSounds(event, kwdFile));
                assertNull(args[7], "The positional cue is sent to all players");
        }

        @Test
        void workerStorageAcknowledgementUsesTheWorkerBankAndPosition() {
                Point worker = new Point(4, 7);
                service.emit(GameEventType.CREATURE_STORED_ITEM, ThingFlag.CREATURE, 1, worker);
                Object[] args = sent.getFirst();
                GameEvent event = new GameEvent((GameEventType) args[0], (ThingFlag) args[1], (int) args[2],
                                (ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]);
                IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[] { IKwdFile.class },
                                (proxy, method, values) -> method.getName().equals("getCreature")
                                                ? SoundFixtures.creature("WORKER_BANK")
                                                : null);
                assertEquals(List.of(new GameEventSounds.Sound("WORKER_BANK", ThingSounds.CREATURE_STORE_ITEM, worker)),
                                GameEventSounds.getSounds(event, kwdFile));
                assertNull(args[7], "The acknowledgement is positional, not an owner-only announcement");
        }

        @Test
        void heartOpeningKeepsItsPositionAndRecipientAndUsesTheRoomBank() {
                Point centre = new Point(3, 4);
                service.emitToPlayer(GameEventType.DUNGEON_HEART_OPENING, centre, (short) 3);
                assertEquals(1, sent.size());
                Object[] args = sent.getFirst();
                assertEquals(centre, args[6]);
                assertEquals((short) 3, args[7], "Opening audio belongs only to the Heart's keeper");
                GameEvent event = new GameEvent((GameEventType) args[0], (ThingFlag) args[1], (int) args[2],
                                (ThingFlag) args[3], (int) args[4], (EntityId) args[5], (Point) args[6]);
                IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[] { IKwdFile.class },
                                (proxy, method, values) -> switch (method.getName()) {
                                        case "getDungeonHeart" -> SoundFixtures.room("HEART_ROOM_BANK");
                                        case "getObject" -> SoundFixtures.object("CORE_OBJECT_BANK");
                                        default -> null;
                                });
                assertEquals(List.of(new GameEventSounds.Sound("HEART_ROOM_BANK", ThingSounds.OBJECT_CREATE, centre)),
                                GameEventSounds.getSounds(event, kwdFile));
        }

        @Test
        void missingHeartRoomDefinitionDoesNotFallBackToTheCoreObjectBank() {
                IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[] { IKwdFile.class }, (proxy, method, values) -> null);
                GameEvent event = new GameEvent(GameEventType.DUNGEON_HEART_OPENING, null, 0, null, 0, null,
                                new Point(3, 4));
                assertTrue(GameEventSounds.getSounds(event, kwdFile).isEmpty());
        }

        @AfterEach
        void tearDown() {
                entityData.close();
        }

        @Test
        void emitCreatesAnEventForEveryone() {
                service.emit(GameEventType.ROOM_SOLD, ThingFlag.ROOM, 7, new Point(3, 4));

                assertEquals(1, sent.size());
                Object[] args = sent.get(0);
                assertEquals(GameEventType.ROOM_SOLD, args[0]);
                assertEquals(ThingFlag.ROOM, args[1]);
                assertEquals(7, args[2]);
                assertEquals(new Point(3, 4), args[6]);
                assertNull(args[7], "No player means everyone");
        }

        @Test
        void emitToPlayerHasNoPlaceAndIsOnlyForThePlayer() {
                service.emitToPlayer(GameEventType.TILES_TAGGED, (short) 2);

                Object[] args = sent.get(0);
                assertNull(args[6]);
                assertNull(args[1]);
                assertEquals((short) 2, args[7]);
        }

        @Test
        void capturedRoomEventCarriesItsTypeOnlyToTheCapturingPlayer() {
                service.emitToPlayer(GameEventType.ROOM_CAPTURED, ThingFlag.ROOM, 42, (short) 3);
                assertEquals(1, sent.size());
                Object[] args = sent.getFirst();
                assertEquals(GameEventType.ROOM_CAPTURED, args[0]);
                assertEquals(ThingFlag.ROOM, args[1]);
                assertEquals(42, args[2]);
                assertNull(args[6], "Narrator speech is not positional");
                assertEquals((short) 3, args[7]);
        }

        @Test
        void entityEventKnowsTheThingTypeOfTheEntity() {
                EntityId entity = entityData.createEntity();
                entityData.setComponents(entity, new ObjectComponent((short) 5, AbstractRoomController.ObjectType.GOLD),
                                new Position(0, new Vector3f(2.4f, 0, 6.2f)));

                service.emit(GameEventType.SLAPPED, entity);

                Object[] args = sent.get(0);
                assertEquals(ThingFlag.OBJECT, args[1]);
                assertEquals(5, args[2]);
                assertEquals(entity, args[5]);
                assertEquals(new Point(2, 6), args[6]);
        }

        @Test
        void entityThatIsNoThingMakesNoEvent() {
                service.emit(GameEventType.SLAPPED, entityData.createEntity(), new Vector3f());

                assertTrue(sent.isEmpty());
        }

        @Test
        void mentorTellsOfAVampireRisenInTheGraveyard() {
                GameEvent event = new GameEvent(GameEventType.GRAVEYARD_VAMPIRE_RISEN, null, 0, null, 0, null, null);

                assertEquals(List.of(new GameEventSounds.Sound(SoundCategory.SPEECH_MENTOR, MentorType.GRAVE001.getId(),
                                null)),
                                GameEventSounds.getSounds(event, null));
        }

        @Test
        void slappedObjectSquawksOnItsOwnCategory() {
                IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[] { IKwdFile.class },
                                (proxy, method, args) -> method.getName().equals("getObject")
                                                ? SoundFixtures.object("OBJECT_CHICKEN")
                                                : null);
                GameEvent event = new GameEvent(GameEventType.SLAPPED, ThingFlag.OBJECT, 3, null, 0, null,
                                new Point(1, 2));

                List<GameEventSounds.Sound> sounds = GameEventSounds.getSounds(event, kwdFile);

                assertEquals(List.of(
                                new GameEventSounds.Sound("OBJECT_CHICKEN", ThingSounds.SLAP, new Point(1, 2)),
                                new GameEventSounds.Sound("OBJECT_CHICKEN", ThingSounds.OBJECT_SLAPPED,
                                                new Point(1, 2))),
                                sounds);
        }

        @Test
        void handSlapIsNotPositional() {
                GameEvent event = new GameEvent(GameEventType.HAND_SLAP, null, 0, null, 0, null, null);

                List<GameEventSounds.Sound> sounds = GameEventSounds.getSounds(event, null);

                assertEquals(List.of(new GameEventSounds.Sound(GlobalCategory.HAND, ThingSounds.SLAP, null)), sounds);
        }

        @Test
        void mentorTellsOfAPrisonerRisenAsASkeleton() {
                GameEvent event = new GameEvent(GameEventType.PRISON_SKELETON_RISEN, null, 0, null, 0, null, null);

                assertEquals(List.of(new GameEventSounds.Sound(SoundCategory.SPEECH_MENTOR, MentorType.PRISN004.getId(),
                                null)),
                                GameEventSounds.getSounds(event, null));
        }

        @Test
        void mentorTellsOfAnAlarm() {
                GameEvent event = new GameEvent(GameEventType.ALARM_RAISED, null, 0, null, 0, null, null);

                assertEquals(List.of(new GameEventSounds.Sound(SoundCategory.SPEECH_MENTOR, MentorType.MISC077.getId(),
                                null)),
                                GameEventSounds.getSounds(event, null));
        }

        @Test
        void sacrificeSpeechIsTheMentorsTempleSpeech() {
                assertEquals(List.of(new GameEventSounds.Sound(SoundCategory.SPEECH_MENTOR, MentorType.MISC075.getId(),
                                null)),
                                GameEventSounds.getSounds(new GameEvent(GameEventType.SACRIFICE_SPEECH, null, 1, null,
                                                0, null, null), null));
                assertEquals(List.of(new GameEventSounds.Sound(SoundCategory.SPEECH_MENTOR, MentorType.TEMPL019.getId(),
                                null)),
                                GameEventSounds.getSounds(new GameEvent(GameEventType.SACRIFICE_SPEECH, null, 20, null,
                                                0, null, null), null));
                assertTrue(GameEventSounds
                                .getSounds(new GameEvent(GameEventType.SACRIFICE_SPEECH, null, 47, null, 0, null, null),
                                                null)
                                .isEmpty());
        }

        @Test
        void thingWithoutSoundCategoryMakesNoSound() {
                IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[] { IKwdFile.class },
                                (proxy, method, args) -> method.getName().equals("getRoomById")
                                                ? SoundFixtures.room(null)
                                                : null);
                GameEvent event = new GameEvent(GameEventType.ROOM_SOLD, ThingFlag.ROOM, 3, null, 0, null,
                                new Point(1, 1));

                assertTrue(GameEventSounds.getSounds(event, kwdFile).isEmpty());
        }

        @Test
        void shockOnTheElectricChairZapsTheChairAndTheVictimCries() {
                IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(getClass().getClassLoader(),
                                new Class<?>[] { IKwdFile.class },
                                (proxy, method, args) -> switch (method.getName()) {
                                        case "getObject" -> SoundFixtures.object("OBJECT_ELECTRIC_CHAIR");
                                        case "getCreature" -> SoundFixtures.creature("CREATURE_TROLL");
                                        default -> null;
                                });
                GameEvent event = new GameEvent(GameEventType.TORTURE_ELECTROCUTED, ThingFlag.OBJECT, 61,
                                ThingFlag.CREATURE, 10,
                                null, new Point(1, 2));

                assertEquals(List.of(
                                new GameEventSounds.Sound("OBJECT_ELECTRIC_CHAIR", ThingSounds.ELECTRIC_CHAIR_ZAP,
                                                new Point(1, 2)),
                                new GameEventSounds.Sound("CREATURE_TROLL", ThingSounds.CREATURE_ELECTROCUTED,
                                                new Point(1, 2))),
                                GameEventSounds.getSounds(event, kwdFile));
        }

        @Test
        void mentorTellsOfAConversion() {
                GameEvent event = new GameEvent(GameEventType.TORTURE_CONVERTED, null, 0, null, 0, null, null);

                assertEquals(List.of(new GameEventSounds.Sound(SoundCategory.SPEECH_MENTOR, MentorType.TORTC004.getId(),
                                null)),
                                GameEventSounds.getSounds(event, null));
        }

        @Test
        void victimOnTheTortureWheelIsNotInterrupted() {
                assertTrue(GameEventSounds.isExclusive(GameEventType.TORTURE_WHEEL));
        }

        @Test
        void onlyHurtIsExclusive() {
                assertTrue(GameEventSounds.isExclusive(GameEventType.CREATURE_HURT));
                assertFalse(GameEventSounds.isExclusive(GameEventType.CREATURE_DIE));
        }
}
