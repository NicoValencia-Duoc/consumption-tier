package consumption.data;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;

final class ProcesadorImagenes {
    private static final float CALIDAD_JPG = 0.85f;

    private ProcesadorImagenes() {
    }

    static void escribir(BufferedImage imagen, String formato, Path temporal) throws IOException {
        if (formato.equals("jpg")) {
            escribirJpg(imagen, temporal);
        } else if (!ImageIO.write(imagen, "png", temporal.toFile())) {
            throw new IOException("No hay codificador PNG disponible.");
        }
    }

    static boolean tieneTransparencia(BufferedImage imagen) {
        if (!imagen.getColorModel().hasAlpha()) return false;
        for (int y = 0; y < imagen.getHeight(); y++) {
            for (int x = 0; x < imagen.getWidth(); x++) {
                if ((imagen.getRGB(x, y) >>> 24) != 255) return true;
            }
        }
        return false;
    }

    static BufferedImage reducir(BufferedImage origen, int ladoMaximo,
                                 boolean transparencia) {
        int ancho = origen.getWidth();
        int alto = origen.getHeight();
        double factor = Math.min(1.0, (double) ladoMaximo / Math.max(ancho, alto));
        int nuevoAncho = Math.max(1, (int) Math.round(ancho * factor));
        int nuevoAlto = Math.max(1, (int) Math.round(alto * factor));

        int tipo = transparencia ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        BufferedImage resultado = new BufferedImage(nuevoAncho, nuevoAlto, tipo);
        Graphics2D g = resultado.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING,
                    RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(origen, 0, 0, nuevoAncho, nuevoAlto, null);
        } finally {
            g.dispose();
        }
        return resultado;
    }

    private static void escribirJpg(BufferedImage imagen, Path destino) throws IOException {
        Iterator<ImageWriter> disponibles = ImageIO.getImageWritersByFormatName("jpeg");
        if (!disponibles.hasNext()) {
            throw new IOException("No hay codificador JPEG disponible.");
        }
        ImageWriter escritor = disponibles.next();
        try (ImageOutputStream salida = ImageIO.createImageOutputStream(destino.toFile())) {
            if (salida == null) throw new IOException("No se pudo abrir la salida JPEG.");
            escritor.setOutput(salida);
            ImageWriteParam parametros = escritor.getDefaultWriteParam();
            if (parametros.canWriteCompressed()) {
                parametros.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                parametros.setCompressionQuality(CALIDAD_JPG);
            }
            escritor.write(null, new IIOImage(imagen, null, null), parametros);
        } finally {
            escritor.dispose();
        }
    }

}