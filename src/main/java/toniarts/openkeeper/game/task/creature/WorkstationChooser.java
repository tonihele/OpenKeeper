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
package toniarts.openkeeper.game.task.creature;

import com.jme3.math.Vector2f;
import com.jme3.math.Vector3f;
import com.simsilica.es.EntityData;
import com.simsilica.es.EntityId;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import toniarts.openkeeper.game.component.Position;
import toniarts.openkeeper.game.component.WorkstationUse;

/**
 * Picks the piece of Workshop furniture a creature works at, like DK II
 * (0x4F5BE0): the nearest piece nobody works at, and if there is none the
 * nearest piece nobody stands beside
 */
public final class WorkstationChooser {

    /**
     * A piece to work at
     *
     * @param furniture the piece
     * @param beside {@code true} to stand beside it, where another creature
     * works at it
     */
    public record Choice(EntityId furniture, boolean beside) {

    }

    private WorkstationChooser() {
        // Static
    }

    /**
     * Picks the piece for a creature. The creature's own place is never taken
     *
     * @param from where the creature is, in tiles
     * @param pieces the furniture of the Workshop
     * @param data the entity data
     * @param self the creature
     * @return the piece, {@code null} if every place is taken
     */
    public static Choice choose(Vector2f from, Collection<EntityId> pieces, EntityData data, EntityId self) {
        List<WorkstationUse> held = getHeldPlaces(data, self);
        for (boolean beside : new boolean[]{false, true}) {
            Optional<EntityId> piece = pieces.stream()
                    .filter(p -> data.getComponent(p, Position.class) != null && !isHeld(held, p, beside))
                    .min(Comparator.comparingDouble(p -> {
                        Vector3f position = data.getComponent(p, Position.class).position;
                        return from.distanceSquared(position.x, position.z);
                    }));
            if (piece.isPresent()) {
                return new Choice(piece.get(), beside);
            }
        }
        return null;
    }

    /**
     * Is a place at a piece taken by another creature
     *
     * @param data the entity data
     * @param piece the piece
     * @param beside {@code true} for the place beside the piece
     * @param self the creature asking, it never takes a place from itself
     * @return {@code true} if another creature has the place
     */
    public static boolean isHeld(EntityData data, EntityId piece, boolean beside, EntityId self) {
        return isHeld(getHeldPlaces(data, self), piece, beside);
    }

    private static boolean isHeld(List<WorkstationUse> held, EntityId piece, boolean beside) {
        return held.stream().anyMatch(use -> use.furniture.equals(piece) && use.beside == beside);
    }

    private static List<WorkstationUse> getHeldPlaces(EntityData data, EntityId self) {
        return data.findEntities(null, WorkstationUse.class).stream()
                .filter(user -> !user.equals(self))
                .map(user -> data.getComponent(user, WorkstationUse.class))
                .toList();
    }

}
