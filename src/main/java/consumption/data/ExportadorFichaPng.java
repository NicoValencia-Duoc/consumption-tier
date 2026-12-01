package consumption.data;

import consumption.model.ItemConsumption;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Locale;
import java.util.Objects;
import javax.imageio.ImageIO;
import javax.imageio.stream.FileImageOutputStream;

public final class ExportadorFichaPng {
    private ExportadorFichaPng() {
    }

    public static final class Destino {
        private final Path archivo;
        private final BasicFileAttributes anterior;

        private Destino(Path archivo, BasicFileAttributes anterior) {
            this.archivo = archivo;
            this.anterior = anterior;
        }

        public Path archivo() { return archivo; }
        public boolean existe() { return anterior != null; }
    }

    public static String nombreSugerido(String titulo) {
        String nombre = titulo == null ? "" : titulo.replaceAll("[\\p{Cntrl}<>:\"/\\\\|?*]", "_").strip();
        nombre = nombre.replaceAll("[. ]+$", "");
        if (nombre.toLowerCase(Locale.ROOT).endsWith(".png")) nombre = nombre.substring(0, nombre.length() - 4);
        nombre = nombre.replaceAll("[. ]+$", "");
        if (nombre.isBlank()) nombre = "registro";
        int limite = nombre.offsetByCodePoints(0, Math.min(60, nombre.codePointCount(0, nombre.length())));
        nombre = nombre.substring(0, limite).replaceAll("[. ]+$", "");
        return "THE_MAW_" + nombre + ".png";
    }

    public static Destino preparar(Path destino) throws IOException {
        if (destino == null) throw new IOException("Destino PNG no indicado.");
        Path ruta = destino.toAbsolutePath().normalize();
        if (ruta.getFileName() == null) throw new IOException("Destino PNG no valido.");
        String nombre = ruta.getFileName().toString();
        if (nombre.matches(".*[\\p{Cntrl}<>:\"/\\\\|?*].*") || nombre.endsWith(" ") || nombre.endsWith(".")) {
            throw new IOException("Nombre de archivo no valido.");
        }
        if (!nombre.contains(".")) ruta = ruta.resolveSibling(nombre + ".png");
        else if (!nombre.toLowerCase(Locale.ROOT).endsWith(".png")) {
            throw new IOException("El destino debe tener extension PNG.");
        }
        if (nombre.split("\\.", 2)[0].matches("(?i)CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9]")) {
            throw new IOException("Nombre de archivo reservado.");
        }
        Path archivo = validarDestino(ruta);
        return new Destino(archivo, atributos(archivo));
    }

    public static void exportar(ItemConsumption item, Destino destino, boolean reemplazar) throws IOException {
        escribir(destino, reemplazar, temporal -> {
            try (var salida = new FileImageOutputStream(temporal.toFile())) {
                if (!ImageIO.write(RenderizadorFicha.renderizar(item), "png", salida)) {
                    throw new IOException("Codificador PNG no disponible.");
                }
            }
        });
    }

    @FunctionalInterface
    interface Codificador {
        void escribir(Path temporal) throws IOException;
    }

    static void escribir(Destino destino, boolean reemplazar, Codificador codificador) throws IOException {
        if (destino == null) throw new IOException("Destino PNG no indicado.");
        if (destino.existe() && !reemplazar) throw new IOException("Reemplazo no autorizado.");
        try {
            BarreraEscritura.conBloqueo(() -> {
                if (Files.exists(Rutas.DIARIO_ACTIVO, LinkOption.NOFOLLOW_LINKS)) {
                    throw new IOException("Recuperacion pendiente.");
                }
                verificar(destino);
                Path temporal = null;
                try {
                    temporal = Files.createTempFile(destino.archivo.getParent(), "the-maw-png-", ".tmp");
                    codificador.escribir(temporal);
                    verificar(destino);
                    if (destino.existe()) {
                        Files.move(temporal, destino.archivo, StandardCopyOption.ATOMIC_MOVE,
                                StandardCopyOption.REPLACE_EXISTING);
                    } else {
                        Files.createLink(destino.archivo, temporal);
                    }
                } catch (IOException | RuntimeException ex) {
                    RegistroErrores.notificar(RegistroErrores.Codigo.EXPORTACION_PNG, ex);
                    throw ex;
                } finally {
                    if (temporal != null) Files.deleteIfExists(temporal);
                }
                return null;
            });
        } catch (IOException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IOException("No se pudo exportar PNG.", ex);
        }
    }

    private static BasicFileAttributes atributos(Path archivo) throws IOException {
        if (Files.notExists(archivo, LinkOption.NOFOLLOW_LINKS)) return null;
        return Files.readAttributes(archivo, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
    }

    private static void verificar(Destino destino) throws IOException {
        Path archivo = validarDestino(destino.archivo);
        BasicFileAttributes actual = atributos(archivo);
        BasicFileAttributes anterior = destino.anterior;
        if (!archivo.equals(destino.archivo) || (anterior == null) != (actual == null)
                || anterior != null && (!Objects.equals(anterior.fileKey(), actual.fileKey())
                || anterior.size() != actual.size() || !anterior.lastModifiedTime().equals(actual.lastModifiedTime())
                || !anterior.creationTime().equals(actual.creationTime()))) {
            throw new IOException("El destino cambio desde la seleccion.");
        }
    }

    private static Path validarDestino(Path ruta) throws IOException {
        Path base = Rutas.BASE.toRealPath();
        Path padre = ruta.getParent().toRealPath();
        Path archivo = padre.resolve(ruta.getFileName());
        if (ruta.startsWith(Rutas.BASE.toAbsolutePath().normalize()) || archivo.startsWith(base)) {
            throw new IOException("No se puede exportar dentro de la carpeta interna de THE MAW.");
        }
        if (Files.isSymbolicLink(archivo)) throw new IOException("Destino PNG mediante enlace simbolico.");
        if (Files.exists(archivo, LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isRegularFile(archivo, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("El destino PNG no es un archivo regular.");
            }
            try (var internos = Files.walk(base)) {
                for (Path interno : (Iterable<Path>) internos::iterator) {
                    if (Files.isRegularFile(interno) && Files.isSameFile(interno, archivo)) {
                        throw new IOException("El destino PNG es un alias de un archivo interno.");
                    }
                }
            }
        }
        return archivo;
    }
}
