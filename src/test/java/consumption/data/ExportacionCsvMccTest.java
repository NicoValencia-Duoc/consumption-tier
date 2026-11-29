package consumption.data;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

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

    @EnabledOnOs({OS.LINUX, OS.MAC})
    @Test void enlaceArchivo() throws Exception {
        ContratoExportacionCsv.enlaceArchivo();
    }

    @EnabledOnOs({OS.LINUX, OS.MAC})
    @Test void enlaceCarpeta() throws Exception {
        ContratoExportacionCsv.enlaceCarpeta();
    }

    @EnabledOnOs({OS.LINUX, OS.MAC})
    @Test void enlaceDuro() throws Exception {
        ContratoExportacionCsv.enlaceDuro();
    }

    @Test void csvExterno() throws Exception {
        ContratoExportacionCsv.csvExterno();
    }

    @Test void directorioYRecuperacionPendiente() throws Exception {
        ContratoExportacionCsv.directorioYRecuperacionPendiente();
    }

    @AfterAll static void limpiar() throws Exception {
        PerfilSinteticoMcc.limpiar();
    }
}