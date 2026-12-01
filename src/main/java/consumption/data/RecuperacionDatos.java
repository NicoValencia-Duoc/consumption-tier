package consumption.data;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public final class RecuperacionDatos {
    private static final int VERSION_ADMITIDA = 1;
    private static final DateTimeFormatter FECHA =
            DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss_SSS");

    private RecuperacionDatos() {}

    public record ConfirmacionMetas(String huellaActual, String huellaRespaldo) {}

    public static final class ConfirmacionMetasRequerida extends IOException {
        private final ConfirmacionMetas confirmacion;

        private ConfirmacionMetasRequerida(ConfirmacionMetas confirmacion) {
            super("El respaldo no contiene metas mensuales. Se perderan las configuraciones actuales; confirma la restauracion fiel.");
            this.confirmacion = confirmacion;
        }

        public ConfirmacionMetas confirmacion() { return confirmacion; }
    }

    private static String huella(byte[] bytes) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }

    static void exigirConfirmacionMetas(byte[] destino, ConfirmacionMetas confirmada) throws IOException {
        if (FormatoMetasMensuales.raiz(destino).has(FormatoMetasMensuales.CLAVE) || !Files.exists(Rutas.DATOS)) return;
        byte[] bytes = Files.readAllBytes(Rutas.DATOS);
        boolean actuales;
        try { actuales = FormatoMetasMensuales.raiz(bytes).has(FormatoMetasMensuales.CLAVE); }
        catch (com.google.gson.JsonParseException | IllegalStateException | java.nio.charset.CharacterCodingException ex) { return; }
        if (actuales) {
            var requerida = new ConfirmacionMetas(huella(bytes), huella(destino));
            if (!requerida.equals(confirmada)) throw new ConfirmacionMetasRequerida(requerida);
        }
    }

    public static Optional<Path> ultimoRespaldoLegible() throws IOException {
        return ultimoRespaldoLegible(false);
    }
    public static Optional<Path> ultimoRespaldoLegible(boolean generos) throws IOException {
        List<Path> copias = RespaldoAutomatico.listar();
        return copias.stream()
                .sorted(Comparator.reverseOrder())
                .filter(zip -> esLegible(zip, generos))
                .findFirst();
    }

    private static boolean esLegible(Path zip, boolean generos) {
        try {
            byte[] bytes = leerDatosZip(zip);
            if (generos) RepositorioJson.prepararRespaldoGeneros(bytes);
            else comprobarContenido(bytes);
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private static byte[] leerDatosZip(Path zip) throws IOException {
        try (ZipFile archivo = new ZipFile(zip.toFile())) {
            ZipEntry entrada = archivo.getEntry("datos.json");
            if (entrada == null || entrada.isDirectory()) {
                throw new IOException("El ZIP no contiene datos.json.");
            }
            try (var entradaDatos = archivo.getInputStream(entrada)) {
                return entradaDatos.readAllBytes();
            }
        }
    }

    static void comprobarContenido(byte[] bytes) throws IOException {
        FormatoMetasMensuales.validarRespaldo(bytes);
        try (Reader lector = new InputStreamReader(
                new java.io.ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
            JsonElement raiz = JsonParser.parseReader(lector);
            if (!raiz.isJsonObject()) throw new IOException("Raiz JSON invalida.");
            JsonObject objeto = raiz.getAsJsonObject();
            if (objeto.has("versionFormato")) {
                JsonElement v = objeto.get("versionFormato");
                if (!v.isJsonPrimitive() || !v.getAsJsonPrimitive().isNumber()) {
                    throw new IOException("Version de formato invalida.");
                }
                int version = v.getAsInt();
                if (version < 0 || version > VERSION_ADMITIDA) {
                    throw new IOException("Version de formato incompatible.");
                }
            }
            for (String nombre : List.of("juegos", "libros", "peliculas", "series")) {
                if (objeto.has(nombre) && !objeto.get(nombre).isJsonArray()) {
                    throw new IOException("Categoria invalida: " + nombre);
                }
            }
            RepositorioJson.comprobarNumeracionLegado(objeto);
        } catch (RuntimeException ex) {
            throw new IOException("JSON no legible en respaldo.", ex);
        }
    }

    public static Path restaurarSoloDatos(Path zip) throws IOException {
        return restaurarSoloDatos(zip, false);
    }

    public static Path restaurarSoloDatos(Path zip, boolean generos) throws IOException {
        return restaurarSoloDatos(zip, generos, null);
    }

    public static Path restaurarSoloDatos(Path zip, boolean generos, ConfirmacionMetas confirmarPerdidaMetas) throws IOException {
        if (generos) Rutas.exigirOrigenEnsayo(zip);
        return ejecutarProtegido(() -> restaurarSoloDatosInterno(zip, generos, confirmarPerdidaMetas));
    }

    private static Path restaurarSoloDatosInterno(Path zip, boolean generos, ConfirmacionMetas confirmarPerdidaMetas) throws IOException {
        byte[] original = leerDatosZip(zip);
        byte[] bytes = original;
        if (generos) bytes = RepositorioJson.prepararRespaldoGeneros(bytes);
        else comprobarContenido(bytes);
        exigirConfirmacionMetas(original, confirmarPerdidaMetas);
        Files.createDirectories(Rutas.BASE);

        Path copiaEmergencia = null;
        if (Files.exists(Rutas.DATOS)) {
            String marca = FECHA.format(LocalDateTime.now());
            copiaEmergencia = Rutas.BASE.resolve("datos-antes-recuperacion-" + marca + ".json");
            Files.copy(Rutas.DATOS, copiaEmergencia);
        }

        Path temporal = Files.createTempFile(Rutas.BASE, "recuperacion-", ".tmp");
        try {
            Files.write(temporal, bytes);
            mover(temporal, Rutas.DATOS);
        } finally {
            Files.deleteIfExists(temporal);
        }
        return copiaEmergencia;
    }

    public static void revertir(Path copiaEmergencia) throws IOException {
        ejecutarProtegido(() -> { revertirInterno(copiaEmergencia); return null; });
    }

    private static void revertirInterno(Path copiaEmergencia) throws IOException {
        if (copiaEmergencia == null) {
            Files.deleteIfExists(Rutas.DATOS);
            return;
        }
        Path temporal = Files.createTempFile(Rutas.BASE, "reversion-", ".tmp");
        try {
            Files.copy(copiaEmergencia, temporal, StandardCopyOption.REPLACE_EXISTING);
            mover(temporal, Rutas.DATOS);
        } finally {
            Files.deleteIfExists(temporal);
        }
    }

    @FunctionalInterface interface Operacion<T> { T ejecutar() throws IOException; }
    static <T> T ejecutarProtegido(Operacion<T> operacion) throws IOException {
        try {
            return BarreraEscritura.conBloqueo(() -> {
                Path active = Rutas.DIARIO_ACTIVO;
                if (Files.exists(active) && !DiarioRestauracion.enTransaccion())
                    throw new IOException("Recuperacion pendiente: operacion bloqueada");
                return operacion.ejecutar();
            });
        } catch (IOException e) { throw e; }
        catch (Exception e) { throw new IOException("Error al adquirir barrera de escritura", e); }
    }

    static void mover(Path origen, Path destino) throws IOException {
        if (Rutas.generosHabilitados()) {
            try (var canal = java.nio.channels.FileChannel.open(origen, StandardOpenOption.WRITE)) {
                canal.force(true);
            }
        }
        try {
            Files.move(origen, destino, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            if (Rutas.generosHabilitados()) throw e;
            Files.move(origen, destino, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}