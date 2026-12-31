/*
 * Copyright (C) 2014-2015 OpenKeeper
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
package toniarts.openkeeper.tools.convert.kmf;

/**
 * KMF Anim Control wrapper<br>
 * A control point that follows a vertex within an animated sprite.
 *
 * @author Toni Helenius <helenius.toni@gmail.com>
 */
public final class AnimControl {

    private int spriteIndex;
    private int vertexIndex;
    private int controlPointId;

    public int getSpriteIndex() {
        return spriteIndex;
    }

    protected void setSpriteIndex(int spriteIndex) {
        this.spriteIndex = spriteIndex;
    }

    public int getVertexIndex() {
        return vertexIndex;
    }

    protected void setVertexIndex(int vertexIndex) {
        this.vertexIndex = vertexIndex;
    }

    public int getControlPointId() {
        return controlPointId;
    }

    protected void setControlPointId(int controlPointId) {
        this.controlPointId = controlPointId;
    }

    /**
     * Get what DK II uses this control point for
     *
     * @return the type of the control point id
     */
    public ControlPointType getControlPointType() {
        return ControlPointType.of(controlPointId);
    }
}
