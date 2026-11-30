package consumption.ui;

import consumption.data.EstadoTabla;
import consumption.data.ExportadorCsv;
import consumption.data.Preferencias;
import consumption.model.BibliotecaGeneros;
import consumption.model.Estado;
import consumption.model.ItemConsumption;
import consumption.model.Numeracion;
import consumption.model.Transicion;

import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

public class PaginaTabla<T extends ItemConsumption> extends VBox {

    static final String ID_CASILLAS = "casillas";
    static final String ID_FAVORITO = "fav";
    static final String ID_NUMERO = "id";
    static final String ID_PORTADA = "portada";
    static final String ID_TITULO = "titulo";
    static final String ID_NOTA = "nota";
    private static final int COMUNES = 5;

    private final String nombreTipo;
    private final Preferencias preferencias;
    private final EstadoTabla recordado;

    private final TableView<T> tabla = new TableView<>();
    private final FilteredList<T> filtrada;
    private final ColumnasTabla<T> columnas;
    private final TableColumn<T, Boolean> columnaCasillas = new TableColumn<>("");
    private boolean restaurando = false;

    private final FiltroTabla<T> filtro;

    private final MenuButton mas = new MenuButton("⋯");
    private final SeleccionTabla<T> seleccion;
    private final CeldasTabla<T> celdas;

    private Runnable alAgregar = () -> {};
    public PaginaTabla(String nombreTipo, List<T> items, Preferencias preferencias) {
        this(nombreTipo, items, preferencias, null);
    }

    public PaginaTabla(String nombreTipo, List<T> items, Preferencias preferencias, BibliotecaGeneros biblioteca) {
        this(nombreTipo, items, preferencias, biblioteca, LocalDate::now);
    }

    PaginaTabla(String nombreTipo, List<T> items, Preferencias preferencias, BibliotecaGeneros biblioteca,
                Supplier<LocalDate> fechaActividad) {
        this.nombreTipo = nombreTipo;
        this.preferencias = preferencias;
        this.recordado = preferencias.estadoTabla(nombreTipo);
        setSpacing(14);

        filtrada = new FilteredList<>(FXCollections.observableArrayList(items));
        columnas = new ColumnasTabla<>(nombreTipo, preferencias, recordado, tabla, filtrada, mas,
                () -> restaurando, this::exportarCsv);
        tabla.setPlaceholder(new Label("( ◉ ) ALGO RESPIRA AQUI · SIN REGISTROS"));
        VBox.setVgrow(tabla, Priority.ALWAYS);

        Label cantidad = new Label();
        cantidad.textProperty().bind(Bindings.createStringBinding(
                () -> "// " + ReglasTabla.textoCantidad(filtrada.size()), filtrada));
        HBox titulo = Terminal.titulo(nombreTipo, cantidad);

        Button agregar = new Button("+ AGREGAR");
        agregar.getStyleClass().add("a2-button");
        agregar.getStyleClass().addAll("pestana", "boton-accion");
        agregar.setOnAction(e -> alAgregar.run());
        mas.getStyleClass().addAll("pestana", "menu-mas");

        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox acciones = new HBox(8, titulo, espacio, agregar, mas);
        acciones.setAlignment(Pos.CENTER_LEFT);
        acciones.setMaxWidth(Double.MAX_VALUE);

        Terminal.corchetes(agregar);
        Terminal.corchetes(mas);
        seleccion = new SeleccionTabla<>(tabla, filtrada, acciones, this::reaplicarFiltros);

        celdas = new CeldasTabla<>(preferencias, seleccion, fechaActividad);

        filtro = new FiltroTabla<>(nombreTipo, items, preferencias, recordado, biblioteca, filtrada,
                () -> restaurando, seleccion::restringirAVisibles);

        TableColumn<T, Object> colNumero = columna(ID_NUMERO, "ID", i -> Numeracion.etiqueta(i.getNumero()));
        colNumero.setPrefWidth(64);
        colNumero.setMaxWidth(90);
        tabla.getColumns().add(colNumero);
        tabla.getColumns().add(columna(ID_FAVORITO, "★", i -> i.isFavorito() ? "★" : ""));
        TableColumn<T, Object> columnaTitulo = columna(ID_TITULO, "TITULO", ItemConsumption::getTitulo);
        columnaTitulo.setCellFactory(col -> celdas.titulo());
        columnaTitulo.setMinWidth(180);
        columnaTitulo.setPrefWidth(230);
        tabla.getColumns().add(columnaTitulo);

        TableColumn<T, Object> nota = columna(ID_NOTA, "NOTA", ItemConsumption::getNota);
        nota.setCellFactory(col -> celdas.nota());

        TableColumn<T, Object> estado = columna("estado", "ESTADO", ItemConsumption::getEstado);
        estado.setCellFactory(col -> celdas.estado());

        TableColumn<T, Object> avance = columna("avance", "AVANCE (%)", ItemConsumption::getPorcentaje);
        avance.setCellFactory(col -> celdas.avance());

        tabla.getColumns().add(nota);
        tabla.getColumns().add(estado);
        tabla.getColumns().add(avance);
        TableColumn<T, Object> colInicio = columna("inicio", "INICIO", PaginaTabla::celdaInicio);
        TableColumn<T, Object> colTermino = columna("termino", "TERMINO", PaginaTabla::celdaTermino);
        ordenarPorFecha(colInicio);
        ordenarPorFecha(colTermino);
        tabla.getColumns().add(colInicio);
        tabla.getColumns().add(colTermino);

        columnaCasillas.setId(ID_CASILLAS);
        columnaCasillas.setSortable(false);
        columnaCasillas.setResizable(false);
        columnaCasillas.setReorderable(false);
        columnaCasillas.setMinWidth(44);
        columnaCasillas.setPrefWidth(44);
        columnaCasillas.setMaxWidth(44);
        columnaCasillas.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(Boolean.TRUE));
        columnaCasillas.setCellFactory(col -> celdas.casilla());
        tabla.getColumns().add(0, columnaCasillas);
        tabla.getColumns().add(1, crearColumnaPortada());
        tabla.setFixedCellSize(preferencias.isTablaCompacta()
                ? Math.max(36, Math.ceil(36 * preferencias.getEscalaTexto() / 100.0))
                : Math.max(48, Math.ceil(48 * preferencias.getEscalaTexto() / 100.0)));


        tabla.setRowFactory(tv -> celdas.fila());
        tabla.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);

        columnas.ajustarAnchoTitulo(columnaTitulo);

        seleccion.instalar(this);

        columnas.escucharOrden();

        getChildren().addAll(seleccion.zonaAcciones(), filtro.controles(), tabla);
        seleccion.actualizarSeleccion();
    }

    public void montar() {
        restaurando = true;

        columnas.restaurarVisibilidad();

        filtro.restaurar();

        columnas.restaurarOrden();
        columnas.construirMenu();
        restaurando = false;
        filtro.guardarSiSaneado();
    }

    private TableColumn<T, Object> crearColumnaPortada() {
        TableColumn<T, Object> c = columna(ID_PORTADA, "", i -> i);
        c.setSortable(false);
        c.setResizable(false);
        c.setReorderable(false);
        c.setMinWidth(52);
        c.setPrefWidth(52);
        c.setMaxWidth(52);
        c.setCellFactory(col -> celdas.miniatura());
        return c;
    }

    void actualizarActividad() {
        reaplicarFiltros();
        tabla.sort();
        tabla.refresh();
        seleccion.actualizarSeleccion();
    }


    private void reaplicarFiltros() {
        filtro.aplicarFiltros();
    }

    private void exportarCsv() {
        FileChooser selector = new FileChooser();
        selector.setTitle("Exportar a CSV");
        selector.setInitialFileName(nombreTipo.toLowerCase(Locale.ROOT) + ".csv");
        selector.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV", "*.csv"));
        File archivo = selector.showSaveDialog(getScene().getWindow());
        if (archivo == null) return;

        Alert alerta;
        try {
            ExportadorCsv.exportar(tabla, archivo.toPath());
            alerta = new Alert(Alert.AlertType.INFORMATION,
                    "Se exportaron " + tabla.getItems().size() + " filas a " + archivo.getName());
        } catch (IOException ex) {
            alerta = new Alert(Alert.AlertType.ERROR, "No se pudo guardar el archivo: " + ex.getMessage());
        }
        alerta.setHeaderText(null);
        alerta.getDialogPane().getStylesheets().setAll(getScene().getStylesheets());
        Terminal.dialogo(alerta, alerta.getAlertType() == Alert.AlertType.ERROR ? "!! ERROR" : "EXPORTAR CSV",
                "boton-accion", null);
        alerta.showAndWait();
    }

    public void setAlAgregar(Runnable accion) {
        this.alAgregar = accion;
    }

    public void setAlEditar(Consumer<T> accion) {
        seleccion.setAlEditar(accion);
    }

    public void setAlEliminar(Consumer<List<T>> accion) { seleccion.setAlEliminar(accion); }
    public void setAlCambiarEstado(BiConsumer<T, Transicion> accion) { seleccion.setAlCambiarEstado(accion); }

    public void setAlVerDetalle(Consumer<T> accion) {
        seleccion.setAlVerDetalle(accion);
    }

    public void setAlFavorito(Consumer<T> accion) {
        seleccion.setAlFavorito(accion);
    }

    public void setAlFavoritosEnLote(Consumer<List<T>> accion) {
        seleccion.setAlFavoritosEnLote(accion);
    }


    public void agregarColumna(
            String id,
            String titulo,
            Function<T, Object> extractor,
            boolean visiblePorDefecto) {

        TableColumn<T, Object> nueva = columna(id, titulo, extractor);
        if (filtro.modoGeneros() && "genero".equals(id)) {
            celdas.configurarGeneros(nueva);
        }

        if ("director".equals(id)) {
            nueva.setMinWidth(130);
            nueva.setPrefWidth(130);
        }

        tabla.getColumns().add(
                tabla.getColumns().size() - COMUNES, nueva
        );

        if (!visiblePorDefecto) {
            columnas.ocultarPorDefecto(id);
        }
    }

    private TableColumn<T, Object> columna(String id, String titulo, Function<T, Object> extractor) {
        TableColumn<T, Object> c = new TableColumn<>(titulo);
        c.setId(id);
        c.getStyleClass().add("col-" + id);
        c.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(extractor.apply(d.getValue())));
        c.setCellFactory(col -> celdas.texto());
        c.sortTypeProperty().addListener((obs, antes, ahora) -> columnas.guardarOrden());
        return c;
    }

    private static FechaCelda celdaInicio(ItemConsumption i) {
        if (i.isSinFechaInicio()) return new FechaCelda(null, "SIN REGISTRO");
        LocalDate f = i.getFechaInicio();
        return new FechaCelda(f, f == null ? "-" : f.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
    }

    private static FechaCelda celdaTermino(ItemConsumption i) {
        if (i.isSinFechaTermino()) return new FechaCelda(null, "SIN REGISTRO");
        LocalDate f = i.getFechaTermino();
        if (f != null) return new FechaCelda(f, f.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        return new FechaCelda(null, i.getEstado() == Estado.EN_PROGRESO ? "EN CURSO" : "-");
    }

    private void ordenarPorFecha(TableColumn<T, Object> columna) {
        columna.setComparator((a, b) -> {
            LocalDate x = ((FechaCelda) a).fecha();
            LocalDate y = ((FechaCelda) b).fecha();
            if (x == null || y == null) {
                if (x == null && y == null) return 0;
                int resultado = (x == null) ? 1 : -1;
                return columna.getSortType() == TableColumn.SortType.DESCENDING ? -resultado : resultado;
            }
            return x.compareTo(y);
        });
    }
}