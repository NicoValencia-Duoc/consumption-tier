package consumption.ui;

import consumption.model.Estado;
import consumption.model.ItemConsumption;
import consumption.model.MetasMensuales.Categoria;
import consumption.model.MetasMensuales.Resultado;
import consumption.model.ReglasRuleta;
import consumption.model.ReglasRuleta.Modalidad;
import consumption.model.ReglasRuleta.Sorteo;
import javafx.event.ActionEvent;
import javafx.event.EventHandler;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class DialogoRuleta {
    private final Dialog<ItemConsumption> dialogo = new Dialog<>();
    private final List<ItemConsumption> biblioteca;
    private final Supplier<Resultado> metas;
    private final Consumer<ItemConsumption> empezar;
    private final EnumMap<Categoria, CheckBox> selectores = new EnumMap<>(Categoria.class);
    private final Label contador = etiqueta("ruleta-contador", "subtitulo");
    private final Label prioridad = etiqueta("ruleta-prioridad", "subtitulo");
    private final Label titulo = etiqueta("ruleta-titulo", "ruleta-titulo");
    private final Label estado = etiqueta("ruleta-estado", "subtitulo");
    private final Label aviso = etiqueta("ruleta-aviso", "error-campo");
    private final Button detalle = Terminal.corchetes(new Button("VER DETALLE"));
    private final Button girar;
    private final CarruselRuleta carrusel = new CarruselRuleta();
    private final EventHandler<WindowEvent> cerrarConPropietario = e -> cerrar();
    private ItemConsumption resultado;
    private boolean ocupado;

    static Optional<ItemConsumption> mostrar(List<String> hojas, List<ItemConsumption> biblioteca,
                                             Supplier<Resultado> metas, Consumer<ItemConsumption> empezar) {
        DialogoRuleta ruleta = new DialogoRuleta(hojas, biblioteca, metas, empezar);
        return ruleta.dialogo.showAndWait();
    }

    private DialogoRuleta(List<String> hojas, List<ItemConsumption> biblioteca,
                          Supplier<Resultado> metas, Consumer<ItemConsumption> empezar) {
        this.biblioteca = biblioteca;
        this.metas = metas;
        this.empezar = empezar;
        dialogo.setTitle("THE MAW DECIDE");
        DialogPane panel = dialogo.getDialogPane();
        panel.setId("dialogo-ruleta");
        panel.getStylesheets().setAll(hojas);
        panel.getButtonTypes().setAll(ButtonType.OK, ButtonType.CLOSE);
        panel.setPrefWidth(600);
        panel.setContent(contenido());
        Terminal.dialogo(dialogo, "THE MAW DECIDE", "boton-accion", "GIRAR");
        girar = (Button) panel.lookupButton(ButtonType.OK);
        girar.setId("ruleta-girar");
        girar.addEventFilter(ActionEvent.ACTION, e -> {
            e.consume();
            girar();
        });
        dialogo.setResultConverter(tipo -> null);
        detalle.setOnAction(e -> abrirDetalle());
        dialogo.setOnShown(e -> {
            Terminal.fondoTematico(dialogo);
            if (dialogo.getOwner() != null) {
                dialogo.getOwner().addEventHandler(WindowEvent.WINDOW_HIDING, cerrarConPropietario);
            }
        });
        dialogo.setOnHiding(e -> cancelar());
        dialogo.setOnHidden(e -> {
            Window propietario = dialogo.getOwner();
            if (propietario != null) {
                propietario.removeEventHandler(WindowEvent.WINDOW_HIDING, cerrarConPropietario);
            }
        });
        Terminal.fondoTematico(dialogo);
        limpiarResultado();
        actualizar();
    }

    private VBox contenido() {
        GridPane tipos = new GridPane();
        tipos.setHgap(12);
        tipos.setVgap(8);
        for (int i = 0; i < 2; i++) {
            ColumnConstraints columna = new ColumnConstraints();
            columna.setPercentWidth(50);
            columna.setHgrow(Priority.ALWAYS);
            tipos.getColumnConstraints().add(columna);
        }
        for (Categoria categoria : Categoria.values()) {
            CheckBox selector = new CheckBox(categoria == Categoria.PELICULAS ? "PELÍCULAS" : categoria.name());
            selector.setId("ruleta-tipo-" + categoria.ordinal());
            selector.getStyleClass().add("etiqueta-form");
            selector.setSelected(true);
            selector.selectedProperty().addListener((obs, antes, ahora) -> {
                limpiarResultado();
                actualizar();
            });
            selectores.put(categoria, selector);
            tipos.add(selector, categoria.ordinal() % 2, categoria.ordinal() / 2);
        }
        detalle.setId("ruleta-detalle");
        detalle.getStyleClass().addAll("pestana", "a2-button");
        StackPane zona = new StackPane(titulo, carrusel);
        zona.setMinHeight(96);
        VBox terminal = new VBox(6, zona, estado, detalle);
        terminal.setAlignment(Pos.CENTER);
        terminal.getStyleClass().add("ruleta-terminal");
        terminal.setMinHeight(136);
        titulo.setMinWidth(0);
        titulo.setMaxWidth(Double.MAX_VALUE);
        titulo.setAlignment(Pos.CENTER);
        titulo.setWrapText(true);
        titulo.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        estado.setAlignment(Pos.CENTER);
        aviso.setWrapText(true);
        return new VBox(10, tipos, contador, prioridad, terminal, aviso);
    }

    private static Label etiqueta(String id, String clase) {
        Label etiqueta = new Label();
        etiqueta.setId(id);
        etiqueta.getStyleClass().add(clase);
        return etiqueta;
    }

    private Set<Categoria> tipos() {
        Set<Categoria> marcados = EnumSet.noneOf(Categoria.class);
        selectores.forEach((tipo, selector) -> {
            if (selector.isSelected()) marcados.add(tipo);
        });
        return marcados;
    }

    private Sorteo actualizar() {
        Set<Categoria> marcados = tipos();
        Sorteo sorteo = ReglasRuleta.preparar(biblioteca, marcados, metas.get());
        contador.setText("PENDIENTES ELEGIBLES: " + (sorteo.modalidad() == Modalidad.BLOQUEADA
                ? "—" : sorteo.candidatos().size()));
        boolean ponderada = sorteo.candidatos().stream().anyMatch(c -> c.peso() == 2);
        prioridad.setText(switch (sorteo.modalidad()) {
            case BLOQUEADA -> "BIBLIOTECA NO DISPONIBLE. GIRO BLOQUEADO.";
            case SIN_PRIORIDAD -> "METAS NO DISPONIBLES. SELECCIÓN SIN PRIORIDAD.";
            case PONDERADA -> ponderada ? "PRIORIDAD: METAS MENSUALES" : "SELECCIÓN SIN PRIORIDAD";
        });
        girar.setDisable(ocupado || marcados.isEmpty() || sorteo.modalidad() == Modalidad.BLOQUEADA);
        return sorteo;
    }

    private void girar() {
        if (ocupado || tipos().isEmpty()) return;
        limpiarResultado();
        Sorteo sorteo = actualizar();
        if (sorteo.modalidad() == Modalidad.BLOQUEADA) return;
        var elegido = sorteo.elegir(ThreadLocalRandom.current()::nextLong);
        if (elegido.isEmpty()) {
            aviso.setText("THE MAW NO ENCUENTRA NADA QUE DEVORAR.");
            return;
        }
        ocupado = true;
        girar.setDisable(true);
        selectores.values().forEach(s -> s.setDisable(true));
        ItemConsumption ganador = elegido.orElseThrow();
        if (Efectos.accionesPermitidas()) {
            titulo.setVisible(false);
            titulo.setManaged(false);
            estado.setText("GIRANDO...");
            carrusel.iniciar(sorteo.candidatos(), ganador, () -> finalizar(ganador));
        } else {
            finalizar(ganador);
        }
    }

    private void finalizar(ItemConsumption elegido) {
        if (!ocupado || !dialogo.isShowing()) return;
        limpiarResultado();
        try {
            confirmar(elegido);
        } finally {
            ocupado = false;
            selectores.values().forEach(s -> s.setDisable(false));
            actualizar();
        }
    }

    private void confirmar(ItemConsumption elegido) {
        if (!ReglasRuleta.sigueElegible(elegido, biblioteca, tipos(), metas.get())) {
            aviso.setText("EL PENDIENTE YA NO ESTÁ DISPONIBLE.");
            return;
        }
        try {
            empezar.accept(elegido);
        } catch (RuntimeException ex) {
            aviso.setText("NO SE PUDO INICIAR EL PENDIENTE // " + ex.getMessage());
            return;
        }
        resultado = elegido;
        titulo.setText(elegido.getTitulo());
        titulo.setTooltip(new Tooltip(elegido.getTitulo()));
        estado.setText(elegido.getTipo() + " // EN PROGRESO");
        detalle.setVisible(true);
    }

    private void abrirDetalle() {
        if (ocupado || resultado == null) return;
        if (ReglasRuleta.preparar(List.of(), tipos(), metas.get()).modalidad() == Modalidad.BLOQUEADA
                || resultado.getEstado() != Estado.EN_PROGRESO
                || biblioteca.stream().noneMatch(item -> item == resultado)) {
            limpiarResultado();
            aviso.setText("EL PENDIENTE YA NO ESTÁ DISPONIBLE.");
            actualizar();
            return;
        }
        dialogo.setResult(resultado);
        dialogo.close();
    }

    private void cerrar() {
        cancelar();
        dialogo.close();
    }

    private void cancelar() {
        carrusel.detener();
        ocupado = false;
    }

    private void limpiarResultado() {
        resultado = null;
        titulo.setManaged(true);
        titulo.setVisible(true);
        titulo.setText("THE MAW ESPERA...");
        titulo.setTooltip(null);
        estado.setText("");
        aviso.setText("");
        detalle.setVisible(false);
    }
}