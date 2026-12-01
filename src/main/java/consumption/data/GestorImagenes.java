package consumption.data;

import consumption.model.ItemConsumption;

import javafx.embed.swing.SwingFXUtils;
import javafx.scene.image.Image;

import java.awt.image.BufferedImage;
import java.nio.ByteOrder;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.FileImageInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class GestorImagenes {

    private static final Path CARPETA =
            Rutas.IMAGENES;
    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final int MAX_LADO = 1200;
    private static final int MAX_DIMENSION = 6000;
    private static final int MAX_CACHE = 256;
    private static final Map<String, Image> CACHE = new LinkedHashMap<>(32, 0.75f, true);

    public static void validar(File origen) {
        String nombre = origen.getName().toLowerCase(Locale.ROOT);
        if (!nombre.matches(".*\\.(png|jpg|jpeg|gif|bmp)")) {
            throw new IllegalArgumentException("La imagen debe ser PNG, JPG, GIF o BMP.");
        }
        validarContenido(origen, nombre.substring(nombre.lastIndexOf('.') + 1));
    }

    private static void validarContenido(File origen, String extension) {
        try {
            if (Files.size(origen.toPath()) > MAX_BYTES) {
                throw new IllegalArgumentException("La imagen pesa mas de 5 MB.");
            }
            try (var flujo = new FileImageInputStream(origen)) {
                var lectores = ImageIO.getImageReaders(flujo);
                if (!lectores.hasNext()) throw new IOException("Formato de imagen desconocido.");
                ImageReader lector = lectores.next();
                try {
                    String formato = lector.getFormatName().toLowerCase(Locale.ROOT);
                    String esperado = extension.equals("jpg") ? "jpeg" : extension;
                    if (!formato.equals(esperado)) throw new IOException("Formato y extension no coinciden.");
                    lector.setInput(flujo, false, true);
                    validarDimensiones(lector.getWidth(0), lector.getHeight(0));
                    if (formato.equals("gif")) {
                        try (var bloques = new FileImageInputStream(origen)) {
                            validarGif(bloques);
                        }
                        var parametros = lector.getDefaultReadParam();
                        int paso = Math.max(1, (Math.max(lector.getWidth(0), lector.getHeight(0)) + MAX_LADO - 1) / MAX_LADO);
                        parametros.setSourceSubsampling(paso, paso, 0, 0);
                        if (lector.read(0, parametros) == null) throw new IOException("GIF invalido.");
                    }
                } finally {
                    lector.dispose();
                }
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("El archivo no contiene una imagen valida.", e);
        }
    }

    private static void validarDimensiones(int ancho, int alto) {
        if (ancho <= 0 || alto <= 0) throw new IllegalArgumentException("Dimensiones de imagen no validas.");
        if (ancho > MAX_DIMENSION || alto > MAX_DIMENSION) {
            throw new IllegalArgumentException("La imagen supera 6000 pixeles por lado.");
        }
    }

    private static void validarGif(FileImageInputStream flujo) throws IOException {
        byte[] cabecera = new byte[6];
        flujo.readFully(cabecera);
        String firma = new String(cabecera, java.nio.charset.StandardCharsets.US_ASCII);
        if (!firma.equals("GIF87a") && !firma.equals("GIF89a")) throw new IOException("Cabecera GIF no valida.");
        flujo.setByteOrder(ByteOrder.LITTLE_ENDIAN);
        validarDimensiones(flujo.readUnsignedShort(), flujo.readUnsignedShort());
        int flags = flujo.readUnsignedByte();
        omitirGif(flujo, 2);
        if ((flags & 128) != 0) omitirGif(flujo, 3L * (2 << (flags & 7)));
        boolean imagen = false;
        while (true) {
            int bloque = flujo.readUnsignedByte();
            if (bloque == 0x3b && imagen) return;
            if (bloque == 0x21) {
                flujo.readUnsignedByte();
                subbloquesGif(flujo);
            } else if (bloque == 0x2c) {
                omitirGif(flujo, 4);
                validarDimensiones(flujo.readUnsignedShort(), flujo.readUnsignedShort());
                int local = flujo.readUnsignedByte();
                if ((local & 128) != 0) omitirGif(flujo, 3L * (2 << (local & 7)));
                int codigo = flujo.readUnsignedByte();
                if (codigo < 2 || codigo > 8 || !subbloquesGif(flujo)) {
                    throw new IOException("Datos GIF no validos.");
                }
                imagen = true;
            } else {
                throw new IOException("Bloque GIF no valido.");
            }
        }
    }

    private static boolean subbloquesGif(FileImageInputStream flujo) throws IOException {
        boolean datos = false;
        int bytes;
        while ((bytes = flujo.readUnsignedByte()) != 0) {
            omitirGif(flujo, bytes);
            datos = true;
        }
        return datos;
    }

    private static void omitirGif(FileImageInputStream flujo, long bytes) throws IOException {
        long destino = flujo.getStreamPosition() + bytes;
        if (destino > flujo.length()) throw new IOException("GIF truncado.");
        flujo.seek(destino);
    }

    public static String copiar(File origen) {
        final String[] resultado = new String[1];
        BarreraEscritura.escritura(() -> resultado[0] = copiarProtegido(origen));
        return resultado[0];
    }

    private static String copiarProtegido(File origen) {
        validar(origen);
        String extension = origen.getName().toLowerCase(Locale.ROOT);
        extension = extension.substring(extension.lastIndexOf('.') + 1);

        if (extension.equals("gif")) {
            return copiarOriginal(origen, ".gif");
        }

        Image imagen = new Image(origen.toURI().toString(), false);
        if (imagen.isError() || imagen.getWidth() <= 0 || imagen.getHeight() <= 0) {
            throw new IllegalArgumentException("El archivo no contiene una imagen valida.");
        }
        if (imagen.getWidth() > 6000 || imagen.getHeight() > 6000) {
            throw new IllegalArgumentException("La imagen supera 6000 pixeles por lado.");
        }

        BufferedImage original = SwingFXUtils.fromFXImage(imagen, null);
        if (original == null) {
            throw new IllegalArgumentException("No se pudo procesar la imagen.");
        }

        boolean transparente = ProcesadorImagenes.tieneTransparencia(original);
        BufferedImage reducida = ProcesadorImagenes.reducir(original, MAX_LADO, transparente);
        String formato = transparente ? "png" : "jpg";
        String sufijo = "." + formato;

        Path temporal = null;
        try {
            Rutas.exigirPerfilSeguro();
            Files.createDirectories(CARPETA);
            temporal = Files.createTempFile(CARPETA, "maw-opt-", ".tmp");
            ProcesadorImagenes.escribir(reducida, formato, temporal);

            boolean originalCompatible = extension.equals("jpg")
                    || extension.equals("jpeg") || extension.equals("png");
            if (originalCompatible && Files.size(temporal) >= Files.size(origen.toPath())) {
                Files.deleteIfExists(temporal);
                temporal = null;
                return copiarOriginal(origen, "." + extension);
            }

            String nombre = UUID.randomUUID() + sufijo;
            Files.move(temporal, CARPETA.resolve(nombre), StandardCopyOption.ATOMIC_MOVE);
            temporal = null;
            return nombre;
        } catch (IOException ex) {
            throw new IllegalArgumentException("No se pudo guardar la portada optimizada.", ex);
        } finally {
            if (temporal != null) {
                try {
                    Files.deleteIfExists(temporal);
                } catch (IOException ex) {
                    RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_TEMPORAL, ex);
                }
            }
        }
    }

    private static String copiarOriginal(File origen, String extension) {
        try {
            Rutas.exigirPerfilSeguro();
            Files.createDirectories(CARPETA);
            String nombre = UUID.randomUUID() + extension;
            Path temporal = Files.createTempFile(CARPETA, "maw-copia-", ".tmp");
            try {
                Files.copy(origen.toPath(), temporal, StandardCopyOption.REPLACE_EXISTING);
                if (extension.equals(".gif")) validarContenido(temporal.toFile(), "gif");
                Files.move(temporal, CARPETA.resolve(nombre), StandardCopyOption.ATOMIC_MOVE);
                return nombre;
            } finally {
                Files.deleteIfExists(temporal);
            }
        } catch (IOException ex) {
            throw new IllegalArgumentException("No se pudo copiar la imagen.", ex);
        }
    }

    public static void eliminar(String nombre) {
        if (nombre == null) return;
        if (!nombre.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(png|jpg|jpeg|gif|bmp)")) {
            throw new IllegalArgumentException("Nombre de portada no valido.");
        }
        BarreraEscritura.escritura(() -> {
            try {
                Path destino = CARPETA.resolve(nombre);
                if (Files.isSymbolicLink(destino))
                    throw new IOException("No se permite eliminar un enlace simbolico.");
                Files.deleteIfExists(destino);
                synchronized (CACHE) {
                    CACHE.keySet().removeIf(k -> k.startsWith(nombre + "@"));
                }
            } catch (IOException ex) {
                throw new IllegalStateException("No se pudo eliminar la portada: " + nombre, ex);
            }
        });
    }

    public static Image imagenDe(ItemConsumption item, double ancho, double alto) {
        String uri;
        String clave;
        if (item.getRutaImagen() != null && Files.exists(CARPETA.resolve(item.getRutaImagen()))) {
            clave = item.getRutaImagen();
            uri = CARPETA.resolve(clave).toUri().toString();
        } else {
            clave = nombreIcono(item.getTipo());
            var recurso = GestorImagenes.class.getResource("/consumption/iconos/" + clave);
            if (recurso == null) return null;
            uri = recurso.toExternalForm();
        }
        return imagenCache(clave, uri, ancho, alto);
    }

    public static Image iconoDeTipo(String tipo, double ancho, double alto) {
        String clave = nombreIcono(tipo);
        var recurso = GestorImagenes.class.getResource("/consumption/iconos/" + clave);
        if (recurso == null) return null;
        String uri = recurso.toExternalForm();
        return imagenCache(clave, uri, ancho, alto);
    }

    private static Image imagenCache(String clave, String uri, double ancho, double alto) {
        String id = clave + "@" + ancho + "x" + alto;
        synchronized (CACHE) {
            Image imagen = CACHE.get(id);
            if (imagen != null) return imagen;
            imagen = new Image(uri, ancho, alto, true, true);
            if (!imagen.isError()) {
                CACHE.put(id, imagen);
                if (CACHE.size() > MAX_CACHE) CACHE.remove(CACHE.keySet().iterator().next());
            }
            return imagen;
        }
    }

    static String nombreIcono(String tipo) {
        return switch (tipo) {
            case "JUEGOS" -> "juego.png";
            case "LIBROS" -> "libro.png";
            case "SERIES" -> "serie.png";
            default -> "pelicula.png";
        };
    }

    public static void limpiarCache() {
        synchronized (CACHE) {
            CACHE.clear();
        }
    }
}