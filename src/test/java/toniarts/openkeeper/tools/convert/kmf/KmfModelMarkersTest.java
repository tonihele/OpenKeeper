package toniarts.openkeeper.tools.convert.kmf;

import com.jme3.export.binary.BinaryExporter;
import com.jme3.export.binary.BinaryImporter;
import com.jme3.math.Vector3f;
import com.jme3.scene.Node;
import com.jme3.system.AppSettings;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import org.junit.jupiter.api.Test;
import toniarts.openkeeper.tools.convert.AssetsConverter;
import toniarts.openkeeper.tools.convert.KmfModelMarkers;
import toniarts.openkeeper.utils.AssetUtils;
import static org.junit.jupiter.api.Assertions.*;

class KmfModelMarkersTest {
    @Test
    void preservesStaticMarkerAndCoordinateConversion() throws Exception {
        Mesh mesh = new Mesh();
        mesh.setGeometries(List.of(new javax.vecmath.Vector3f(1, 2, -3), new javax.vecmath.Vector3f(4, 5, 6)));
        MeshControl control = new MeshControl();
        control.setGeometryIndex(0);
        control.setControlPointId(10001);
        MeshControl lavaSpill = new MeshControl();
        lavaSpill.setGeometryIndex(1);
        lavaSpill.setControlPointId(10002);
        mesh.setControls(List.of(control, lavaSpill));
        Node model = new Node();
        KmfModelMarkers.addStatic(model, mesh);
        var bytes = new ByteArrayOutputStream();
        BinaryExporter.getInstance().save(model, bytes);
        Node loaded = (Node) BinaryImporter.getInstance().load(new ByteArrayInputStream(bytes.toByteArray()));
        var marker = loaded.getChild("KMF marker 10001");
        assertEquals(new Vector3f(1, 3, 2), marker.getLocalTranslation());
        assertEquals(Integer.valueOf(10001), marker.getUserData(KmfModelMarkers.MARKER_ID));
        var bucketMarker = loaded.getChild("KMF marker 10002");
        assertEquals(new Vector3f(4, -6, 5), bucketMarker.getLocalTranslation());
        assertEquals(Integer.valueOf(10002), bucketMarker.getUserData(KmfModelMarkers.MARKER_ID));
    }

    @Test
    void loadingTheModelKeepsTheMarkerOnTheMesh() {
        Mesh mesh = new Mesh();
        mesh.setGeometries(List.of(new javax.vecmath.Vector3f(0.18f, 0, 0.33f)));
        MeshControl lavaSpill = new MeshControl();
        lavaSpill.setGeometryIndex(0);
        lavaSpill.setControlPointId(10002);
        mesh.setControls(List.of(lavaSpill));
        Node meshNode = new Node("Workshop Steel Bucket");
        meshNode.setLocalTranslation(0, 0.2f, 0);
        KmfModelMarkers.addStatic(meshNode, mesh);
        Node model = new Node("Root");
        model.attachChild(meshNode);

        // The model loading moves every part to the model's origin, the marker has to stay where it is on the mesh
        AssetUtils.resetSpatial(model);

        assertEquals(Vector3f.ZERO, meshNode.getLocalTranslation());
        assertEquals(new Vector3f(0.18f, -0.33f, 0), meshNode.getChild("KMF marker 10002").getLocalTranslation());
    }

    @Test
    void olderModelsRequireReconversionButCurrentModelsDoNot() {
        var settings = new AppSettings(false);
        var models = AssetsConverter.ConvertProcess.MODELS;
        settings.putInteger(models.getSettingName(), 18);
        assertTrue(AssetsConverter.isConversionNeeded(models, settings));
        assertTrue(AssetsConverter.getConversionNeeded(settings).contains(models));
        settings.putInteger(models.getSettingName(), models.getVersion());
        assertFalse(AssetsConverter.isConversionNeeded(models, settings));
        assertFalse(AssetsConverter.getConversionNeeded(settings).contains(models));
    }
}
