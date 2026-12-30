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
package toniarts.openkeeper.audio.plugins.decoder.tag.id3v2;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Hand built ID3v2 tags.
 */
final class Id3Fixture {

    private Id3Fixture() {
    }

    static byte[] syncsafe(int v) {
        return new byte[]{(byte) (v >>> 21 & 0x7F), (byte) (v >>> 14 & 0x7F), (byte) (v >>> 7 & 0x7F), (byte) (v & 0x7F)};
    }

    static byte[] be32(int v) {
        return new byte[]{(byte) (v >>> 24), (byte) (v >>> 16), (byte) (v >>> 8), (byte) v};
    }

    static byte[] cat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) {
            out.write(p, 0, p.length);
        }
        return out.toByteArray();
    }

    static byte[] latin1(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    /** Encoding byte 0 followed by the text. */
    static byte[] text(String s) {
        return cat(new byte[]{0}, latin1(s));
    }

    /** Encoding byte 1 (UTF-16 with byte order mark) followed by the text. */
    static byte[] utf16(String s, boolean big) {
        byte[] bom = big ? new byte[]{(byte) 0xFE, (byte) 0xFF} : new byte[]{(byte) 0xFF, (byte) 0xFE};
        byte[] body = s.getBytes(big ? StandardCharsets.UTF_16BE : StandardCharsets.UTF_16LE);
        return cat(new byte[]{1}, bom, body);
    }

    static byte[] utf8(String s) {
        return cat(new byte[]{3}, s.getBytes(StandardCharsets.UTF_8));
    }

    /** ID3v2.3 / 2.4 frame (four character id). */
    static byte[] frame(int version, String id, byte[] data) {
        return frame(version, id, 0, data);
    }

    static byte[] frame(int version, String id, int flags, byte[] data) {
        byte[] size = version == 4 ? syncsafe(data.length) : be32(data.length);
        return cat(latin1(id), size, new byte[]{(byte) (flags >>> 8), (byte) flags}, data);
    }

    /** ID3v2.2 frame (three character id). */
    static byte[] frame22(String id, byte[] data) {
        return cat(latin1(id), new byte[]{(byte) (data.length >>> 16), (byte) (data.length >>> 8), (byte) data.length}, data);
    }

    static byte[] tag(int version, int flags, byte[]... content) {
        byte[] body = cat(content);
        return cat(latin1("ID3"), new byte[]{(byte) version, 0, (byte) flags}, syncsafe(body.length), body);
    }

    static byte[] padding(int n) {
        return new byte[n];
    }
}
