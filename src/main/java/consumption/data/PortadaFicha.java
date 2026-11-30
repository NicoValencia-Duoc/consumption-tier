package consumption.data;

import consumption.model.ItemConsumption;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

final class PortadaFicha {
    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final int MAX_LADO = 6000;
    private static final int LADO_RENDER = 1200;

    record Imagen(BufferedImage contenido, boolean icono) {}

    private PortadaFicha() {
    }

    static Imagen cargar(ItemConsumption item) throws IOException {
        BufferedImage portada = leerPortada(Rutas.IMAGENES, item.getRutaImagen());
        if (portada != null) return new Imagen(portada, false);
        String recurso = "/consumption/iconos/" + GestorImagenes.nombreIcono(item.getTipo());
        try (InputStream entrada = PortadaFicha.class.getResourceAsStream(recurso)) {
            return new Imagen(leerIcono(entrada), true);
        }
    }

    static BufferedImage leerIcono(InputStream entrada) throws IOException {
        BufferedImage icono = entrada == null ? null : decodificar(entrada);
        if (icono == null) throw new IOException("No se pudo cargar el icono del tipo.");
        return icono;
    }

    static BufferedImage leerPortada(Path carpeta, String nombre) {
        if (nombre == null || !nombre.matches(
                "(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(png|jpg|jpeg|gif|bmp)")) {
            return null;
        }
        try {
            Path raiz = carpeta.toAbsolutePath().normalize();
            if (!raiz.toRealPath().equals(raiz) || Files.isSymbolicLink(raiz)) return null;
            Path archivo = raiz.resolve(nombre);
            if (!Files.isRegularFile(archivo, LinkOption.NOFOLLOW_LINKS)
                    || !archivo.toRealPath().equals(archivo) || Files.size(archivo) > MAX_BYTES) return null;
            if (archivo.getFileSystem().supportedFileAttributeViews().contains("unix")
                    && ((Number) Files.getAttribute(archivo, "unix:nlink", LinkOption.NOFOLLOW_LINKS))
                    .longValue() != 1) return null;
            try (InputStream entrada = Files.newInputStream(archivo, LinkOption.NOFOLLOW_LINKS)) {
                byte[] bytes = entrada.readNBytes((int) MAX_BYTES + 1);
                if (bytes.length > MAX_BYTES) return null;
                try (var memoria = new ByteArrayInputStream(bytes)) {
                    return decodificar(memoria);
                }
            }
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }

    private static BufferedImage decodificar(InputStream entrada) throws IOException {
        try (var flujo = new MemoryCacheImageInputStream(entrada)) {
            Iterator<ImageReader> lectores = ImageIO.getImageReaders(flujo);
            if (!lectores.hasNext()) return null;
            ImageReader lector = lectores.next();
            try {
                String formato = lector.getFormatName().toLowerCase(Locale.ROOT);
                if (!formato.matches("png|jpeg|jpg|gif|bmp")) return null;
                lector.setInput(flujo, false, true);
                int ancho = lector.getWidth(0);
                int alto = lector.getHeight(0);
                if (ancho <= 0 || alto <= 0 || ancho > MAX_LADO || alto > MAX_LADO) return null;
                int paso = Math.max(1, (Math.max(ancho, alto) + LADO_RENDER - 1) / LADO_RENDER);
                var parametros = lector.getDefaultReadParam();
                parametros.setSourceSubsampling(paso, paso, 0, 0);
                return lector.read(0, parametros);
            } finally {
                lector.dispose();
            }
        }
    }
}