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
package toniarts.openkeeper.video.tgq;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/**
 * Builders for synthetic TGQ video frames and EA container chunks.
 */
public final class TgqFixture {

    public static final String EOB = "10";
    private static final String[] LUMA_DC = {"100", "00", "01", "101", "110", "1110", "11110", "111110", "1111110"};
    private static final String[] CHROMA_DC = {"00", "01", "10", "110", "1110", "11110", "111110", "1111110", "11111110"};

    private TgqFixture() {
    }

    public static String bits(int value, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = n - 1; i >= 0; i--) {
            sb.append(value >>> i & 1);
        }
        return sb.toString();
    }

    /** A macroblock with the given luma DC difference in the first block, everything else empty. */
    public static String macroblock(int lumaDiff, String lumaAc) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            if (i == 0 && lumaDiff != 0) {
                int size = 32 - Integer.numberOfLeadingZeros(Math.abs(lumaDiff));
                sb.append(LUMA_DC[size]);
                int raw = lumaDiff > 0 ? lumaDiff : lumaDiff + (1 << size) - 1;
                sb.append(bits(raw, size));
                sb.append(lumaAc);
            } else {
                sb.append(LUMA_DC[0]);
            }
            sb.append(EOB);
        }
        for (int i = 0; i < 2; i++) {
            sb.append(CHROMA_DC[0]).append(EOB);
        }
        return sb.toString();
    }

    /** Turns a bit string into the little endian 32 bit words the bit reader expects. */
    public static byte[] packBits(String bitString) {
        StringBuilder sb = new StringBuilder(bitString);
        while (sb.length() % 32 != 0) {
            sb.append('0');
        }
        sb.append("0".repeat(64));
        ByteBuffer out = ByteBuffer.allocate(sb.length() / 8).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < sb.length(); i += 32) {
            out.putInt((int) Long.parseLong(sb.substring(i, i + 32), 2));
        }
        return out.array();
    }

    public static ByteBuffer videoFrame(int width, int height, int quantizer, String bitString) {
        byte[] data = packBits(bitString);
        ByteBuffer buf = ByteBuffer.allocate(8 + data.length).order(ByteOrder.LITTLE_ENDIAN);
        buf.putShort((short) width).putShort((short) height).put((byte) quantizer).put(new byte[3]).put(data);
        buf.rewind();
        return buf;
    }

    public static byte[] chunk(String tag, byte[] body) {
        ByteBuffer b = ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN);
        b.put(tag.getBytes(StandardCharsets.US_ASCII)).putInt(8 + body.length).put(body);
        return b.array();
    }

    public static byte[] cat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) {
            out.write(p, 0, p.length);
        }
        return out.toByteArray();
    }

    public static byte[] bytes(int... values) {
        byte[] b = new byte[values.length];
        for (int i = 0; i < b.length; i++) {
            b[i] = (byte) values[i];
        }
        return b;
    }

    /** Audio header body: PT, platform and the sub stream tags. */
    public static byte[] audioHeaderBody(int platform, int channels, int compression, int samples) {
        return cat("PT".getBytes(StandardCharsets.US_ASCII), bytes(platform, 0),
                bytes(0x05, 1, 7), // unknown tag, skipped
                bytes(0xFD, 0x82, 1, channels, 0x83, 1, compression, 0x85, 4, samples >>> 24, samples >>> 16, samples >>> 8, samples, 0x77, 1, 9, 0x8A, 1, 0),
                bytes(0xFF));
    }

    /** One EA XA ADPCM audio chunk body with a single 28 sample group. */
    public static byte[] adpcmBody(int coeffByte, int shiftByte, int sampleByte) {
        ByteBuffer b = ByteBuffer.allocate(12 + 30).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(28).putShort((short) 0).putShort((short) 0).putShort((short) 0).putShort((short) 0);
        b.put((byte) coeffByte).put((byte) shiftByte);
        for (int i = 0; i < 28; i++) {
            b.put((byte) sampleByte);
        }
        return b.array();
    }
}
