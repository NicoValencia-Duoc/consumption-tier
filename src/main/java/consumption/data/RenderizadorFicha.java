package consumption.data;

import consumption.model.Estado;
import consumption.model.Formato;
import consumption.model.ItemConsumption;
import consumption.model.Tier;
import consumption.ui.Nombres;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class RenderizadorFicha {
    public static final int LADO = 1080;
    private static final int MARGEN = 38;
    private static final int ANCHO = LADO - MARGEN * 2;
    private static final int PORTADA_Y = 119;
    private static final Color FONDO = new Color(0x0c0c0e);
    private static final Color OSCURO = new Color(0x08080a);
    private static final Color BORDE = new Color(0x47443a);
    private static final Color ACENTO = new Color(0xf3dd16);
    private static final Color TEXTO = new Color(0xe7e3d8);
    private static final Color SECUNDARIO = new Color(0xb6b0a1);
    private static final Color PIE = new Color(0x78756b);
    private static final Color NOTA = new Color(0x57e4a0);

    record Calificacion(Tier tier, String texto) {}
    record Linea(TextLayout layout, String texto) {}
    record Titulo(List<Linea> lineas, float alto) {}

    private RenderizadorFicha() {
    }

    public static BufferedImage renderizar(ItemConsumption item) throws IOException {
        return componer(item, PortadaFicha.cargar(item));
    }

    static Calificacion calificacion(ItemConsumption item) {
        if (item.getEstado() == Estado.PENDIENTE) return new Calificacion(null, "PENDIENTE");
        Tier tier = item.getTier();
        return tier == null ? new Calificacion(null, "SIN CALIFICACION")
                : new Calificacion(tier, Formato.decimal(item.getNota()));
    }

    static Color colorTier(Tier tier) {
        return switch (tier) {
            case S -> new Color(0xff2fa0);
            case A -> new Color(0xff8a1f);
            case B -> new Color(0xfcee0a);
            case C -> new Color(0x39ff88);
            case D -> new Color(0x2fd8ff);
            case F -> new Color(0x9b6bff);
        };
    }

    static Font fuente(String archivo) throws IOException {
        try (InputStream flujo = RenderizadorFicha.class.getResourceAsStream("/consumption/fuentes/" + archivo)) {
            if (flujo == null) throw new IOException("Fuente no disponible: " + archivo);
            return Font.createFont(Font.TRUETYPE_FONT, flujo);
        } catch (FontFormatException ex) {
            throw new IOException("Fuente no valida: " + archivo, ex);
        }
    }

    static Titulo titulo(Graphics2D g, Font fuente, String texto) {
        for (int tamano = 47; tamano >= 32; tamano--) {
            Font principal = fuente.deriveFont((float) tamano);
            Font alterna = new Font(Font.SANS_SERIF, Font.BOLD, tamano);
            AttributedString atributos = new AttributedString(texto);
            atributos.addAttribute(TextAttribute.FONT, principal);
            for (int i = 0; i < texto.length();) {
                int cp = texto.codePointAt(i);
                int fin = i + Character.charCount(cp);
                if (!principal.canDisplay(cp)) atributos.addAttribute(TextAttribute.FONT, alterna, i, fin);
                i = fin;
            }
            var medidor = new LineBreakMeasurer(atributos.getIterator(), g.getFontRenderContext());
            List<Linea> lineas = new ArrayList<>();
            float alto = 0;
            while (medidor.getPosition() < texto.length()) {
                int inicio = medidor.getPosition();
                TextLayout linea = medidor.nextLayout(ANCHO - 12);
                lineas.add(new Linea(linea, texto.substring(inicio, medidor.getPosition())));
                alto += linea.getAscent() + linea.getDescent() + linea.getLeading() + 3;
            }
            if (alto <= 185 || tamano == 32) return new Titulo(List.copyOf(lineas), alto);
        }
        throw new IllegalStateException("No se pudo disponer el titulo.");
    }

    static Rectangle contener(BufferedImage imagen, Rectangle marco, boolean icono) {
        double limite = icono ? 0.8 : 1;
        double factor = Math.min(marco.width * limite / imagen.getWidth(),
                marco.height * limite / imagen.getHeight());
        int ancho = Math.max(1, (int) Math.round(imagen.getWidth() * factor));
        int alto = Math.max(1, (int) Math.round(imagen.getHeight() * factor));
        return new Rectangle(marco.x + (marco.width - ancho) / 2,
                marco.y + (marco.height - alto) / 2, ancho, alto);
    }

    static BufferedImage componer(ItemConsumption item, PortadaFicha.Imagen portada) throws IOException {
        BufferedImage imagen = new BufferedImage(LADO, LADO, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = imagen.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            Font orbitron = fuente("Orbitron-Bold.ttf");
            Font mono = fuente("ShareTechMono-Regular.ttf");
            Titulo titulo = titulo(g, orbitron, item.getTitulo());
            Calificacion calificacion = calificacion(item);
            int alto = Math.min(570, 975 - PORTADA_Y - 78 - (int) Math.ceil(titulo.alto()) - 25 - 105);
            fondo(g, orbitron, mono);
            portada(g, portada, alto, calificacion.tier(), orbitron);
            int fin = PORTADA_Y + alto;
            texto(g, "// " + Nombres.singular(item.getTipo()), mono.deriveFont(25f), SECUNDARIO,
                    MARGEN, fin + 47);
            float y = fin + 78;
            g.setColor(TEXTO);
            for (Linea linea : titulo.lineas()) {
                TextLayout layout = linea.layout();
                y += layout.getAscent();
                layout.draw(g, MARGEN + 4, y);
                y += layout.getDescent() + layout.getLeading() + 3;
            }
            calificacion(g, calificacion, orbitron, mono, (int) Math.ceil(y) + 25);
            return imagen;
        } finally {
            g.dispose();
        }
    }

    private static void fondo(Graphics2D g, Font orbitron, Font mono) {
        g.setColor(FONDO);
        g.fillRect(0, 0, LADO, LADO);
        g.setColor(BORDE);
        g.setStroke(new BasicStroke(2));
        g.drawRect(1, 1, LADO - 2, LADO - 2);
        g.drawLine(MARGEN, 93, LADO - MARGEN, 93);
        g.setColor(ACENTO);
        g.fillRect(2, 2, 41, 5);
        g.fillRect(2, 2, 5, 41);
        g.fillRect(LADO - 43, LADO - 7, 41, 5);
        g.fillRect(LADO - 7, LADO - 43, 5, 41);
        texto(g, "THE MAW", orbitron.deriveFont(34f), ACENTO, MARGEN, 72);
        String registro = "// REGISTRO";
        Font etiqueta = mono.deriveFont(26f);
        int ancho = g.getFontMetrics(etiqueta).stringWidth(registro);
        texto(g, registro, etiqueta, SECUNDARIO, LADO - MARGEN - ancho, 68);
        Font pie = mono.deriveFont(20f).deriveFont(Map.of(TextAttribute.TRACKING, 0.15f));
        texto(g, "THE MAW // CONSUMPTION TIER", pie, PIE, MARGEN, 1037);
    }

    private static void portada(Graphics2D g, PortadaFicha.Imagen portada, int alto, Tier tier, Font fuente) {
        g.setColor(OSCURO);
        g.fillRect(MARGEN, PORTADA_Y, ANCHO, alto);
        Rectangle marco = new Rectangle(MARGEN + 2, PORTADA_Y + 2, ANCHO - 4, alto - 4);
        Rectangle destino = contener(portada.contenido(), marco, portada.icono());
        g.drawImage(portada.contenido(), destino.x, destino.y, destino.width, destino.height, null);
        g.setColor(BORDE);
        g.drawRect(MARGEN + 1, PORTADA_Y + 1, ANCHO - 2, alto - 2);
        if (tier != null) {
            int x = LADO - MARGEN - 22 - 145;
            int y = PORTADA_Y + 22;
            Color color = colorTier(tier);
            for (int halo = 18; halo >= 1; halo--) {
                g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 7));
                g.fillRect(x - halo, y - halo, 145 + 2 * halo, 145 + 2 * halo);
            }
            g.setColor(color);
            g.fillRect(x, y, 145, 145);
            Font letra = fuente.deriveFont(84f);
            var medida = new TextLayout(tier.getLetra(), letra, g.getFontRenderContext()).getBounds();
            texto(g, tier.getLetra(), letra, OSCURO, (float) (x + (145 - medida.getWidth()) / 2 - medida.getX()),
                    (float) (y + (145 - medida.getHeight()) / 2 - medida.getY()));
        }
    }

    private static void calificacion(Graphics2D g, Calificacion calificacion, Font orbitron, Font mono, int y) {
        g.setColor(BORDE);
        g.drawLine(MARGEN, y, LADO - MARGEN, y);
        if (calificacion.tier() != null) {
            Font fuente = orbitron.deriveFont(79f);
            texto(g, calificacion.texto(), fuente, NOTA, MARGEN, y + 93);
            int ancho = g.getFontMetrics(fuente).stringWidth(calificacion.texto());
            texto(g, "/ 10", mono.deriveFont(24f), SECUNDARIO, MARGEN + ancho + 20, y + 93);
        } else {
            Font fuente = orbitron.deriveFont(36f);
            int ancho = g.getFontMetrics(fuente).stringWidth(calificacion.texto()) + 52;
            g.setColor(PIE);
            g.setStroke(new BasicStroke(2, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                    10, new float[]{8, 6}, 0));
            g.drawRect(MARGEN, y + 18, ancho, 91);
            texto(g, calificacion.texto(), fuente, SECUNDARIO, MARGEN + 26, y + 76);
        }
    }

    private static void texto(Graphics2D g, String valor, Font fuente, Color color, float x, float y) {
        g.setFont(fuente);
        g.setColor(color);
        g.drawString(valor, x, y);
    }
}