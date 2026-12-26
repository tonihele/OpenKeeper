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
package toniarts.openkeeper.view.fogofwar;

import toniarts.openkeeper.utils.Point;

/**
 * The read-only fog-of-war query surface for a single viewer. This is the
 * only way the presentation layer may look at fog - nothing should read raw
 * explored/perceived state directly.
 */
public interface IFogOfWarInformation {

    /**
     * Used where no fog of war applies (main menu map preview, model viewer,
     * lighting without fog): everything is simply always visible.
     */
    IFogOfWarInformation ALWAYS_VISIBLE = new IFogOfWarInformation() {
        @Override
        public boolean isVisible(Point p) {
            return true;
        }

        @Override
        public boolean isExplored(Point p) {
            return true;
        }

        @Override
        public boolean isPerceived(Point p) {
            return true;
        }

        @Override
        public boolean isHighlightable(Point p) {
            return true;
        }

        @Override
        public boolean isPendingTagged(Point p) {
            return false;
        }
    };

    /**
     * Should this tile be rendered/treated as visible right now? Folds in
     * perception (for terrain that reveals through fog) and the camera
     * mode (first-person/possession bypasses fog entirely).
     */
    boolean isVisible(Point p);

    /**
     * Is this tile explored, including an active scripted reveal? Permanent
     * exploration survives when the scripted reveal ends.
     */
    boolean isExplored(Point p);

    /** Has the viewer explored this tile independently of temporary scripted reveals? */
    default boolean isPermanentlyExplored(Point p) {
        return isExplored(p);
    }

    /**
     * Should this tile receive normal lighting? Includes temporary Sight of
     * Evil coverage without granting permanent exploration or interaction.
     * Perception alone still uses the claim-scan lighting rules.
     */
    default boolean isLightingRevealed(Point p) {
        return isExplored(p);
    }

    /**
     * Has a creature of the viewer been within perception range of this
     * tile at some point? Sticky, never cleared during play.
     */
    boolean isPerceived(Point p);

    /**
     * The drag-box highlight rule: unexplored, or explored and
     * taggable, or perceived, taggable and revealed-through-fog terrain.
     */
    boolean isHighlightable(Point p);

    /**
     * Local-only, optimistic "looks tagged" state for a still-unexplored
     * tile the viewer has dragged over. Fog never reaches the server, so the
     * server's own selected state on an unexplored tile only ever reflects
     * whether its real, hidden terrain happens to be taggable - it says
     * nothing about what the player, seeing generic rock, intended. This
     * flag lets the tile render as tagged anyway while it's still unexplored;
     * once revealed, the real selected state takes over (showing the tag if
     * the terrain really is taggable, or dropping it if not).
     */
    boolean isPendingTagged(Point p);

}
