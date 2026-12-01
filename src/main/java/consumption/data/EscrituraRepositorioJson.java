package consumption.data;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;

final class EscrituraRepositorioJson {
    private EscrituraRepositorioJson() {
    }

    static void guardarLegado(Path archivo, String texto) {
        Path temporal = null;
        try {
            Files.createDirectories(archivo.getParent());
            temporal = Files.createTempFile(archivo.getParent(), "datos-", ".tmp");
            var codificado = StandardCharsets.UTF_8.newEncoder().encode(CharBuffer.wrap(texto));
            byte[] bytes = new byte[codificado.remaining()];
            codificado.get(bytes);
            escribirVerificado(temporal, bytes);
            try {
                Files.move(temporal, archivo, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temporal, archivo, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo guardar datos.json.", ex);
        } finally {
            limpiar(temporal, "No se pudo limpiar temporal: ");
        }
    }

    @FunctionalInterface
    interface OperacionArchivo {
        void ejecutar(Path temporal, Path destino) throws IOException;
    }

    static void guardarGeneros(Path archivo, byte[] bytes, byte[] instantanea) {
        guardarEstricto(archivo, bytes, instantanea, "datos-generos-", "No se pudo guardar el formato de generos.",
                (temporal, destino) -> {}, EscrituraRepositorioJson::moverAtomico);
    }

    static void guardarAbandonos(Path archivo, byte[] bytes, byte[] instantanea) {
        guardarEstricto(archivo, bytes, instantanea, "datos-abandono-", "No se guardaron los abandonos.",
                (temporal, destino) -> {}, EscrituraRepositorioJson::moverAtomico);
    }

    static void guardarMetas(Path archivo, byte[] bytes, byte[] instantanea) {
        guardarMetas(archivo, bytes, instantanea, (temporal, destino) -> {}, EscrituraRepositorioJson::moverAtomico);
    }

    static void guardarMetas(Path archivo, byte[] bytes, byte[] instantanea,
                             OperacionArchivo trasEscribir, OperacionArchivo mover) {
        guardarEstricto(archivo, bytes, instantanea, "datos-metas-", "No se pudieron guardar las metas mensuales.", trasEscribir, mover);
    }

    private static void moverAtomico(Path temporal, Path destino) throws IOException {
        Files.move(temporal, destino, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    private static void guardarEstricto(Path archivo, byte[] bytes, byte[] instantanea,
                                        String prefijo, String mensaje, OperacionArchivo trasEscribir,
                                        OperacionArchivo mover) {
        Path temporal = null;
        try {
            Files.createDirectories(archivo.getParent());
            exigirInstantanea(archivo, instantanea, "Los datos cambiaron desde la ultima carga. Recarga antes de guardar.");
            temporal = Files.createTempFile(archivo.getParent(), prefijo, ".tmp");
            escribirDurable(temporal, bytes);
            trasEscribir.ejecutar(temporal, archivo);
            verificar(temporal, bytes);
            exigirInstantanea(archivo, instantanea, "Los datos cambiaron durante la escritura. Recarga antes de guardar.");
            mover.ejecutar(temporal, archivo);
        } catch (IOException ex) {
            throw new IllegalStateException(mensaje, ex);
        } finally {
            limpiar(temporal, "Temporal pendiente: ");
        }
    }

    private static void exigirInstantanea(Path archivo, byte[] instantanea, String mensaje) throws IOException {
        if (!Arrays.equals(instantanea, Files.exists(archivo) ? Files.readAllBytes(archivo) : null))
            throw new IOException(mensaje);
    }

    private static void escribirVerificado(Path temporal, byte[] bytes) throws IOException {
        escribirDurable(temporal, bytes);
        verificar(temporal, bytes);
    }

    private static void escribirDurable(Path temporal, byte[] bytes) throws IOException {
        try (var canal = FileChannel.open(temporal, StandardOpenOption.WRITE)) {
            var buffer = ByteBuffer.wrap(bytes);
            while (buffer.hasRemaining()) canal.write(buffer);
            canal.force(true);
        }
    }

    private static void verificar(Path temporal, byte[] bytes) throws IOException {
        if (!Arrays.equals(bytes, Files.readAllBytes(temporal)))
            throw new IOException("No se pudo verificar la escritura temporal.");
    }

    private static void limpiar(Path temporal, String mensaje) {
        if (temporal != null) try {
            Files.deleteIfExists(temporal);
        } catch (IOException ex) {
            RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_TEMPORAL, ex);
        }
    }
}