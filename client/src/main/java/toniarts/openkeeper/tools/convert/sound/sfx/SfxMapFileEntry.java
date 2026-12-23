/*
 * Copyright (C) 2014-2017 OpenKeeper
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
package toniarts.openkeeper.tools.convert.sound.sfx;

import java.util.Arrays;
import java.util.EnumSet;
import toniarts.openkeeper.tools.convert.IFlagEnum;

/**
 *
 * @author archdemon
 */
public final class SfxMapFileEntry {

    public enum MixerChannel implements IFlagEnum {
        MASTER(0x01),
        MUSIC(0x02),
        VOICE(0x04),
        SOUND_EFFECTS(0x08);

        private final long flagValue;

        MixerChannel(long flagValue) {
            this.flagValue = flagValue;
        }

        @Override
        public long getFlagValue() {
            return flagValue;
        }
    }

    // private final static byte SIZE = 24; // 24 bytes

    private final SfxMapFile parent;
    protected int eventPointer; // Fixed up by DKII at load time
    protected EnumSet<MixerChannel> mixerChannels = EnumSet.noneOf(MixerChannel.class);
    protected int eaxEnvironment;
    protected float eaxVolume;
    protected float eaxDecay;
    protected float eaxDamping;
    protected SfxGroupEntry[] groups;

    public SfxMapFileEntry(SfxMapFile parent) {
        this.parent = parent;
    }

    public SfxMapFile getParent() {
        return parent;
    }

    public SfxGroupEntry[] getGroups() {
        return groups;
    }

    /**
     * @return the mixer volume factors applied to this entry
     */
    public EnumSet<MixerChannel> getMixerChannels() {
        return mixerChannels.clone();
    }

    /**
     * @return the EAX environment preset identifier
     */
    public int getEaxEnvironment() {
        return eaxEnvironment;
    }

    /**
     * @return the EAX reverb volume
     */
    public float getEaxVolume() {
        return eaxVolume;
    }

    /**
     * @return the EAX reverb decay time in seconds
     */
    public float getEaxDecay() {
        return eaxDecay;
    }

    /**
     * @return the EAX reverb damping factor
     */
    public float getEaxDamping() {
        return eaxDamping;
    }

    @Override
    public String toString() {
        return "SfxEntry{" + "mixerChannels=" + mixerChannels
                + ", eaxEnvironment=" + eaxEnvironment
                + ", eaxVolume=" + eaxVolume
                + ", eaxDecay=" + eaxDecay
                + ", eaxDamping=" + eaxDamping
                + ", entries=" + Arrays.toString(groups) + "}";
    }
}