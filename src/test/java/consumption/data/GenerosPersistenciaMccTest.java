package consumption.data;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterAll;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class GenerosPersistenciaMccTest {
    @Test void migracionCompleta() throws Exception {
        ContratoGenerosPersistencia.migracionCompleta();
    }

    @Test void formatoInvalido() throws Exception {
        ContratoGenerosPersistencia.formatoInvalido();
    }

    @Test void altaBajaYGuardado() throws Exception {
        ContratoGenerosPersistencia.altaBajaYGuardado();
    }

    @Test void escrituraConInstantaneaObsoleta() throws Exception {
        ContratoGenerosPersistencia.escrituraConInstantaneaObsoleta();
    }

    @Test void bibliotecaDanadaYReconstruccion() throws Exception {
        ContratoGenerosPersistencia.bibliotecaDanadaYReconstruccion();
    }

    @Test void respaldoHistorico() throws Exception {
        ContratoGenerosPersistencia.respaldoHistorico();
    }

    @Test void respaldoFormatoDos() throws Exception {
        ContratoGenerosPersistencia.respaldoFormatoDos();
    }

    @Test void recuperarPapeleraSinAutorizacion() throws Exception {
        ContratoGenerosPersistencia.recuperarPapeleraSinAutorizacion();
    }

    @Test void recuperarPapeleraConAutorizacion() throws Exception {
        ContratoGenerosPersistencia.recuperarPapeleraConAutorizacion();
    }

    @Test void recuperarBorrador() throws Exception {
        ContratoGenerosPersistencia.recuperarBorrador();
    }

    @Test void recuperarRechazado() throws Exception {
        ContratoGenerosPersistencia.recuperarRechazado();
    }

    @Test void recuperarLote() throws Exception {
        ContratoGenerosPersistencia.recuperarLote();
    }

    @Test void falloEscrituraAltaBaja() throws Exception {
        assumeTrue(ContratoGenerosPersistencia.permiteDenegarEscritura(), "Requiere denegacion efectiva de creacion de archivos (POSIX o ACL)");
        ContratoGenerosPersistencia.falloEscrituraAltaBaja();
    }

    @Test void falloEscrituraMigracion() throws Exception {
        assumeTrue(ContratoGenerosPersistencia.permiteDenegarEscritura(), "Requiere denegacion efectiva de creacion de archivos (POSIX o ACL)");
        ContratoGenerosPersistencia.falloEscrituraMigracion();
    }

    @Test void rollbackDatosYPapelera() throws Exception {
        ContratoGenerosPersistencia.rollbackDatosYPapelera();
    }

    @Test void rollbackPendienteBloqueaEscritura() throws Exception {
        ContratoGenerosPersistencia.rollbackPendienteBloqueaEscritura();
    }

    @Test void recuperacionTrasProcesoInterrumpido() throws Exception {
        ContratoGenerosPersistencia.recuperacionTrasProcesoInterrumpido();
    }

    @Test void recuperacionDeCommitConfirmado() throws Exception {
        ContratoGenerosPersistencia.recuperacionDeCommitConfirmado();
    }

    @AfterAll static void limpiar() throws Exception {
        PerfilSinteticoMcc.limpiar();
    }
}