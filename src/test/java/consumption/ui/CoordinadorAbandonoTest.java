package consumption.ui;

import consumption.data.AbandonoAutomatico;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CoordinadorAbandonoTest {
    private static final LocalDate HOY = LocalDate.of(2026, 11, 30);

    @Test void pulsoSelectivoYRecuperacion() {
        var fechas = new ArrayList<LocalDate>();
        var c = new CoordinadorAbandono(f -> {
            fechas.add(f);
            return new AbandonoAutomatico.Resultado(List.of(), List.of(), null, false);
        }, r -> {}, ex -> {});
        c.pulso(HOY, true);
        for (int i = 0; i < 120; i++) c.pulso(HOY, true);
        c.pulso(HOY.plusDays(1), false);
        c.pulso(HOY.plusDays(5), false);
        c.pulso(HOY.plusDays(5), true);
        c.pulso(HOY, true);
        c.solicitar();
        c.pulso(HOY, false);
        c.pulso(HOY, true);
        c.pulso(HOY, true);
        c.cerrar();
        c.solicitar();
        c.pulso(HOY.plusDays(1), true);
        assertEquals(List.of(HOY, HOY.plusDays(5), HOY, HOY), fechas);
    }

    @Test void falloNoReintentaPorPulsoYNoRepiteAvisos() {
        var intentos = new AtomicInteger();
        var avisos = new AtomicInteger();
        var c = new CoordinadorAbandono(f -> {
            int n = intentos.incrementAndGet();
            return new AbandonoAutomatico.Resultado(List.of(), List.of(),
                    n < 3 ? new IllegalStateException("Fallo") : null, false);
        }, r -> avisos.incrementAndGet(), ex -> {});
        c.pulso(HOY, true);
        c.pulso(HOY, true);
        c.pulso(HOY.plusDays(1), true);
        assertEquals(2, intentos.get());
        assertEquals(1, avisos.get());
        c.solicitar();
        c.pulso(HOY.plusDays(1), true);
        assertEquals(3, intentos.get());
        assertEquals(2, avisos.get());
    }

    @Test void errorPresentacionNoReejecutaEvaluacion() {
        var intentos = new AtomicInteger();
        var errores = new AtomicInteger();
        var c = new CoordinadorAbandono(f -> {
            intentos.incrementAndGet();
            return new AbandonoAutomatico.Resultado(List.of(), List.of(), null, false);
        }, r -> { throw new IllegalStateException("Pantalla"); }, ex -> errores.incrementAndGet());
        c.pulso(HOY, true);
        c.pulso(HOY, true);
        assertEquals(1, intentos.get());
        assertEquals(1, errores.get());
    }
}