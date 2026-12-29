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
import com.simsilica.es.EntityId;
import com.simsilica.es.base.DefaultEntityData;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.ObjectViewState;
import toniarts.openkeeper.game.component.ObjectViewState.GameObjectAnimState;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Spin;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.component.TrainingBlow;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Creature.AnimationType;
import toniarts.openkeeper.tools.convert.map.CreatureSleepFixtures;
import toniarts.openkeeper.tools.convert.map.GameLevel;
import toniarts.openkeeper.tools.convert.map.GameObject;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.tools.convert.map.TrainingDummyFixtures;
import toniarts.openkeeper.utils.Point;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The training dummy recoils from the trainee's blows
 */
class TrainingDummySystemTest {

    private static final float TICK = 0.25f;
    private static final short DUMMY_OBJECT = 14;
    private static final short GOBLIN = 7;
    private static final Point DUMMY_TILE = new Point(2, 2);

    private final DefaultEntityData entityData = new DefaultEntityData();
    private final EntityId dummy = entityData.createEntity();
    private final double[] gameTime = new double[1];
    private final List<Object> effects = new ArrayList<>();
    private final List<String> sounds = new ArrayList<>();
    private final TrainingDummySystem system;

    TrainingDummySystemTest() {
        entityData.setComponents(dummy, new Position(0, new Vector3f(DUMMY_TILE.x, 0, DUMMY_TILE.y)),
                new ObjectViewState(DUMMY_OBJECT, GameObject.State.NONE, GameObjectAnimState.MESH_RESOURCE, true));

        // The Training Dummy's recoil, as in DK II's data: 20 frames at 30 fps
        GameObject dummyObject = TrainingDummyFixtures.trainingDummy(DUMMY_OBJECT, 20, 30);

        // A Goblin's blow lands 0.75 seconds into its swing of 15 + 28 + 15 frames at 30 fps
        Creature goblin = CreatureSleepFixtures.sleeper(0);
        CreatureSleepFixtures.setShotDelay(goblin, 0.75f);
        CreatureSleepFixtures.setSwing(goblin, AnimationType.MELEE_ATTACK, 28, 30, 15, 15);
        GameLevel level = CreatureSleepFixtures.level(4);
        IKwdFile kwdFile = (IKwdFile) Proxy.newProxyInstance(
                IKwdFile.class.getClassLoader(), new Class<?>[]{IKwdFile.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getObject" -> ((Integer) args[0]) == DUMMY_OBJECT ? dummyObject : null;
                    case "getCreature" -> goblin;
                    case "getGameLevel" -> level;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        IRoomController trainingRoom = (IRoomController) Proxy.newProxyInstance(
                IRoomController.class.getClassLoader(), new Class<?>[]{IRoomController.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getFloorFurniture" -> Set.of(dummy);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        IMapController mapController = (IMapController) Proxy.newProxyInstance(
                IMapController.class.getClassLoader(), new Class<?>[]{IMapController.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getRoomControllerByCoordinates" -> DUMMY_TILE.equals(args[0]) ? trainingRoom : null;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        IGameTimer gameTimer = () -> gameTime[0];
        GameEventService gameEventService = (GameEventService) Proxy.newProxyInstance(
                GameEventService.class.getClassLoader(), new Class<?>[]{GameEventService.class}, (proxy, method, args) -> {
                    if (method.getName().equals("emitEffect")) {
                        effects.add(args[0]);
                        effects.add(args[1]);
                    } else {
                        sounds.add(args[0] + " " + args[1].equals(dummy) + " " + gameTime[0]);
                    }
                    return null;
                });
        system = new TrainingDummySystem(entityData, kwdFile, mapController, gameTimer, gameEventService);
    }

    @Test
    void dummyRecoilsWhenTheBlowLands() {
        trainee(AnimationType.MELEE_ATTACK);

        // DK II lands the blow the creature's shot delay into the swing (0x498CA0). The goblin is seen swinging on the
        // first tick, at 0.25 seconds
        tick(0.75f);
        assertEquals(GameObjectAnimState.MESH_RESOURCE, dummyAnimation());
        tick(TICK);
        assertEquals(GameObjectAnimState.ADDITIONAL_RESOURCE_1, dummyAnimation());
    }

    /**
     * DKII.EXE 0x4A13F0 plays the dummy's misc effect, the Straw Flying
     * Effect, at the dummy when it is hit
     */
    @Test
    void strawFliesFromTheDummyWhenTheBlowLands() {
        trainee(AnimationType.MELEE_ATTACK);

        tick(0.75f);
        assertEquals(List.of(), effects);
        tick(TICK);
        assertEquals(List.of(80, new Vector3f(DUMMY_TILE.x, 0, DUMMY_TILE.y)), effects);
    }

    /**
     * DKII.EXE 0x4A13F0 plays the sound of the dummy's own bank with the blow
     */
    @Test
    void theDummyIsHeardWhenTheBlowLands() {
        trainee(AnimationType.MELEE_ATTACK);

        tick(3);
        assertEquals(List.of("TRAINING_DUMMY_HIT true 1.0"), sounds);
    }

    @Test
    void dummyStandsStillAfterTheRecoil() {
        trainee(AnimationType.MELEE_ATTACK);
        tick(1);

        // The recoil lasts 20 frames at 30 fps, 0.67 seconds
        tick(TICK * 2);
        assertEquals(GameObjectAnimState.ADDITIONAL_RESOURCE_1, dummyAnimation());
        tick(TICK);
        assertEquals(GameObjectAnimState.MESH_RESOURCE, dummyAnimation());
    }

    @Test
    void everyBlowSpinsTheDummyOnce() {
        trainee(AnimationType.MELEE_ATTACK);
        tick(1);
        assertEquals(GameObject.State.SPINNING, entityData.getComponent(dummy, ObjectViewState.class).state);

        // The spin lasts 21 ticks (0x4A13F0), longer than the recoil, and the end of the recoil doesn't start it over
        assertEquals(1 + 21 * TICK, entityData.getComponent(dummy, Spin.class).endTime);
        tick(1);
        assertEquals(GameObject.State.NONE, entityData.getComponent(dummy, ObjectViewState.class).state);
        assertEquals(1 + 21 * TICK, entityData.getComponent(dummy, Spin.class).endTime);
    }

    @Test
    void traineeSwingsOnceThenPicksANewSpot() {
        EntityId goblin = trainee(AnimationType.MELEE_ATTACK);
        tick(1);

        // DK II goes back to picking a spot when the swing has played out (0x4857F0, 0x485310), a turn after the turn
        // its last frame is reached: 9 turns after it started. No second blow follows on the same spot
        TrainingBlow blow = entityData.getComponent(goblin, TrainingBlow.class);
        assertEquals(TrainingBlow.LANDED, blow.nextBlowTime);
        assertEquals(TICK + 9 * TICK, blow.swingEndTime);
        tick(3.0f);
        assertEquals(GameObjectAnimState.MESH_RESOURCE, dummyAnimation());

        // Walking to the new spot clears it, the next swing is scheduled afresh
        entityData.setComponent(goblin, new CreatureViewState(GOBLIN, 0, AnimationType.WALK));
        tick(TICK);
        assertNull(entityData.getComponent(goblin, TrainingBlow.class));
    }

    @Test
    void walkingTraineeDoesNotHitTheDummy() {
        trainee(AnimationType.WALK);

        tick(5);
        assertEquals(GameObjectAnimState.MESH_RESOURCE, dummyAnimation());
    }

    private EntityId trainee(AnimationType animation) {
        EntityId goblin = entityData.createEntity();
        entityData.setComponents(goblin,
                new TaskComponent(1, null, DUMMY_TILE, TaskType.TRAIN, 0, true),
                new CreatureViewState(GOBLIN, 0, animation));
        return goblin;
    }

    private void tick(float seconds) {
        for (int i = 0; i < Math.round(seconds / TICK); i++) {
            gameTime[0] += TICK;
            system.processTick(TICK);
        }
    }

    private GameObjectAnimState dummyAnimation() {
        return entityData.getComponent(dummy, ObjectViewState.class).animState;
    }

}
