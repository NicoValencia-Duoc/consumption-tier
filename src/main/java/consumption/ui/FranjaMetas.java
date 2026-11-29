package consumption.ui;

import consumption.model.MetasMensuales;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

final class FranjaMetas extends HBox {
    private final Label mes = etiqueta("");
    private final GridPane grilla = new GridPane();
    private final VBox[] bloques = new VBox[4];
    private final Label[] valores = new Label[4];
    private final HBox[] barras = new HBox[4];
    private MetasMensuales.Resultado resultado;
    private int columnas = 4;

    FranjaMetas() {
        super(10);
        setId("metas-franja");
        setAlignment(Pos.CENTER_LEFT);
        setPadding(new Insets(3, 8, 3, 8));
        setStyle("-fx-border-color: -c-ln; -fx-border-width: 1; -fx-background-color: -c-pn;");
        VBox titulo = new VBox(etiqueta("METAS"), mes);
        titulo.setMinWidth(Region.USE_PREF_SIZE);
        grilla.setHgap(12);
        grilla.setVgap(4);
        HBox.setHgrow(grilla, Priority.ALWAYS);
        grilla.setMinWidth(0);
        for (var c : MetasMensuales.Categoria.values()) {
            int i = c.ordinal();
            Label nombre = etiqueta(c == MetasMensuales.Categoria.PELICULAS ? "PELÍCULAS" : c.name());
            valores[i] = etiqueta("");
            Region separador = new Region();
            HBox.setHgrow(separador, Priority.ALWAYS);
            HBox cabecera = new HBox(4, nombre, separador, valores[i]);
            cabecera.setAlignment(Pos.CENTER_LEFT);
            barras[i] = new HBox(2);
            barras[i].setMinWidth(0);
            bloques[i] = new VBox(1, cabecera, barras[i]);
            bloques[i].setId("metas-" + c.name().toLowerCase(Locale.ROOT));
            bloques[i].setMinWidth(0);
        }
        distribuir(4);
        getChildren().addAll(titulo, grilla);
        grilla.widthProperty().addListener((o, a, b) -> adaptar());
        setVisible(false);
        setManaged(false);
    }

    private static Label etiqueta(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("subtitulo");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    private void distribuir(int n) {
        columnas = n;
        grilla.getChildren().clear();
        grilla.getColumnConstraints().clear();
        for (int i = 0; i < n; i++) {
            ColumnConstraints c = new ColumnConstraints();
            c.setPercentWidth(100.0 / n);
            c.setHgrow(Priority.ALWAYS);
            grilla.getColumnConstraints().add(c);
        }
        for (int i = 0; i < bloques.length; i++) grilla.add(bloques[i], i % n, i / n);
    }

    private void adaptar() {
        if (resultado == null || !resultado.visible()) return;
        double ancho = grilla.getWidth();
        double minimo = 0;
        for (VBox bloque : bloques) minimo = Math.max(minimo, bloque.getChildren().getFirst().prefWidth(-1));
        int n = ancho > 0 && ancho < 4 * minimo + 36 ? 2 : 4;
        if (n != columnas) distribuir(n);
        double anchoPreferido20 = 20 * 4 + 19 * 2;
        int segmentos = (ancho - (n - 1) * 12) / n >= anchoPreferido20 ? 20 : 10;
        for (var a : resultado.avances()) dibujar(a, segmentos);
    }

    private void dibujar(MetasMensuales.Avance a, int segmentos) {
        HBox barra = barras[a.categoria().ordinal()];
        barra.getChildren().clear();
        int llenos = a.meta() == 0 ? 0 : (int) Math.floor(segmentos * Math.min(1.0, (double) a.avance() / a.meta()));
        for (int j = 0; j < segmentos; j++) {
            Region r = new Region();
            r.getStyleClass().add("led-seg");
            if (j < llenos) r.setStyle("-fx-background-color: -c-acento;");
            r.setMinSize(0, 8);
            r.setPrefSize(4, 8);
            r.setMaxSize(Double.MAX_VALUE, 8);
            HBox.setHgrow(r, Priority.ALWAYS);
            barra.getChildren().add(r);
        }
    }

    MetasMensuales.Resultado resultado() { return resultado; }

    void actualizar(MetasMensuales.Resultado nuevo) {
        if (nuevo.equals(resultado)) return;
        resultado = nuevo;
        setVisible(nuevo.visible());
        setManaged(nuevo.visible());
        if (!nuevo.visible()) return;
        mes.setText(nuevo.mes().format(DateTimeFormatter.ofPattern("MMM uuuu", Locale.forLanguageTag("es"))).toUpperCase(Locale.ROOT));
        for (var a : nuevo.avances()) {
            int i = a.categoria().ordinal();
            String texto = a.meta() == 0 ? "—" : a.avance() + "/" + a.meta();
            if (a.estado() == MetasMensuales.EstadoMeta.CUMPLIDA) texto += " ✓";
            if (a.estado() == MetasMensuales.EstadoMeta.SUPERADA) texto += " ↑";
            valores[i].setText(texto);
            bloques[i].setOpacity(a.meta() == 0 ? .5 : 1);
            bloques[i].setAccessibleText(a.categoria() + " " + texto + " " + a.estado());
        }
        adaptar();
    }
}