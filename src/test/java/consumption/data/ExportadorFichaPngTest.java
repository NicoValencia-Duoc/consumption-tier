package consumption.data;

import consumption.model.Estado;
import consumption.model.ItemConsumption;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExportadorFichaPngTest {
    private Path hogar;
    private ItemConsumption item;

    @BeforeEach void preparar() throws IOException {
        hogar = PerfilSinteticoMcc.preparar();
        item = RenderizadorFichaTest.tipos("Prueba ñ", 8, Estado.TERMINADO).getFirst();
        BarreraEscritura.escritura(() -> {});
    }

    @AfterAll static void limpiar() throws IOException {
        PerfilSinteticoMcc.limpiar();
    }

    @Test void nombres() {
        assertEquals("THE_MAW_Árbol 日本.png", ExportadorFichaPng.nombreSugerido("Árbol 日本"));
        assertEquals("THE_MAW_a_b_c.png", ExportadorFichaPng.nombreSugerido("a/b:c.png"));
        assertEquals("THE_MAW_registro.png", ExportadorFichaPng.nombreSugerido("..."));
        assertEquals("THE_MAW_CON.png", ExportadorFichaPng.nombreSugerido("CON"));
        assertTrue(ExportadorFichaPng.nombreSugerido("😀".repeat(80)).getBytes(StandardCharsets.UTF_8).length <= 255);
        assertEquals("THE_MAW_registro.png", ExportadorFichaPng.nombreSugerido(null));
    }

    @Test void destinosYFormato() throws IOException {
        var destino = ExportadorFichaPng.preparar(hogar.resolve("ficha"));
        assertEquals(hogar.resolve("ficha.png"), destino.archivo());
        ExportadorFichaPng.exportar(item, destino, false);
        var imagen = ImageIO.read(destino.archivo().toFile());
        assertEquals(1080, imagen.getWidth());
        assertEquals(1080, imagen.getHeight());
        assertEquals(hogar.resolve("otra.PNG"), ExportadorFichaPng.preparar(hogar.resolve("otra.PNG")).archivo());
        for (String nombre : List.of("malo.jpg", "CON.png", "carpeta/otro.png")) {
            assertThrows(IOException.class, () -> ExportadorFichaPng.preparar(hogar.resolve(nombre)));
        }
        if (hogar.getFileSystem().getSeparator().equals("\\")) {
            assertThrows(InvalidPathException.class, () -> hogar.resolve("a?.png"));
        } else {
            assertThrows(IOException.class, () -> ExportadorFichaPng.preparar(hogar.resolve("a?.png")));
        }
        Files.createDirectory(hogar.resolve("directorio.png"));
        assertThrows(IOException.class, () -> ExportadorFichaPng.preparar(hogar.resolve("directorio.png")));
        sinTemporales();
    }

    @Test void internosYAlias() throws IOException {
        Path interno = Files.writeString(Rutas.DATOS, "sintetico");
        Files.createDirectories(Rutas.IMAGENES);
        Files.createDirectories(Rutas.RESPALDOS);
        Map<String, byte[]> antes = internos();
        for (Path ruta : List.of(Rutas.BASE.resolve("ficha.png"), Rutas.IMAGENES.resolve("ficha.png"),
                Rutas.RESPALDOS.resolve("ficha.png"), Rutas.DIARIO_RESTAURACION.resolve("ficha.png"))) {
            assertThrows(IOException.class, () -> ExportadorFichaPng.preparar(ruta));
        }
        Path enlace = hogar.resolve("enlace.png");
        Path carpeta = hogar.resolve("alias");
        if (crearEnlace(enlace, interno, true)) {
            assertThrows(IOException.class, () -> ExportadorFichaPng.preparar(enlace));
        }
        if (crearEnlace(carpeta, Rutas.BASE, true)) {
            assertThrows(IOException.class, () -> ExportadorFichaPng.preparar(carpeta.resolve("ficha.png")));
        }
        Path duro = hogar.resolve("duro.png");
        if (crearEnlace(duro, interno, false)) {
            assertThrows(IOException.class, () -> ExportadorFichaPng.preparar(duro));
        }
        iguales(antes, internos());
        sinTemporales();
    }

    @Test void consentimientoYDestinoSobrevenido() throws IOException {
        Path ruta = hogar.resolve("ficha.png");
        var nuevo = ExportadorFichaPng.preparar(ruta);
        Files.writeString(ruta, "anterior");
        assertThrows(IOException.class, () -> ExportadorFichaPng.exportar(item, nuevo, false));
        var existente = ExportadorFichaPng.preparar(ruta);
        assertThrows(IOException.class, () -> ExportadorFichaPng.exportar(item, existente, false));
        assertEquals("anterior", Files.readString(ruta));
        ExportadorFichaPng.exportar(item, existente, true);
        assertEquals(1080, ImageIO.read(ruta.toFile()).getWidth());
        assertThrows(IOException.class, () -> ExportadorFichaPng.exportar(item, existente, true));
        sinTemporales();
    }

    @Test void fallosYRestauracion() throws IOException {
        Path ruta = Files.writeString(hogar.resolve("ficha.png"), "anterior");
        var destino = ExportadorFichaPng.preparar(ruta);
        assertThrows(IOException.class, () -> ExportadorFichaPng.escribir(destino, true, temporal -> {
            Files.writeString(temporal, "parcial");
            throw new IOException("fallo inducido");
        }));
        assertEquals("anterior", Files.readString(ruta));
        assertThrows(IOException.class, () -> ExportadorFichaPng.escribir(destino, true, Files::delete));
        assertEquals("anterior", Files.readString(ruta));
        Path nuevo = hogar.resolve("nuevo.png");
        var preparado = ExportadorFichaPng.preparar(nuevo);
        assertThrows(IOException.class, () -> ExportadorFichaPng.escribir(preparado, false, temporal -> {
            Files.writeString(temporal, "salida");
            Files.writeString(nuevo, "sobrevenido");
        }));
        assertEquals("sobrevenido", Files.readString(nuevo));
        sinTemporales();
    }

    @Test void permisosReales() throws IOException {
        assumeTrue(hogar.getFileSystem().supportedFileAttributeViews().contains("posix"),
                "El sistema de archivos no ofrece permisos POSIX.");
        Path carpeta = Files.createDirectory(hogar.resolve("solo-lectura"));
        Path ruta = Files.writeString(carpeta.resolve("ficha.png"), "anterior");
        var destino = ExportadorFichaPng.preparar(ruta);
        Files.setPosixFilePermissions(carpeta, PosixFilePermissions.fromString("r-x------"));
        try {
            assertThrows(IOException.class, () -> ExportadorFichaPng.exportar(item, destino, true));
            assertEquals("anterior", Files.readString(ruta));
        } finally {
            Files.setPosixFilePermissions(carpeta, PosixFilePermissions.fromString("rwx------"));
        }
        sinTemporales();
    }

    @Test void barreraYConcurrencia() throws Exception {
        Path ruta = hogar.resolve("ficha.png");
        var destino = ExportadorFichaPng.preparar(ruta);
        Files.createDirectory(Rutas.DIARIO_ACTIVO);
        assertThrows(IOException.class, () -> ExportadorFichaPng.exportar(item, destino, false));
        assertFalse(Files.exists(ruta));
        Files.delete(Rutas.DIARIO_ACTIVO);
        Callable<Boolean> peticion = () -> {
            try {
                ExportadorFichaPng.exportar(item, destino, false);
                return true;
            } catch (IOException ex) {
                return false;
            }
        };
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var resultados = ejecutor.invokeAll(List.of(peticion, peticion));
            assertTrue(resultados.get(0).get() ^ resultados.get(1).get());
        }
        assertEquals(1080, ImageIO.read(ruta.toFile()).getWidth());
        sinTemporales();
    }

    @Test void integridadInterna() throws IOException {
        for (Path archivo : List.of(Rutas.DATOS, Rutas.PREFERENCIAS, Rutas.PAPELERA,
                Rutas.IMAGENES.resolve("portada.png"), Rutas.RESPALDOS.resolve("respaldo.zip"))) {
            Files.createDirectories(archivo.getParent());
            Files.writeString(archivo, "sintetico " + archivo.getFileName());
        }
        var antes = internos();
        var destino = ExportadorFichaPng.preparar(hogar.resolve("ficha.png"));
        ExportadorFichaPng.exportar(item, destino, false);
        assertThrows(IOException.class, () -> ExportadorFichaPng.exportar(item, destino, false));
        iguales(antes, internos());
        sinTemporales();
    }

    private boolean crearEnlace(Path enlace, Path destino, boolean simbolico) throws IOException {
        try {
            if (simbolico) Files.createSymbolicLink(enlace, destino);
            else Files.createLink(enlace, destino);
            System.out.println("Subcaso enlace disponible: " + enlace.getFileName());
            return true;
        } catch (IOException | UnsupportedOperationException | SecurityException ex) {
            if (hogar.getFileSystem().supportedFileAttributeViews().contains("unix")) throw ex;
            System.out.println("Subcaso NO EJECUTADO: enlace no disponible: " + enlace.getFileName() + ": " + ex);
            return false;
        }
    }

    private Map<String, byte[]> internos() throws IOException {
        Map<String, byte[]> mapa = new TreeMap<>();
        try (var rutas = Files.walk(Rutas.BASE)) {
            for (Path ruta : rutas.filter(Files::isRegularFile).toList()) {
                mapa.put(ruta.toString(), Files.readAllBytes(ruta));
            }
        }
        return mapa;
    }

    private void iguales(Map<String, byte[]> antes, Map<String, byte[]> despues) {
        assertEquals(antes.keySet(), despues.keySet());
        for (String ruta : antes.keySet()) assertArrayEquals(antes.get(ruta), despues.get(ruta));
    }

    private void sinTemporales() throws IOException {
        try (var rutas = Files.walk(hogar)) {
            assertFalse(rutas.anyMatch(ruta -> ruta.getFileName().toString().startsWith("the-maw-png-")));
        }
    }
}