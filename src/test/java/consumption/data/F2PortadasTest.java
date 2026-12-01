package consumption.data;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.stream.FileImageOutputStream;
import static org.junit.jupiter.api.Assertions.*;

class F2PortadasTest {
    private Path hogar;

    @BeforeEach void preparar() throws IOException {
        hogar = PerfilSinteticoMcc.preparar();
        Files.createDirectories(Rutas.IMAGENES);
    }

    @AfterEach void limpiar() throws IOException {
        PerfilSinteticoMcc.limpiar();
    }

    @Test void gifAnimadoSeConservaBytePorByte() throws IOException {
        Path origen = gif();
        String nombre = GestorImagenes.copiar(origen.toFile());
        assertTrue(nombre.endsWith(".gif"));
        Path copia = Rutas.IMAGENES.resolve(nombre);
        assertArrayEquals(Files.readAllBytes(origen), Files.readAllBytes(copia));
        try (var entrada = ImageIO.createImageInputStream(copia.toFile())) {
            var lector = ImageIO.getImageReaders(entrada).next();
            try {
                lector.setInput(entrada);
                assertEquals(2, lector.getNumImages(true));
                assertNotEquals(lector.read(0).getRGB(0, 0), lector.read(1).getRGB(0, 0));
            } finally { lector.dispose(); }
        }
        assertEquals(List.of(nombre), portadas());
    }

    @Test void gifFalsoTruncadoYExtensionFalsa() throws IOException {
        Path bueno = gif();
        String portada = GestorImagenes.copiar(bueno.toFile());
        byte[] previo = Files.readAllBytes(Rutas.IMAGENES.resolve(portada));
        byte[] datos = Files.readAllBytes(bueno);
        Path falso = Files.writeString(hogar.resolve("falso.gif"), "texto no GIF");
        Path truncado = Files.write(hogar.resolve("truncado.gif"), Arrays.copyOf(datos, datos.length - 1));
        Path mitad = Files.write(hogar.resolve("mitad.gif"), Arrays.copyOf(datos, datos.length / 2));
        Path extension = Files.write(hogar.resolve("falso.png"), datos);
        for (Path p : List.of(falso, truncado, mitad, extension)) {
            assertThrows(IllegalArgumentException.class, () -> GestorImagenes.validar(p.toFile()), p.toString());
            assertThrows(IllegalArgumentException.class, () -> GestorImagenes.copiar(p.toFile()), p.toString());
        }
        assertEquals(List.of(portada), portadas());
        assertArrayEquals(previo, Files.readAllBytes(Rutas.IMAGENES.resolve(portada)));
    }

    @Test void dimensionesAntesDelRasterYFormatos() throws IOException {
        for (String formato : List.of("png", "jpg", "jpeg", "bmp")) {
            Path origen = hogar.resolve("valida." + formato);
            assertTrue(ImageIO.write(solido(8, 8, Color.BLUE), formato, origen.toFile()));
            assertDoesNotThrow(() -> GestorImagenes.validar(origen.toFile()), formato);
        }
        Path limite = hogar.resolve("limite.png");
        assertTrue(ImageIO.write(solido(6000, 1, Color.BLUE), "png", limite.toFile()));
        assertDoesNotThrow(() -> GestorImagenes.validar(limite.toFile()));
        Path grande = hogar.resolve("grande.png");
        assertTrue(ImageIO.write(solido(6001, 1, Color.BLUE), "png", grande.toFile()));
        byte[] completa = Files.readAllBytes(grande);
        Files.write(grande, Arrays.copyOf(completa, 33));
        assertThrows(IOException.class, () -> ImageIO.read(grande.toFile()));
        var error = assertThrows(IllegalArgumentException.class, () -> GestorImagenes.validar(grande.toFile()));
        assertTrue(error.getMessage().contains("6000"), error::getMessage);
        error = assertThrows(IllegalArgumentException.class, () -> GestorImagenes.copiar(grande.toFile()));
        assertTrue(error.getMessage().contains("6000"), error::getMessage);
        assertTrue(portadas().isEmpty());
    }

    @Test void limiteDeBytesYDimensionesDelLienzoGif() throws IOException {
        Path excesiva = Files.write(hogar.resolve("excesiva.gif"), new byte[5 * 1024 * 1024 + 1]);
        assertTrue(assertThrows(IllegalArgumentException.class, () -> GestorImagenes.validar(excesiva.toFile()))
                .getMessage().contains("5 MB"));
        byte[] datos = Files.readAllBytes(gif());
        datos[6] = (byte) (6001 & 255);
        datos[7] = (byte) (6001 >> 8);
        Path lienzo = Files.write(hogar.resolve("lienzo.gif"), datos);
        assertTrue(assertThrows(IllegalArgumentException.class, () -> GestorImagenes.validar(lienzo.toFile()))
                .getMessage().contains("6000"));
        assertTrue(portadas().isEmpty());
    }

    private Path gif() throws IOException {
        Path p = hogar.resolve("animada.gif");
        var escritor = ImageIO.getImageWritersByFormatName("gif").next();
        try (var salida = new FileImageOutputStream(p.toFile())) {
            escritor.setOutput(salida);
            escritor.prepareWriteSequence(null);
            for (Color c : List.of(Color.RED, Color.BLUE)) {
                escritor.writeToSequence(new IIOImage(solido(12, 8, c), null, null), escritor.getDefaultWriteParam());
            }
            escritor.endWriteSequence();
        } finally { escritor.dispose(); }
        return p;
    }

    private BufferedImage solido(int ancho, int alto, Color color) {
        var imagen = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
        var g = imagen.createGraphics();
        try { g.setColor(color); g.fillRect(0, 0, ancho, alto); } finally { g.dispose(); }
        return imagen;
    }

    private List<String> portadas() throws IOException {
        try (var rutas = Files.list(Rutas.IMAGENES)) {
            return rutas.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }
}
