package consumption.data;

import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.locks.ReentrantLock;

public final class BarreraEscritura {
    private static final Path DIRECTORIO = Rutas.DIARIO_RESTAURACION;
    private static final Path ACTIVO = Rutas.DIARIO_ACTIVO;
    private static final Path ARCHIVO_BLOQUEO = Rutas.DIARIO_BLOQUEO;
    private static final ReentrantLock BLOQUEO_JVM = new ReentrantLock(true);
    private static final ThreadLocal<Integer> PROFUNDIDAD = ThreadLocal.withInitial(() -> 0);
    private BarreraEscritura() {
    }

    @FunctionalInterface
    public interface Accion<T> {
        T ejecutar() throws Exception;
    }

    public static <T> T conBloqueo(Accion<T> accion) throws Exception {
        BLOQUEO_JVM.lock();
        try {
            Rutas.exigirPerfilSeguro();
            int profundidad = PROFUNDIDAD.get();
            if (profundidad > 0) {
                PROFUNDIDAD.set(profundidad + 1);
                try {
                    return accion.ejecutar();
                } finally {
                    PROFUNDIDAD.set(profundidad);
                }
            }
            Files.createDirectories(DIRECTORIO);
            try (FileChannel canal = FileChannel.open(ARCHIVO_BLOQUEO, Rutas.generosAislados()
                    ? java.util.Set.of(StandardOpenOption.CREATE, StandardOpenOption.WRITE, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                    : java.util.Set.of(StandardOpenOption.CREATE, StandardOpenOption.WRITE));
                 FileLock bloqueo = canal.lock()) {
                Rutas.exigirPerfilSeguro();
                PROFUNDIDAD.set(1);
                try {
                    return accion.ejecutar();
                } finally {
                    PROFUNDIDAD.remove();
                }
            }
        } finally {
            BLOQUEO_JVM.unlock();
        }
    }

    public static void escritura(Runnable accion) {
        try {
            conBloqueo(() -> {
                if (Files.exists(ACTIVO) && !DiarioRestauracion.enTransaccion())
                    throw new IllegalStateException("Recuperacion pendiente: escritura bloqueada");
                accion.run();
                return null;
            });
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("No se pudo adquirir el bloqueo de escritura", ex);
        }
    }
}