/*
 * Copyright (C) 2014-2018 OpenKeeper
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

import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import toniarts.openkeeper.common.RoomInstance;
import toniarts.openkeeper.game.component.CaptureMark;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureMood;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Death;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.InHand;
import toniarts.openkeeper.game.component.KeeperInformation;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.controller.ICreaturesController;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.controller.entity.EntityController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.event.GameEvent;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.GameTimeCounter;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.Utils;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Handles creatures torturing. When enough... persuasion has been received... join the player army
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class CreatureTorturingSystem extends GameTimeCounter {

    /**
     * What a torture victim can tell about its keeper. The numbers are DK
     * II's. OpenKeeper has no panel that shows the keeper information, the
     * victim only tells it once.
     */
    private static final int INFO_ARTISAN = 3;
    private static final int INFO_THINKER = 4;
    private static final int INFO_FIGHTER = 5;
    private static final int INFO_ARTISAN_2 = 7;
    private static final int INFO_FIGHTER_2 = 8;
    private static final int INFO_THINKER_2 = 9;
    private static final int INFO_ANY = 10;
    private static final int INFO_ROOM = 11;

    private static final short TORTURE_COALS_OBJECT_ID = 62;
    private static final short TORTURE_WATER_OBJECT_ID = 63;

    private final EntityData entityData;
    private final ICreaturesController creaturesController;
    private final IMapController mapController;
    private final GameEventService gameEventService;
    private final int chanceOfDyingWhenConverted;
    private final EntitySet torturedEntities;
    private final EntitySet keeperInformation;
    private final Random random;
    private final double tortureInterval;
    private final Map<EntityId, IRoomController> chambersByVictim = new HashMap<>();

    /**
     * The torture
     *
     * @param entityData the entity data
     * @param creaturesController the creatures, for converting the victims
     * @param mapController the map, for the chambers
     * @param gameEventService the game events
     * @param gameSettings the level variables
     * @param ticksPerSecond the level's ticks per second
     */
    public CreatureTorturingSystem(EntityData entityData, ICreaturesController creaturesController, IMapController mapController,
            GameEventService gameEventService, Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings,
            int ticksPerSecond) {
        this(entityData, creaturesController, mapController, gameEventService, gameSettings, ticksPerSecond, new Random());
    }

    CreatureTorturingSystem(EntityData entityData, ICreaturesController creaturesController, IMapController mapController,
            GameEventService gameEventService, Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings,
            int ticksPerSecond, Random random) {
        this.random = random;
        tortureInterval = getTortureInterval(ticksPerSecond);
        this.entityData = entityData;
        this.gameEventService = gameEventService;
        this.creaturesController = creaturesController;
        this.mapController = mapController;
        chanceOfDyingWhenConverted = (int) gameSettings.get(Variable.MiscVariable.MiscType.TORTURE_CHANCE_OF_DYING_WHEN_CONVERTED).getValue();

        // Mind the position also here, since the player may move tortured entities between torture rooms, kinda still tortured but not counting towards death at the time
        // It is read per tick instead of being in the set, a set gets every change of its components, and Position changes with every step of every creature
        torturedEntities = entityData.getEntities(CreatureTortured.class, CreatureComponent.class, Owner.class);
        keeperInformation = entityData.getEntities(KeeperInformation.class);
    }

    @Override
    public void processTick(float tpf) {
        super.processTick(tpf);
        // Add new & remove old
        if (torturedEntities.applyChanges()) {
            processRemovedEntities(torturedEntities.getRemovedEntities());
        }

        // Process ticks
        for (Entity entity : torturedEntities) {
            // Keep track of the chamber on every tick, the room may be gone before the next check
            Position position = entityData.getComponent(entity.getId(), Position.class);
            IRoomController chamber = position != null ? getChamber(entity, position) : null;
            CreatureTortured creatureTortured = entity.get(CreatureTortured.class);
            if (chamber != null) {
                playTortureSounds(entity, creatureTortured.device, position, chamber);
            }
            // Like in DK II, the torture works once a second, and that second takes a tick more (0x47B590)
            if (timeElapsed - creatureTortured.tortureCheckTime < tortureInterval || chamber == null) {
                continue;
            }

            CreatureComponent creatureComponent = entity.get(CreatureComponent.class);
            Owner owner = entity.get(Owner.class);
            short playerId = chamber.getRoomInstance().getOwnerId();
            double tortureCheckTime = creatureTortured.tortureCheckTime + tortureInterval;

            tortureForASecond(entity.getId(), owner.ownerId == playerId);

            if (creatureTortured.timeTortured + 1 >= creatureComponent.tortureTimeToConvert) {
                if (owner.ownerId != playerId) {

                    // Some die instead, the torture starts over for them until death comes
                    if (Utils.getRandom().nextInt(100) < chanceOfDyingWhenConverted) {
                        Health health = entityData.getComponent(entity.getId(), Health.class);
                        if (health != null) {
                            EntityController.setDamage(entityData, entity.getId(), health.health);
                        }
                        entity.set(new CreatureTortured(0, tortureCheckTime, creatureTortured.healthCheckTime, creatureTortured.device));
                        continue;
                    }

                    // Convert!
                    entityData.removeComponent(entity.getId(), CreatureTortured.class);
                    leaveDevice(entity.getId());
                    creaturesController.createController(entity.getId()).convertCreature(playerId);

                    // It is ours now, our capture mark comes off (0x4F2800)
                    CaptureMark mark = entityData.getComponent(entity.getId(), CaptureMark.class);
                    if (mark != null) {
                        entityData.setComponent(entity.getId(), new CaptureMark(mark.players & ~(1 << playerId)));
                    }

                    // The mentor tells both keepers, like DK II (CRoom_sub_4F2800)
                    gameEventService.emitToPlayer(GameEventType.TORTURE_CONVERTED_BY_ENEMY, owner.ownerId);
                    gameEventService.emitToPlayer(GameEventType.TORTURE_CONVERTED, playerId);
                    continue;
                }
            }

            entity.set(new CreatureTortured(creatureTortured.timeTortured + 1, tortureCheckTime, creatureTortured.healthCheckTime, creatureTortured.device));
        }
    }

    /**
     * How long a second of torture takes. DK II counts a byte down from the
     * ticks per second to 0 and only on the tick it finds 0 does it change the
     * victim's health and mood and add a second to its torture time, so the
     * second takes a tick more (DKII.EXE 0x47B590). The conversion comes after
     * the victim's torture time to convert in these seconds.
     *
     * @param ticksPerSecond the level's ticks per second
     * @return the length of a second of torture, in seconds
     */
    public static double getTortureInterval(int ticksPerSecond) {
        return (ticksPerSecond + 1) / (double) ticksPerSecond;
    }

    /**
     * A second of torture. Like in DK II, the keeper's own victim gets its
     * torture mood change, which a Mistress enjoys. The health change is done
     * by the health system.
     */
    private void tortureForASecond(EntityId victim, boolean ownCreature) {
        if (!ownCreature) {
            return;
        }
        Creature creature = creaturesController.createController(victim).getCreature();
        CreatureMood mood = entityData.getComponent(victim, CreatureMood.class);
        if (creature == null || mood == null || creature.getAttributes().getTortureMoodChange() == 0
                || (creature.getFlags2() != null && creature.getFlags2().contains(Creature.CreatureFlag2.IS_EMOTIONLESS))) {
            return;
        }
        entityData.setComponent(victim, mood.add(CreatureMood.REASON_OTHER, creature.getAttributes().getTortureMoodChange()));
    }

    /**
     * A victim on a torture device is heard like in DK II (CreatureInstance_cpp_499300): each shock of the
     * Electric Chair zaps, on the same tick as the victim turns into its skeleton, and on a wheel the victim
     * cries out all the time. Over a trough of coals or water it only cries out when it is dipped, with its
     * splash.
     */
    private void playTortureSounds(Entity victim, EntityId device, Position position, IRoomController chamber) {
        ObjectComponent deviceObject = device != null ? entityData.getComponent(device, ObjectComponent.class) : null;
        if (deviceObject == null) {
            return;
        }
        if (deviceObject.objectId != CreatureViewSystem.ELECTRIC_CHAIR_OBJECT_ID) {
            if (!isOverTrough(position, chamber)) {
                gameEventService.emit(GameEventType.TORTURE_WHEEL, victim.getId());
            }
            return;
        }
        CreatureViewState view = entityData.getComponent(victim.getId(), CreatureViewState.class);
        if (view != null && CreatureViewSystem.isShockDue(view, timeElapsed)) {
            gameEventService.emitAt(GameEventType.TORTURE_ELECTROCUTED, GameEvent.ThingFlag.OBJECT, deviceObject.objectId,
                    victim.getId(), position.position);
        }
    }

    private boolean isOverTrough(Position position, IRoomController chamber) {
        Point tile = WorldUtils.vectorToPoint(position.position);
        for (EntityId furniture : chamber.getWallFurniture()) {
            ObjectComponent object = entityData.getComponent(furniture, ObjectComponent.class);
            if (object != null && (object.objectId == TORTURE_COALS_OBJECT_ID || object.objectId == TORTURE_WATER_OBJECT_ID)
                    && tile.equals(WorldUtils.vectorToPoint(entityData.getComponent(furniture, Position.class).position))) {
                return true;
            }
        }
        return false;
    }

    private IRoomController getChamber(Entity entity, Position position) {
        IRoomController chamber = mapController.getRoomControllerByCoordinates(WorldUtils.vectorToPoint(position.position));
        if (chamber == null || !chamber.hasObjectControl(AbstractRoomController.ObjectType.TORTUREE)) {
            return null;
        }
        chambersByVictim.put(entity.getId(), chamber);
        return chamber;
    }

    /**
     * The victim is no longer tortured: it died, was picked up, or the chamber
     * set it free. Like in DK II, a chamber sets its victims free when it is
     * sold or destroyed, and when it is built again with no device left for
     * the victim (0x4F1F10 puts each victim in state 0x88, 0x484CE0, which
     * finds no device and falls back to state 1, where 0x4773D0 clears the
     * torturer's hold +0x3CB)
     */
    private void processRemovedEntities(Set<Entity> entities) {
        for (Entity entity : entities) {
            EntityId victim = entity.getId();
            IRoomController chamber = chambersByVictim.get(victim);
            if (chamber == null) {
                continue;
            }
            leaveDevice(victim);

            // A victim moved by the keeper is in another state by now
            CreatureAi ai = entityData.getComponent(victim, CreatureAi.class);
            boolean leftWithoutDevice = ai != null && ai.getCreatureState() == CreatureState.TORTURED
                    && entityData.getComponent(victim, CreatureTortured.class) == null;

            // An enemy tortured to death tells something about its keeper
            Owner owner = entityData.getComponent(victim, Owner.class);
            short playerId = chamber.getRoomInstance().getOwnerId();
            CreatureComponent creatureComponent = entityData.getComponent(victim, CreatureComponent.class);
            if (entityData.getComponent(victim, Death.class) != null && owner != null && creatureComponent != null
                    && owner.ownerId != playerId) {
                revealInformation(playerId, owner.ownerId, creaturesController.createController(victim).getCreature());
            }

            if (!chamber.getRoomInstance().isDestroyed() && !leftWithoutDevice
                    || entityData.getComponent(victim, Death.class) != null
                    || entityData.getComponent(victim, InHand.class) != null
                    || entityData.getComponent(victim, CreatureComponent.class) == null) {
                continue;
            }

            // Set free
            entityData.setComponent(victim, new Owner(owner.ownerId, owner.ownerId));
            creaturesController.createController(victim).getStateMachine().changeState(CreatureState.IDLE);
        }
    }

    /**
     * Like in DK II, the victim tells one thing its keeper's torturer does not
     * know yet, picked at random. Depending on its job, a creature knows two
     * things about its keeper, any creature one more, and it can always tell
     * where one of the keeper's rooms is. OpenKeeper reveals the room, a
     * room not revealed this way yet. What the torturer knows is kept in a
     * KeeperInformation entity.
     *
     * @param playerId the torturer
     * @param victimOwnerId the keeper of the victim
     * @param creature the victim
     */
    private void revealInformation(short playerId, short victimOwnerId, Creature creature) {
        Entity entity = getKeeperInformation(playerId, victimOwnerId);
        KeeperInformation known = entity.get(KeeperInformation.class);
        List<Integer> info = new ArrayList<>(4);
        for (int item : getInformation(creature)) {
            if (!known.told.contains(item)) {
                info.add(item);
            }
        }
        info.add(INFO_ROOM);

        int item = info.get(random.nextInt(info.size()));
        if (item != INFO_ROOM) {
            Set<Integer> told = new HashSet<>(known.told);
            told.add(item);
            entity.set(new KeeperInformation(playerId, victimOwnerId, told, known.roomsRevealed));
            return;
        }

        for (IRoomController room : mapController.getRoomControllers()) {
            RoomInstance roomInstance = room.getRoomInstance();
            if (roomInstance.getOwnerId() == victimOwnerId && !roomInstance.isDestroyed()
                    && !known.roomsRevealed.contains(room.getEntityId())) {
                Set<EntityId> roomsRevealed = new HashSet<>(known.roomsRevealed);
                roomsRevealed.add(room.getEntityId());
                entity.set(new KeeperInformation(playerId, victimOwnerId, known.told, roomsRevealed));
                mapController.revealTiles(new ArrayList<Point>(roomInstance.getCoordinates()), playerId);
                return;
            }
        }
    }

    private Entity getKeeperInformation(short playerId, short keeperId) {
        keeperInformation.applyChanges();
        for (Entity entity : keeperInformation) {
            KeeperInformation known = entity.get(KeeperInformation.class);
            if (known.playerId == playerId && known.keeperId == keeperId) {
                return entity;
            }
        }

        EntityId entityId = entityData.createEntity();
        entityData.setComponent(entityId, new KeeperInformation(playerId, keeperId, Set.of(), Set.of()));
        keeperInformation.applyChanges();
        return keeperInformation.getEntity(entityId);
    }

    private static int[] getInformation(Creature creature) {
        Creature.JobClass jobClass = (creature != null ? creature.getJobClass() : null);
        if (jobClass == null) {
            return new int[]{INFO_ANY};
        }
        return switch (jobClass) {
            case ARTISAN ->
                new int[]{INFO_ARTISAN, INFO_ARTISAN_2, INFO_ANY};
            case THINKER ->
                new int[]{INFO_THINKER, INFO_THINKER_2, INFO_ANY};
            case FIGHTER ->
                new int[]{INFO_FIGHTER, INFO_FIGHTER_2, INFO_ANY};
            default ->
                new int[]{INFO_ANY};
        };
    }

    private void leaveDevice(EntityId victim) {
        IRoomController chamber = chambersByVictim.remove(victim);
        if (chamber != null) {
            chamber.getObjectControl(AbstractRoomController.ObjectType.TORTUREE).removeItem(victim);
        }
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        torturedEntities.release();
        keeperInformation.release();
        chambersByVictim.clear();
    }

}
