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
package toniarts.openkeeper.tools.convert.kmf;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class KmfFileTest {

    /** Little endian writer for KMF sections, the section sizes are not read by the parser */
    private static final class W {

        private final ByteBuffer bb = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN);

        W tag(String t) {
            bb.put(t.getBytes(StandardCharsets.US_ASCII));
            return this;
        }

        W i(int v) {
            bb.putInt(v);
            return this;
        }

        W s(int v) {
            bb.putShort((short) v);
            return this;
        }

        W b(int v) {
            bb.put((byte) v);
            return this;
        }

        W f(float v) {
            bb.putFloat(v);
            return this;
        }

        W str(String v) {
            bb.put(v.getBytes(StandardCharsets.ISO_8859_1)).put((byte) 0);
            return this;
        }

        byte[] bytes() {
            return java.util.Arrays.copyOf(bb.array(), bb.position());
        }
    }

    private static W header(int type) {
        return new W().tag("KMSH").i(0).i(3).tag("HEAD").i(8).i(type).i(0);
    }

    private static W materials(W w) {
        w.tag("MATL").i(0).i(2);
        w.tag("MAT2").i(0).str("Rock").i(2).str("rock_a").str("rock_b").i(0x40 | 0x1).f(0.5f).f(2f).str("env");
        w.tag("MAT2").i(0).str("Glass").i(1).str("glass").i(0x1 | 0x2).f(0.25f).f(9f).str("");
        return w;
    }

    static byte[] mesh() {
        W w = header(1);
        materials(w);
        w.tag("MESH").i(0).tag("HEAD").i(0).str("Cube").i(2).i(3).f(1f).f(2f).f(3f).f(0.5f).i(2);
        w.tag("CTRL").i(0).i(1).i(7).i(8);
        w.tag("SPRS").i(0);
        // Sprite headers: triangles per lod, vertices, mm factor
        w.tag("SPHD").i(0).i(2).i(1).i(3).f(0.75f);
        w.tag("SPHD").i(0).i(0).i(0).i(0).f(0f);
        // Sprite data
        w.tag("SPRS").i(0).i(1);
        w.b(0).b(1).b(2).b(2).b(1).b(0);
        w.b(0).b(1).b(2);
        for (int v = 0; v < 3; v++) {
            w.s(v).s(10 + v).s(20 + v).f(0f).f(1f).f(0f);
        }
        w.tag("SPRS").i(0).i(0);
        w.tag("GEOM").i(0);
        w.f(1).f(2).f(3).f(4).f(5).f(6).f(7).f(8).f(9);
        return w.bytes();
    }

    static byte[] anim() {
        return anim(130, new int[]{1, 2, 3, 4}, i -> i % 256);
    }

    /** All vertices stay on the first geometries, which is what the model loader needs */
    static byte[] animWithShortIndices() {
        return anim(20, new int[]{0, 0}, i -> 0);
    }

    private static byte[] anim(int frames, int[] itab, java.util.function.IntUnaryOperator offsets) {
        W w = header(2);
        materials(w);
        // name, sprites, frames, indexes, geoms, function, pos, cubeScale, scale, lods
        w.tag("ANIM").i(0).tag("HEAD").i(0).str("Walk").i(1).i(frames).i(2).i(2).i(1).f(1f).f(2f).f(3f).f(4f).f(2f).i(1);
        w.tag("CTRL").i(0).i(1).s(1).s(2).i(3);
        w.tag("SPRS").i(0);
        w.tag("SPHD").i(0).i(1).i(2).f(0.5f);
        w.tag("SPRS").i(0).i(1);
        w.tag("POLY").i(0).b(0).b(1).b(0);
        w.tag("VERT").i(0);
        for (int v = 0; v < 2; v++) {
            w.s(v).s(v + 1).f(1f).f(0f).f(0f).s(v);
        }
        // 130 frames need 2 chunks of the index table
        w.tag("ITAB").i(0);
        for (int v : itab) {
            w.i(v);
        }
        w.tag("GEOM").i(0);
        // 10 bit packed coordinates, 512 + 511 is 1.0 and 512 is 0
        int packed = ((512 + 511) << 20) | (512 << 10) | 0;
        w.i(packed).b(5);
        w.i(0).b(6);
        w.tag("VGEO").i(0);
        for (int i = 0; i < 2 * frames; i++) {
            w.b(offsets.applyAsInt(i));
        }
        return w.bytes();
    }

    static byte[] grop() {
        W w = header(3);
        w.tag("GROP").i(0).tag("HEAD").i(0).i(2);
        w.tag("ELEM").i(0).str("PartA").f(1f).f(2f).f(3f);
        w.tag("ELEM").i(0).str("PartB").f(4f).f(5f).f(6f);
        return w.bytes();
    }

    @Test
    void parsesMesh() {
        KmfFile kmf = new KmfFile(mesh());
        assertEquals(KmfFile.Type.MESH, kmf.getType());
        assertEquals(3, kmf.getVersion());
        assertNull(kmf.getAnim());
        assertNull(kmf.getGrops());

        assertEquals(2, kmf.getMaterials().size());
        Material rock = kmf.getMaterials().get(0);
        assertEquals("Rock", rock.getName());
        assertEquals(List.of("rock_a", "rock_b"), rock.getTextures());
        assertEquals(EnumSet.of(Material.MaterialFlag.HAS_ALPHA, Material.MaterialFlag.IS_SHININESS_SET), rock.getFlag());
        assertEquals(0.5f, rock.getBrightness());
        assertEquals(2f, rock.getShininess());
        assertEquals("env", rock.getEnvironmentMappingTexture());
        assertEquals(0f, kmf.getMaterials().get(1).getShininess(), "only used when the flag is set");

        Mesh mesh = kmf.getMesh();
        assertEquals("Cube", mesh.getName());
        assertEquals(1f, mesh.getPos().x);
        assertEquals(3f, mesh.getPos().z);
        assertEquals(0.5f, mesh.getScale());
        assertEquals(7, mesh.getControls().get(0).getGeometryIndex());
        assertEquals(8, mesh.getControls().get(0).getControlPointId());
        assertEquals(3, mesh.getGeometries().size());
        assertEquals(9f, mesh.getGeometries().get(2).z);

        MeshSprite sprite = mesh.getSprites().get(0);
        assertEquals(0.75f, sprite.getMmFactor());
        assertEquals(1, sprite.getMaterialIndex());
        assertEquals(2, sprite.getTriangles().size());
        assertEquals(2, sprite.getTriangles().get(0).size());
        assertArrayEquals(new byte[]{0, 1, 2}, sprite.getTriangles().get(0).get(0).getTriangle());
        assertArrayEquals(new byte[]{2, 1, 0}, sprite.getTriangles().get(0).get(1).getTriangle());
        assertEquals(1, sprite.getTriangles().get(1).size());
        assertEquals(3, sprite.getVertices().size());
        MeshVertex vertex = sprite.getVertices().get(2);
        assertEquals(2, vertex.getGeomIndex());
        assertArrayEquals(new int[]{12, 22}, vertex.getUv().getUv());
        assertEquals(1f, vertex.getNormal().y);
    }

    @Test
    void parsesAnimation() {
        KmfFile kmf = new KmfFile(anim());
        assertEquals(KmfFile.Type.ANIM, kmf.getType());
        Anim anim = kmf.getAnim();
        assertEquals("Walk", anim.getName());
        assertEquals(130, anim.getFrames());
        assertEquals(2, anim.getIndexes());
        assertEquals(Anim.FrameFactorFunction.WRAP, anim.getFrameFactorFunction());
        assertEquals(1f, anim.getPos().x);
        assertEquals(4f, anim.getCubeScale());
        assertEquals(2f, anim.getScale());
        assertEquals(3, anim.getControls().get(0).getControlPointId());
        assertEquals(2, anim.getControls().get(0).getVertexIndex());

        assertEquals(2, anim.getItab().length);
        assertArrayEquals(new int[]{3, 4}, anim.getItab()[1]);

        // The last geometry is repeated for interpolation
        assertEquals(3, anim.getGeometries().size());
        assertEquals(2f, anim.getGeometries().get(0).getGeometry().x, 1e-4f, "scaled by the animation scale");
        assertEquals(0f, anim.getGeometries().get(0).getGeometry().y, 1e-4f);
        assertEquals(-512 / 511f * 2f, anim.getGeometries().get(1).getGeometry().x, 1e-4f);
        assertEquals(5, anim.getGeometries().get(0).getFrameBase());
        assertSame(anim.getGeometries().get(1), anim.getGeometries().get(2));

        assertEquals(130, anim.getOffsets()[0].length);
        assertEquals(1, anim.getOffsets()[0][1]);
        assertEquals((130 + 5) % 256, anim.getOffsets()[1][5]);

        AnimSprite sprite = anim.getSprites().get(0);
        assertEquals(1, sprite.getMaterialIndex());
        assertEquals(1, sprite.getTriangles().get(0).size());
        assertEquals(2, sprite.getVertices().size());
        assertEquals(1, sprite.getVertices().get(1).getItabIndex());
        assertArrayEquals(new int[]{1, 2}, sprite.getVertices().get(1).getUv().getUv());
    }

    @Test
    void parsesGroups() {
        KmfFile kmf = new KmfFile(grop());
        assertEquals(KmfFile.Type.GROP, kmf.getType());
        assertNull(kmf.getMaterials());
        assertEquals(2, kmf.getGrops().size());
        assertEquals("PartB", kmf.getGrops().get(1).getName());
        assertEquals(6f, kmf.getGrops().get(1).getPos().z);
    }

    @Test
    void readsFromFileAndStream(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("m.kmf");
        Files.write(file, grop());
        assertEquals(2, new KmfFile(file).getGrops().size());
        assertEquals(2, new KmfFile(new ByteArrayInputStream(grop())).getGrops().size());
        assertThrows(RuntimeException.class, () -> new KmfFile(dir.resolve("none.kmf")));
    }

    @Test
    void rejectsInvalidData() {
        byte[] bad = mesh();
        bad[0] = 'X';
        assertThrows(RuntimeException.class, () -> new KmfFile(bad));
        assertThrows(RuntimeException.class, () -> new KmfFile(java.util.Arrays.copyOf(mesh(), 40)));
        assertThrows(RuntimeException.class, () -> KmfFile.Type.toType(9));
        assertThrows(RuntimeException.class, () -> Anim.FrameFactorFunction.toFrameFactorFunction(5));
        assertEquals(Anim.FrameFactorFunction.CLAMP, Anim.FrameFactorFunction.toFrameFactorFunction(0));
        assertEquals(KmfFile.Type.ANIM, KmfFile.Type.toType(2));
    }

    @Test
    void materialEquality() {
        Material a = new KmfFile(mesh()).getMaterials().get(0);
        Material same = new KmfFile(mesh()).getMaterials().get(0);
        assertEquals(a, same);
        assertEquals(a.hashCode(), same.hashCode());
        assertNotEquals(a, new KmfFile(mesh()).getMaterials().get(1));
        assertFalse(a.equals(null));
        assertNotEquals(a, "Rock");
        assertEquals("Rock", a.toString());
        assertTrue(a.equalsIgnoreCase(List.of("A"), List.of("a")));
        assertTrue(a.equalsIgnoreCase(null, null));
        assertFalse(a.equalsIgnoreCase(null, List.of("a")));
        assertFalse(a.equalsIgnoreCase(List.of("a", "b"), List.of("a")));
        assertFalse(a.equalsIgnoreCase(List.of("a"), List.of("b")));
    }
}
