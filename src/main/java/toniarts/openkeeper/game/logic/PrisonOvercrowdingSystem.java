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
import java.util.HashMap;
import java.util.Map;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.PrisonEscape;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.controller.IMapController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.controller.room.PrisonController;
import toniarts.openkeeper.game.controller.room.storage.RoomPrisonerControl;
import toniarts.openkeeper.game.event.GameEvent.ThingFlag;
import toniarts.openkeeper.game.event.GameEventService;
import toniarts.openkeeper.game.event.GameEventType;
import toniarts.openkeeper.tools.convert.map.Variable;
import toniarts.openkeeper.utils.Point;

/**
 * An overcrowded Prison risks a jail break. Like in DK II (DKII.EXE 0x4E5A70),
 * a Prison takes in prisoners over its safe capacity, and each one taken in
 * over it rolls for a jail break: the chance is the number of prisoners over
 * the safe capacity times OVERCROWDING_JAIL_BREAK_PERCENTAGE_PER_EXTRA_CREATURE.
 * In the jail break every prisoner of the Prison sets off for its door
 * (0x4E2E60, 0x4E2E70).
 */
public final class PrisonOvercrowdingSystem implements IGameLogicUpdatable {

    private final IMapController mapController;
    private final int jailBreakPercentagePerExtraPrisoner;
    private final EntitySet prisoners;
    private final EntitySet escaping;
    private final GameEventService gameEventService;
    private Map<EntityId, Point> openGates = Map.of();

    public PrisonOvercrowdingSystem(EntityData entityData, IMapController mapController,
            Map<Variable.MiscVariable.MiscType, Variable.MiscVariable> gameSettings, GameEventService gameEventService) {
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
        if (escaping.applyChanges()) {
            updateGates();
        }
    }

    // Both a rescuer and overcrowding can start a jail break. The gate is shared by
    // all escapees and independent of the intake bar (DK II 0x473D96, 0x4E35C0).
    // TODO (#1381 S44) Compare opening and closing times with DK II, sync the cues
    // with the gate animation when available, and listen to both in game.
    // A door that a creature opened has made its sound, and it stays open after the jail break (0x514420).
    private void updateGates() {
        Map<EntityId, Point> active = new HashMap<>();
        for (Entity prisoner : escaping) {
            EntityId room = prisoner.get(Stored.class).room;
            if (!active.containsKey(room) && mapController.getRoomController(room) instanceof PrisonController prison
                    && prison.getDoor() != null && !prison.isDoorOpen()) {
                active.put(room, prison.getDoor());
                if (!prison.getDoor().equals(openGates.get(room))) {
                    gameEventService.emit(GameEventType.PRISON_GATE_OPENED, ThingFlag.ROOM, prison.getRoom().getRoomId(), prison.getDoor());
                }
            }
        }
        // A sold or rebuilt Prison may no longer have the gate that opened.
        openGates.forEach((room, door) -> {
            if (!active.containsKey(room) && mapController.getRoomController(room) instanceof PrisonController prison
                    && door.equals(prison.getDoor()) && !prison.isDoorOpen()) {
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
        prisoners.release();
        escaping.release();
    }
}
