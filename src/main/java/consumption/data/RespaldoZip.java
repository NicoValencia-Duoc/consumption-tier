package consumption.data;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Locale;
import java.util.Objects;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

public class RespaldoZip {

    private static final String PREFIJO_IMAGENES = "imagenes/";

    public static final class DestinoManual {
        private final Path solicitado;
        private final Path archivo;
        private final BasicFileAttributes anterior;
        private final Object identidadPadre;

        private DestinoManual(Path solicitado, Path archivo, BasicFileAttributes anterior, Object identidadPadre) {
            this.solicitado = solicitado;
            this.archivo = archivo;
            this.anterior = anterior;
            this.identidadPadre = identidadPadre;
        }

        public Path archivo() { return archivo; }
        public boolean existe() { return anterior != null; }
    }

    public static DestinoManual prepararManual(Path destino) throws IOException {
        if (destino == null) throw new IOException("Destino ZIP no indicado.");
        Path ruta = destino.toAbsolutePath().normalize();
        if (ruta.getFileName() == null || ruta.getParent() == null
                || !ruta.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip")) {
            throw new IOException("El destino debe tener extension ZIP.");
        }
        Path archivo = validarDestinoManual(ruta);
        return new DestinoManual(ruta, archivo, atributos(archivo), atributos(archivo.getParent()).fileKey());
    }

    public static void crear(Path destino) throws IOException {
        crear(prepararManual(destino), false);
    }

    public static void crear(DestinoManual destino, boolean reemplazar) throws IOException {
        if (destino == null) throw new IOException("Destino ZIP no indicado.");
        if (destino.existe() && !reemplazar) throw new IOException("Reemplazo no autorizado.");
        RecuperacionDatos.ejecutarProtegido(() -> {
            verificarManual(destino);
            crearInterno(destino.archivo, destino);
            return null;
        });
    }

    static void crearAutomatico(Path destino) throws IOException {
        RecuperacionDatos.ejecutarProtegido(() -> {
            Path ruta = destino.toAbsolutePath().normalize();
            Path respaldos = Rutas.RESPALDOS.toAbsolutePath().normalize();
            if (!respaldos.equals(ruta.getParent()) || Files.isSymbolicLink(respaldos)
                    || !respaldos.toRealPath().equals(Rutas.BASE.toRealPath().resolve("respaldos"))
                    || !ruta.getFileName().toString().matches("auto-.*~[0-9]{4}\\.zip\\.tmp")
                    || !Files.notExists(ruta, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("Destino automatico no valido.");
            }
            crearInterno(ruta, null);
            return null;
        });
    }

    private static Path validarDestinoManual(Path ruta) throws IOException {
        Path base = Rutas.BASE.toAbsolutePath().normalize();
        Path realBase = Files.notExists(base, LinkOption.NOFOLLOW_LINKS)
                ? base.getParent().toRealPath().resolve(base.getFileName()) : base.toRealPath();
        Path archivo = ruta.getParent().toRealPath().resolve(ruta.getFileName());
        if (ruta.startsWith(base) || archivo.startsWith(realBase)) {
            throw new IOException("No se puede respaldar dentro de la carpeta interna de THE MAW.");
        }
        if (Files.isSymbolicLink(archivo)) throw new IOException("Destino ZIP mediante enlace simbolico.");
        if (Files.exists(archivo, LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isRegularFile(archivo, LinkOption.NOFOLLOW_LINKS)) {
                throw new IOException("El destino ZIP no es un archivo regular.");
            }
            if (Files.isDirectory(realBase)) {
                try (var internos = Files.walk(realBase)) {
                    for (Path interno : (Iterable<Path>) internos::iterator) {
                        if (Files.isRegularFile(interno) && Files.isSameFile(interno, archivo)) {
                            throw new IOException("El destino ZIP es un alias de un archivo interno.");
                        }
                    }
                }
            }
        }
        return archivo;
    }

    private static BasicFileAttributes atributos(Path archivo) throws IOException {
        if (Files.notExists(archivo, LinkOption.NOFOLLOW_LINKS)) return null;
        return Files.readAttributes(archivo, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
    }

    private static void verificarManual(DestinoManual destino) throws IOException {
        Path archivo = validarDestinoManual(destino.solicitado);
        BasicFileAttributes actual = atributos(archivo);
        BasicFileAttributes anterior = destino.anterior;
        if (!archivo.equals(destino.archivo)
                || !Objects.equals(destino.identidadPadre, atributos(archivo.getParent()).fileKey())
                || (anterior == null) != (actual == null)
                || anterior != null && (!Objects.equals(anterior.fileKey(), actual.fileKey())
                || anterior.size() != actual.size() || !anterior.lastModifiedTime().equals(actual.lastModifiedTime())
                || !anterior.creationTime().equals(actual.creationTime()))) {
            throw new IOException("El destino cambio desde la seleccion.");
        }
    }

    private static void crearInterno(Path destino, DestinoManual manual) throws IOException {
        if (!Files.exists(Rutas.DATOS)) {
            throw new IOException("Aun no hay datos guardados para respaldar.");
        }
        Path parent = destino.toAbsolutePath().getParent();
        if (parent == null) throw new IOException("Destino ZIP sin directorio.");
        Files.createDirectories(parent);
        Path temporal = Files.createTempFile(parent, "maw-respaldo-", ".tmp");
        try {
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(temporal))) {
                agregar(zip, Rutas.DATOS, "datos.json");
                if (Files.isDirectory(Rutas.IMAGENES)) {
                    try (Stream<Path> archivos = Files.list(Rutas.IMAGENES)) {
                        for (Path imagen : (Iterable<Path>) archivos::iterator) {
                            String nombre = PREFIJO_IMAGENES + imagen.getFileName();
                            if (Files.isRegularFile(imagen, LinkOption.NOFOLLOW_LINKS) && esNombreSeguro(nombre))
                                agregar(zip, imagen, nombre);
                        }
                    }
                }
            }
            if (manual != null) {
                verificarManual(manual);
                if (!manual.existe()) {
                    if (Rutas.generosHabilitados()) {
                        try (var canal = java.nio.channels.FileChannel.open(temporal, StandardOpenOption.WRITE)) {
                            canal.force(true);
                        }
                    }
                    Files.createLink(destino, temporal);
                } else {
                    RecuperacionDatos.mover(temporal, destino);
                }
            } else {
                RecuperacionDatos.mover(temporal, destino);
            }
        } finally { Files.deleteIfExists(temporal); }
    }

    private static void agregar(ZipOutputStream zip, Path archivo, String nombre) throws IOException {
        zip.putNextEntry(new ZipEntry(nombre));
        Files.copy(archivo, zip);
        zip.closeEntry();
    }

    private static final DateTimeFormatter SELLO = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss_SSS");

    public static Path restaurar(Path origen) throws IOException { return restaurar(origen, false); }

    public static Path restaurar(Path origen, boolean generos) throws IOException {
        return restaurar(origen, generos, null);
    }

    public static Path restaurar(Path origen, boolean generos, RecuperacionDatos.ConfirmacionMetas confirmarPerdidaMetas) throws IOException {
        if (generos) Rutas.exigirOrigenEnsayo(origen);
        return RecuperacionDatos.ejecutarProtegido(() -> {
            DiarioZipImagenes.recuperarPendiente();
            return restaurarInterno(origen, generos, confirmarPerdidaMetas);
        });
    }

    private static Path restaurarInterno(Path origen, boolean generos, RecuperacionDatos.ConfirmacionMetas confirmarPerdidaMetas) throws IOException {
        Files.createDirectories(Rutas.BASE);
        if (Files.isSymbolicLink(Rutas.IMAGENES)) throw new IOException("Directorio de imagenes simbolico.");
        Path padre = Files.isDirectory(Rutas.IMAGENES) ? Rutas.IMAGENES : Rutas.BASE;
        Path staging = Files.createTempDirectory(padre, "maw-restaurar-zip-");
        Throwable fallo = null;
        try {
            return restaurarPreparado(origen, generos, confirmarPerdidaMetas, staging);
        } catch (IOException | RuntimeException | Error ex) {
            fallo = ex;
            throw ex;
        } finally {
            try {
                DiarioZipImagenes.limpiarStaging(staging);
            } catch (IOException | RuntimeException ex) {
                if (fallo != null) fallo.addSuppressed(ex);
                else RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_TEMPORAL, ex);
            }
        }
    }

    private static Path restaurarPreparado(Path origen, boolean generos,
                                           RecuperacionDatos.ConfirmacionMetas confirmarPerdidaMetas, Path staging) throws IOException {
        Map<String, Path> contenido = new LinkedHashMap<>();
        long total = 0;
        final long MAX_ENTRADA = 64L * 1024 * 1024;
        final long MAX_TOTAL = 512L * 1024 * 1024;
        byte[] buffer = new byte[8192];
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(origen))) {
            ZipEntry entrada;
            while ((entrada = zip.getNextEntry()) != null) {
                String nombre = entrada.getName();
                if (entrada.isDirectory() || !esNombreSeguro(nombre))
                    throw new IOException("Entrada ZIP no permitida: " + nombre);
                if (contenido.containsKey(nombre)) throw new IOException("Entrada ZIP duplicada: " + nombre);
                if (contenido.size() >= 10000) throw new IOException("Demasiadas entradas ZIP.");
                Path preparado = staging.resolve(nombre.equals("datos.json") ? nombre : nombre.substring(PREFIJO_IMAGENES.length()));
                long tamano = 0;
                try (var salida = Files.newOutputStream(preparado, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                    int n;
                    while ((n = zip.read(buffer)) != -1) {
                        if (tamano + n > MAX_ENTRADA || total + n > MAX_TOTAL)
                            throw new IOException("Respaldo excede los limites admitidos.");
                        salida.write(buffer, 0, n);
                        tamano += n;
                        total += n;
                    }
                }
                contenido.put(nombre, preparado);
            }
        }
        Path datosPreparados = contenido.get("datos.json");
        if (datosPreparados == null) throw new IOException("El archivo no es un respaldo valido (falta datos.json).");
        byte[] original = Files.readAllBytes(datosPreparados);
        byte[] datos = original;
        if (generos) datos = RepositorioJson.prepararRespaldoGeneros(original);
        else RecuperacionDatos.comprobarContenido(original);
        RecuperacionDatos.exigirConfirmacionMetas(original, confirmarPerdidaMetas);
        if (generos) Files.write(datosPreparados, datos);
        original = null;
        datos = null;

        java.util.List<Path> objetivos = new java.util.ArrayList<>();
        objetivos.add(Rutas.DATOS);
        objetivos.add(Rutas.PAPELERA);
        Set<Path> rutasImagenes = new HashSet<>();
        Set<Object> identidades = new HashSet<>();
        for (String nombre : contenido.keySet()) {
            if (!nombre.equals("datos.json")) {
                Path imagen = Rutas.IMAGENES.resolve(nombre.substring(PREFIJO_IMAGENES.length()));
                if (!rutasImagenes.add(imagen)) throw new IOException("Destinos ZIP coincidentes.");
                if (Files.exists(imagen, LinkOption.NOFOLLOW_LINKS)) {
                    BasicFileAttributes atributos = Files.readAttributes(imagen, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                    if (!atributos.isRegularFile()) throw new IOException("Imagen destino no es archivo regular.");
                    Object identidad = atributos.fileKey();
                    if (identidad != null && !identidades.add(identidad)) throw new IOException("Destinos ZIP coincidentes.");
                }
                objetivos.add(imagen);
            }
        }
        Path copiaEmergencia = null;
        if (Files.exists(Rutas.DATOS)) {
            copiaEmergencia = Rutas.BASE.resolve(
                    "datos-antes-restaurar-" + SELLO.format(LocalDateTime.now()) + ".json");
            Files.copy(Rutas.DATOS, copiaEmergencia);
        }
        Files.createDirectories(Rutas.IMAGENES);
        DiarioZipImagenes.iniciar(objetivos, staging);
        try {
            for (Map.Entry<String, Path> e : contenido.entrySet()) {
                if (e.getKey().equals("datos.json")) continue;
                Path imagen = Rutas.IMAGENES.resolve(e.getKey().substring(PREFIJO_IMAGENES.length()));
                if (Files.isSymbolicLink(imagen)) throw new IOException("Imagen destino es enlace simbolico.");
                escribirAtomico(imagen, e.getValue());
                if (Boolean.getBoolean("maw.b03.haltAfterImage")) Runtime.getRuntime().halt(73);
                if (Boolean.getBoolean("maw.b03.failAfterImage")) throw new IOException("Fallo inyectado despues de imagen");
            }
            escribirAtomico(Rutas.DATOS, datosPreparados);
            if (Boolean.getBoolean("maw.b03.haltAfterJson")) Runtime.getRuntime().halt(74);
            DiarioZipImagenes.limpiarStaging(staging);
            DiarioZipImagenes.confirmar();
        } catch (IOException | RuntimeException ex) {
            try { DiarioZipImagenes.recuperarPendiente(); }
            catch (IOException | RuntimeException rollback) { ex.addSuppressed(rollback); }
            throw ex;
        }
        return copiaEmergencia;
    }

    private static void escribirAtomico(Path destino, Path preparado) throws IOException {
        Path temporal = Files.createTempFile(destino.getParent(), "maw-restaurar-", ".tmp");
        try {
            Files.copy(preparado, temporal, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            RecuperacionDatos.mover(temporal, destino);
        } finally { Files.deleteIfExists(temporal); }
    }

    private static boolean esNombreSeguro(String nombre) {
        if (nombre.equals("datos.json")) return true;
        return nombre.startsWith(PREFIJO_IMAGENES)
                && nombre.substring(PREFIJO_IMAGENES.length()).matches("[\\w\\-]+\\.(png|jpg|jpeg|gif|bmp)");
    }
}