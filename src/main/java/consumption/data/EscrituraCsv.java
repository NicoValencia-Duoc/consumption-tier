package consumption.data;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

final class EscrituraCsv {
    private EscrituraCsv() {}

    static void escribir(String csv, Path destino) throws IOException {
        try {
            BarreraEscritura.conBloqueo(() -> {
                if (Files.exists(Rutas.DIARIO_ACTIVO)) {
                    throw new IOException("Recuperacion pendiente");
                }
                Path archivo = validarDestino(destino);
                Path temporal = null;
                try {
                    temporal = Files.createTempFile(archivo.getParent(), "the-maw-export-", ".tmp");
                    Files.writeString(temporal, csv, StandardCharsets.UTF_8);
                    validarDestino(archivo);
                    try {
                        Files.move(temporal, archivo, StandardCopyOption.ATOMIC_MOVE,
                                StandardCopyOption.REPLACE_EXISTING);
                    } catch (AtomicMoveNotSupportedException ex) {
                        Files.move(temporal, archivo, StandardCopyOption.REPLACE_EXISTING);
                    }
                } catch (IOException | RuntimeException ex) {
                    RegistroErrores.notificar(RegistroErrores.Codigo.EXPORTACION_CSV, ex);
                    throw ex;
                } finally {
                    if (temporal != null) Files.deleteIfExists(temporal);
                }
                return null;
            });
        } catch (IOException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IOException("No se pudo exportar CSV", ex);
        }
    }

    private static Path validarDestino(Path destino) throws IOException {
        if (destino == null) throw new IOException("Destino CSV no indicado.");
        Path ruta = destino.toAbsolutePath().normalize();
        if (ruta.getFileName() == null || !ruta.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw new IOException("El destino debe tener extension CSV.");
        }
        Path base = Rutas.BASE.toRealPath();
        Path padre = ruta.getParent().toRealPath();
        Path archivo = padre.resolve(ruta.getFileName());
        if (ruta.startsWith(Rutas.BASE.toAbsolutePath().normalize()) || archivo.startsWith(base)) {
            throw new IOException("No se puede exportar dentro de la carpeta interna de THE MAW.");
        }
        if (Files.isSymbolicLink(archivo)) throw new IOException("Destino CSV mediante enlace simbolico.");
        if (Files.exists(archivo, LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isRegularFile(archivo, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("El destino CSV no es un archivo regular.");
            }
            try (var internos = Files.walk(base)) {
                for (Path interno : (Iterable<Path>) internos::iterator) {
                    if (Files.isRegularFile(interno) && Files.isSameFile(interno, archivo)) {
                        throw new IOException("El destino CSV es un alias de un archivo interno.");
                    }
                }
            }
        }
        return archivo;
    }
}