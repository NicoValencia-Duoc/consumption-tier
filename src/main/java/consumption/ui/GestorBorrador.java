package consumption.ui;

import consumption.data.RegistroErrores;
import consumption.data.BorradorFormulario;

import javafx.animation.PauseTransition;
import javafx.util.Duration;

import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

final class GestorBorrador {
    private final Supplier<String> tipo;
    private final BooleanSupplier nuevo;
    private final Runnable persistir;
    private final Consumer<String> mensaje;
    private final PauseTransition demoraBorrador = new PauseTransition(Duration.millis(400));
    private boolean preservarBorrador;
    private boolean restaurandoBorrador;
    private boolean capturarBorrador;

    GestorBorrador(Supplier<String> tipo, BooleanSupplier nuevo, Runnable persistir,
                   Consumer<String> mensaje) {
        this.tipo = tipo;
        this.nuevo = nuevo;
        this.persistir = persistir;
        this.mensaje = mensaje;
    }

    void instalar(boolean usaGeneros, BooleanSupplier preguntar,
                  Predicate<BorradorFormulario.Datos> recuperar, Runnable marcarModificado,
                  Consumer<RuntimeException> avisar) {
        boolean incompatible = false;
        try {
            Optional<BorradorFormulario.Datos> previo = BorradorFormulario.leer(tipo.get());
            if (previo.isPresent()) {
                if (!usaGeneros && previo.get().generos != null) {
                    preservarBorrador = true;
                    incompatible = true;
                    throw new IllegalStateException("BORRADOR DE GENEROS: requiere el modo nuevo.");
                }
                if (preguntar.getAsBoolean()) {
                    restaurandoBorrador = true;
                    try {
                        if (!recuperar.test(previo.get())) {
                            preservarBorrador = true;
                            return;
                        }
                    } finally {
                        restaurandoBorrador = false;
                    }
                    marcarModificado.run();
                } else {
                    BorradorFormulario.borrar(tipo.get());
                }
            }
            capturarBorrador = true;
        } catch (RuntimeException ex) {
            if (!incompatible && !(ex instanceof IllegalArgumentException)) RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_BORRADOR, ex);
            preservarBorrador = true;
            avisar.accept(ex);
        }
    }

    void programar() {
        if (!puedeCapturar()) return;
        demoraBorrador.stop();
        demoraBorrador.setOnFinished(ev -> {
            if (!puedeCapturar()) return;
            try {
                persistir.run();
            } catch (RuntimeException ex) {
                RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_BORRADOR, ex);
                mensaje.accept("!! BORRADOR NO GUARDADO: " + ex.getMessage());
            }
        });
        demoraBorrador.playFromStart();
    }

    private boolean puedeCapturar() {
        return capturarBorrador && !restaurandoBorrador && nuevo.getAsBoolean();
    }

    void cerrar(boolean descarteConfirmado, boolean modificado) {
        demoraBorrador.stop();
        if (!descarteConfirmado && capturarBorrador && modificado && nuevo.getAsBoolean()) {
            try {
                persistir.run();
            } catch (RuntimeException ex) {
                mensaje.accept("!! BORRADOR NO GUARDADO: " + ex.getMessage());
                RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_BORRADOR, ex);
            }
        }
    }

    void confirmarGuardado() {
        detenerCaptura();
        try {
            borrarSiNuevo();
        } catch (RuntimeException ex) {
            RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_BORRADOR, ex);
        }
    }

    void descartar() {
        detenerCaptura();
        borrarSiNuevo();
    }

    private void detenerCaptura() {
        demoraBorrador.stop();
        capturarBorrador = false;
    }

    private void borrarSiNuevo() {
        if (nuevo.getAsBoolean() && !preservarBorrador) {
            BorradorFormulario.borrar(tipo.get());
        }
    }
}
