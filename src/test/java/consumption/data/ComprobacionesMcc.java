package consumption.data;

import java.util.Arrays;
import java.util.Objects;

final class ComprobacionesMcc {
    @FunctionalInterface
    interface Accion { void ejecutar() throws Exception; }

    private ComprobacionesMcc() {}

    static void exigir(boolean condicion) {
        if (!condicion) throw new AssertionError("Condicion incumplida");
    }

    static void igual(Object esperado, Object real) {
        if (!Objects.equals(esperado, real)) {
            throw new AssertionError("Esperado: " + esperado + "; real: " + real);
        }
    }

    static void bytes(byte[] esperado, byte[] real) {
        if (!Arrays.equals(esperado, real)) throw new AssertionError("Contenido binario diferente");
    }

    static void rechaza(Class<? extends Exception> tipo, Accion accion) throws Exception {
        try {
            accion.ejecutar();
        } catch (Exception ex) {
            if (tipo.isInstance(ex)) return;
            throw ex;
        }
        throw new AssertionError("Se esperaba " + tipo.getSimpleName());
    }
}