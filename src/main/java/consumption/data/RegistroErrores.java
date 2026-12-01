package consumption.data;

import com.sun.nio.file.ExtendedOpenOption;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

public final class RegistroErrores implements AutoCloseable {
    public enum Codigo {
        ARRANQUE_RECUPERACION(true), ARRANQUE_PREFERENCIAS(true), ARRANQUE_BIBLIOTECA(true),
        ARRANQUE_RESTAURACION(true), ARRANQUE_INESPERADO(true), CIERRE(true),
        RECURSO_ICONO(false), RECURSO_CSS(false), RECURSO_FUENTE(false), RECURSO_MUSICA(false),
        PERSISTENCIA_GUARDADO(true), PERSISTENCIA_ELIMINACION(true), PERSISTENCIA_PAPELERA(true),
        PERSISTENCIA_RECHAZADOS(true), PERSISTENCIA_RESTAURACION(true), PERSISTENCIA_RESPALDO(true),
        PERSISTENCIA_ROLLBACK(true), PERSISTENCIA_BORRADOR(false), PERSISTENCIA_TEMPORAL(false),
        PERSISTENCIA_PREFERENCIAS(true), PERSISTENCIA_ABANDONO(true), PERSISTENCIA_GENEROS(true),
        PRESENTACION_POSTCOMMIT(false), EXPORTACION_CSV(false), EXPORTACION_PNG(false),
        CARPETA_DATOS(false), AUDIO_MUSICA_APERTURA(false), AUDIO_MUSICA_REPRODUCCION(false),
        AUDIO_MUSICA_CIERRE(false), AUDIO_CLIP_APERTURA(false), AUDIO_CLIP_REPRODUCCION(false),
        AUDIO_CLIP_CIERRE(false);

        private final boolean grave;
        Codigo(boolean grave) { this.grave = grave; }
    }

    private enum Categoria {
        SIN_CAUSA, IO, ACCESO, SEGURIDAD, ESTADO, ARGUMENTO, AUDIO, MEDIA, ENLACE, RUNTIME, OTRA;
        static Categoria de(Throwable fallo) {
            if (fallo == null) return SIN_CAUSA;
            if (fallo instanceof java.nio.file.AccessDeniedException) return ACCESO;
            if (fallo instanceof IOException) return IO;
            if (fallo instanceof SecurityException) return SEGURIDAD;
            if (fallo instanceof javax.sound.sampled.LineUnavailableException) return AUDIO;
            if (fallo instanceof javafx.scene.media.MediaException) return MEDIA;
            if (fallo instanceof IllegalStateException) return ESTADO;
            if (fallo instanceof IllegalArgumentException) return ARGUMENTO;
            if (fallo instanceof LinkageError) return ENLACE;
            if (fallo instanceof RuntimeException) return RUNTIME;
            return OTRA;
        }
    }

    private record Clave(Codigo codigo, Categoria categoria) {}
    private static final class Ventana {
        final long inicio;
        int omitidas;
        Ventana(long inicio) { this.inicio = inicio; }
    }
    interface Salida extends AutoCloseable {
        void escribir(byte[] linea) throws IOException;
        @Override void close() throws IOException;
    }

    static final int LIMITE = 256 * 1024;
    static final int MAX_ENTRADA = 1024;
    static final long INTERVALO = 60_000_000_000L;
    private final Map<Clave, Ventana> ventanas = new HashMap<>();
    private final Clock reloj;
    private final LongSupplier monotono;
    private final Consumer<String> consola;
    private Salida salida;
    private boolean cerrado;

    private RegistroErrores(Salida salida, Clock reloj, LongSupplier monotono, Consumer<String> consola) {
        this.salida = salida;
        this.reloj = reloj;
        this.monotono = monotono;
        this.consola = consola;
    }

    private static volatile RegistroErrores sesion;

    public static synchronized void iniciarSesion() {
        if (sesion == null) sesion = iniciar();
    }

    public static void notificar(Codigo codigo, Throwable fallo) {
        RegistroErrores actual = sesion;
        if (actual != null) actual.registrar(codigo, fallo);
    }

    public static synchronized void cerrarSesion() {
        RegistroErrores actual = sesion;
        sesion = null;
        if (actual != null) actual.close();
    }

    public static RegistroErrores iniciar() {
        try {
            Rutas.exigirPerfilSeguro();
            return abrir(Rutas.BASE, Clock.systemUTC(), System::nanoTime, System.err::println);
        } catch (IOException | RuntimeException | ExceptionInInitializerError | NoClassDefFoundError ex) {
            RegistroErrores registro = new RegistroErrores(null, Clock.systemUTC(), System::nanoTime, System.err::println);
            registro.fallback("REGISTRO_NO_DISPONIBLE");
            return registro;
        }
    }

    static RegistroErrores abrir(Path base, Clock reloj, LongSupplier monotono, Consumer<String> consola) {
        try {
            return new RegistroErrores(new Archivos(base), reloj, monotono, consola);
        } catch (IOException | RuntimeException ex) {
            RegistroErrores registro = new RegistroErrores(null, reloj, monotono, consola);
            registro.fallback("REGISTRO_NO_DISPONIBLE");
            return registro;
        }
    }

    static RegistroErrores conSalida(Salida salida, Clock reloj, LongSupplier monotono, Consumer<String> consola) {
        return new RegistroErrores(salida, reloj, monotono, consola);
    }

    public synchronized void registrar(Codigo codigo, Throwable fallo) {
        if (cerrado || codigo == null) return;
        Clave clave = new Clave(codigo, Categoria.de(fallo));
        long ahora = monotono.getAsLong();
        Ventana anterior = ventanas.get(clave);
        if (anterior != null && ahora - anterior.inicio < INTERVALO) {
            if (anterior.omitidas < Integer.MAX_VALUE) anterior.omitidas++;
            return;
        }
        var iterador = ventanas.entrySet().iterator();
        while (iterador.hasNext()) {
            var entrada = iterador.next();
            Ventana ventana = entrada.getValue();
            if (ahora - ventana.inicio >= INTERVALO) {
                resumir(entrada.getKey(), ventana);
                iterador.remove();
            }
        }
        ventanas.put(clave, new Ventana(ahora));
        emitir(clave, 0);
    }

    private void resumir(Clave clave, Ventana ventana) {
        if (ventana.omitidas > 0) emitir(clave, ventana.omitidas);
    }

    private void emitir(Clave clave, int omitidas) {
        String linea = reloj.instant() + " " + (clave.codigo.grave ? "SEVERE" : "WARNING")
                + " " + clave.codigo.name() + " " + clave.categoria.name()
                + (omitidas == 0 ? "" : " repetidas=" + omitidas) + "\n";
        if (salida == null) { fallback(linea.stripTrailing()); return; }
        try {
            byte[] bytes = linea.getBytes(StandardCharsets.UTF_8);
            if (bytes.length > MAX_ENTRADA) throw new IOException();
            salida.escribir(bytes);
        } catch (IOException | RuntimeException ex) {
            liberarSalida();
            fallback("REGISTRO_NO_DISPONIBLE");
            fallback(linea.stripTrailing());
        }
    }

    private void fallback(String linea) {
        try { consola.accept(linea); } catch (RuntimeException ex) { }
    }

    private void liberarSalida() {
        Salida anterior = salida;
        salida = null;
        if (anterior != null) {
            try { anterior.close(); }
            catch (IOException | RuntimeException ex) { fallback("REGISTRO_CIERRE_FALLIDO"); }
        }
    }

    @Override public synchronized void close() {
        if (cerrado) return;
        cerrado = true;
        try { ventanas.forEach(this::resumir); }
        finally { ventanas.clear(); liberarSalida(); }
    }

    private static final class Archivos implements Salida {
        private static final LinkOption NOFOLLOW = LinkOption.NOFOLLOW_LINKS;
        private final Path carpeta;
        private final boolean exclusionWindows;
        private final FileChannel bloqueo;
        private final FileLock titular;
        private FileChannel actual;
        private Object identidad;
        private long bytes;

        Archivos(Path base) throws IOException {
            base = base.toAbsolutePath().normalize();
            directorio(base);
            carpeta = base.resolve("registro");
            directorio(carpeta);
            exclusionWindows = carpeta.getFileSystem() == FileSystems.getDefault()
                    && System.getProperty("os.name", "").startsWith("Windows")
                    && Files.getFileStore(carpeta).type().equalsIgnoreCase("NTFS");
            Path lock = carpeta.resolve("registro.lock");
            BasicFileAttributes previo = regular(lock);
            if (previo != null && previo.size() != 0) throw new IOException();
            FileChannel canal = abrirCanal(lock, StandardOpenOption.CREATE);
            boolean listo = false;
            try {
                FileLock obtenido = canal.tryLock();
                if (obtenido == null) throw new IOException();
                BasicFileAttributes adquirido = regular(lock);
                if (adquirido == null || adquirido.size() != 0) throw new IOException();
                verificarGeneraciones();
                bloqueo = canal;
                titular = obtenido;
                listo = true;
            } finally {
                if (!listo) canal.close();
            }
        }

        private FileChannel abrirCanal(Path ruta, StandardOpenOption creacion) throws IOException {
            if (exclusionWindows) {
                return FileChannel.open(ruta, creacion, StandardOpenOption.WRITE, NOFOLLOW,
                        ExtendedOpenOption.NOSHARE_WRITE, ExtendedOpenOption.NOSHARE_DELETE);
            }
            return FileChannel.open(ruta, creacion, StandardOpenOption.WRITE, NOFOLLOW);
        }

        private static BasicFileAttributes atributos(Path ruta) throws IOException {
            try { return Files.readAttributes(ruta, BasicFileAttributes.class, NOFOLLOW); }
            catch (NoSuchFileException ex) { return null; }
        }

        private static void directorio(Path ruta) throws IOException {
            if (atributos(ruta) == null) {
                if (ruta.getParent() == null || !ruta.getParent().equals(ruta.getParent().toRealPath())) throw new IOException();
                Files.createDirectory(ruta);
            }
            BasicFileAttributes datos = atributos(ruta);
            if (datos == null || !datos.isDirectory() || !ruta.equals(ruta.toRealPath())) throw new IOException();
        }

        private static BasicFileAttributes regular(Path ruta) throws IOException {
            BasicFileAttributes datos = atributos(ruta);
            if (datos == null) return null;
            if (!datos.isRegularFile()) throw new IOException();
            if (ruta.getFileSystem().supportedFileAttributeViews().contains("unix")
                    && ((Number) Files.getAttribute(ruta, "unix:nlink", NOFOLLOW)).longValue() != 1) throw new IOException();
            return datos;
        }

        private Path archivo(int generacion) { return carpeta.resolve("errores-" + generacion + ".log"); }

        private void verificarGeneraciones() throws IOException {
            if (!carpeta.equals(carpeta.toRealPath())) throw new IOException();
            for (int i = 0; i < 3; i++) {
                BasicFileAttributes datos = regular(archivo(i));
                if (datos != null && datos.size() > LIMITE + MAX_ENTRADA) throw new IOException();
            }
        }

        private void abrirNuevaGeneracion() throws IOException {
            if (actual != null) { actual.close(); actual = null; }
            verificarGeneraciones();
            BasicFileAttributes anterior = regular(archivo(0));
            if (anterior != null) {
                if (anterior.size() == 0) Files.delete(archivo(0));
                else {
                    if (regular(archivo(1)) != null) Files.move(archivo(1), archivo(2), StandardCopyOption.REPLACE_EXISTING);
                    Files.move(archivo(0), archivo(1), StandardCopyOption.REPLACE_EXISTING);
                }
            }
            actual = abrirCanal(archivo(0), StandardOpenOption.CREATE_NEW);
            BasicFileAttributes creado = regular(archivo(0));
            if (creado == null || (creado.fileKey() == null && !exclusionWindows)
                    || actual.size() != 0) throw new IOException();
            identidad = creado.fileKey();
            bytes = 0;
        }

        @Override public void escribir(byte[] linea) throws IOException {
            if (linea.length > MAX_ENTRADA) throw new IOException();
            if (actual == null || bytes + linea.length > LIMITE) abrirNuevaGeneracion();
            if (!carpeta.equals(carpeta.toRealPath())) throw new IOException();
            BasicFileAttributes datos = regular(archivo(0));
            if (datos == null) throw new IOException();
            if (identidad != null) {
                if (!Objects.equals(identidad, datos.fileKey())) throw new IOException();
            } else if (!exclusionWindows) throw new IOException();
            if ((exclusionWindows ? actual.size() : datos.size()) != bytes) throw new IOException();
            ByteBuffer buffer = ByteBuffer.wrap(linea);
            while (buffer.hasRemaining()) actual.write(buffer);
            bytes += linea.length;
        }

        @Override public void close() throws IOException {
            try (FileChannel canal = bloqueo; FileLock lock = titular; FileChannel registro = actual) { }
        }
    }
}
