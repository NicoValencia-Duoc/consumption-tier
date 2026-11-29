package consumption.ui;

import consumption.model.MetasMensuales;
import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

final class DialogoMetas {
    private DialogoMetas() {}

    static void mostrar(List<String> hojas, MetasMensuales.Resultado resultado,
                        Supplier<LocalDate> fecha, BiConsumer<YearMonth, MetasMensuales.Cantidades> guardar) {
        if (!resultado.disponible()) {
            Avisos.mostrar(hojas, Alert.AlertType.ERROR, "METAS NO DISPONIBLES // " + resultado.motivo());
            return;
        }
        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle("METAS MENSUALES");
        DialogPane panel = d.getDialogPane();
        panel.setId("dialogo-metas");
        panel.getStylesheets().setAll(hojas);
        panel.getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        YearMonth mes = resultado.mes();
        Label fechaLabel = new Label("// " + mes.format(DateTimeFormatter.ofPattern("MMMM uuuu", Locale.forLanguageTag("es"))).toUpperCase(Locale.ROOT));
        fechaLabel.getStyleClass().add("subtitulo");
        GridPane campos = new GridPane();
        campos.setHgap(8);
        campos.setVgap(8);
        ColumnConstraints izq = new ColumnConstraints();
        izq.setHgrow(Priority.ALWAYS);
        campos.getColumnConstraints().add(izq);
        TextField[] entradas = new TextField[4];
        Label error = new Label();
        error.getStyleClass().add("error-campo");
        error.setId("metas-error");
        error.setWrapText(true);
        error.setMaxWidth(490);
        error.setManaged(false);
        error.setVisible(false);
        for (var a : resultado.avances()) {
            int i = a.categoria().ordinal();
            Label nombre = new Label(a.categoria() == MetasMensuales.Categoria.PELICULAS ? "PELÍCULAS" : a.categoria().name());
            nombre.getStyleClass().add("etiqueta-form");
            TextField entrada = new TextField(Integer.toString(a.meta()));
            entrada.setId("meta-" + i);
            entrada.setAccessibleText(nombre.getText());
            nombre.setLabelFor(entrada);
            entrada.setPrefColumnCount(5);
            entrada.setAlignment(Pos.CENTER);
            entradas[i] = entrada;
            Button menos = boton("−", "meta-menos-" + i), mas = boton("+", "meta-mas-" + i);
            menos.setAccessibleText("Disminuir " + nombre.getText());
            mas.setAccessibleText("Aumentar " + nombre.getText());
            menos.setOnAction(e -> ajustar(entrada, -1));
            mas.setOnAction(e -> ajustar(entrada, 1));
            campos.addRow(i, nombre, menos, entrada, mas);
        }
        Label nota = new Label("0 = SIN META · MÁXIMO 99 POR CATEGORÍA");
        nota.getStyleClass().add("subtitulo");
        panel.setContent(new VBox(12, fechaLabel, campos, nota, error));
        Terminal.dialogo(d, "METAS MENSUALES", "boton-accion", "GUARDAR");
        Button aceptar = (Button) panel.lookupButton(ButtonType.OK);
        aceptar.addEventFilter(ActionEvent.ACTION, e -> {
            if (!YearMonth.from(fecha.get()).equals(mes)) {
                fallo(error, "EL MES CAMBIÓ. Cancela y vuelve a abrir METAS MES.");
                e.consume();
                return;
            }
            int[] cantidades = new int[4];
            for (int i = 0; i < entradas.length; i++) {
                try {
                    cantidades[i] = cantidad(entradas[i].getText());
                }
                catch (IllegalArgumentException ex) {
                    fallo(error, entradas[i].getAccessibleText() + ": introduce un entero entre 0 y 99.");
                    entradas[i].requestFocus();
                    e.consume();
                    return;
                }
            }
            try {
                guardar.accept(mes, new MetasMensuales.Cantidades(cantidades[0], cantidades[1], cantidades[2], cantidades[3]));
            } catch (RuntimeException ex) {
                fallo(error, "NO SE GUARDARON LAS METAS // " + ex.getMessage());
                e.consume();
            }
        });
        for (TextField entrada : entradas) entrada.setOnAction(e -> aceptar.fire());
        d.setOnShown(e -> {
            Terminal.fondoTematico(d);
            entradas[0].requestFocus();
        });
        Terminal.fondoTematico(d);
        d.showAndWait();
    }

    private static Button boton(String texto, String id) {
        Button b = Terminal.corchetes(new Button(texto));
        b.setId(id);
        b.getStyleClass().addAll("pestana", "a2-button");
        return b;
    }

    static int cantidad(String texto) {
        if (texto == null || !texto.matches("[0-9]{1,2}")) throw new IllegalArgumentException("Meta inválida");
        return Integer.parseInt(texto);
    }

    private static void ajustar(TextField entrada, int delta) {
        try {
            entrada.setText(Integer.toString(Math.max(0, Math.min(99, cantidad(entrada.getText()) + delta))));
        }
        catch (IllegalArgumentException ex) {
            entrada.requestFocus();
        }
    }

    private static void fallo(Label error, String texto) {
        error.setText(texto);
        error.setManaged(true);
        error.setVisible(true);
        if (error.getScene() != null && error.getScene().getWindow() instanceof javafx.stage.Stage stage) stage.sizeToScene();
    }
}