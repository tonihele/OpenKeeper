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
package toniarts.openkeeper.audio.plugins.decoder;

/** Public entry to the package private fixture for tests in other packages. */
public final class MpegFixtureAccess {

    private MpegFixtureAccess() {
    }

    public static byte[] stereoStream(int frames) {
        MpegFixture.Spec s = MpegFixture.stereo44();
        s.alloc[0][0] = 4;
        s.alloc[1][0] = 4;
        s.scaleFactor = 12;
        s.sample = i -> i % 2 == 0 ? 14 : 1;
        return MpegFixture.stream(s, frames);
    }
}
