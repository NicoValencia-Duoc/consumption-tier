package consumption.data;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

public final class DiarioZipImagenes {
    private static final Path DIRECTORIO = Rutas.BASE.resolve("diario-zip-imagenes-b03");
    private static final Path ACTIVO = DIRECTORIO.resolve("active");

    private DiarioZipImagenes() {
    }

    static void exigirSinPendiente() throws IOException {
        if (pendiente()) throw new IOException("Restauracion ZIP pendiente; escritura de metas bloqueada.");
    }

    static boolean pendiente() {
        return Files.exists(ACTIVO, LinkOption.NOFOLLOW_LINKS);
    }

    public static void iniciar(List<Path> destinos) throws IOException {
        iniciar(destinos, null);
    }

    static void iniciar(List<Path> destinos, Path staging) throws IOException {
        if (Files.exists(ACTIVO)) throw new IOException("Restauracion ZIP pendiente");
        Files.createDirectories(DIRECTORIO);
        String id = UUID.randomUUID().toString();
        Path transaccion = DIRECTORIO.resolve(id);
        Files.createDirectory(transaccion);
        Properties manifiesto = new Properties();
        manifiesto.setProperty("id", id);
        manifiesto.setProperty("count", Integer.toString(destinos.size()));
        if (staging != null) {
            Path preparado = validarStaging(staging);
            manifiesto.setProperty("staging", Rutas.BASE.toAbsolutePath().normalize().relativize(preparado).toString());
        }
        for (int i = 0; i < destinos.size(); i++) {
            Path destino = destinos.get(i).toAbsolutePath().normalize();
            if (!destino.startsWith(Rutas.BASE.toAbsolutePath().normalize())) throw new IOException("Ruta fuera de base");
            if (Files.isSymbolicLink(destino)) throw new IOException("Destino simbolico");
            manifiesto.setProperty("path." + i, Rutas.BASE.toAbsolutePath().normalize().relativize(destino).toString());
            boolean existe = Files.exists(destino, LinkOption.NOFOLLOW_LINKS);
            manifiesto.setProperty("exists." + i, Boolean.toString(existe));
            if (existe) {
                Path respaldo = transaccion.resolve(i + ".before");
                Files.copy(destino, respaldo);
                forzar(respaldo);
                manifiesto.setProperty("sha." + i, huella(respaldo));
            }
        }
        Path propiedades = transaccion.resolve("manifest.tmp");
        try (OutputStream flujo = Files.newOutputStream(propiedades)) {
            manifiesto.store(flujo, "ZIP restore before images and JSON");
        }
        forzar(propiedades);
        Files.move(propiedades, transaccion.resolve("manifest"), StandardCopyOption.ATOMIC_MOVE);
        forzarDirectorio(transaccion);
        escribirAtomico(ACTIVO, id.getBytes(StandardCharsets.UTF_8));
        forzarDirectorio(DIRECTORIO);
    }

    public static void confirmar() throws IOException {
        if (!Files.exists(ACTIVO)) throw new IOException("No hay diario ZIP activo");
        String id = Files.readString(ACTIVO).trim();
        Path transaccion = DIRECTORIO.resolve(id);
        escribirAtomico(transaccion.resolve("committed"), id.getBytes(StandardCharsets.UTF_8));
        Files.delete(ACTIVO);
        forzarDirectorio(DIRECTORIO);
    }

    public static void recuperarPendiente() throws IOException {
        try {
            BarreraEscritura.conBloqueo(() -> {
                recuperarInterno();
                return null;
            });
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("Recuperacion ZIP fallida", e);
        }
    }

    private static void recuperarInterno() throws IOException {
        if (!Files.exists(ACTIVO)) return;
        String id = Files.readString(ACTIVO).trim();
        if (!id.matches("[0-9a-fA-F-]{36}")) throw new IOException("ID de diario ZIP invalido");
        Path transaccion = DIRECTORIO.resolve(id);
        Properties manifiesto = new Properties();
        try (InputStream entrada = Files.newInputStream(transaccion.resolve("manifest"))) {
            manifiesto.load(entrada);
        }
        if (!id.equals(manifiesto.getProperty("id"))) throw new IOException("Diario ZIP no coincide");
        String relativaStaging = manifiesto.getProperty("staging");
        Path staging = relativaStaging == null ? null : validarStaging(Rutas.BASE.resolve(relativaStaging));
        if (Files.exists(transaccion.resolve("committed"))) {
            if (!id.equals(Files.readString(transaccion.resolve("committed")).trim())) throw new IOException("Confirmacion ZIP invalida");
            limpiarTrasRecuperacion(staging);
            Files.delete(ACTIVO);
            return;
        }
        int cantidad = Integer.parseInt(manifiesto.getProperty("count","-1"));
        if (cantidad < 2 || cantidad > 10002) throw new IOException("Cantidad invalida de destinos");
        List<Path> destinos = new ArrayList<>();
        for (int i = 0; i < cantidad; i++) {
            String relativa = manifiesto.getProperty("path." + i);
            if (relativa == null) throw new IOException("Falta destino en diario");
            Path destino = Rutas.BASE.resolve(relativa).toAbsolutePath().normalize();
            if (!destino.startsWith(Rutas.BASE.toAbsolutePath().normalize()) || Files.isSymbolicLink(destino)) throw new IOException("Destino inseguro");
            String existe = manifiesto.getProperty("exists." + i);
            if ("true".equals(existe)) {
                Path anterior = transaccion.resolve(i + ".before");
                if (!Files.isRegularFile(anterior) || !huella(anterior).equals(manifiesto.getProperty("sha." + i))) throw new IOException("Instantanea alterada: "+i);
            } else if (!"false".equals(existe)) throw new IOException("Indicador invalido");
            destinos.add(destino);
        }
        for (int i = 0; i < cantidad; i++) {
            Path destino = destinos.get(i);
            if ("true".equals(manifiesto.getProperty("exists." + i))) {
                Files.createDirectories(destino.getParent());
                Path temporal = Files.createTempFile(destino.getParent(),"zip-rollback-",".tmp");
                try {
                    Files.copy(transaccion.resolve(i + ".before"), temporal, StandardCopyOption.REPLACE_EXISTING);
                    forzar(temporal);
                    RecuperacionDatos.mover(temporal, destino);
                } finally {
                    Files.deleteIfExists(temporal);
                }
            } else Files.deleteIfExists(destino);
        }
        limpiarTrasRecuperacion(staging);
        Files.delete(ACTIVO);
        forzarDirectorio(DIRECTORIO);
    }

    private static Path validarStaging(Path ruta) throws IOException {
        Path base = Rutas.BASE.toAbsolutePath().normalize();
        Path imagenes = Rutas.IMAGENES.toAbsolutePath().normalize();
        Path staging = ruta.toAbsolutePath().normalize();
        if ((!base.equals(staging.getParent()) && !imagenes.equals(staging.getParent()))
                || !staging.getFileName().toString().matches("maw-restaurar-zip-[0-9]+")
                || Files.isSymbolicLink(staging.getParent()) || Files.isSymbolicLink(staging))
            throw new IOException("Temporal de diario ZIP inseguro");
        return staging;
    }

    static void limpiarStaging(Path ruta) throws IOException {
        if (ruta == null) return;
        Path staging = validarStaging(ruta);
        if (Files.notExists(staging, LinkOption.NOFOLLOW_LINKS)) return;
        if (!Files.isDirectory(staging, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Temporal ZIP no es directorio");
        try (var archivos = Files.list(staging)) {
            for (Path archivo : (Iterable<Path>) archivos::iterator) {
                if (!Files.isRegularFile(archivo, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Entrada temporal ZIP insegura");
                Files.delete(archivo);
            }
        }
        Files.delete(staging);
    }

    private static void limpiarTrasRecuperacion(Path staging) {
        try { limpiarStaging(staging); }
        catch (IOException | RuntimeException ex) {
            RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_TEMPORAL, ex);
        }
    }

    private static String huella(Path archivo) throws IOException {
        try {
            MessageDigest resumen = MessageDigest.getInstance("SHA-256");
            try (InputStream entrada = Files.newInputStream(archivo)) {
                byte[] buffer = new byte[8192];
                int leidos;
                while ((leidos = entrada.read(buffer)) != -1) resumen.update(buffer, 0, leidos);
            }
            return HexFormat.of().formatHex(resumen.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    private static void forzar(Path archivo) throws IOException {
        try (FileChannel canal = FileChannel.open(archivo, StandardOpenOption.READ)) {
            canal.force(true);
        }
    }

    private static void forzarDirectorio(Path directorio) {
        try (FileChannel canal = FileChannel.open(directorio, StandardOpenOption.READ)) {
            canal.force(true);
        } catch (IOException | UnsupportedOperationException ignorada) {
        }
    }

    private static void escribirAtomico(Path destino, byte[] datos) throws IOException {
        Path temporal = Files.createTempFile(destino.getParent(),"journal-",".tmp");
        try {
            Files.write(temporal, datos);
            forzar(temporal);
            Files.move(temporal, destino, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporal);
        }
    }
}