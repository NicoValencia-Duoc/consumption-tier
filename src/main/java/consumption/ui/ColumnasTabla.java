package consumption.ui;

import static consumption.ui.PaginaTabla.ID_CASILLAS;
import static consumption.ui.PaginaTabla.ID_FAVORITO;
import static consumption.ui.PaginaTabla.ID_NUMERO;
import static consumption.ui.PaginaTabla.ID_PORTADA;
import static consumption.ui.PaginaTabla.ID_TITULO;
import static consumption.ui.PaginaTabla.ID_NOTA;

import consumption.data.EstadoTabla;
import consumption.data.Preferencias;
import consumption.model.ItemConsumption;

import javafx.beans.binding.Bindings;
import javafx.collections.ListChangeListener;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.scene.control.CheckBox;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

final class ColumnasTabla<T extends ItemConsumption> {
    private final String nombreTipo;
    private final Preferencias preferencias;
    private final EstadoTabla recordado;
    private final TableView<T> tabla;
    private final MenuButton mas;
    private final BooleanSupplier restaurando;
    private final Runnable exportar;
    private final Set<String> ocultasPorDefecto = new HashSet<>();

    ColumnasTabla(String nombreTipo, Preferencias preferencias, EstadoTabla recordado,
                  TableView<T> tabla, FilteredList<T> filtrada, MenuButton mas,
                  BooleanSupplier restaurando, Runnable exportar) {
        this.nombreTipo = nombreTipo;
        this.preferencias = preferencias;
        this.recordado = recordado;
        this.tabla = tabla;
        this.mas = mas;
        this.restaurando = restaurando;
        this.exportar = exportar;
        if ("PENDIENTES".equals(nombreTipo)) {
            ocultasPorDefecto.addAll(List.of("nota", "estado", "avance", "inicio", "termino"));
        } else {
            ocultasPorDefecto.addAll(List.of("inicio", "termino"));
        }

        SortedList<T> ordenada = new SortedList<>(filtrada);
        ordenada.comparatorProperty().bind(
                Bindings.createObjectBinding(this::comparadorConDesempate, tabla.comparatorProperty()));
        tabla.setItems(ordenada);
        tabla.setSortPolicy(t -> t.getItems() instanceof SortedList
                ? Boolean.TRUE
                : TableView.DEFAULT_SORT_POLICY.call(t));
    }

    void ajustarAnchoTitulo(TableColumn<T, ?> columnaTitulo) {
        final double anchoTituloBase = 230;
        tabla.widthProperty().addListener((obs, antes, ahora) -> {
            double disponible = ahora.doubleValue() - 20;
            if (disponible <= 0) return;

            double otros = 0;
            for (TableColumn<T, ?> c : tabla.getColumns()) {
                if (c != columnaTitulo && c.isVisible()) {
                    otros += c.getWidth() > 0 ? c.getWidth() : c.getPrefWidth();
                }
            }

            columnaTitulo.setPrefWidth(Math.max(anchoTituloBase, disponible - otros));
        });

    }

    void escucharOrden() {
        tabla.getSortOrder().addListener((ListChangeListener<TableColumn<T, ?>>) c -> guardarOrden());
    }

    void ocultarPorDefecto(String id) {
        ocultasPorDefecto.add(id);
    }

    void restaurarVisibilidad() {
        List<String> guardadas = recordado.getColumnas();
        for (TableColumn<T, ?> c : tabla.getColumns()) {
            String id = c.getId();
            if (id == null || esFija(id)) continue;
            c.setVisible(guardadas == null ? !ocultasPorDefecto.contains(id) : guardadas.contains(id));
        }

    }

    void restaurarOrden() {
        TableColumn<T, ?> orden = columnaPorId(recordado.getOrdenColumna());
        if (orden == null || !orden.isVisible() || !orden.isSortable()) {
            boolean porTitulo = "PENDIENTES".equals(nombreTipo);
            orden = columnaPorId(porTitulo ? ID_TITULO : ID_NOTA);
            orden.setSortType(porTitulo ? TableColumn.SortType.ASCENDING : TableColumn.SortType.DESCENDING);
        } else {
            orden.setSortType(recordado.isOrdenAscendente()
                    ? TableColumn.SortType.ASCENDING : TableColumn.SortType.DESCENDING);
        }
        tabla.getSortOrder().clear();
        tabla.getSortOrder().add(orden);

    }

    void construirMenu() {
        MenuItem exportar = new MenuItem("EXPORTAR CSV");
        exportar.setOnAction(e -> this.exportar.run());
        MenuItem rotulo = new MenuItem("COLUMNAS");
        rotulo.setDisable(true);
        mas.getItems().setAll(exportar, new SeparatorMenuItem(), rotulo);

        for (TableColumn<T, ?> c : tabla.getColumns()) {
            String id = c.getId();
            if (id == null || esFija(id)) continue;
            CheckBox casilla = new CheckBox(c.getText());
            casilla.setSelected(c.isVisible());
            casilla.selectedProperty().addListener((obs, antes, ahora) -> alternarColumna(c, ahora));
            mas.getItems().add(new CustomMenuItem(casilla, false));
        }
    }

    private void alternarColumna(TableColumn<T, ?> columna, boolean visible) {
        columna.setVisible(visible);
        if (!visible && tabla.getSortOrder().contains(columna)) {
            tabla.getSortOrder().remove(columna);
            if (tabla.getSortOrder().isEmpty()) {
                TableColumn<T, ?> titulo = columnaPorId(ID_TITULO);
                titulo.setSortType(TableColumn.SortType.ASCENDING);
                tabla.getSortOrder().add(titulo);
            }
        }
        guardarColumnas();
    }

    private void guardarColumnas() {
        if (restaurando.getAsBoolean()) return;
        List<String> ids = new ArrayList<>();
        for (TableColumn<T, ?> c : tabla.getColumns()) {
            String id = c.getId();
            if (id == null || esFija(id)) continue;
            if (c.isVisible()) ids.add(id);
        }
        recordado.setColumnas(ids);
        preferencias.guardar();
    }

    void guardarOrden() {
        if (restaurando.getAsBoolean()) return;
        if (tabla.getSortOrder().isEmpty()) {
            recordado.setOrdenColumna(null);
        } else {
            TableColumn<T, ?> c = tabla.getSortOrder().get(0);
            recordado.setOrdenColumna(c.getId());
            recordado.setOrdenAscendente(c.getSortType() == TableColumn.SortType.ASCENDING);
        }
        preferencias.guardar();
    }

    private TableColumn<T, ?> columnaPorId(String id) {
        if (id == null) return null;
        for (TableColumn<T, ?> c : tabla.getColumns()) {
            if (id.equals(c.getId())) return c;
        }
        return null;
    }

    private static boolean esFija(String id) {
        return ID_FAVORITO.equals(id) || ID_TITULO.equals(id) || ID_NUMERO.equals(id)
                || ID_CASILLAS.equals(id) || ID_PORTADA.equals(id);
    }

    private Comparator<T> comparadorConDesempate() {
        Comparator<T> alfabetico = Comparator.comparing(ItemConsumption::getTitulo, String.CASE_INSENSITIVE_ORDER);
        Comparator<T> base = tabla.getComparator();
        return (base == null) ? alfabetico : base.thenComparing(alfabetico);
    }

}
