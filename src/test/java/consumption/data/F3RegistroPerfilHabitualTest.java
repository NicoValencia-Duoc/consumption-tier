package consumption.data;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;
import static org.junit.jupiter.api.Assertions.*;
class F3RegistroPerfilHabitualTest {
    @TempDir Path hogar;
    @Test void ubicacionHabitualYExclusionRespaldo() throws Exception {
        System.setProperty("user.home", hogar.toString()); assertEquals(hogar.resolve("consumption-personal"), Rutas.BASE);
        Files.createDirectories(Rutas.IMAGENES); Files.writeString(Rutas.DATOS, "{\"juegos\":[]}"); Files.writeString(Rutas.IMAGENES.resolve("prueba.png"), "portada");
        try (var r = RegistroErrores.iniciar()) { r.registrar(RegistroErrores.Codigo.CIERRE, null); }
        assertTrue(Files.readString(Rutas.BASE.resolve("registro/errores-0.log")).contains("CIERRE"));
        Path zip = hogar.resolve("sintetico.zip"); RespaldoZip.crear(zip);
        try (var z = new ZipFile(zip.toFile())) { assertEquals(2, z.size()); assertNotNull(z.getEntry("datos.json")); assertNotNull(z.getEntry("imagenes/prueba.png")); }
        assertEquals("{\"juegos\":[]}", Files.readString(Rutas.DATOS)); assertEquals("portada", Files.readString(Rutas.IMAGENES.resolve("prueba.png")));
    }
}
