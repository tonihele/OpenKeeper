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
package toniarts.openkeeper.game.state;

import com.jme3.math.Vector2f;
import com.simsilica.es.Entity;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntitySet;
import com.simsilica.es.filter.FieldFilter;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import toniarts.openkeeper.game.component.CreatureViewState;
import toniarts.openkeeper.game.component.Owner;
import toniarts.openkeeper.game.sound.MentorType;
import toniarts.openkeeper.tools.convert.map.Creature;

/**
 * The mentor teases a keeper who leaves the mouse alone (DKII.EXE 0x407380):
 * once the pointer has stood still for 160 seconds, and not again before it
 * has moved. The line is another one if the keeper is watching a Torture
 * Chamber while more than 4 of its Mistresses are on a torture device. After
 * 180 seconds the view goes to one of the keeper's rooms, and on to another
 * every 15 seconds until the pointer moves. The keyboard doesn't count as
 * moving, and the time stands still while the game is paused.
 */
final class IdleKeeperState extends AbstractPauseAwareState {

    private static final float IDLE_SECONDS = 160;
    private static final float TOUR_SECONDS = 180;
    private static final float TOUR_STOP_SECONDS = 15;
    private static final short MISTRESS_ID = 4;
    private static final int WATCHED_MISTRESSES = 4;

    /**
     * What a creature on a torture device shows, whether it was put there or
     * went by itself
     */
    private static final Set<Creature.AnimationType> TORTURED = EnumSet.of(Creature.AnimationType.TORTURED_WHEEL,
            Creature.AnimationType.TORTURED_CHAIR, Creature.AnimationType.TORTURED_CHAIR_SKELETON);

    private final short playerId;
    private final EntitySet mistresses;
    private final Supplier<Vector2f> pointer;
    private final BooleanSupplier watchingTortureChamber;
    private final Consumer<MentorType> mentor;
    private final Runnable roomTour;
    private final Vector2f lastPointer = new Vector2f();
    private float idleTime;
    private float nextRoomTime = TOUR_SECONDS;

    /**
     * Create the state
     *
     * @param playerId the keeper
     * @param entityData the entity data
     * @param pointer where the mouse pointer is
     * @param watchingTortureChamber whether the view is on a Torture Chamber
     * @param mentor speaks the line
     * @param roomTour takes the view to one of the keeper's rooms
     */
    IdleKeeperState(short playerId, EntityData entityData, Supplier<Vector2f> pointer,
            BooleanSupplier watchingTortureChamber, Consumer<MentorType> mentor, Runnable roomTour) {
        this.playerId = playerId;
        this.pointer = pointer;
        this.watchingTortureChamber = watchingTortureChamber;
        this.mentor = mentor;
        this.roomTour = roomTour;
        mistresses = entityData.getEntities(new FieldFilter<>(CreatureViewState.class, "creatureId", MISTRESS_ID),
                CreatureViewState.class, Owner.class);
    }

    @Override
    public void update(float tpf) {
        mistresses.applyChanges();

        if (!lastPointer.equals(pointer.get())) {
            lastPointer.set(pointer.get());
            idleTime = 0;
            nextRoomTime = TOUR_SECONDS;
            return;
        }

        boolean teased = idleTime > IDLE_SECONDS;
        idleTime += tpf;
        if (!teased && idleTime > IDLE_SECONDS) {
            mentor.accept(watchingTortureChamber.getAsBoolean() && countTorturedMistresses() > WATCHED_MISTRESSES
                    ? MentorType.SILLY013 : MentorType.SILLY006);
        }
        if (idleTime > nextRoomTime) {
            nextRoomTime = idleTime + TOUR_STOP_SECONDS;
            roomTour.run();
        }
    }

    private int countTorturedMistresses() {
        int count = 0;
        for (Entity mistress : mistresses) {
            if (mistress.get(Owner.class).ownerId == playerId && TORTURED.contains(mistress.get(CreatureViewState.class).state)) {
                count++;
            }
        }
        return count;
    }

    @Override
    public boolean isPauseable() {
        return true;
    }

    @Override
    public void cleanup() {
        mistresses.release();
        super.cleanup();
    }

}
