package consumption.data;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static consumption.data.RegistroErrores.Codigo.*;

class F3RegistroErroresTest {
    @TempDir Path temporal;
    final Clock reloj = Clock.fixed(Instant.parse("2026-11-30T18:00:00Z"), ZoneOffset.UTC);
    final AtomicLong tiempo = new AtomicLong();
    final List<String> consola = new ArrayList<>();
    Path base() { return temporal.resolve("perfil"); }
    Path carpeta() { return base().resolve("registro"); }
    Path log(int n) { return carpeta().resolve("errores-" + n + ".log"); }
    RegistroErrores abrir() { return RegistroErrores.abrir(base(), reloj, tiempo::get, consola::add); }
    String leer(int n) throws IOException { return Files.readString(log(n), StandardCharsets.UTF_8); }
    void fallo() { assertEquals(1, consola.stream().filter("REGISTRO_NO_DISPONIBLE"::equals).count()); }

    @Test void persistenciaReinicioYArchivoAjeno() throws Exception {
        try (var r = abrir()) { r.registrar(PERSISTENCIA_GUARDADO, new IOException()); }
        String primero = leer(0);
        assertEquals("2026-11-30T18:00:00Z SEVERE PERSISTENCIA_GUARDADO IO\n", primero);
        Files.writeString(carpeta().resolve("ajeno.txt"), "no tocar");
        try (var r = abrir()) { }
        assertEquals(primero, leer(0)); assertFalse(Files.exists(log(1)));
        try (var r = abrir()) { r.registrar(RECURSO_FUENTE, null); r.close(); r.registrar(CIERRE, null); }
        assertEquals(primero, leer(1));
        assertEquals("2026-11-30T18:00:00Z WARNING RECURSO_FUENTE SIN_CAUSA\n", leer(0));
        assertEquals("no tocar", Files.readString(carpeta().resolve("ajeno.txt"))); assertTrue(consola.isEmpty());
    }

    @Test void rotacionMasDeTresCiclos() throws Exception {
        int generaciones = 0; long anterior = -1;
        try (var r = abrir()) {
            for (int i = 0; i < 26000; i++) {
                tiempo.addAndGet(RegistroErrores.INTERVALO); r.registrar(PERSISTENCIA_GUARDADO, new IOException());
                if (i % 500 == 0) {
                    long actual;
                    try (var lector = FileChannel.open(log(0), StandardOpenOption.READ)) { actual = lector.size(); }
                    if (anterior < 0 || actual < anterior) {
                        generaciones++;
                        if (anterior >= 0) assertTrue(Files.size(log(1)) >= anterior);
                    }
                    anterior = actual;
                }
            }
            r.registrar(AUDIO_CLIP_CIERRE, null);
        }
        assertTrue(generaciones >= 5, "generaciones=" + generaciones);
        long total = 0;
        for (int i = 0; i < 3; i++) {
            total += Files.size(log(i)); assertTrue(Files.size(log(i)) <= RegistroErrores.LIMITE);
            assertTrue(leer(i).endsWith("\n"));
            for (String linea : Files.readAllLines(log(i))) assertTrue(linea.getBytes(StandardCharsets.UTF_8).length + 1 <= RegistroErrores.MAX_ENTRADA);
        }
        assertTrue(total <= 768L * 1024); assertTrue(leer(0).contains("AUDIO_CLIP_CIERRE"));
        try (var archivos = Files.list(carpeta())) { assertEquals(4, archivos.count()); }
        assertEquals(0, Files.size(carpeta().resolve("registro.lock"))); assertTrue(consola.isEmpty());
        System.out.println("F3 rotacion generaciones observadas=" + generaciones + " bytes=" + total);
    }

    static class CANARIO_CLASE_PRIVADA extends RuntimeException {
        CANARIO_CLASE_PRIVADA() { super("CANARIO_TITULO\nINYECCION\rhttps://privado.example/CANARIO_URL", new IOException("/home/CANARIO_USUARIO")); addSuppressed(new Exception("CANARIO_JSON")); }
    }

    @Test void privacidadEsquemaCerrado() throws Exception {
        try (var r = abrir()) {
            r.registrar(EXPORTACION_PNG, new CANARIO_CLASE_PRIVADA());
            r.registrar(PERSISTENCIA_GUARDADO, new IOException("C:\\Users\\CANARIO_RUTA\r\nOTRO"));
            r.registrar(PERSISTENCIA_GUARDADO, new IOException("CANARIO_COMENTARIO"));
        }
        String s = leer(0);
        assertFalse(s.contains("CANARIO")); assertFalse(s.contains("INYECCION")); assertFalse(s.contains("http")); assertFalse(s.contains("\r"));
        assertEquals(3, s.lines().count()); assertTrue(s.contains("EXPORTACION_PNG RUNTIME")); assertTrue(s.contains("repetidas=1")); assertTrue(consola.isEmpty());
    }

    @Test void deduplicacionCategoriaYVentanaExacta() throws Exception {
        try (var r = abrir()) {
            r.registrar(PERSISTENCIA_GUARDADO, new IOException()); r.registrar(PERSISTENCIA_GUARDADO, new IOException());
            r.registrar(PERSISTENCIA_GUARDADO, new IllegalStateException()); r.registrar(EXPORTACION_CSV, new IOException());
            tiempo.set(RegistroErrores.INTERVALO - 1); r.registrar(PERSISTENCIA_GUARDADO, new IOException());
            assertEquals(3, leer(0).lines().count());
            tiempo.incrementAndGet(); r.registrar(PERSISTENCIA_GUARDADO, new IOException());
            assertEquals(5, leer(0).lines().count()); assertTrue(leer(0).contains("repetidas=2")); r.registrar(PERSISTENCIA_GUARDADO, new IOException());
        }
        assertEquals(6, leer(0).lines().count()); assertTrue(leer(0).endsWith("IO repetidas=1\n"));
    }

    @Test void concurrenciaYVolumen() throws Exception {
        try (var r = abrir(); var executor = Executors.newFixedThreadPool(8)) {
            var futuros = new ArrayList<java.util.concurrent.Future<?>>();
            for (int i = 0; i < 8; i++) futuros.add(executor.submit(() -> { for (int j = 0; j < 1000; j++) r.registrar(AUDIO_CLIP_APERTURA, new IOException()); }));
            for (var f : futuros) f.get(30, TimeUnit.SECONDS); assertEquals(1, leer(0).lines().count());
        }
        assertEquals(2, leer(0).lines().count()); assertTrue(leer(0).contains("repetidas=7999"));
    }

    @Test void bloqueoUnicoYReinicio() throws Exception {
        try (var primero = abrir()) {
            primero.registrar(CIERRE, null);
            try (var segundo = abrir()) { segundo.registrar(PERSISTENCIA_GUARDADO, new IOException("CANARIO")); }
            fallo(); assertEquals(1, leer(0).lines().count()); assertFalse(String.join("\n", consola).contains("CANARIO"));
        }
        try (var nuevo = abrir()) { nuevo.registrar(RECURSO_CSS, null); }
        assertTrue(leer(1).contains("CIERRE")); assertTrue(leer(0).contains("RECURSO_CSS"));
    }

    @Test void destinoNoRegularYDatosIntactos() throws Exception {
        Files.createDirectory(base()); Files.writeString(base().resolve("datos.json"), "CANARIO_DATOS"); Files.writeString(carpeta(), "archivo ajeno");
        try (var r = abrir()) { r.registrar(CIERRE, new CANARIO_CLASE_PRIVADA()); }
        fallo(); assertEquals("archivo ajeno", Files.readString(carpeta())); assertEquals("CANARIO_DATOS", Files.readString(base().resolve("datos.json"))); assertFalse(String.join("\n", consola).contains("CANARIO"));
    }

    @Test void enlacesSimbolicosRechazados() throws Exception {
        Files.createDirectories(carpeta()); Path externo = temporal.resolve("externo.txt"); Files.writeString(externo,"intacto");
        try { Files.createSymbolicLink(log(0), externo); } catch (UnsupportedOperationException | IOException ex) { Assumptions.assumeTrue(false, "Proveedor sin symlink: " + ex.getClass().getSimpleName()); }
        try (var r = abrir()) { r.registrar(CIERRE, null); }
        fallo(); assertEquals("intacto", Files.readString(externo));
        Files.delete(log(0)); consola.clear(); Files.delete(carpeta().resolve("registro.lock")); Files.createSymbolicLink(carpeta().resolve("registro.lock"), externo);
        try (var r = abrir()) { r.registrar(CIERRE, null); }
        fallo(); assertEquals("intacto", Files.readString(externo));
    }

    @Test void enlaceDuroRechazado() throws Exception {
        Files.createDirectories(carpeta()); Path externo = temporal.resolve("externo.txt"); Files.writeString(externo,"intacto");
        Assumptions.assumeTrue(Files.getFileStore(carpeta()).supportsFileAttributeView("unix")); Files.createLink(log(0), externo);
        try (var r = abrir()) { r.registrar(CIERRE, null); }
        fallo(); assertEquals("intacto", Files.readString(externo)); assertTrue(Files.isSameFile(log(0), externo));
    }

    @Test void permisosPosixReales() throws Exception {
        Files.createDirectories(carpeta()); Assumptions.assumeTrue(Files.getFileStore(carpeta()).supportsFileAttributeView("posix"));
        Files.writeString(base().resolve("datos.json"), "intacto"); var permisos = Files.getPosixFilePermissions(carpeta());
        Files.setPosixFilePermissions(carpeta(), PosixFilePermissions.fromString("r-x------"));
        try { assertFalse(Files.isWritable(carpeta())); try (var r = abrir()) { r.registrar(PERSISTENCIA_GUARDADO, new IOException("CANARIO")); } fallo(); assertFalse(Files.exists(log(0))); }
        finally { Files.setPosixFilePermissions(carpeta(), permisos); }
        assertEquals("intacto", Files.readString(base().resolve("datos.json"))); assertFalse(String.join("\n", consola).contains("CANARIO"));
    }

    @Test void falloEscrituraYCierreSinReintento() {
        AtomicInteger escrituras = new AtomicInteger(), cierres = new AtomicInteger();
        var salida = new RegistroErrores.Salida() {
            public void escribir(byte[] b) throws IOException { escrituras.incrementAndGet(); throw new IOException("CANARIO_ESCRITURA"); }
            public void close() throws IOException { cierres.incrementAndGet(); throw new IOException("CANARIO_CIERRE"); }
        };
        try (var r = RegistroErrores.conSalida(salida, reloj, tiempo::get, consola::add)) { r.registrar(CIERRE, new CANARIO_CLASE_PRIVADA()); r.registrar(EXPORTACION_PNG, null); r.close(); }
        assertEquals(1, escrituras.get()); assertEquals(1, cierres.get()); fallo(); assertTrue(consola.contains("REGISTRO_CIERRE_FALLIDO")); assertFalse(String.join("\n", consola).contains("CANARIO"));
        try (var r = RegistroErrores.conSalida(null, reloj, tiempo::get, x -> { throw new IllegalStateException(); })) { assertDoesNotThrow(() -> r.registrar(CIERRE, null)); }
    }

    @Test void alteracionRealDelArchivoNoSeSobrescribe() throws Exception {
        try (var r = abrir()) {
            r.registrar(CIERRE, null);
            boolean windowsNtfs = System.getProperty("os.name", "").startsWith("Windows")
                    && Files.getFileStore(carpeta()).type().equalsIgnoreCase("NTFS");
            if (windowsNtfs) {
                String antes = leer(0);
                assertThrows(IOException.class, () -> {
                    try (var canal = FileChannel.open(log(0), StandardOpenOption.WRITE)) {
                        canal.write(ByteBuffer.wrap("externo".getBytes(StandardCharsets.UTF_8)));
                    }
                });
                assertThrows(IOException.class, () -> Files.move(log(0), carpeta().resolve("movido.log")));
                assertThrows(IOException.class, () -> Files.delete(log(0)));
                assertEquals(antes, leer(0));
                r.registrar(EXPORTACION_CSV, null);
                assertTrue(leer(0).startsWith(antes));
                assertTrue(leer(0).contains("EXPORTACION_CSV"));
                assertFalse(Files.exists(carpeta().resolve("movido.log")));
                assertTrue(consola.isEmpty());
            } else {
                Files.writeString(log(0), "externo");
                r.registrar(EXPORTACION_CSV, null);
                fallo();
                assertEquals("externo", leer(0));
            }
        }
    }
}
