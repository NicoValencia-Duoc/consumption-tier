package consumption.data;
import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import static org.junit.jupiter.api.Assertions.*;
class F3RegistroPerfilAisladoTest {
    @Test void ubicacionAislada() throws Exception {
        Path base = Files.createTempDirectory(Path.of(System.getProperty("java.io.tmpdir")).toRealPath(), "maw-32c-");
        try {
            Files.writeString(base.resolve(".maw-32c-sintetico"), "MAW32C_SYNTHETIC_ONLY\n"); System.setProperty("maw.generos.aislado", base.toString()); assertEquals(base, Rutas.BASE);
            try (var r = RegistroErrores.iniciar()) { r.registrar(RegistroErrores.Codigo.ARRANQUE_BIBLIOTECA, null); }
            assertTrue(Files.readString(base.resolve("registro/errores-0.log")).contains("ARRANQUE_BIBLIOTECA")); Rutas.exigirPerfilSeguro();
        } finally { try (var archivos = Files.walk(base)) { for (Path p : archivos.sorted(Comparator.reverseOrder()).toList()) Files.delete(p); } }
    }
}
