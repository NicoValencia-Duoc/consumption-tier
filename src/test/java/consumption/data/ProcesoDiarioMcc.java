package consumption.data;

import java.nio.file.Files;
import java.nio.file.Path;

public final class ProcesoDiarioMcc {
    private ProcesoDiarioMcc() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 2 || System.getProperty("maw.generos.aislado") != null) {
            throw new IllegalArgumentException("Perfil sintetico obligatorio");
        }
        Path hogar = Path.of(args[0]).toRealPath();
        if (!hogar.getFileName().toString().startsWith("maw-mcc-junit-")
                || !hogar.equals(Path.of(System.getProperty("user.home")).toRealPath())
                || !Files.readString(hogar.resolve("marca-proceso-mcc")).equals(args[1])
                || !Rutas.BASE.equals(hogar.resolve("consumption-personal"))) {
            throw new IllegalStateException("Perfil de prueba no autorizado");
        }
        DiarioRestauracion.ejecutar(() -> {
            Files.writeString(Rutas.DATOS, "{\"interrumpido\":true}");
            Files.writeString(Rutas.PAPELERA, "{\"interrumpido\":true}");
            Runtime.getRuntime().halt(73);
        });
        throw new IllegalStateException("No se interrumpio el proceso");
    }
}