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

import com.jme3.math.FastMath;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.EntitySet;
import com.simsilica.es.filter.FieldFilter;
import java.util.HashMap;
import java.util.Map;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.PrisonEscape;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.PrisonController;
import toniarts.openkeeper.game.controller.room.storage.RoomPrisonerControl;
import toniarts.openkeeper.game.event.GameEvent.ThingFlag;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * An overcrowded Prison risks a jail break. Like in DK II (DKII.EXE 0x4E5A70),
 * a Prison takes in prisoners over its safe capacity, and each one taken in
 * over it rolls for a jail break: the chance is the number of prisoners over
 * the safe capacity times OVERCROWDING_JAIL_BREAK_PERCENTAGE_PER_EXTRA_CREATURE.
 * In the jail break every prisoner of the Prison sets off for its door
 * (0x4E2E60, 0x4E2E70).
 */
public final class PrisonOvercrowdingSystem implements IGameLogicUpdatable {

    private final EntityData entityData;
    private final EntitySet imps;
    private final Map<EntityId, Point> impTiles = new HashMap<>();
    private final Map<EntityId, Passage> passages = new HashMap<>();

    private final IMapController mapController;
    private final int jailBreakPercentagePerExtraPrisoner;
    private final EntitySet prisoners;
    private final EntitySet escaping;
    private final GameEventService gameEventService;
    private Map<EntityId, Point> openGates = Map.of();
    private double time;

    private record Passage(Point door, double closeAt) {
    }

    public PrisonOvercrowdingSystem(EntityData entityData, short impId, IMapController mapController,
            Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings, GameEventService gameEventService) {
        this.entityData = entityData;
        imps = entityData.getEntities(new FieldFilter<>(CreatureComponent.class, "creatureId", impId),
                CreatureComponent.class, Owner.class, Position.class);
        this.gameEventService = gameEventService;
        this.mapController = mapController;
        jailBreakPercentagePerExtraPrisoner = (int) gameSettings.get(Variable.MiscVariable.MiscType.OVERCROWDING_JAIL_BREAK_PERCENTAGE_PER_EXTRA_CREATURE).getValue();

        prisoners = entityData.getEntities(CreatureImprisoned.class, Stored.class);
        escaping = entityData.getEntities(CreatureImprisoned.class, Stored.class, PrisonEscape.class);
    }

    @Override
    public void processTick(float tpf) {
        if (prisoners.applyChanges()) {
            for (Entity prisoner : prisoners.getAddedEntities()) {
                rollJailBreak(prisoner.get(Stored.class));
            }
        }
        time += tpf;
        boolean changed = escaping.applyChanges();
        changed |= passages.entrySet().removeIf(entry -> time >= entry.getValue().closeAt()
                || !(mapController.getRoomController(entry.getKey()) instanceof PrisonController prison)
                || !entry.getValue().door().equals(prison.getDoor()));
        if (imps.applyChanges()) {
            for (Entity imp : imps.getRemovedEntities()) {
                impTiles.remove(imp.getId());
            }
            for (Entity imp : imps.getAddedEntities()) {
                changed |= checkPassage(imp);
            }
            for (Entity imp : imps.getChangedEntities()) {
                changed |= checkPassage(imp);
            }
        }
        if (changed) {
            updateGates();
        }
    }

    // DK II checks the keeper's delivering Imp at the door (0x4E2940) and
    // the returning Imp just inside it (0x4E29E0). Use the step back onto
    // the door for the latter so a worker idling in the cage stays silent.
    private boolean checkPassage(Entity imp) {
        Point tile = WorldUtils.vectorToPoint(imp.get(Position.class).position);
        Point previous = impTiles.put(imp.getId(), tile);
        if (tile.equals(previous) || !(mapController.getRoomControllerByCoordinates(tile) instanceof PrisonController prison)
                || !tile.equals(prison.getDoor()) || imp.get(Owner.class).ownerId != prison.getOwnerId()
                || entityData.getComponent(imp.getId(), CreatureImprisoned.class) != null) {
            return false;
        }
        boolean leaving = previous != null && previous.x == tile.x && previous.y == tile.y + 1;
        if (!leaving) {
            TaskComponent task = entityData.getComponent(imp.getId(), TaskComponent.class);
            if (!prison.isPrisonOpen() || task == null || task.taskType != TaskType.CARRY_CREATURE_TO_JAIL
                    || task.targetLocation == null || !prison.isCageTile(task.targetLocation)) {
                return false;
            }
        }
        // The native countdown is twice the tick rate (0x4E29CD, 0x4E2AAA).
        passages.put(prison.getEntityId(), new Passage(tile, time + 2));
        return true;
    }

    // Both a rescuer and overcrowding can start a jail break. The gate is shared by
    // all escapees and independent of the intake bar (DK II 0x473D96, 0x4E35C0).
    // TODO (#1381 S44) Compare opening and closing times with DK II, sync the cues
    // with the gate animation when available, and listen to both in game.
    private void updateGates() {
        Map<EntityId, Point> active = new HashMap<>();
        passages.forEach((room, passage) -> active.put(room, passage.door()));
        for (Entity prisoner : escaping) {
            EntityId room = prisoner.get(Stored.class).room;
            if (!active.containsKey(room) && mapController.getRoomController(room) instanceof PrisonController prison
                    && prison.getDoor() != null) {
                active.put(room, prison.getDoor());
            }
        }
        active.forEach((room, door) -> {
            if (!door.equals(openGates.get(room)) && mapController.getRoomController(room) instanceof PrisonController prison) {
                gameEventService.emit(GameEventType.PRISON_GATE_OPENED, ThingFlag.ROOM, prison.getRoom().getRoomId(), door);
            }
        });
        // A sold or rebuilt Prison may no longer have the gate that opened.
        openGates.forEach((room, door) -> {
            if (!active.containsKey(room) && mapController.getRoomController(room) instanceof PrisonController prison
                    && door.equals(prison.getDoor())) {
                gameEventService.emit(GameEventType.PRISON_GATE_CLOSED, ThingFlag.ROOM, prison.getRoom().getRoomId(), door);
            }
        });
        openGates = active;
    }

    private void rollJailBreak(Stored stored) {
        IRoomController room = mapController.getRoomController(stored.room);
        if (room == null || !(room.getObjectControl(ObjectType.PRISONER) instanceof RoomPrisonerControl prison)) {
            return;
        }
        int extraPrisoners = prison.getCurrentCapacity() - prison.getMaxCapacity();
        if (extraPrisoners > 0 && FastMath.rand.nextInt(100) < extraPrisoners * jailBreakPercentagePerExtraPrisoner) {
            prison.breakOut(prisoner -> true);
        }
    }

    @Override
    public void start() {

    }

    @Override
    public void stop() {
        imps.release();
        impTiles.clear();
        passages.clear();
        prisoners.release();
        escaping.release();
    }
}
