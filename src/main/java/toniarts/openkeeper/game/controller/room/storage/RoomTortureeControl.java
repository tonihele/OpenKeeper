/*
 * Copyright (C) 2014-2016 OpenKeeper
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
package toniarts.openkeeper.game.controller.room.storage;

import com.jme3.math.Vector3f;
import com.jme3.math.Vector2f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import com.simsilica.es.filter.FieldFilter;
import toniarts.openkeeper.utils.Point;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import toniarts.openkeeper.game.component.CreatureComponent;
import toniarts.openkeeper.game.component.CreatureAi;
import toniarts.openkeeper.game.component.CreatureImprisoned;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.controller.creature.CreatureState;
import toniarts.openkeeper.game.component.CreatureTortured;
import toniarts.openkeeper.game.component.Health;
import toniarts.openkeeper.game.component.ObjectComponent;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.Stored;
import toniarts.openkeeper.game.component.TaskComponent;
import toniarts.openkeeper.game.controller.IGameTimer;
import toniarts.openkeeper.game.controller.entity.EntityController;
import toniarts.openkeeper.game.controller.room.AbstractRoomController.ObjectType;
import toniarts.openkeeper.game.controller.room.IRoomController;
import toniarts.openkeeper.game.task.TaskType;
import toniarts.openkeeper.tools.convert.map.Creature;
import toniarts.openkeeper.tools.convert.map.IKwdFile;
import toniarts.openkeeper.utils.WorldUtils;

/**
 * Holds out the creatures tortured in a room
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public abstract class RoomTortureeControl extends AbstractRoomObjectControl<EntityId> {

    private static final short ELECTRIC_CHAIR_OBJECT_ID = 61;
    private static final short TORTURE_COALS_OBJECT_ID = 62;
    private static final short TORTURE_WATER_OBJECT_ID = 63;

    private final IGameTimer gameTimer;
    private boolean destroyed;

    public RoomTortureeControl(IKwdFile kwdFile, IRoomController parent, EntityData entityData, IGameTimer gameTimer) {
        super(kwdFile, parent, entityData, gameTimer, ObjectType.TORTUREE);
        this.gameTimer = gameTimer;
    }

    @Override
    protected int getObjectsPerTile() {
        return 1;
    }

    /**
     * Puts a victim on a torture device. Like in DK II, each device holds one
     * victim. The victim goes on the free device closest to where it was
     * dropped.
     *
     * @param torturee the victim
     * @param p where the victim was dropped, may be {@code null}
     * @return the device the victim is on, {@code null} if every device is
     * taken
     */
    @Override
    public synchronized EntityId addItem(EntityId torturee, Point p) {
        return reserveDevice(torturee, p == null ? null : WorldUtils.pointToVector2f(p), false);
    }

    /**
     * Admits a drop only on the selected device's tile and within its native
     * entry distance. Stores admission under the same room lock used for removal and
     * reconstruction. Callers may notify scripts after success; device refresh
     * and saved-game restoration do not call this method.
     *
     * @return the selected device, or null when admission is refused
     */
    public synchronized EntityId admit(EntityId victim, Vector2f dropPosition) {
        if (dropPosition == null || !Float.isFinite(dropPosition.x) || !Float.isFinite(dropPosition.y)) {
            return null;
        }
        CreatureComponent creature = entityData.getComponent(victim, CreatureComponent.class);
        Health health = entityData.getComponent(victim, Health.class);
        Owner owner = entityData.getComponent(victim, Owner.class);
        if (creature == null || health == null || health.health <= 0 || owner == null || isVictim(victim)
                || (owner.ownerId == parent.getOwnerId() && creature.creatureId == kwdFile.getImp().getCreatureId())) {
            return null;
        }
        EntityId device = reserveDevice(victim, dropPosition, true);
        if (device == null) {
            return null;
        }
        Position devicePosition = entityData.getComponent(device, Position.class);
        CreatureTortured previous = entityData.getComponent(victim, CreatureTortured.class);
        double now = gameTimer.getGameTime();
        entityData.setComponents(victim,
                new Position(devicePosition.rotation, new Vector3f(devicePosition.position.x,
                        WorldUtils.FLOOR_HEIGHT, devicePosition.position.z)),
                new CreatureAi(now, CreatureState.TORTURED, creature.creatureId),
                new CreatureTortured(previous == null ? 0 : previous.timeTortured, now, now, device),
                new Owner(owner.ownerId, parent.getOwnerId()));
        entityData.removeComponent(victim, CreatureImprisoned.class);
        return device;
    }

    private EntityId reserveDevice(EntityId torturee, Vector2f p, boolean dropped) {
        if (destroyed || isVictim(torturee)) {
            return null;
        }
        EntityId device = getFreeDevice(p);
        if (device == null || (dropped && !canDropAtDevice(p, device))) {
            return null;
        }

        objectsByCoordinate.computeIfAbsent(getDevicePoint(device), point -> new ArrayList<>()).add(torturee);
        setRoomStorageToItem(torturee, false);
        addCurrentCapacity(1);
        killIfNotElectrocutable(torturee, device);

        return device;
    }

    /** The native entry guard is separate from the nearest-device selector. */
    private boolean canDropAtDevice(Vector2f dropPosition, EntityId device) {
        if (!getDevicePoint(device).equals(WorldUtils.vectorToPoint(dropPosition))) {
            return false;
        }
        Position position = entityData.getComponent(device, Position.class);
        // DK II uses 12 fractional bits and truncates each squared axis separately.
        long dx = Math.round((double) position.position.x * 4096) - Math.round((double) dropPosition.x * 4096);
        long dy = Math.round((double) position.position.z * 4096) - Math.round((double) dropPosition.y * 4096);
        return (dx * dx >> 12) + (dy * dy >> 12) < 4096;
    }

    /**
     * Puts the victims on the devices again after the room has been constructed
     * again (e.g. extended), as the old devices are gone. A victim stays on the
     * tile it was on if there is a device there still. Otherwise it goes on the
     * closest free device, or is set free if there is none.
     */
    public synchronized void refreshDevices() {
        Map<Point, EntityId> devicesByPoint = new HashMap<>();
        for (EntityId device : getDevices()) {
            devicesByPoint.put(getDevicePoint(device), device);
        }
        Map<EntityId, Point> moved = new LinkedHashMap<>();
        for (Iterator<Map.Entry<Point, Collection<EntityId>>> it = objectsByCoordinate.entrySet().iterator(); it.hasNext();) {
            Map.Entry<Point, Collection<EntityId>> entry = it.next();
            EntityId device = devicesByPoint.get(entry.getKey());
            for (EntityId victim : entry.getValue()) {
                if (device != null) {
                    setDevice(victim, device);
                } else {
                    moved.put(victim, entry.getKey());
                }
            }
            if (device == null) {
                it.remove();
            }
        }
        for (Map.Entry<EntityId, Point> entry : moved.entrySet()) {
            EntityId victim = entry.getKey();
            EntityId device = getFreeDevice(WorldUtils.pointToVector2f(entry.getValue()));
            if (device == null) {
                entityData.removeComponent(victim, Stored.class);
                entityData.removeComponent(victim, CreatureTortured.class);
                addCurrentCapacity(-1);
                continue;
            }
            objectsByCoordinate.computeIfAbsent(getDevicePoint(device), point -> new ArrayList<>()).add(victim);
            Position devicePosition = entityData.getComponent(device, Position.class);
            entityData.setComponent(victim, new Position(devicePosition.rotation,
                    new Vector3f(devicePosition.position.x, WorldUtils.FLOOR_HEIGHT, devicePosition.position.z)));
            setDevice(victim, device);
            killIfNotElectrocutable(victim, device);
        }
    }

    private void setDevice(EntityId victim, EntityId device) {
        CreatureTortured tortured = entityData.getComponent(victim, CreatureTortured.class);
        if (tortured != null) {
            entityData.setComponent(victim, new CreatureTortured(tortured.timeTortured,
                    tortured.tortureCheckTime, tortured.healthCheckTime, device));
        }
    }

    @Override
    public synchronized void removeItem(EntityId object) {
        if (!isVictim(object)) {
            return;
        }
        super.removeItem(object);

        addCurrentCapacity(-1);
    }

    @Override
    public synchronized void destroy() {
        destroyed = true;

        // The victims are set free
        for (Collection<EntityId> victims : objectsByCoordinate.values()) {
            for (EntityId victim : victims) {
                entityData.removeComponent(victim, Stored.class);
                entityData.removeComponent(victim, CreatureTortured.class);
            }
        }
        objectsByCoordinate.clear();

        super.destroy();
    }

    @Override
    public synchronized Collection<EntityId> getItems(Point p) {
        Collection<EntityId> items = super.getItems(p);
        return items == null ? null : List.copyOf(items);
    }

    @Override
    public synchronized Collection<EntityId> getItems() {
        return List.copyOf(super.getItems());
    }

    private boolean isVictim(EntityId object) {
        for (Collection<EntityId> victims : objectsByCoordinate.values()) {
            if (victims.contains(object)) {
                return true;
            }
        }
        return false;
    }

    private EntityId getFreeDevice(Vector2f p) {
        EntityId closest = null;
        double closestDistance = Double.POSITIVE_INFINITY;
        boolean closestOnTile = false;
        Point dropTile = p == null ? null : WorldUtils.vectorToPoint(p);
        for (EntityId device : getDevices()) {
            Point devicePoint = getDevicePoint(device);
            Collection<EntityId> victims = objectsByCoordinate.get(devicePoint);
            if (victims != null && !victims.isEmpty() || isTorturedVoluntarily(device)) {
                continue;
            }
            Position position = entityData.getComponent(device, Position.class);
            double dx = p == null ? 0 : position.position.x - p.x;
            double dy = p == null ? 0 : position.position.z - p.y;
            double distance = dx * dx + dy * dy;
            boolean onTile = devicePoint.equals(dropTile);
            if (closest == null || (onTile && !closestOnTile)
                    || (onTile == closestOnTile && distance < closestDistance)) {
                closest = device;
                closestDistance = distance;
                closestOnTile = onTile;
            }
        }
        return closest;
    }

    /**
     * DK II puts no victim on a device a creature tortures itself on
     * (0x4F2180 skips devices with a creature in state 0x83 or 0x88), so the
     * creature stays on it
     */
    private boolean isTorturedVoluntarily(EntityId device) {
        for (EntityId creature : entityData.findEntities(new FieldFilter<>(TaskComponent.class, "targetEntity", device), TaskComponent.class)) {
            TaskComponent task = entityData.getComponent(creature, TaskComponent.class);
            if (task.taskType == TaskType.TORTURE && task.taskStarted) {
                return true;
            }
        }
        return false;
    }

    /**
     * Like DK II, a victim that can't be electrocuted (creature data +0x686
     * bit 0x80000), such as an Imp or a Firefly, dies once it is on the
     * Electric Chair: its on-device state (0x484CE0) sets its health to 0
     * (0x4B2AD0)
     */
    private void killIfNotElectrocutable(EntityId victim, EntityId device) {
        Health health = entityData.getComponent(victim, Health.class);
        if (health != null && isElectricChair(device) && !canBeElectrocuted(victim)) {
            EntityController.setDamage(entityData, victim, health.health);
        }
    }

    private boolean canBeElectrocuted(EntityId creature) {
        CreatureComponent creatureComponent = entityData.getComponent(creature, CreatureComponent.class);
        return creatureComponent == null
                || kwdFile.getCreature(creatureComponent.creatureId).getFlags().contains(Creature.CreatureFlag.CAN_BE_ELECTROCUTED);
    }

    private boolean isElectricChair(EntityId device) {
        ObjectComponent objectComponent = entityData.getComponent(device, ObjectComponent.class);
        return objectComponent != null && objectComponent.objectId == ELECTRIC_CHAIR_OBJECT_ID;
    }

    private List<EntityId> getDevices() {
        List<EntityId> devices = new ArrayList<>(parent.getFloorFurniture());
        devices.addAll(parent.getWallFurniture());

        // The coals and water troughs under the wheels on the wall hold no victim
        devices.removeIf(device -> {
            ObjectComponent objectComponent = entityData.getComponent(device, ObjectComponent.class);
            return objectComponent != null && (objectComponent.objectId == TORTURE_COALS_OBJECT_ID
                    || objectComponent.objectId == TORTURE_WATER_OBJECT_ID);
        });
        return devices;
    }

    private Point getDevicePoint(EntityId device) {
        return WorldUtils.vectorToPoint(entityData.getComponent(device, Position.class).position);
    }

    /**
     * Like in DK II, the victims stay on their devices and the new owner of
     * the chamber holds them, its own creatures too. They keep their own owner
     * (DKII.EXE 0x4F1FB0, 0x484CE0)
     */
    @Override
    public void captured(short playerId) {
        for (EntityId victim : getItems()) {
            changeEntityOwner(victim, playerId, false);
        }
    }

    @Override
    protected Collection<Point> getCoordinates() {

        // Only furniture, once per tile
        Set<Point> coordinates = new LinkedHashSet<>(parent.getFloorFurnitureCount() + parent.getWallFurnitureCount());
        for (EntityId oc : parent.getFloorFurniture()) {
            coordinates.add(WorldUtils.vectorToPoint(entityData.getComponent(oc, Position.class).position));
        }
        for (EntityId oc : parent.getWallFurniture()) {
            coordinates.add(WorldUtils.vectorToPoint(entityData.getComponent(oc, Position.class).position));
        }
        return coordinates;
    }

}
