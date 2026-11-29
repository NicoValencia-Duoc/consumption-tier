package consumption.ui;

import consumption.model.ItemConsumption;
import consumption.model.Transicion;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableSet;
import javafx.collections.SetChangeListener;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

final class SeleccionTabla<T extends ItemConsumption> {
    private final TableView<T> tabla;
    private final FilteredList<T> filtrada;
    private final Runnable alFiltrar;
    private final ObservableSet<T> marcados = FXCollections.observableSet(new HashSet<T>());
    private final StackPane zonaAcciones;
    private final HBox acciones;
    private final HBox barraSeleccion;
    private final Label contador = new Label();
    private final Button botonTodo = new Button();
    { botonTodo.getStyleClass().add("a2-button"); }
    private final Button editar = new Button("EDITAR");
    { editar.getStyleClass().add("a2-button"); }
    private final Button favorito = new Button("★ FAVORITO");
    { favorito.getStyleClass().add("a2-button"); }
    private final Button detalle = new Button("DETALLE");
    { detalle.getStyleClass().add("a2-button"); }
    private final Button eliminar = new Button();
    { eliminar.getStyleClass().add("a2-button"); }
    private final Button empezar = new Button(Transicion.EMPEZAR.getEtiqueta());
    { empezar.getStyleClass().add("a2-button"); }
    private final Button terminar = new Button(Transicion.TERMINAR.getEtiqueta());
    { terminar.getStyleClass().add("a2-button"); }
    private final Button abandonar = new Button(Transicion.ABANDONAR.getEtiqueta());
    { abandonar.getStyleClass().add("a2-button"); }

    private ContextMenu menuAbierto;

    private Consumer<T> alEditar = t -> {};
    private Consumer<List<T>> alEliminar = lote -> {};
    private BiConsumer<T, Transicion> alCambiarEstado = (t, transicion) -> {};
    private Consumer<T> alVerDetalle = t -> {
    };
    private Consumer<T> alFavorito = t -> {
    };
    private Consumer<List<T>> alFavoritosEnLote;

    SeleccionTabla(TableView<T> tabla, FilteredList<T> filtrada, HBox acciones, Runnable alFiltrar) {
        this.tabla = tabla;
        this.filtrada = filtrada;
        this.acciones = acciones;
        this.alFiltrar = alFiltrar;
        Button cerrar = new Button("✕");
        cerrar.getStyleClass().add("a2-exento");
        cerrar.getStyleClass().addAll("pestana", "cerrar-plano");
        cerrar.setOnAction(e -> marcados.clear());
        contador.getStyleClass().add("contador-seleccion");

        botonTodo.getStyleClass().add("pestana");
        botonTodo.setOnAction(e -> alternarTodo());
        editar.getStyleClass().add("pestana");
        editar.setOnAction(e -> alEditar.accept(unico()));
        favorito.getStyleClass().add("pestana");
        favorito.setOnAction(e -> favoritoEnLote());
        detalle.getStyleClass().add("pestana");
        detalle.setOnAction(e -> alVerDetalle.accept(unico()));
        eliminar.getStyleClass().addAll("pestana", "boton-peligro");
        eliminar.setOnAction(e -> alEliminar.accept(new ArrayList<>(marcados)));

        empezar.getStyleClass().add("pestana");
        empezar.setOnAction(e -> alCambiarEstado.accept(unico(), Transicion.EMPEZAR));
        terminar.getStyleClass().addAll("pestana", "boton-accion");
        terminar.setOnAction(e -> alCambiarEstado.accept(unico(), Transicion.TERMINAR));
        abandonar.getStyleClass().add("pestana");
        abandonar.setOnAction(e -> alCambiarEstado.accept(unico(), Transicion.ABANDONAR));

        for (Button b : new Button[] {botonTodo, editar, empezar, terminar, abandonar, favorito, detalle, eliminar}) {
            Terminal.corchetes(b);
        }

        barraSeleccion = new HBox(8, cerrar, contador,
                botonTodo, editar, empezar, terminar, abandonar, favorito, detalle, eliminar);
        barraSeleccion.getStyleClass().add("barra-seleccion");

        barraSeleccion.setPadding(new javafx.geometry.Insets(0, 0, 0, 10));
        barraSeleccion.setAlignment(Pos.CENTER_LEFT);
        barraSeleccion.setMinWidth(Region.USE_PREF_SIZE);
        for (Button b : new Button[] {cerrar, botonTodo, editar, empezar, terminar,
                abandonar, favorito, detalle, eliminar}) {
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        Region separadorBarra = new Region();
        separadorBarra.setMinHeight(16);
        separadorBarra.setPrefHeight(16);
        separadorBarra.setMaxHeight(16);
        VBox contenidoSeleccion = new VBox(0, barraSeleccion, separadorBarra);
        contenidoSeleccion.setMinWidth(Region.USE_PREF_SIZE);
        ScrollPane desplazamientoSeleccion = new ScrollPane(contenidoSeleccion);
        desplazamientoSeleccion.setFitToHeight(false);
        desplazamientoSeleccion.setFitToWidth(false);
        desplazamientoSeleccion.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        desplazamientoSeleccion.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        desplazamientoSeleccion.setPannable(true);
        desplazamientoSeleccion.setMinWidth(0);
        desplazamientoSeleccion.setMaxWidth(Double.MAX_VALUE);
        desplazamientoSeleccion.setVisible(false);

        desplazamientoSeleccion.setPrefHeight(62);
        desplazamientoSeleccion.setMinHeight(62);
        desplazamientoSeleccion.setMaxHeight(62);
        zonaAcciones = new StackPane(acciones, desplazamientoSeleccion);
        zonaAcciones.setAlignment(Pos.TOP_LEFT);
        zonaAcciones.setMinHeight(62);
        zonaAcciones.setPrefHeight(62);
        zonaAcciones.setMaxHeight(62);
        StackPane.setAlignment(acciones, Pos.TOP_LEFT);
        StackPane.setAlignment(desplazamientoSeleccion, Pos.TOP_LEFT);
        barraSeleccion.visibleProperty().addListener((obs, antes, activo) ->
                desplazamientoSeleccion.setVisible(activo));

    }

    StackPane zonaAcciones() {
        return zonaAcciones;
    }

    void instalar(Node pagina) {
        tabla.getSelectionModel().selectedItemProperty().addListener((obs, antes, ahora) -> {
            if (ahora != null) Platform.runLater(() -> tabla.getSelectionModel().clearSelection());
        });
        marcados.addListener((SetChangeListener<T>) cambio -> actualizarSeleccion());
        pagina.addEventFilter(KeyEvent.KEY_PRESSED, ev -> {
            if (ev.getCode() == KeyCode.ESCAPE && !marcados.isEmpty()) {
                marcados.clear();
                ev.consume();
            }
        });

    }

    void restringirAVisibles() {
        marcados.retainAll(new HashSet<>(filtrada));
    }

    void escuchar(SetChangeListener<T> escucha) {
        marcados.addListener(escucha);
    }

    boolean hayMarcados() {
        return !marcados.isEmpty();
    }

    boolean estaMarcado(T item) {
        return marcados.contains(item);
    }

    void clic(T item, int cantidad) {
        alternar(item);
        if (cantidad == 2) {
            alternar(item);
            alVerDetalle.accept(item);
        }
    }

    void alternar(T item) {
        if (!marcados.remove(item)) marcados.add(item);
    }

    private void alternarTodo() {
        if (marcados.containsAll(filtrada)) marcados.clear();
        else marcados.addAll(filtrada);
    }

    void abrirMenu(T item, TableRow<T> fila, double x, double y) {
        if (menuAbierto != null) menuAbierto.hide();
        List<T> objetivo = marcados.contains(item) ? new ArrayList<>(marcados) : List.of(item);
        menuAbierto = new MenuAcciones<>(objetivo, alEditar, this::favoritoEn, alCambiarEstado, alEliminar);
        menuAbierto.show(fila, x, y);
    }

    private T unico() {
        return marcados.size() == 1 ? marcados.iterator().next() : null;
    }

    private void favoritoEnLote() {
        favoritoEn(new ArrayList<>(marcados));
    }

    private void favoritoEn(List<T> lista) {
        boolean todas = lista.stream().allMatch(ItemConsumption::isFavorito);
        List<T> cambiar = lista.stream()
                .filter(i -> ReglasTabla.debeAlternarFavorito(i.isFavorito(), todas))
                .toList();
        if (alFavoritosEnLote != null) {
            if (!cambiar.isEmpty()) alFavoritosEnLote.accept(cambiar);
        } else {
            for (T i : cambiar) alFavorito.accept(i);
        }
        tabla.refresh();
        alFiltrar.run();
    }

    void actualizarSeleccion() {
        int n = marcados.size();
        boolean activo = n > 0;
        boolean estabaActiva = barraSeleccion.isVisible();

        acciones.setVisible(!activo);
        barraSeleccion.setVisible(activo);
        if (!activo) return;

        contador.setText(ReglasTabla.textoSeleccionados(n));
        botonTodo.setText(ReglasTabla.textoSeleccionarTodo(marcados.containsAll(filtrada)));
        T unica = unico();
        editar.setDisable(unica == null);
        detalle.setDisable(unica == null);
        empezar.setDisable(unica == null || !Transicion.EMPEZAR.permitidaDesde(unica.getEstado()));
        terminar.setDisable(unica == null || !Transicion.TERMINAR.permitidaDesde(unica.getEstado()));
        abandonar.setDisable(unica == null || !Transicion.ABANDONAR.permitidaDesde(unica.getEstado()));
        eliminar.setText(ReglasTabla.textoEliminar(n));
        eliminar.setDisable(false);
        if (!estabaActiva) tabla.requestFocus();
    }

    void setAlEditar(Consumer<T> accion) {
        this.alEditar = accion;
    }

    void setAlEliminar(Consumer<List<T>> accion) { this.alEliminar = accion; }
    void setAlCambiarEstado(BiConsumer<T, Transicion> accion) { this.alCambiarEstado = accion; }

    void setAlVerDetalle(Consumer<T> accion) {
        this.alVerDetalle = accion;
    }

    void setAlFavorito(Consumer<T> accion) {
        this.alFavorito = accion;
    }

    void setAlFavoritosEnLote(Consumer<List<T>> accion) {
        this.alFavoritosEnLote = accion;
    }


}