package consumption.ui;

import consumption.data.AbandonoAutomatico;
import consumption.model.Estado;
import consumption.model.ItemConsumption;
import consumption.model.Juego;
import javafx.scene.control.Alert;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

class NotificacionAbandonoTest {
    private ItemConsumption registro() {
        return new Juego("Ensayo", 8, Estado.ABANDONADO, "PC", "Accion", "Estudio", 2024, 4);
    }

    @Test void sinConfirmadosNoHayAviso() {
        assertNull(NotificacionAbandono.de(new AbandonoAutomatico.Resultado(List.of(), List.of(1), null, false)));
    }

    @Test void cantidadConfirmadaSingularYPlural() {
        var uno = NotificacionAbandono.de(new AbandonoAutomatico.Resultado(
                List.of(registro()), List.of(), null, false));
        var dos = NotificacionAbandono.de(new AbandonoAutomatico.Resultado(
                List.of(registro(), registro()), List.of(), null, false));
        assertEquals(Alert.AlertType.INFORMATION, uno.tipo());
        assertEquals("1 registro paso a ABANDONADO por inactividad.", uno.texto());
        assertEquals("2 registros pasaron a ABANDONADO por inactividad.", dos.texto());
    }

    @Test void erroresDistinguenGarantiasDeRecuperacion() {
        var error = new IllegalStateException("Ensayo");
        var previo = NotificacionAbandono.de(new AbandonoAutomatico.Resultado(List.of(), List.of(), error, false));
        var verificado = NotificacionAbandono.de(new AbandonoAutomatico.Resultado(
                List.of(), List.of(), error, false, true));
        var incierto = NotificacionAbandono.de(new AbandonoAutomatico.Resultado(
                List.of(), List.of(), error, true));
        assertEquals(Alert.AlertType.ERROR, previo.tipo());
        assertEquals("!! NO SE GUARDO", previo.titulo());
        assertFalse(previo.texto().contains("restauraron"));
        assertTrue(verificado.texto().contains("verificaron"));
        assertTrue(incierto.texto().contains("bloqueada"));
        assertFalse(incierto.texto().contains("restauraron"));
    }

    @Test void commitNoSeConfundeConRollback() {
        var posterior = NotificacionAbandono.de(new AbandonoAutomatico.Resultado(
                List.of(registro()), List.of(), new IllegalStateException("Ensayo"), false));
        var interfaz = NotificacionAbandono.errorPresentacion(1);
        assertTrue(posterior.texto().contains("Abandonos guardados: 1"));
        assertTrue(interfaz.texto().contains("Abandonos guardados: 1"));
        assertEquals("!! ERROR DE PRESENTACION", interfaz.titulo());
    }
}