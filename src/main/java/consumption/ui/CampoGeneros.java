package consumption.ui;

import consumption.data.RegistroErrores;
import consumption.data.RepositorioJson;
import consumption.model.AmbitoGenero;
import consumption.model.BibliotecaGeneros;
import consumption.model.ItemConsumption;
import consumption.model.NombreGenero;
import consumption.model.ReferenciaGenero;
import consumption.model.TagGenero;

import javafx.beans.binding.Bindings;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.UUID;

final class CampoGeneros extends VBox {
    private final RepositorioJson repositorio;
    private final List<ItemConsumption> items;
    private final AmbitoGenero ambito;
    private final Runnable alCambiar;
    private final Runnable alCambiarBiblioteca;
    private final LinkedHashMap<UUID, ReferenciaGenero> seleccion = new LinkedHashMap<>();
    private final FlowPane chips = new FlowPane(5, 5);
    private final TextField entrada = new TextField();
    private final VBox lista = new VBox(4);
    private final Label mensaje = new Label();
    private boolean mostrarSinUso;
    private UUID confirmar;
    private List<ReferenciaGenero> chipsActuales = List.of();
    private record EstadoFila(TagGenero tag, BibliotecaGeneros.Uso uso, boolean filtrando, boolean confirmar) {}
    private Map<EstadoFila, VBox> filasActuales = Map.of();
    private Button plegarActual;

    CampoGeneros(RepositorioJson repositorio, List<ItemConsumption> items, AmbitoGenero ambito,
                 List<ReferenciaGenero> iniciales, Runnable alCambiar, Runnable alCambiarBiblioteca) {
        super(6);
        this.repositorio = repositorio;
        this.items = items;
        this.ambito = ambito;
        this.alCambiar = alCambiar;
        this.alCambiarBiblioteca = alCambiarBiblioteca;
        setMinWidth(0);
        setMaxWidth(Double.MAX_VALUE);
        getStyleClass().add("campo-generos");
        chips.setMinWidth(0);
        chips.managedProperty().bind(Bindings.isNotEmpty(chips.getChildren()));
        chips.visibleProperty().bind(chips.managedProperty());
        entrada.setPromptText("ESCRIBIR GENERO...");
        entrada.setMinWidth(0);
        entrada.textProperty().addListener((observable, anterior, actual) -> {
            confirmar = null;
            refrescar();
        });
        entrada.addEventFilter(KeyEvent.KEY_PRESSED, ev -> {
            if (ev.getCode() == KeyCode.ENTER || (ev.getCode() == KeyCode.TAB && !ev.isShiftDown()
                    && !entrada.getText().isBlank() && !coincidencias().isEmpty())) {
                ev.consume();
                agregarEntrada(ev.getCode() == KeyCode.ENTER);
            }
        });
        Label titulo = new Label("TAGS EN " + ambito.etiqueta() + ":");
        titulo.getStyleClass().add("subtitulo");
        titulo.setWrapText(true);
        ScrollPane scroll = new ScrollPane(lista);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.prefViewportHeightProperty().bind(Bindings.createDoubleBinding(
                () -> Math.min(140, lista.prefHeight(lista.getWidth() > 0 ? lista.getWidth() : -1)),
                lista.widthProperty(), lista.layoutBoundsProperty(), lista.getChildren()));
        scroll.setMinHeight(0);
        scroll.setMaxHeight(USE_PREF_SIZE);
        scroll.managedProperty().bind(Bindings.isNotEmpty(lista.getChildren()));
        scroll.visibleProperty().bind(scroll.managedProperty());
        scroll.setMinWidth(0);
        mensaje.getStyleClass().add("mensaje-error");
        mensaje.setWrapText(true);
        mensaje.managedProperty().bind(mensaje.textProperty().isNotEmpty());
        mensaje.visibleProperty().bind(mensaje.managedProperty());
        VBox campo = new VBox(4, chips, entrada);
        campo.getStyleClass().add("generos-chips");
        campo.setMinWidth(0);
        getChildren().addAll(campo, titulo, scroll, mensaje);
        cargar(iniciales);
    }

    List<ReferenciaGenero> referencias() {
        return seleccion.values().stream().filter(r -> repositorio.bibliotecaGeneros().buscar(r.id())
                .filter(t -> t.activo() && t.ambito() == ambito && t.nombre().equals(r.nombre())).isPresent()).toList();
    }

    void cargar(List<ReferenciaGenero> refs) {
        repositorio.bibliotecaGeneros().resolver(ambito, refs);
        seleccion.clear();
        refs.forEach(r -> seleccion.put(r.id(), r));
        refrescar();
    }

    private List<TagGenero> coincidencias() {
        String clave = NombreGenero.clave(entrada.getText());
        return repositorio.bibliotecaGeneros().activos(ambito).stream()
                .filter(t -> clave.isEmpty() || t.clave().contains(clave))
                .sorted(Comparator.comparing((TagGenero t) -> !t.clave().equals(clave))
                        .thenComparing(t -> !t.clave().startsWith(clave)).thenComparing(TagGenero::clave)).toList();
    }

    private void agregarEntrada(boolean permitirCrear) {
        String texto = entrada.getText().strip();
        String clave = NombreGenero.clave(texto);
        if (clave.isEmpty()) return;
        boolean operacion = false;
        boolean publicado = false;
        try {
            var existentes = coincidencias();
            TagGenero tag;
            if (!existentes.isEmpty()
                    && (!permitirCrear
                    || existentes.getFirst().clave().equals(clave)))
                tag = existentes.getFirst();
            else if (permitirCrear) {
                operacion = true;
                tag = repositorio.altaGenero(ambito, texto, items);
                publicado = true;
                notificarBiblioteca();
            }
            else return;
            agregar(tag);
        } catch (RuntimeException ex) {
            if (publicado) RegistroErrores.notificar(RegistroErrores.Codigo.PRESENTACION_POSTCOMMIT, ex);
            else if (operacion && !(ex instanceof IllegalArgumentException)) RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_GENEROS, ex);
            mensaje.setText("!! " + ex.getMessage());
        }
    }

    private void agregar(TagGenero tag) {
        boolean nuevo = seleccion.putIfAbsent(tag.id(), ReferenciaGenero.de(tag)) == null;
        entrada.clear();
        mensaje.setText("");
        confirmar = null;
        refrescar();
        if (nuevo) alCambiar.run();
        entrada.requestFocus();
    }

    private void notificarBiblioteca() {
        try {
            alCambiarBiblioteca.run();
        }
        catch (RuntimeException ex) {
            RegistroErrores.notificar(RegistroErrores.Codigo.PRESENTACION_POSTCOMMIT, ex);
        }
    }

    private Button boton(String texto, boolean peligro) {
        Button b = Terminal.corchetes(new Button(texto));
        b.getStyleClass().addAll("pestana", "a2-button", "genero-boton");
        if (peligro) b.getStyleClass().add("boton-peligro");
        b.setDefaultButton(false);
        b.setCancelButton(false);
        return b;
    }

    private void refrescar() {
        var referencias = referencias();
        if (!chipsActuales.equals(referencias)) {
            chips.getChildren().clear();
            for (var ref : referencias) {
                Label nombre = new Label(NombreGenero.mostrar(ref.nombre()));
                nombre.setWrapText(true);
                nombre.setMinWidth(0);
                nombre.maxWidthProperty().bind(Bindings.max(widthProperty().subtract(90), 40));
                Button quitar = boton("X", false);
                quitar.setAccessibleText("QUITAR " + NombreGenero.mostrar(ref.nombre()) + " DE ESTE ITEM");
                quitar.getStyleClass().add("genero-seleccionado");
                quitar.setOnAction(e -> {
                    seleccion.remove(ref.id());
                    confirmar = null;
                    refrescar();
                    alCambiar.run();
                });
                HBox chip = new HBox(4, nombre, quitar);
                chip.setAlignment(Pos.CENTER_LEFT);
                chip.getStyleClass().add("genero-chip");
                chips.getChildren().add(chip);
            }
            chipsActuales = referencias;
        }
        List<Node> nodos = new ArrayList<>();
        Map<EstadoFila, VBox> nuevas = new HashMap<>();
        List<TagGenero> sinUso = new ArrayList<>();
        var biblioteca = repositorio.bibliotecaGeneros();
        var usos = biblioteca.usos(ambito, items);
        var cero = new BibliotecaGeneros.Uso(0, 0, 0);
        for (var tag : coincidencias()) {
            var uso = usos.getOrDefault(tag.id(), cero);
            if (uso.total() == 0) sinUso.add(tag);
            else nodos.add(filaActual(tag, uso, nuevas));
        }
        if (!sinUso.isEmpty()) {
            boolean filtrando = !entrada.getText().isBlank();
            String texto = "TAGS SIN USO (" + sinUso.size() + ") " + (mostrarSinUso || filtrando ? "-" : "+");
            if (plegarActual == null) {
                plegarActual = boton(texto, false);
                plegarActual.setMaxWidth(Double.MAX_VALUE);
                plegarActual.setOnAction(e -> {
                    mostrarSinUso = !mostrarSinUso;
                    refrescar();
                });
            } else if (!plegarActual.getText().equals("[ " + texto + " ]")) plegarActual.setText(texto);
            nodos.add(plegarActual);
            if (mostrarSinUso || filtrando) for (var tag : sinUso) nodos.add(filaActual(tag, cero, nuevas));
        } else plegarActual = null;
        if (!lista.getChildren().equals(nodos)) lista.getChildren().setAll(nodos);
        filasActuales = nuevas;
    }

    private VBox filaActual(TagGenero tag, BibliotecaGeneros.Uso uso, Map<EstadoFila, VBox> nuevas) {
        var estado = new EstadoFila(tag, uso, !entrada.getText().isBlank(), tag.id().equals(confirmar));
        VBox actual = filasActuales.get(estado);
        if (actual == null) actual = fila(tag, uso);
        nuevas.put(estado, actual);
        return actual;
    }

    private VBox fila(TagGenero tag, BibliotecaGeneros.Uso uso) {
        Button agregar = boton(tag.etiqueta(), false);
        agregar.setWrapText(true);
        agregar.setMinWidth(0);
        agregar.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(agregar, Priority.ALWAYS);
        if (!entrada.getText().isBlank()) agregar.getStyleClass().add("genero-coincidente");
        agregar.setOnAction(e -> agregar(tag));
        Label cantidad = new Label(Integer.toString(uso.total()));
        cantidad.getStyleClass().add("subtitulo");
        Button borrar = boton("X", true);
        borrar.setAccessibleText("BORRAR " + tag.etiqueta() + " DE LA BIBLIOTECA");
        borrar.setOnAction(e -> {
            confirmar = tag.id();
            refrescar();
        });
        HBox linea = new HBox(5, agregar, cantidad, borrar);
        linea.setAlignment(Pos.CENTER_LEFT);
        VBox fila = new VBox(4, linea);
        fila.setMinWidth(0);
        if (tag.id().equals(confirmar)) {
            String desglose = ambito == AmbitoGenero.AUDIOVISUAL ? " · " + uso.peliculas() + " PELICULAS · " + uso.series() + " SERIES" : "";
            Label pregunta = new Label("BORRAR «" + tag.etiqueta() + "» DE " + uso.total() + " ITEMS?" + desglose
                    + "\nINMEDIATO. CANCELAR EL FORMULARIO NO LO REVIERTE.");
            pregunta.setWrapText(true);
            pregunta.getStyleClass().add("genero-alerta");
            Button si = boton("SI", true);
            Button no = boton("NO", false);
            si.setOnAction(e -> {
                boolean publicado = false;
                try {
                    if (!repositorio.bibliotecaGeneros().uso(ambito, tag.id(), items).equals(uso)) {
                        refrescar();
                        return;
                    }
                    repositorio.bajaGenero(ambito, tag.id(), items);
                    publicado = true;
                    seleccion.remove(tag.id());
                    confirmar = null;
                    mensaje.setText("");
                    refrescar();
                    alCambiar.run();
                    notificarBiblioteca();
                } catch (RuntimeException ex) {
                    if (publicado) RegistroErrores.notificar(RegistroErrores.Codigo.PRESENTACION_POSTCOMMIT, ex);
                    else if (!(ex instanceof IllegalArgumentException)) RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_GENEROS, ex);
                    mensaje.setText("!! " + ex.getMessage());
                }
            });
            no.setOnAction(e -> {
                confirmar = null;
                refrescar();
            });
            fila.getChildren().addAll(pregunta, new HBox(5, si, no));
        }
        return fila;
    }
}