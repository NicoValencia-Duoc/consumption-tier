package consumption.data;

import consumption.model.Estado;
import consumption.model.Formato;
import consumption.model.ItemConsumption;
import consumption.model.Juego;
import consumption.model.Libro;
import consumption.model.Pelicula;
import consumption.model.Serie;
import consumption.model.Tier;

import java.awt.Color;
import java.awt.Font;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RenderizadorFichaTest {
    @TempDir Path temporal;

    static List<ItemConsumption> tipos(String titulo, double nota, Estado estado) {
        return List.of(new Juego(titulo, nota, estado, "PC", "Accion", "Estudio", 2020, 0),
                new Libro(titulo, nota, estado, "Autor", "Fantasia", 100, 2020),
                new Pelicula(titulo, nota, estado, "Director", "Drama", 100, 2020),
                new Serie(titulo, nota, estado, "Creador", "Drama", 2020, 1, 12, "Chile"));
    }

    @Test void pngRealYComposicion() throws IOException {
        ItemConsumption item = tipos("Horizonte de ceniza", 9.2, Estado.TERMINADO).getFirst();
        BufferedImage png = RenderizadorFicha.renderizar(item);
        var bytes = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(png, "png", bytes));
        BufferedImage lectura = ImageIO.read(new ByteArrayInputStream(bytes.toByteArray()));
        assertEquals(1080, lectura.getWidth());
        assertEquals(1080, lectura.getHeight());
        assertFalse(lectura.getColorModel().hasAlpha());
        assertEquals(0xfff3dd16, lectura.getRGB(3, 3));
        assertEquals(0xff0c0c0e, lectura.getRGB(20, 100));
        assertEquals(0xffff8a1f, lectura.getRGB(885, 150));
        assertArrayEquals(pixeles(png), pixeles(lectura));
    }

    @Test void matrizDeCalificacion() {
        int casos = 0;
        double[] notas = {9.8, 9, 8, 6.5, 4.5, 2, 0, 0};
        Tier[] tiers = {Tier.S, Tier.A, Tier.B, Tier.C, Tier.D, Tier.F, null, Tier.F};
        for (Estado estado : Estado.values()) {
            for (int i = 0; i < notas.length; i++) {
                for (ItemConsumption item : tipos("Registro", notas[i], estado)) {
                    if (i == 7) item.setCriterio(item.getNombresCriterios().getFirst(), 0.0);
                    var c = RenderizadorFicha.calificacion(item);
                    assertEquals(estado == Estado.PENDIENTE ? null : tiers[i], c.tier());
                    assertEquals(estado == Estado.PENDIENTE ? "PENDIENTE" : tiers[i] == null
                            ? "SIN CALIFICACION" : Formato.decimal(notas[i]), c.texto());
                    casos++;
                }
            }
        }
        assertEquals(128, casos);
    }

    @Test void umbralesSinRedondearTier() {
        for (Tier tier : Tier.values()) {
            double minimo = tier.getMinimo();
            for (double n : new double[]{Math.max(0, minimo - .01), minimo, minimo + .01}) {
                ItemConsumption item = tipos("Limite", n, Estado.EN_PROGRESO).getFirst();
                var c = RenderizadorFicha.calificacion(item);
                assertEquals(item.getTier(), c.tier());
                assertEquals(item.getTier() == null ? "SIN CALIFICACION" : Formato.decimal(n), c.texto());
            }
        }
        ItemConsumption item = tipos("Limite", 9.49, Estado.TERMINADO).getFirst();
        assertEquals(new RenderizadorFicha.Calificacion(Tier.A, "9,5"), RenderizadorFicha.calificacion(item));
    }

    @Test void coloresDeLosSeisTiers() throws IOException {
        int[] colores = {0xffff2fa0, 0xffff8a1f, 0xfffcee0a, 0xff39ff88, 0xff2fd8ff, 0xff9b6bff};
        int i = 0;
        for (Tier tier : Tier.values()) {
            var item = tipos("Tier " + tier, Math.max(.1, tier.getMinimo()), Estado.TERMINADO).getFirst();
            assertEquals(colores[i++], RenderizadorFicha.renderizar(item).getRGB(885, 150));
        }
    }

    @Test void tituloCompletoYGeometria() throws IOException {
        BufferedImage lienzo = new BufferedImage(1080, 1080, BufferedImage.TYPE_INT_RGB);
        var g = lienzo.createGraphics();
        try {
            Font fuente = RenderizadorFicha.fuente("Orbitron-Bold.ttf");
            for (String titulo : List.of("Corto", "W".repeat(80), "ÑÉ ΩЖ Üß ".repeat(8),
                    "Crónicas del último horizonte: la memoria de los mundos que nunca llegaron a ser",
                    "W".repeat(76) + "😀ΩÑ")) {
                for (var item : tipos(titulo, 9.2, Estado.TERMINADO)) {
                    var plan = RenderizadorFicha.titulo(g, fuente, item.getTitulo());
                    assertEquals(item.getTitulo(), String.join("", plan.lineas().stream()
                            .map(RenderizadorFicha.Linea::texto).toList()));
                    assertTrue(plan.alto() <= 185, () -> "Altura " + plan.alto());
                    for (var linea : plan.lineas()) {
                        var b = linea.layout().getBounds();
                        assertTrue(b.getMinX() >= -4 && b.getMaxX() <= 996, b::toString);
                    }
                    assertEquals(1080, RenderizadorFicha.renderizar(item).getHeight());
                }
            }
        } finally {
            g.dispose();
        }
    }

    @Test void contenerSinRecorte() throws IOException {
        var marco = new Rectangle(40, 121, 1000, 566);
        for (int[] dim : new int[][]{{600, 900}, {900, 900}, {1200, 400}, {1, 6000}, {6000, 1}}) {
            var imagen = solido(dim[0], dim[1], Color.RED);
            Rectangle r = RenderizadorFicha.contener(imagen, marco, false);
            assertTrue(marco.contains(r));
            assertTrue(Math.abs(r.getCenterX() - marco.getCenterX()) <= .5);
            assertTrue(Math.abs(r.getCenterY() - marco.getCenterY()) <= .5);
            double factor = Math.min((double) marco.width / dim[0], (double) marco.height / dim[1]);
            assertTrue(Math.abs(r.width - dim[0] * factor) <= 1);
            assertTrue(Math.abs(r.height - dim[1] * factor) <= 1);
            if (dim[0] >= 100 && dim[1] >= 100) {
                var g = imagen.createGraphics();
                g.setColor(Color.GREEN);
                g.fillRect(0, 0, 50, 50);
                g.setColor(Color.BLUE);
                g.fillRect(dim[0] - 50, 0, 50, 50);
                g.setColor(Color.YELLOW);
                g.fillRect(0, dim[1] - 50, 50, 50);
                g.setColor(Color.CYAN);
                g.fillRect(dim[0] - 50, dim[1] - 50, 50, 50);
                g.dispose();
            }
            var tarjeta = RenderizadorFicha.componer(tipos("Registro", 0, Estado.PENDIENTE).getFirst(),
                    new PortadaFicha.Imagen(imagen, false));
            assertEquals(Color.RED.getRGB(), tarjeta.getRGB(r.x + r.width / 2, r.y + r.height / 2));
            if (dim[0] >= 100 && dim[1] >= 100) {
                int m = Math.max(2, (int) (25 * factor));
                assertEquals(Color.GREEN.getRGB(), tarjeta.getRGB(r.x + m, r.y + m));
                assertEquals(Color.BLUE.getRGB(), tarjeta.getRGB(r.x + r.width - 1 - m, r.y + m));
                assertEquals(Color.YELLOW.getRGB(), tarjeta.getRGB(r.x + m, r.y + r.height - 1 - m));
                assertEquals(Color.CYAN.getRGB(),
                        tarjeta.getRGB(r.x + r.width - 1 - m, r.y + r.height - 1 - m));
            }
        }
    }

    @Test void formatosYPrimerFotograma() throws IOException {
        for (String formato : List.of("png", "jpg", "bmp", "gif")) {
            String nombre = UUID.randomUUID() + "." + formato;
            Path ruta = temporal.resolve(nombre);
            if (formato.equals("gif")) {
                var escritor = ImageIO.getImageWritersByFormatName("gif").next();
                try (var flujo = new MemoryCacheImageOutputStream(Files.newOutputStream(ruta))) {
                    escritor.setOutput(flujo);
                    escritor.prepareWriteSequence(null);
                    escritor.writeToSequence(new IIOImage(solido(32, 32, Color.RED), null, null), null);
                    escritor.writeToSequence(new IIOImage(solido(32, 32, Color.BLUE), null, null), null);
                    escritor.endWriteSequence();
                } finally {
                    escritor.dispose();
                }
            } else {
                assertTrue(ImageIO.write(solido(32, 32, Color.RED), formato, ruta.toFile()));
            }
            byte[] antes = Files.readAllBytes(ruta);
            BufferedImage resultado = PortadaFicha.leerPortada(temporal, nombre);
            assertNotNull(resultado);
            assertTrue(new Color(resultado.getRGB(16, 16)).getRed() > 240);
            assertArrayEquals(pixeles(resultado), pixeles(PortadaFicha.leerPortada(temporal, nombre)));
            assertArrayEquals(antes, Files.readAllBytes(ruta));
        }
        var transparente = new BufferedImage(600, 900, BufferedImage.TYPE_INT_ARGB);
        var tarjeta = RenderizadorFicha.componer(tipos("Transparente", 0, Estado.PENDIENTE).getFirst(),
                new PortadaFicha.Imagen(transparente, false));
        assertEquals(0xff08080a, tarjeta.getRGB(540, 400));
    }

    @Test void fallbackOriginalYErrorDeIcono() throws IOException {
        for (ItemConsumption item : tipos("Sin portada", 0, Estado.PENDIENTE)) {
            var sin = RenderizadorFicha.renderizar(item);
            item.setRutaImagen("../datos.json");
            assertArrayEquals(pixeles(sin), pixeles(RenderizadorFicha.renderizar(item)));
            item.setRutaImagen(UUID.randomUUID() + ".png");
            assertArrayEquals(pixeles(sin), pixeles(RenderizadorFicha.renderizar(item)));
        }
        String nombre = UUID.randomUUID() + ".png";
        Files.writeString(temporal.resolve(nombre), "corrupta");
        assertNull(PortadaFicha.leerPortada(temporal, nombre));
        assertThrows(IOException.class, () -> PortadaFicha.leerIcono(null));
        assertThrows(IOException.class, () -> PortadaFicha.leerIcono(new ByteArrayInputStream(new byte[0])));
    }

    @Test void rutasYLimitesDeLectura() throws IOException {
        Path carpeta = Files.createDirectory(temporal.resolve("imagenes"));
        Path externo = temporal.resolve(UUID.randomUUID() + ".png");
        ImageIO.write(solido(8, 8, Color.RED), "png", externo.toFile());
        assertNull(PortadaFicha.leerPortada(carpeta, "../" + externo.getFileName()));
        assertNull(PortadaFicha.leerPortada(carpeta, externo.toString()));
        if (carpeta.getFileSystem().supportedFileAttributeViews().contains("unix")) {
            Path enlace = Files.createSymbolicLink(carpeta.resolve(UUID.randomUUID() + ".png"), externo);
            Path duro = Files.createLink(carpeta.resolve(UUID.randomUUID() + ".png"), externo);
            assertNull(PortadaFicha.leerPortada(carpeta, enlace.getFileName().toString()));
            assertNull(PortadaFicha.leerPortada(carpeta, duro.getFileName().toString()));
            System.out.println("Subcasos enlaces Unix ejecutados.");
        } else {
            System.out.println("Subcasos enlaces NO EJECUTADOS: sistema sin vista de atributos unix.");
        }
        Path grande = carpeta.resolve(UUID.randomUUID() + ".png");
        Files.write(grande, new byte[5 * 1024 * 1024 + 1]);
        assertNull(PortadaFicha.leerPortada(carpeta, grande.getFileName().toString()));
        ImageIO.write(solido(6001, 1, Color.RED), "png", grande.toFile());
        assertNull(PortadaFicha.leerPortada(carpeta, grande.getFileName().toString()));
        ImageIO.write(solido(6000, 1, Color.RED), "png", grande.toFile());
        assertNotNull(PortadaFicha.leerPortada(carpeta, grande.getFileName().toString()));
    }

    @Test void determinismoYPrivacidad() throws IOException {
        ItemConsumption item = tipos("Registro", 9.2, Estado.EN_PROGRESO).getFirst();
        var inicial = RenderizadorFicha.renderizar(item);
        item.setComentario("Privado");
        item.setConQuien("Persona privada");
        item.setFechaInicio(LocalDate.of(2026, 11, 1));
        item.setRutaImagen("../privado.png");
        var estado = item.capturarEstado();
        assertArrayEquals(pixeles(inicial), pixeles(RenderizadorFicha.renderizar(item)));
        assertEquals(estado, item.capturarEstado());
        assertEquals("Privado", item.getComentario());
        assertEquals("Persona privada", item.getConQuien());
        assertEquals("../privado.png", item.getRutaImagen());
    }

    private static BufferedImage solido(int ancho, int alto, Color color) {
        var imagen = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
        var g = imagen.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, ancho, alto);
        g.dispose();
        return imagen;
    }

    private static int[] pixeles(BufferedImage imagen) {
        return imagen.getRGB(0, 0, imagen.getWidth(), imagen.getHeight(), null, 0, imagen.getWidth());
    }
}