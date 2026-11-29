package consumption.data;

import java.io.IOException;
import java.nio.file.Path;

public class Rutas {

    private static final ConfiguracionPerfil PERFIL = new ConfiguracionPerfil(System.getProperty("maw.generos.aislado"));
    public static final Path BASE = PERFIL.base();

    public static boolean generosAislados() { return PERFIL.aislado(); }
    public static boolean generosHabilitados() { return PERFIL.generosHabilitados(); }
    static void exigirGenerosHabilitados() { PERFIL.exigirGenerosHabilitados(); }
    static void exigirOrigenEnsayo(Path archivo) throws IOException { PERFIL.exigirOrigenEnsayo(archivo); }
    static void exigirPerfilSeguro() throws IOException { PERFIL.exigirPerfilSeguro(); }
    public static final Path DATOS = BASE.resolve("datos.json");
    public static final Path IMAGENES = BASE.resolve("imagenes");
    public static final Path PREFERENCIAS = BASE.resolve("preferencias.json");
    public static final Path RESPALDOS = BASE.resolve("respaldos");
    public static final Path PAPELERA = BASE.resolve("papelera.json");

    static final Path DIARIO_RESTAURACION = BASE.resolve("diario-restauracion-c14");
    static final Path DIARIO_ACTIVO = DIARIO_RESTAURACION.resolve("active");
    static final Path DIARIO_BLOQUEO = DIARIO_RESTAURACION.resolve("operation.lock");

    private Rutas() {}
}