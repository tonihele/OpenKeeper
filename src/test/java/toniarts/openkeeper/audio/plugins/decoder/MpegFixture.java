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

import java.io.ByteArrayOutputStream;
import java.util.function.IntUnaryOperator;

/**
 * Builds synthetic MPEG audio (Layer I / II) streams for tests. The encoder
 * is deliberately simple: it writes the bit allocation, scale factors and
 * quantised samples that the decoder reads back, so frames are valid and have
 * a known result.
 */
final class MpegFixture {

    static final int MPEG1 = 3;
    static final int MPEG2 = 2;
    static final int MPEG25 = 0;

    static final int STEREO = 0;
    static final int JOINT_STEREO = 1;
    static final int DUAL_CHANNEL = 2;
    static final int MONO = 3;

    private static final int[][] NBAL = {{4, 4, 3, 2}, {4, 3}, {4, 3, 2}};
    private static final int[][] SUBBAND_GROUP = {
        {0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 3, 3, 3, 3, 3, 3, 3},
        {0, 0, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1},
        {0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2}
    };

    /** Frame description. */
    static final class Spec {

        int version = MPEG1;
        int layer = 2;
        boolean crc;
        int bitrateIndex = 8;
        int frequencyIndex = 0;
        boolean padding;
        int mode = STEREO;
        int modeExtension;
        // 128 kbit/s stereo at 44.1 kHz selects table group 0 with 27 subbands
        int tableGroup = 0;
        int subbands = 27;
        /** allocation code per channel and subband, default 0 (silent) */
        int[][] alloc = new int[2][32];
        /** scale factor index used for every allocated subband */
        int scaleFactor = 3;
        /** sample code provider (channel, granule*3+sample) -> raw code */
        IntUnaryOperator sample = c -> 0;
        boolean corruptCrc;
        /** overrides the computed frame size, used for free format frames */
        int forcedSize;
        /** bits per sample / grouping resolved from the allocation */
        int[] bits = new int[0];

        Spec copy() {
            Spec s = new Spec();
            s.version = version;
            s.layer = layer;
            s.crc = crc;
            s.bitrateIndex = bitrateIndex;
            s.frequencyIndex = frequencyIndex;
            s.padding = padding;
            s.mode = mode;
            s.modeExtension = modeExtension;
            s.tableGroup = tableGroup;
            s.subbands = subbands;
            s.alloc = new int[][]{alloc[0].clone(), alloc[1].clone()};
            s.scaleFactor = scaleFactor;
            s.sample = sample;
            s.corruptCrc = corruptCrc;
            s.forcedSize = forcedSize;
            return s;
        }

        int channels() {
            return mode == MONO ? 1 : 2;
        }

        int bound() {
            int bound = 0;
            if (mode == JOINT_STEREO) {
                bound = (modeExtension << 2) + 4;
            }
            if (bound > subbands || bound == 0) {
                bound = subbands;
            }
            return bound;
        }
    }

    static final int[] RATE_MPEG1_L2 = {0, 32000, 48000, 56000, 64000, 80000, 96000, 112000, 128000, 160000, 192000, 224000, 256000, 320000, 384000};
    static final int[] RATE_LSF = {0, 8000, 16000, 24000, 32000, 40000, 48000, 56000, 64000, 80000, 96000, 112000, 128000, 144000, 160000};
    static final int[] RATE_MPEG1_L1 = {0, 32000, 64000, 96000, 128000, 160000, 192000, 224000, 256000, 288000, 320000, 352000, 384000, 416000, 448000};
    static final int[][] FREQ = {{22050, 24000, 16000}, {44100, 48000, 32000}, {11025, 12000, 8000}};

    private MpegFixture() {
    }

    static Spec stereo44() {
        return new Spec();
    }

    static Spec mono44() {
        Spec s = new Spec();
        s.mode = MONO;
        s.bitrateIndex = 4; // 64 kbit/s
        s.tableGroup = 0;
        s.subbands = 27;
        return s;
    }

    static Spec layer1Stereo() {
        Spec s = new Spec();
        s.layer = 1;
        s.bitrateIndex = 4; // 128 kbit/s
        s.subbands = 32;
        return s;
    }

    static int bitrate(Spec s) {
        if (s.layer == 1) {
            return RATE_MPEG1_L1[s.bitrateIndex];
        }
        return s.version == MPEG1 ? RATE_MPEG1_L2[s.bitrateIndex] : RATE_LSF[s.bitrateIndex];
    }

    static int frequency(Spec s) {
        int v = s.version == MPEG1 ? 1 : s.version == MPEG2 ? 0 : 2;
        return FREQ[v][s.frequencyIndex];
    }

    /** Whole frame size in bytes including the header. */
    static int frameSize(Spec s) {
        if (s.forcedSize > 0) {
            return s.forcedSize;
        }
        int pad = s.padding ? 1 : 0;
        if (s.layer == 1) {
            return (12 * bitrate(s) / frequency(s) + pad) * 4;
        }
        return 144 * bitrate(s) / frequency(s) + pad;
    }

    static int header(Spec s) {
        int h = 0xFFE00000;
        h |= s.version << 19;
        h |= (4 - s.layer) << 17;
        h |= (s.crc ? 0 : 1) << 16;
        h |= s.bitrateIndex << 12;
        h |= s.frequencyIndex << 10;
        h |= (s.padding ? 1 : 0) << 9;
        h |= s.mode << 6;
        h |= s.modeExtension << 4;
        return h;
    }

    /** Bits writer. */
    static final class Bits {

        private final ByteArrayOutputStream out = new ByteArrayOutputStream();
        private int cur;
        private int n;
        private final java.util.List<int[]> log = new java.util.ArrayList<>();

        void put(int value, int bits) {
            log.add(new int[]{value, bits});
            for (int i = bits - 1; i >= 0; i--) {
                cur = cur << 1 | value >>> i & 1;
                if (++n == 8) {
                    out.write(cur);
                    cur = 0;
                    n = 0;
                }
            }
        }

        byte[] toBytes(int size) {
            while (n != 0) {
                put(0, 1);
            }
            byte[] b = out.toByteArray();
            return java.util.Arrays.copyOf(b, size);
        }
    }

    static byte[] frame(Spec spec) {
        Spec s = spec.copy();
        for (int sb = s.bound(); sb < 32; sb++) {
            s.alloc[1][sb] = s.alloc[0][sb];
        }
        int size = frameSize(s);
        byte[] out = new byte[size];
        int h = header(s);
        out[0] = (byte) (h >>> 24);
        out[1] = (byte) (h >>> 16);
        out[2] = (byte) (h >>> 8);
        out[3] = (byte) h;
        Bits body = new Bits();
        Bits crcBits = new Bits();
        if (s.layer == 1) {
            layer1Body(s, body, crcBits);
        } else {
            layer2Body(s, body, crcBits);
        }
        int offset = 4;
        if (s.crc) {
            int crc = crc16(h & 0xFFFF, crcBits);
            if (s.corruptCrc) {
                crc ^= 0x5A5A;
            }
            out[4] = (byte) (crc >>> 8);
            out[5] = (byte) crc;
            offset = 6;
        }
        byte[] data = body.toBytes(size - offset);
        System.arraycopy(data, 0, out, offset, data.length);
        return out;
    }

    private static int crc16(int header, Bits protectedBits) {
        int crc = 0xFFFF;
        crc = crcUpdate(crc, header, 16);
        for (int[] e : protectedBits.log) {
            crc = crcUpdate(crc, e[0], e[1]);
        }
        return crc & 0xFFFF;
    }

    private static int crcUpdate(int crc, int value, int bits) {
        for (int i = bits - 1; i >= 0; i--) {
            boolean in = (value >>> i & 1) != 0;
            boolean top = (crc & 0x8000) != 0;
            crc = crc << 1 & 0xFFFF;
            if (in ^ top) {
                crc ^= 0x8005;
            }
        }
        return crc;
    }

    private static void both(Bits body, Bits crc, int value, int bits) {
        body.put(value, bits);
        crc.put(value, bits);
    }

    private static void layer1Body(Spec s, Bits body, Bits crc) {
        int ch = s.channels();
        int bound = s.bound();
        for (int sb = 0; sb < 32; sb++) {
            both(body, crc, s.alloc[0][sb], 4);
            if (ch == 2 && sb < bound) {
                both(body, crc, s.alloc[1][sb], 4);
            }
        }
        for (int sb = 0; sb < 32; sb++) {
            if (s.alloc[0][sb] != 0) {
                body.put(s.scaleFactor, 6);
            }
            if (ch == 2 && s.alloc[1][sb] != 0) {
                body.put(s.scaleFactor, 6);
            }
        }
        for (int gr = 0; gr < 12; gr++) {
            for (int sb = 0; sb < 32; sb++) {
                if (s.alloc[0][sb] != 0) {
                    body.put(s.sample.applyAsInt(gr), s.alloc[0][sb] + 1);
                }
                if (ch == 2 && sb < bound && s.alloc[1][sb] != 0) {
                    body.put(s.sample.applyAsInt(gr), s.alloc[1][sb] + 1);
                }
            }
        }
    }

    private static final int[] ALLOCATION = {5, 7, 3, 10, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16};
    private static final int[][][] INDEX = {
        {{0, 0, 2, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16}, {0, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 16}, {0, 0, 1, 2, 3, 4, 5, 16}, {0, 0, 1, 16}},
        {{0, 0, 1, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15}, {0, 0, 1, 3, 4, 5, 6, 7}},
        {{0, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14}, {0, 0, 1, 3, 4, 5, 6, 7}, {0, 0, 1, 3}}
    };
    private static final int[] STEPPING = {3, 5, 7, 9, 15, 31, 63, 127, 255, 511, 1023, 2047, 4095, 8191, 16383, 32767, 65535};

    private static void layer2Body(Spec s, Bits body, Bits crc) {
        layer2Allocations(s, body, crc);
        layer2Selections(s, body, crc);
        layer2ScaleFactors(s, body);
        layer2Samples(s, body);
    }

    /** Writes the bit allocations of both channels */
    private static void layer2Allocations(Spec s, Bits body, Bits crc) {
        int ch = s.channels();
        int bound = s.bound();
        for (int sb = 0; sb < s.subbands; sb++) {
            int l = NBAL[s.tableGroup][SUBBAND_GROUP[s.tableGroup][sb]];
            both(body, crc, s.alloc[0][sb], l);
            if (ch == 2 && sb < bound) {
                both(body, crc, s.alloc[1][sb], l);
            }
        }
    }

    /** Writes the scale factor selections */
    private static void layer2Selections(Spec s, Bits body, Bits crc) {
        int ch = s.channels();
        for (int sb = 0; sb < s.subbands; sb++) {
            if (s.alloc[0][sb] != 0) {
                both(body, crc, 2, 2);
            }
            if (ch == 2 && s.alloc[1][sb] != 0) {
                both(body, crc, 2, 2);
            }
        }
    }

    /** Writes the scale factors */
    private static void layer2ScaleFactors(Spec s, Bits body) {
        int ch = s.channels();
        for (int sb = 0; sb < s.subbands; sb++) {
            if (s.alloc[0][sb] != 0) {
                body.put(s.scaleFactor, 6);
            }
            if (ch == 2 && s.alloc[1][sb] != 0) {
                body.put(s.scaleFactor, 6);
            }
        }
    }

    /** Writes the samples of the 12 granules */
    private static void layer2Samples(Spec s, Bits body) {
        int ch = s.channels();
        int bound = s.bound();
        for (int gr = 0; gr < 12; gr++) {
            for (int sb = 0; sb < s.subbands; sb++) {
                for (int c = 0; c < (sb < bound ? ch : 1); c++) {
                    int a = s.alloc[c][sb];
                    if (a == 0) {
                        continue;
                    }
                    layer2Triple(s, body, gr, INDEX[s.tableGroup][SUBBAND_GROUP[s.tableGroup][sb]][a]);
                }
            }
        }
    }

    /** Writes the three samples of a granule, grouped into one code for the 3, 5 and 9 step quantizations */
    private static void layer2Triple(Spec s, Bits body, int gr, int index) {
        int k = ALLOCATION[index];
        if (index == 0 || index == 1 || index == 3) {
            int steps = STEPPING[index];
            int code = 0;
            int mul = 1;
            for (int i = 0; i < 3; i++) {
                code += Math.floorMod(s.sample.applyAsInt(gr * 3 + i), steps) * mul;
                mul *= steps;
            }
            body.put(code, k);
        } else {
            for (int i = 0; i < 3; i++) {
                body.put(s.sample.applyAsInt(gr * 3 + i) & (1 << k) - 1, k);
            }
        }
    }

    /** Concatenates {@code count} copies of the frame. */
    static byte[] stream(Spec s, int count) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] f = frame(s);
        for (int i = 0; i < count; i++) {
            out.write(f, 0, f.length);
        }
        return out.toByteArray();
    }

    static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) {
            out.write(p, 0, p.length);
        }
        return out.toByteArray();
    }
}
