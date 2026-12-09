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

import java.util.NoSuchElementException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UtilityClassesTest {

    @Test
    void mediaQueueBasics() {
        MediaQueue q = new MediaQueue(1);
        assertTrue(q.isEmpty());
        assertThrows(NoSuchElementException.class, q::firstElement);
        assertThrows(NoSuchElementException.class, q::lastElement);

        q.addElement("a");
        q.addElement("b");
        q.addElement("c");

        assertEquals(3, q.size());
        assertEquals("a", q.firstElement());
        assertEquals("c", q.lastElement());
        assertEquals("b", q.getElementAt(1));
        assertEquals(1, q.indexOf("b"));
        assertEquals(-1, q.indexOf("b", 2));
        assertEquals(-1, q.indexOf("z"));
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> q.getElementAt(3));
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> q.getElementAt(-1));
    }

    @Test
    void mediaQueueRemoval() {
        MediaQueue q = new MediaQueue();
        q.addElement(1);
        q.addElement(2);
        q.addElement(3);

        assertTrue(q.removeElement(2));
        assertFalse(q.removeElement(9));
        q.removeElementAt(1);
        assertEquals(1, q.size());
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> q.removeElementAt(1));
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> q.removeElementAt(-1));
        q.removeAllElements();
        assertTrue(q.isEmpty());
        q.addElement("x");
        q.close();
    }

    @Test
    void splineInterpolatesThroughItsPoints() {
        Spline spline = new Spline();
        double[] y = {0, 1, 4, 9, 16};

        assertEquals(0, spline.getValue(y, 0), 1e-9);
        assertEquals(1, spline.getValue(y, 0.25), 1e-9);
        assertEquals(4, spline.getValue(y, 0.5), 1e-9);
        assertEquals(16, spline.getValue(y, 1), 1e-9);
        double mid = spline.getValue(y, 0.375);
        assertTrue(mid > 1 && mid < 4);

        assertEquals(2, spline.getValue(new float[]{2, 2, 2, 2}, 0.4), 1e-6);
        assertEquals(5, spline.getValue(new int[]{5, 5, 5}, 0.7), 1e-6);
    }

    @Test
    void splineArrays() {
        Spline spline = new Spline();
        double[] out = spline.getArray(new double[]{1, 1, 1, 1}, 7);
        assertEquals(7, out.length);
        for (double d : out) {
            assertEquals(1, d, 1e-9);
        }
        assertEquals(5, spline.getArray(new float[]{3, 3, 3}, 5).length);
        assertEquals(4, spline.getArray(new int[]{3, 3, 3}, 4).length);
        assertNull(spline.getArray(new double[]{1, 2, 3}, 2));
        assertNull(spline.getArray(new float[]{1, 2, 3}, 2));
        assertNull(spline.getArray(new int[]{1, 2, 3}, 2));
        assertEquals(0, spline.getValue(new double[]{1, 2}, 0.5), 1e-9, "too few points");
        spline.close();
    }

    @Test
    void contextHoldsSettings() {
        int buffer = Context.getInputBufferSize();
        int depth = Context.getVerificationDepth();
        int limit = Context.getStreamCountLimit();
        boolean logging = Context.getLogging();
        boolean applet = Context.isApplet();
        try {
            Context.setInputBufferSize(10);
            assertEquals(1024, Context.getInputBufferSize());
            Context.setInputBufferSize(4096);
            assertEquals(4096, Context.getInputBufferSize());
            Context.setVerificationDepth(77);
            assertEquals(77, Context.getVerificationDepth());
            Context.setStreamCountLimit(0);
            assertEquals(limit, Context.getStreamCountLimit());
            Context.setStreamCountLimit(limit + 3);
            assertEquals(limit + 3, Context.getStreamCountLimit());
            Context.setLogging(true);
            assertTrue(Context.getLogging());
            Context.setAppletFlag(false);
            assertFalse(Context.isApplet());
            Context.activatePlugIn("mpx");
            assertTrue(Context.getActivePlugIns().contains("mpx"));
            assertFalse(Context.isJSharp());
            assertFalse(Context.isJava1());
            assertTrue(Context.isJavaSound());
            assertNotNull(Context.getVendor());
            assertNotNull(Context.getVersion());
            assertNotNull(Context.getOs());
            assertNotNull(Context.getOsVersion());
            assertNotNull(Context.getClassVersion());
        } finally {
            Context.setInputBufferSize(buffer);
            Context.setVerificationDepth(depth);
            Context.setLogging(logging);
            Context.setAppletFlag(applet);
        }
    }

    @Test
    void crc16FollowsTheMpegPolynomial() {
        CRC16 crc = new CRC16();
        assertEquals(-1L, crc.getValue());

        crc.update(0xAB, 8);
        long a = crc.getValue();
        crc.reset();
        assertEquals(-1L, crc.getValue());
        crc.update(0xA, 4);
        crc.update(0xB, 4);
        // Same bits fed in two pieces give another result than one byte? They are the same bit string
        assertEquals(a, crc.getValue());
        crc.update(0x1FF, 8); // only the low 8 bits are used
        assertNotEquals(a, crc.getValue());
    }

    @Test
    void mediaInformationCloneAndEmbed() {
        MediaInformation info = new MediaInformation();
        info.put("k", "v");
        info.put("nested", new MediaInformation());

        MediaInformation clone = (MediaInformation) info.clone();
        assertEquals("v", clone.get("k"));
        assertEquals(info.get(MediaInformation.I_BITRATE), clone.get(MediaInformation.I_BITRATE));
        assertEquals(clone, info.getHashtable());

        MediaInformation other = new MediaInformation();
        other.embed(info);
        other.embed(null);
        assertEquals("v", other.get("k"));

        info.close();
        assertTrue(info.isEmpty());
    }

    @Test
    void audioInformationDefaultsAndDeviceRates() {
        AudioInformation info = new AudioInformation();
        assertEquals(16, info.get(AudioInformation.I_SAMPLE_SIZE));
        assertEquals(-1, info.get(AudioInformation.I_DEVICE_SAMPLE_RATE));

        info.put(AudioInformation.I_SAMPLE_RATE, 22050);
        info.put(AudioInformation.I_CHANNEL_NUMBER, 2);

        assertEquals(22050, info.get(AudioInformation.I_DEVICE_SAMPLE_RATE));
        assertEquals(2, info.get(AudioInformation.I_DEVICE_CHANNEL_NUMBER));

        info.put(AudioInformation.I_SAMPLE_RATE, 44100);
        assertEquals(22050, info.get(AudioInformation.I_DEVICE_SAMPLE_RATE), "the device rate sticks once set");
        info.clearAudioContent();
        assertNull(info.get(AudioInformation.I_SAMPLE_RATE));
        assertEquals(false, info.get(MediaInformation.B_AUDIO));
    }

    @Test
    void unsupportedMediaExceptionMessages() {
        assertNull(new UnsupportedMediaException().getMessage());
        assertEquals("x", new UnsupportedMediaException("x").getMessage());
    }
}
