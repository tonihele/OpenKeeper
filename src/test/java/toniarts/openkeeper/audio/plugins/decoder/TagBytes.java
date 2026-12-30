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

import java.nio.charset.StandardCharsets;

/** Minimal ID3v2.3 tag builder for stream tests. */
final class TagBytes {

    private TagBytes() {
    }

    static byte[] id3v23Title(String title) {
        byte[] text = title.getBytes(StandardCharsets.ISO_8859_1);
        int frameLen = 1 + text.length;
        byte[] body = new byte[10 + frameLen + 256 - 10 - frameLen];
        System.arraycopy("TIT2".getBytes(StandardCharsets.US_ASCII), 0, body, 0, 4);
        body[7] = (byte) frameLen;
        System.arraycopy(text, 0, body, 11, text.length);
        byte[] out = new byte[10 + body.length];
        System.arraycopy("ID3".getBytes(StandardCharsets.US_ASCII), 0, out, 0, 3);
        out[3] = 3;
        int size = body.length;
        out[6] = (byte) (size >>> 21 & 0x7F);
        out[7] = (byte) (size >>> 14 & 0x7F);
        out[8] = (byte) (size >>> 7 & 0x7F);
        out[9] = (byte) (size & 0x7F);
        System.arraycopy(body, 0, out, 10, body.length);
        return out;
    }
}
