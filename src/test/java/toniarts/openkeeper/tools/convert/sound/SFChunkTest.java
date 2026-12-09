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
package toniarts.openkeeper.tools.convert.sound;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import toniarts.openkeeper.tools.convert.ByteArrayResourceReader;
import toniarts.openkeeper.tools.convert.IResourceChunkReader;
import toniarts.openkeeper.tools.convert.ResourceChunkReader;

import static org.junit.jupiter.api.Assertions.*;

class SFChunkTest {

    private static ByteBuffer le(int size) {
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static byte[] chunk(String code, byte[] payload) {
        ByteBuffer bb = le(8 + payload.length);
        bb.put(code.getBytes(StandardCharsets.US_ASCII)).putInt(payload.length).put(payload);
        return bb.array();
    }

    private static IResourceChunkReader reader(ByteBuffer bb) {
        bb.flip();
        return new ResourceChunkReader(bb);
    }

    @Test
    void parsesTheHeaderOfAContainer() throws IOException {
        byte[] container = chunk("RIFF", "sfbk".getBytes(StandardCharsets.US_ASCII));
        SFChunk chunk = new SFChunk(new ByteArrayResourceReader(container));
        assertEquals(SFChunk.Type.RIFF, chunk.getType());
        assertEquals(SFChunk.SubType.sfbk, chunk.getSubType());
        assertTrue(chunk.getChilds().isEmpty());
        assertTrue(chunk.toString().contains("type=RIFF"));
    }

    @Test
    void leafChunksCarryOnlyTheirSubType() throws IOException {
        SFChunk chunk = new SFChunk(new ByteArrayResourceReader(chunk("isng", "EMU8000\0".getBytes(StandardCharsets.US_ASCII))));
        assertNull(chunk.getType());
        assertEquals(SFChunk.SubType.isng, chunk.getSubType());
        // Every kind of record chunk is accepted, with one record each
        Object[][] records = {{"smpl", 2}, {"ifil", 4}, {"iver", 4}, {"phdr", 38}, {"pbag", 4}, {"pmod", 10},
            {"pgen", 8}, {"inst", 22}, {"ibag", 4}, {"imod", 10}, {"igen", 8}, {"shdr", 46}, {"INAM", 6}};
        for (Object[] record : records) {
            String code = (String) record[0];
            SFChunk parsed = new SFChunk(new ByteArrayResourceReader(chunk(code, new byte[(int) record[1]])));
            assertEquals(SFChunk.SubType.valueOf(code), parsed.getSubType());
        }
    }

    @Test
    void unknownCodesAreRejected() {
        assertThrows(RuntimeException.class, () -> new SFChunk(new ByteArrayResourceReader(chunk("zzzz", new byte[4]))));
    }

    @Test
    void fileWrapper(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("bank.sf2");
        Files.write(file, chunk("RIFF", "sfbk".getBytes(StandardCharsets.US_ASCII)));
        SFFile sf = new SFFile(file);
        assertEquals(SFChunk.SubType.sfbk, sf.getChunk().getSubType());
        assertTrue(sf.toString().startsWith("Sf2File"));
        assertThrows(RuntimeException.class, () -> new SFFile(dir.resolve("none.sf2")));
    }

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] r = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, r, a.length, b.length);
        return r;
    }

    @Test
    void sampleHeaderRecord() throws IOException {
        ByteBuffer bb = le(46);
        bb.put(Arrays.copyOf("Piano".getBytes(StandardCharsets.US_ASCII), 20));
        bb.putInt(10).putInt(20).putInt(12).putInt(18).putInt(44100).put((byte) 60).put((byte) -3).putShort((short) 5).putShort((short) 1);
        SFChunk.sfSample sample = new SFChunk.sfSample(reader(bb));
        assertEquals("Piano", sample.achSampleName);
        assertEquals(20, sample.dwEnd);
        assertEquals(44100, sample.dwSampleRate);
        assertEquals(60, sample.byOriginalKey);
        assertEquals(-3, sample.chCorrection);
        assertEquals(5, sample.wSampleLink);
        assertEquals(SFChunk.SFSampleLink.monoSample, sample.sfSampleType);
        assertTrue(sample.toString().contains("Piano"));
    }

    @Test
    void presetAndInstrumentRecords() throws IOException {
        ByteBuffer bb = le(38 + 22 + 4 + 4 + 4);
        bb.put(Arrays.copyOf("Grand".getBytes(StandardCharsets.US_ASCII), 20)).putShort((short) 1).putShort((short) 2).putShort((short) 3)
                .putInt(4).putInt(5).putInt(6);
        bb.put(Arrays.copyOf("Inst".getBytes(StandardCharsets.US_ASCII), 20)).putShort((short) 9);
        bb.putShort((short) 7).putShort((short) 8);
        bb.putShort((short) 1).putShort((short) 2);
        bb.putShort((short) 2).putShort((short) 4);
        IResourceChunkReader r = reader(bb);
        SFChunk.sfPresetHeader header = new SFChunk.sfPresetHeader(r);
        assertEquals("Grand", header.achPresetName);
        assertEquals(1, header.wPreset);
        assertEquals(2, header.wBank);
        assertEquals(3, header.wPresetBagNdx);
        assertEquals(6, header.dwMorphology);
        assertTrue(header.toString().contains("Grand"));
        SFChunk.sfInst inst = new SFChunk.sfInst(r);
        assertEquals("Inst", inst.achInstName);
        assertEquals(9, inst.wInstBagNdx);
        assertTrue(inst.toString().contains("Inst"));
        SFChunk.sfPresetBag bag = new SFChunk.sfPresetBag(r);
        assertEquals(7, bag.wGenNdx);
        assertEquals(8, bag.wModNdx);
        assertTrue(bag.toString().contains("wGenNdx=7"));
        SFChunk.sfInstBag instBag = new SFChunk.sfInstBag(r);
        assertEquals(1, instBag.wInstGenNdx);
        assertEquals(2, instBag.wInstModNdx);
        assertTrue(instBag.toString().contains("wInstModNdx=2"));
        SFChunk.sfVersionTag version = new SFChunk.sfVersionTag(r);
        assertEquals(2, version.major);
        assertEquals(4, version.minor);
        assertTrue(version.toString().contains("major=2"));
    }

    @Test
    void generatorAndModulatorRecords() throws IOException {
        // modulator, generator, amount, amount source, transform
        ByteBuffer mod = le(10);
        mod.putShort((short) 0).putShort((short) 0).putShort((short) -7).putShort((short) 0).putShort((short) 0);
        SFChunk.sfModList list = new SFChunk.sfModList(reader(mod));
        assertEquals(-7, list.modAmount);
        assertEquals(SFChunk.Modulators.NoController, list.sfModSrcOper.bIndex);
        assertEquals(SFChunk.Generators.startAddrsOffset, list.sfModDestOper.bIndex);
        assertEquals(SFChunk.Transforms.Linear, list.sfModTransOper.bIndex);
        assertEquals(SFChunk.ModulatorTypes.Linear, list.sfModAmtSrcOper.bType);
        assertFalse(list.sfModSrcOper.cc);
        assertNotNull(list.toString());

        ByteBuffer imod = le(10);
        imod.putShort((short) 0).putShort((short) 0).putShort((short) 3).putShort((short) 0).putShort((short) 0);
        SFChunk.sfInstModList instList = new SFChunk.sfInstModList(reader(imod));
        assertEquals(3, instList.modAmount);
        assertNotNull(instList.toString());

        ByteBuffer gen = le(8);
        gen.putShort((short) 0).put((byte) 12).put((byte) 99).putShort((short) -4).putShort((short) 65535);
        SFChunk.sfGenList genList = new SFChunk.sfGenList(reader(gen));
        assertEquals(12, genList.genAmount.ranges.byLo);
        assertEquals(99, genList.genAmount.ranges.byHi);
        assertEquals(-4, genList.genAmount.shAmount);
        assertEquals(65535, genList.genAmount.wAmount);
        assertNotNull(genList.toString());

        ByteBuffer igen = le(8);
        igen.putShort((short) 0).put((byte) 1).put((byte) 2).putShort((short) 0).putShort((short) 0);
        assertNotNull(new SFChunk.sfInstGenList(reader(igen)).toString());
    }
}
