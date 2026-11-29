package consumption.data;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterAll;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExportacionCsvMccTest {
    @Test void extensionInvalida() throws Exception {
        ContratoExportacionCsv.extensionInvalida();
    }

    @Test void archivosInternos() throws Exception {
        ContratoExportacionCsv.archivosInternos();
    }

    @Test void rutaNormalizada() throws Exception {
        ContratoExportacionCsv.rutaNormalizada();
    }

    @Test void enlaceArchivo() throws Exception {
        comprobarCapacidadEnlace(true, false);
        ContratoExportacionCsv.enlaceArchivo();
    }

    @Test void enlaceCarpeta() throws Exception {
        comprobarCapacidadEnlace(true, true);
        ContratoExportacionCsv.enlaceCarpeta();
    }

    @Test void enlaceDuro() throws Exception {
        comprobarCapacidadEnlace(false, false);
        ContratoExportacionCsv.enlaceDuro();
    }

    @Test void csvExterno() throws Exception {
        ContratoExportacionCsv.csvExterno();
    }

    @Test void directorioYRecuperacionPendiente() throws Exception {
        ContratoExportacionCsv.directorioYRecuperacionPendiente();
    }

    private static void comprobarCapacidadEnlace(boolean simbolico, boolean carpeta) throws IOException {
        Path hogar = PerfilSinteticoMcc.preparar();
        Path destino = carpeta ? Rutas.BASE : Files.writeString(Rutas.DATOS, "sintetico");
        Path enlace = hogar.resolve(carpeta ? "prueba-enlace" : "prueba-enlace.csv");
        try {
            if (simbolico) Files.createSymbolicLink(enlace, destino);
            else Files.createLink(enlace, destino);
        } catch (IOException | UnsupportedOperationException | SecurityException ex) {
            assumeTrue(false, "No se pudo crear el enlace de prueba: " + ex);
            return;
        }
        try {
            assertTrue(Files.isSameFile(enlace, destino));
            assertTrue(!simbolico || Files.isSymbolicLink(enlace));
        } finally {
            Files.delete(enlace);
        }
    }

    @AfterAll static void limpiar() throws Exception {
        PerfilSinteticoMcc.limpiar();
    }
}