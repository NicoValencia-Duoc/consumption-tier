package consumption.data;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.LinkOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Objects;

final class ConfiguracionPerfil {
    private final String aislado;
    private final Path base;
    private final Object identidad;

    ConfiguracionPerfil(String aislado) {
        this.aislado = aislado;
        this.base = resolverBase(aislado);
        try {
            this.identidad = aislado() ? atributos(base).fileKey() : null;
        } catch (IOException ex) {
            throw new IllegalStateException("Activacion aislada rechazada. No se usara el perfil personal.", ex);
        }
    }

    Path base() { return base; }
    boolean aislado() { return aislado != null; }
    boolean generosHabilitados() {
        return aislado() || Boolean.parseBoolean(System.getProperty("maw.generos.habitual", "true"));
    }

    private static Path resolverBase(String aislado) {
        if (aislado == null) return Path.of(System.getProperty("user.home"), "consumption-personal");
        try {
            Path temporal = Path.of(System.getProperty("java.io.tmpdir")).toRealPath();
            Path ruta = Path.of(aislado).toAbsolutePath().normalize();
            Path real = ruta.toRealPath();
            if (!ruta.equals(real) || !temporal.equals(real.getParent())
                    || !real.getFileName().toString().startsWith("maw-32c-"))
                throw new IOException("Directorio de ensayo fuera del temporal autorizado.");
            verificarArbol(real);
            return real;
        } catch (IOException | RuntimeException ex) {
            throw new IllegalStateException("Activacion aislada rechazada. No se usara el perfil personal.", ex);
        }
    }

    private static BasicFileAttributes atributos(Path ruta) throws IOException {
        return Files.readAttributes(ruta, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
    }

    private static void verificarArbol(Path raiz) throws IOException {
        if (!atributos(raiz).isDirectory() || !raiz.equals(raiz.toRealPath()))
            throw new IOException("Raiz de ensayo no segura.");
        Path marca = raiz.resolve(".maw-32c-sintetico");
        if (!Files.isRegularFile(marca, LinkOption.NOFOLLOW_LINKS)
                || !Files.readString(marca).equals("MAW32C_SYNTHETIC_ONLY\n"))
            throw new IOException("Falta la marca del entorno sintetico.");
        boolean unix = raiz.getFileSystem().supportedFileAttributeViews().contains("unix");
        try (var archivos = Files.walk(raiz)) {
            for (Path ruta : (Iterable<Path>) archivos::iterator) {
                BasicFileAttributes atributos = atributos(ruta);
                if (atributos.isSymbolicLink())
                    throw new IOException("El entorno de ensayo contiene enlaces simbolicos.");
                if (!atributos.isDirectory() && !atributos.isRegularFile())
                    throw new IOException("El entorno de ensayo contiene archivos no regulares.");
                if (unix && atributos.isRegularFile()
                        && ((Number) Files.getAttribute(ruta, "unix:nlink", LinkOption.NOFOLLOW_LINKS)).longValue() != 1)
                    throw new IOException("El entorno de ensayo contiene enlaces duros.");
            }
        } catch (java.io.UncheckedIOException ex) {
            throw ex.getCause();
        }
    }

    void exigirPerfilSeguro() throws IOException {
        if (!aislado()) return;
        if (!Objects.equals(identidad, atributos(base).fileKey()))
            throw new IOException("La raiz del entorno de ensayo ha cambiado.");
        verificarArbol(base);
    }

    void exigirGenerosHabilitados() {
        if (!generosHabilitados()) throw new IllegalStateException("Formato 2 deshabilitado.");
    }
    void exigirOrigenEnsayo(Path archivo) throws IOException {
        exigirGenerosHabilitados();
        if (!aislado()) return;
        exigirPerfilSeguro();
        Path ruta = archivo.toAbsolutePath().normalize();
        Path real = ruta.toRealPath();
        if (!ruta.equals(real) || !real.startsWith(base) || !Files.isRegularFile(real))
            throw new IOException("El respaldo de ensayo debe estar en la carpeta sintetica, sin enlaces.");
    }
}