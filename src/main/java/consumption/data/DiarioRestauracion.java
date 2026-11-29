package consumption.data;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

public final class DiarioRestauracion {
    private static final Path DIRECTORIO = Rutas.DIARIO_RESTAURACION;
    private static final Path ACTIVO = Rutas.DIARIO_ACTIVO;
    private static final List<Path> DESTINOS = List.of(Rutas.DATOS, Rutas.PAPELERA);

    private static final ThreadLocal<Boolean> EN_TRANSACCION = ThreadLocal.withInitial(() -> false);

    private DiarioRestauracion() {
    }

    static boolean enTransaccion() {
        return EN_TRANSACCION.get();
    }
    @FunctionalInterface
    public interface Trabajo {
        void ejecutar() throws Exception;
    }

    private static void escribirAtomico(Path destino, byte[] bytes) throws IOException {
        Rutas.exigirPerfilSeguro();
        Files.createDirectories(destino.getParent());
        Path temporal = Files.createTempFile(destino.getParent(), "journal-", ".tmp");
        try {
            try (FileChannel canal = FileChannel.open(temporal, StandardOpenOption.WRITE)) {
                var buffer = ByteBuffer.wrap(bytes);
                while (buffer.hasRemaining()) canal.write(buffer);
                canal.force(true);
            }
            Files.move(temporal, destino, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temporal);
        }
    }

    private static String huella(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    private static <T> T conBloqueo(Operacion<T> accion) throws Exception {
        return BarreraEscritura.conBloqueo(accion::ejecutar);
    }
    @FunctionalInterface
    private interface Operacion<T> {
        T ejecutar() throws Exception;
    }

    public static void recuperarAntesDeCargar() throws Exception {
        conBloqueo(() -> {
            recuperarConBloqueo();
            return null;
        });
    }

    public static void ejecutar(Trabajo trabajo) throws Exception {
        conBloqueo(() -> {
            recuperarConBloqueo();
            String id = UUID.randomUUID().toString();
            Path transaccion = DIRECTORIO.resolve(id);
            Files.createDirectory(transaccion);
            Properties manifiesto = new Properties();
            manifiesto.setProperty("id", id);
            for (int i = 0; i < DESTINOS.size(); i++) {
                Path archivo = DESTINOS.get(i);
                boolean existe = Files.exists(archivo);
                manifiesto.setProperty("f" + i + ".exists", Boolean.toString(existe));
                if (existe) {
                    byte[] contenido = Files.readAllBytes(archivo);
                    escribirAtomico(transaccion.resolve("f" + i + ".before"), contenido);
                    manifiesto.setProperty("f" + i + ".sha", huella(contenido));
                    manifiesto.setProperty("f" + i + ".size", Integer.toString(contenido.length));
                }
            }
            ByteArrayOutputStream salida = new ByteArrayOutputStream();
            manifiesto.store(salida, "C14 experimental journal");
            escribirAtomico(transaccion.resolve("manifest"), salida.toByteArray());
            escribirAtomico(ACTIVO, id.getBytes(StandardCharsets.UTF_8));
            try {
                EN_TRANSACCION.set(true);
                try {
                    trabajo.ejecutar();
                } finally {
                    EN_TRANSACCION.remove();
                }
                Rutas.exigirPerfilSeguro();
                escribirAtomico(transaccion.resolve("committed"), id.getBytes(StandardCharsets.UTF_8));
                Files.delete(ACTIVO);
            } catch (Exception ex) {
                try {
                    recuperarConBloqueo();
                } catch (Exception fallo) {
                    ex.addSuppressed(fallo);
                }
                throw ex;
            }
            return null;
        });
    }

    private static void recuperarConBloqueo() throws Exception {
        Rutas.exigirPerfilSeguro();
        if (!Files.exists(ACTIVO)) return;
        String id = Files.readString(ACTIVO).trim();
        if (!id.matches("[0-9a-fA-F-]{36}")) throw new IOException("Identificador de transaccion invalido");
        Path transaccion = DIRECTORIO.resolve(id);
        Properties manifiesto = new Properties();
        try (InputStream entrada = Files.newInputStream(transaccion.resolve("manifest"))) {
            manifiesto.load(entrada);
        }
        if (!id.equals(manifiesto.getProperty("id"))) throw new IOException("Identificador del manifiesto no coincide");
        if (Files.exists(transaccion.resolve("committed"))) {
            if (!id.equals(Files.readString(transaccion.resolve("committed")).trim())) throw new IOException("Identificador de confirmacion no coincide");
            Files.delete(ACTIVO);
            return;
        }
        List<byte[]> contenidos = new ArrayList<>();
        for (int i = 0; i < DESTINOS.size(); i++) {
            String indicador = manifiesto.getProperty("f" + i + ".exists");
            if ("false".equals(indicador)) contenidos.add(null);
            else if ("true".equals(indicador)) {
                byte[] contenido = Files.readAllBytes(transaccion.resolve("f" + i + ".before"));
                if (!huella(contenido).equals(manifiesto.getProperty("f" + i + ".sha"))
                        || contenido.length != Long.parseLong(manifiesto.getProperty("f" + i + ".size", "-1")))
                    throw new IOException("Instantanea invalida: "+i);
                contenidos.add(contenido);
            } else throw new IOException("Indicador de existencia invalido: "+i);
        }
        for (int i = 0; i < DESTINOS.size(); i++) {
            if (i == 1 && Boolean.getBoolean("maw.c17.failRollbackSecond"))
                throw new IOException("C17 fallo inyectado durante la restauracion del segundo archivo");
            if (contenidos.get(i) == null) Files.deleteIfExists(DESTINOS.get(i));
            else escribirAtomico(DESTINOS.get(i), contenidos.get(i));
        }
        Files.delete(ACTIVO);
    }
}