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
package toniarts.openkeeper.tools.convert.map;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Little endian byte writer and the KWD container framing, used to build
 * synthetic map files in tests. The item layouts are written by the tests
 * themselves, mirroring the order the parser reads them.
 */
final class KwdBytes {

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    KwdBytes u8(int v) {
        out.write(v & 0xFF);
        return this;
    }

    KwdBytes u16(int v) {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
        return this;
    }

    KwdBytes i32(int v) {
        return u16(v).u16(v >>> 16);
    }

    /**
     * 20.12 fixed point as used by the parser's readIntegerAsFloat
     */
    KwdBytes fixed(float v) {
        return i32(Math.round(v * 4096f));
    }

    /**
     * 16.16 fixed point as used by readIntegerAsDouble
     */
    KwdBytes dbl(float v) {
        return i32(Math.round(v * 65536f));
    }

    /**
     * 4.12 fixed point as used by readShortAsFloat
     */
    KwdBytes shortFixed(float v) {
        return u16(Math.round(v * 4096f));
    }

    KwdBytes zeros(int n) {
        out.writeBytes(new byte[n]);
        return this;
    }

    KwdBytes bytes(byte[] b) {
        out.writeBytes(b);
        return this;
    }

    KwdBytes str(String s, int length) {
        byte[] b = s.getBytes(Charset.forName("windows-1252"));
        out.writeBytes(Arrays.copyOf(b, length));
        return this;
    }

    KwdBytes utf16(String s, int chars) {
        byte[] b = s.getBytes(StandardCharsets.UTF_16LE);
        out.writeBytes(Arrays.copyOf(b, chars * 2));
        return this;
    }

    /**
     * An 84 byte art resource, data words in the type specific order
     */
    KwdBytes art(String name, int flags, int type, int a, int b, int c) {
        str(name, 64).i32(flags);
        i32(a).i32(b).i32(c);
        return u8(type).u16(0).u8(0);
    }

    /**
     * An animating mesh resource
     */
    KwdBytes artAnim(String name, int flags, int frames, int fps, int startDist, int endDist, int startAf, int endAf) {
        str(name, 64).i32(flags).i32(frames).i32(fps).u16(startDist).u16(endDist);
        return u8(6).u8(startAf).u8(endAf).u8(0);
    }

    KwdBytes art(String name, int type) {
        return art(name, 0, type, 0, 0, 0);
    }

    KwdBytes noArt() {
        return zeros(84);
    }

    /**
     * 24 byte light
     */
    KwdBytes light(float x, float y, float z, float radius, int flags, int r, int g, int b, int a) {
        return fixed(x).fixed(y).fixed(z).fixed(radius).i32(flags).u8(r).u8(g).u8(b).u8(a);
    }

    int size() {
        return out.size();
    }

    byte[] toBytes() {
        return out.toByteArray();
    }

    ByteBuffer buffer() {
        return ByteBuffer.wrap(toBytes()).order(ByteOrder.LITTLE_ENDIAN);
    }

    // ---- Container framing

    private static KwdBytes timestamp(KwdBytes w) {
        // Year, day, month, 2 skipped, hour, minute, second, 1 skipped
        return w.u16(2014).u8(12).u8(6).zeros(2).u8(10).u8(30).u8(15).u8(0);
    }

    /**
     * A block with the common header: item count, unknown, two timestamps,
     * the checks and the data size
     */
    static byte[] block(MapDataTypeEnum type, int check1, int check2, int itemCount, byte[] payload) {
        KwdBytes w = new KwdBytes();
        w.i32(type.getValue()).i32(4).i32(56 + payload.length).i32(check1).i32(28);
        w.i32(itemCount).i32(0);
        timestamp(w);
        timestamp(w);
        w.i32(check2).i32(payload.length);
        return w.bytes(payload).toBytes();
    }

    static byte[] mapBlock(int width, int height, byte[] payload) {
        KwdBytes w = new KwdBytes();
        w.i32(MapDataTypeEnum.MAP.getValue()).i32(4).i32(36 + payload.length).i32(101).i32(8);
        w.i32(width).i32(height).i32(102).i32(payload.length);
        return w.bytes(payload).toBytes();
    }

    static byte[] triggersBlock(int genericCount, int actionCount, byte[] payload) {
        KwdBytes w = new KwdBytes();
        w.i32(MapDataTypeEnum.TRIGGERS.getValue()).i32(4).i32(60 + payload.length).i32(211).i32(32);
        w.i32(genericCount).i32(actionCount).i32(0);
        timestamp(w);
        timestamp(w);
        w.i32(212).i32(payload.length);
        return w.bytes(payload).toBytes();
    }

    /**
     * The level block, the size of the fixed part depends on the extended
     * header flag
     */
    static byte[] levelBlock(byte[] fixedPart, int dataSize, int pathCount, int height, byte[] paths) {
        KwdBytes w = new KwdBytes();
        w.i32(MapDataTypeEnum.LEVEL.getValue()).i32(4).i32(56 + fixedPart.length - 8 + paths.length).i32(221).i32(28);
        w.u16(pathCount).u16(height).i32(0);
        timestamp(w);
        timestamp(w);
        w.i32(223).i32(dataSize);
        return w.bytes(fixedPart).bytes(paths).toBytes();
    }
}
