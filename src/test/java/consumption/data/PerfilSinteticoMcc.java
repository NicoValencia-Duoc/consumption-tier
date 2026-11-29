package consumption.data;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

final class PerfilSinteticoMcc {
    private static final Path HOGAR = crearHogar();

    private PerfilSinteticoMcc() {}

    private static Path crearHogar() {
        if (System.getProperty("maw.generos.aislado") != null) {
            throw new IllegalStateException("No se admite un perfil externo en estas pruebas.");
        }
        try {
            Path hogar = Files.createTempDirectory("maw-mcc-junit-").toRealPath();
            System.setProperty("user.home", hogar.toString());
            System.setProperty("maw.generos.habitual", "true");
            if (!Rutas.BASE.equals(hogar.resolve("consumption-personal"))) {
                throw new IllegalStateException("Rutas ya inicializada; pruebas detenidas sin escribir datos.");
            }
            return hogar;
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    static Path preparar() throws IOException {
        limpiar();
        Files.createDirectories(Rutas.BASE);
        return HOGAR;
    }

    static void limpiar() throws IOException {
        if (!Rutas.BASE.equals(HOGAR.resolve("consumption-personal"))) {
            throw new IllegalStateException("Perfil de prueba no autorizado.");
        }
        try (var rutas = Files.walk(HOGAR)) {
            for (Path ruta : rutas.sorted(Comparator.reverseOrder()).toList()) {
                if (!ruta.equals(HOGAR)) Files.deleteIfExists(ruta);
            }
        }
    }
}