package consumption.data;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipFile;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class F2RespaldoManualTest {
    private Path hogar;

    @BeforeEach void preparar() throws IOException {
        hogar = PerfilSinteticoMcc.preparar();
        BarreraEscritura.escritura(() -> {});
        Files.writeString(Rutas.DATOS, "{}");
        Files.writeString(Rutas.PREFERENCIAS, "sintetico");
        Files.createDirectories(Rutas.IMAGENES);
        Files.write(Rutas.IMAGENES.resolve("a.png"), new byte[]{1, 2, 3});
        Files.createDirectories(Rutas.RESPALDOS);
    }

    @AfterEach void limpiar() throws IOException {
        PerfilSinteticoMcc.limpiar();
    }

    @Test void nuevoYReemplazoConsentido() throws IOException {
        Path archivo = hogar.resolve("copia.ZIP");
        var antes = internos();
        RespaldoZip.crear(archivo);
        comprobarZip(archivo, "{}");
        byte[] previo = Files.readAllBytes(archivo);
        assertThrows(IOException.class, () -> RespaldoZip.crear(archivo));
        assertArrayEquals(previo, Files.readAllBytes(archivo));
        var destino = RespaldoZip.prepararManual(archivo);
        assertTrue(destino.existe());
        assertThrows(IOException.class, () -> RespaldoZip.crear(destino, false));
        assertArrayEquals(previo, Files.readAllBytes(archivo));
        Files.writeString(Rutas.DATOS, "{\"versionFormato\":1}");
        RespaldoZip.crear(destino, true);
        comprobarZip(archivo, "{\"versionFormato\":1}");
        assertThrows(IOException.class, () -> RespaldoZip.crear(destino, true));
        antes.put(Rutas.DATOS, Files.readAllBytes(Rutas.DATOS));
        iguales(antes, internos());
        sinTemporales();
    }

    @Test void internosExtensionYDirectorio() throws IOException {
        Path carpeta = Files.createDirectory(hogar.resolve("directorio.zip"));
        var antes = internos();
        for (Path archivo : List.of(Rutas.DATOS, Rutas.PREFERENCIAS, Rutas.BASE.resolve("interno.zip"),
                Rutas.IMAGENES.resolve("x.zip"), Rutas.RESPALDOS.resolve("x.zip"),
                hogar.resolve("consumption-personal/imagenes/../x.zip"), carpeta,
                hogar.resolve("copia.txt"), hogar.resolve("copia.zip.tmp"))) {
            assertThrows(IOException.class, () -> RespaldoZip.crear(archivo), archivo.toString());
        }
        assertThrows(IOException.class, () -> RespaldoZip.crearAutomatico(hogar.resolve("auto-2026-01-01_00-00-00~0000.zip.tmp")));
        iguales(antes, internos());
        sinTemporales();
    }

    @Test void enlaceSimbolicoYPadreInterno() throws IOException {
        Path enlace = hogar.resolve("alias.zip");
        Path carpeta = hogar.resolve("alias");
        try {
            Files.createSymbolicLink(enlace, Rutas.DATOS);
            Files.createSymbolicLink(carpeta, Rutas.BASE);
        } catch (IOException | UnsupportedOperationException | SecurityException ex) {
            if (hogar.getFileSystem().supportedFileAttributeViews().contains("unix")) throw ex;
            assumeTrue(false, "Enlaces simbolicos no disponibles: " + ex);
        }
        var antes = internos();
        assertThrows(IOException.class, () -> RespaldoZip.crear(enlace));
        assertThrows(IOException.class, () -> RespaldoZip.crear(carpeta.resolve("copia.zip")));
        iguales(antes, internos());
        sinTemporales();
    }

    @Test void enlaceDuroInterno() throws IOException {
        Path enlace = hogar.resolve("duro.zip");
        try {
            Files.createLink(enlace, Rutas.DATOS);
        } catch (IOException | UnsupportedOperationException | SecurityException ex) {
            if (hogar.getFileSystem().supportedFileAttributeViews().contains("unix")) throw ex;
            assumeTrue(false, "Enlace duro no disponible: " + ex);
        }
        var antes = internos();
        assertThrows(IOException.class, () -> RespaldoZip.crear(enlace));
        iguales(antes, internos());
        sinTemporales();
    }

    @Test void destinoSobrevenidoOCambiado() throws IOException {
        Path archivo = hogar.resolve("copia.zip");
        var nuevo = RespaldoZip.prepararManual(archivo);
        Files.writeString(archivo, "sobrevenido");
        assertThrows(IOException.class, () -> RespaldoZip.crear(nuevo, false));
        assertEquals("sobrevenido", Files.readString(archivo));
        var anterior = RespaldoZip.prepararManual(archivo);
        Files.writeString(archivo, "cambio mas largo");
        assertThrows(IOException.class, () -> RespaldoZip.crear(anterior, true));
        assertEquals("cambio mas largo", Files.readString(archivo));
        sinTemporales();
    }

    @Test void permisosRealesYTemporales() throws IOException {
        assumeTrue(hogar.getFileSystem().supportedFileAttributeViews().contains("posix"), "Permisos POSIX no disponibles.");
        Path carpeta = Files.createDirectory(hogar.resolve("solo-lectura"));
        Path archivo = Files.writeString(carpeta.resolve("copia.zip"), "anterior");
        var destino = RespaldoZip.prepararManual(archivo);
        var antes = internos();
        Files.setPosixFilePermissions(carpeta, PosixFilePermissions.fromString("r-x------"));
        try {
            assertThrows(IOException.class, () -> RespaldoZip.crear(destino, true));
            assertEquals("anterior", Files.readString(archivo));
        } finally {
            Files.setPosixFilePermissions(carpeta, PosixFilePermissions.fromString("rwx------"));
        }
        iguales(antes, internos());
        sinTemporales();
    }

    private void comprobarZip(Path archivo, String datos) throws IOException {
        try (var zip = new ZipFile(archivo.toFile())) {
            assertEquals(datos, new String(zip.getInputStream(zip.getEntry("datos.json")).readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
            assertArrayEquals(new byte[]{1, 2, 3}, zip.getInputStream(zip.getEntry("imagenes/a.png")).readAllBytes());
        }
    }

    private Map<Path, byte[]> internos() throws IOException {
        Map<Path, byte[]> mapa = new TreeMap<>();
        try (var rutas = Files.walk(Rutas.BASE)) {
            for (Path ruta : rutas.filter(Files::isRegularFile).toList()) mapa.put(ruta, Files.readAllBytes(ruta));
        }
        return mapa;
    }

    private void iguales(Map<Path, byte[]> antes, Map<Path, byte[]> despues) {
        assertEquals(antes.keySet(), despues.keySet());
        for (Path ruta : antes.keySet()) assertArrayEquals(antes.get(ruta), despues.get(ruta), ruta.toString());
    }

    private void sinTemporales() throws IOException {
        try (var rutas = Files.walk(hogar)) {
            assertFalse(rutas.anyMatch(p -> p.getFileName().toString().startsWith("maw-respaldo-")));
        }
    }
}
