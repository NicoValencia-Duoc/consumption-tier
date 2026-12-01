package consumption.data;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;
class F3RegistroPerfilInvalidoTest {
    @TempDir Path hogar;
    @Test void noCreaPerfilAlternativo() {
        System.setProperty("user.home", hogar.toString()); System.setProperty("maw.generos.aislado", hogar.resolve("CANARIO_INVALIDO").toString());
        var original = System.err; var bytes = new ByteArrayOutputStream();
        try (var captura = new PrintStream(bytes, true, StandardCharsets.UTF_8)) { System.setErr(captura); try (var r = RegistroErrores.iniciar()) { r.registrar(RegistroErrores.Codigo.ARRANQUE_INESPERADO, new IllegalStateException("CANARIO")); } }
        finally { System.setErr(original); }
        String texto = bytes.toString(StandardCharsets.UTF_8); assertTrue(texto.contains("REGISTRO_NO_DISPONIBLE")); assertTrue(texto.contains("ARRANQUE_INESPERADO")); assertFalse(texto.contains("CANARIO")); assertFalse(Files.exists(hogar.resolve("consumption-personal")));
    }
}
