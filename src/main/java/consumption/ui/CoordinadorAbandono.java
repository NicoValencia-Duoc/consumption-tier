package consumption.ui;

import consumption.data.AbandonoAutomatico;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

final class CoordinadorAbandono {
    private LocalDate ultimaFecha;
    private boolean pendiente = true;
    private boolean evaluando;
    private boolean cerrado;
    private boolean episodioError;
    private final Function<LocalDate, AbandonoAutomatico.Resultado> evaluar;
    private final Consumer<AbandonoAutomatico.Resultado> resultado;
    private final Consumer<RuntimeException> errorPresentacion;

    CoordinadorAbandono(Function<LocalDate, AbandonoAutomatico.Resultado> evaluar,
                        Consumer<AbandonoAutomatico.Resultado> resultado,
                        Consumer<RuntimeException> errorPresentacion) {
        this.evaluar = evaluar;
        this.resultado = resultado;
        this.errorPresentacion = errorPresentacion;
    }

    void solicitar() {
        if (!cerrado) pendiente = true;
    }

    void pulso(LocalDate fecha, boolean seguro) {
        if (cerrado) return;
        if (!fecha.equals(ultimaFecha)) {
            ultimaFecha = fecha;
            pendiente = true;
        }
        if (!pendiente || !seguro || evaluando) return;
        pendiente = false;
        evaluando = true;
        try {
            AbandonoAutomatico.Resultado actual;
            try {
                actual = evaluar.apply(fecha);
            } catch (RuntimeException ex) {
                actual = new AbandonoAutomatico.Resultado(List.of(), List.of(), ex, false);
            }
            boolean notificar = actual.error() == null || !episodioError || !actual.confirmados().isEmpty();
            episodioError = actual.error() != null;
            if (notificar) resultado.accept(actual);
        } catch (RuntimeException ex) {
            errorPresentacion.accept(ex);
        } finally {
            evaluando = false;
        }
    }

    void cerrar() {
        cerrado = true;
        pendiente = false;
    }
}