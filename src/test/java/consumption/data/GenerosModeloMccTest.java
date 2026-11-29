package consumption.data;

import org.junit.jupiter.api.Test;

class GenerosModeloMccTest {
    @Test void normalizacion() throws Exception {
        ContratoGenerosModelo.normalizacion();
    }

    @Test void duplicadosYAmbitos() throws Exception {
        ContratoGenerosModelo.duplicadosYAmbitos();
    }

    @Test void bajaYRecuperacionExplicita() throws Exception {
        ContratoGenerosModelo.bajaYRecuperacionExplicita();
    }

    @Test void referenciasInvalidas() throws Exception {
        ContratoGenerosModelo.referenciasInvalidas();
    }

    @Test void consultaExactaYLibre() throws Exception {
        ContratoGenerosModelo.consultaExactaYLibre();
    }

    @Test void consultaMalformada() throws Exception {
        ContratoGenerosModelo.consultaMalformada();
    }

    @Test void rankingE2() throws Exception {
        ContratoGenerosModelo.rankingE2();
    }

    @Test void rankingSinTope() throws Exception {
        ContratoGenerosModelo.rankingSinTope();
    }

    @Test void configuracionRegional() {
        ContratoGenerosModelo.configuracionRegional();
    }

}