package consumption.ui;

import consumption.data.GestorImagenes;
import consumption.data.Preferencias;
import consumption.model.Estado;
import consumption.model.Formato;
import consumption.model.ItemConsumption;
import consumption.model.NombreGenero;
import consumption.model.ReferenciaGenero;

import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.SetChangeListener;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

final class CeldasTabla<T extends ItemConsumption> {

    private static final PseudoClass MARCADA = PseudoClass.getPseudoClass("marcada");
    private static final PseudoClass DESTELLO = PseudoClass.getPseudoClass("destello");

    private final Preferencias preferencias;
    private final SeleccionTabla<T> seleccion;
    private final Supplier<LocalDate> fechaActividad;

    CeldasTabla(Preferencias preferencias, SeleccionTabla<T> seleccion, Supplier<LocalDate> fechaActividad) {
        this.fechaActividad = fechaActividad;
        this.preferencias = preferencias;
        this.seleccion = seleccion;
    }

    TableCell<T, Boolean> casilla() {
        return new CeldaCasilla();
    }

    TableCell<T, Object> miniatura() {
        return new CeldaMiniatura();
    }

    TableRow<T> fila() {
        return new FilaTabla();
    }

    void configurarGeneros(TableColumn<T, Object> columna) {
        columna.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(new GenerosCelda(d.getValue().getGeneros())));
        columna.setComparator(Comparator.comparing(Object::toString, String.CASE_INSENSITIVE_ORDER));
        columna.setCellFactory(c -> new CeldaGeneros());
    }

    TableCell<T, Object> nota() {
        return new TableCell<>() {
            @Override
            protected void updateItem(Object valor, boolean vacio) {
                super.updateItem(valor, vacio);
                int fila = getIndex();
                if (vacio || valor == null || getTableView() == null
                        || fila < 0 || fila >= getTableView().getItems().size()) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                T item = getTableView().getItems().get(fila);
                setText(Formato.decimal(item.getNota()));
                setGraphic(EtiquetaTier.de(item, "tier-chico"));
                setContentDisplay(ContentDisplay.RIGHT);
                setGraphicTextGap(8);
            }
        };
    }

    TableCell<T, Object> estado() {
        return new TableCell<>() {
            @Override
            protected void updateItem(Object valor, boolean vacio) {
                super.updateItem(valor, vacio);
                for (Estado e : Estado.values()) getStyleClass().remove(e.getClaseCss());
                if (vacio || valor == null) {
                    setText(null);
                    return;
                }
                Estado e = (Estado) valor;
                setText((e == Estado.PENDIENTE ? "▒ " : "● ") + e.getEtiqueta());
                getStyleClass().add(e.getClaseCss());
            }
        };
    }

    TableCell<T, Object> avance() {
        return new TableCell<>() {
            @Override
            protected void updateItem(Object valor, boolean vacio) {
                super.updateItem(valor, vacio);
                setText(null);
                T item = (getTableRow() == null) ? null : getTableRow().getItem();
                if (vacio || valor == null || item == null || item.getEstado() == Estado.PENDIENTE) {
                    setGraphic(null);
                    return;
                }
                setGraphic(new BarritaAvance(((Number) valor).doubleValue()));
            }
        };
    }

    TableCell<T, Object> titulo() {
        return new CeldaTitulo();
    }

    private class CeldaTitulo extends TableCell<T, Object> {
        private final Label titulo = new Label();
        private final Label alerta = new Label();
        private final VBox caja = new VBox(titulo, alerta);

        CeldaTitulo() {
            titulo.getStyleClass().add("table-cell");
            titulo.setStyle("-fx-padding: 0; -fx-text-fill: -c-tx;");
            alerta.getStyleClass().addAll("dias-en-curso", "abandono-etiqueta");
            alerta.setStyle("-fx-text-fill: -c-yl; -fx-padding: 0;");
            caja.setAlignment(Pos.CENTER);
            caja.setMouseTransparent(true);
            caja.setMinWidth(0);
            titulo.setMinWidth(0);
            titulo.setMaxWidth(Double.MAX_VALUE);
            titulo.setAlignment(Pos.CENTER);
            caja.maxWidthProperty().bind(Bindings.createDoubleBinding(() -> Math.max(0,
                    getWidth() - getInsets().getLeft() - getInsets().getRight()), widthProperty(), insetsProperty()));
        }

        @Override
        protected void updateItem(Object valor, boolean vacio) {
            super.updateItem(valor, vacio);
            setStyle("");
            setGraphic(null);
            setContentDisplay(ContentDisplay.LEFT);
            setTooltip(null);
            setAccessibleHelp(null);
            setText(vacio || valor == null ? null : valor.toString());
            int indice = getIndex();
            if (vacio || valor == null || getTableView() == null
                    || indice < 0 || indice >= getTableView().getItems().size()) return;
            T item = getTableView().getItems().get(indice);
            AdvertenciaAbandono advertencia = AdvertenciaAbandono.de(item, fechaActividad.get());
            if (advertencia == null) return;
            titulo.setText("! " + valor);
            alerta.setText(advertencia.texto());
            setText(null);
            setGraphic(caja);
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            setStyle("-fx-border-color: transparent transparent transparent -c-yl; "
                    + "-fx-border-width: 0 0 0 2; -fx-padding: 0 4;");
            setTooltip(TooltipoComentario.de(advertencia.conComentario(item.getComentario())));
            setAccessibleHelp(advertencia.ayuda());
        }
    }


    TableCell<T, Object> texto() {
        return new TableCell<>() {
            @Override
            protected void updateItem(Object valor, boolean vacio) {
                super.updateItem(valor, vacio);
                if (vacio || valor == null) {
                    setText(null);
                } else if (valor instanceof Double decimal) {
                    setText(Formato.decimal(decimal));
                } else {
                    setText(valor.toString());
                }
            }
        };
    }

    private class CeldaCasilla extends TableCell<T, Boolean> {
        private static final boolean SIEMPRE_VISIBLES = true;
        private final CheckBox casilla = new CheckBox();
        private final SetChangeListener<T> escucha = cambio -> pintar();

        CeldaCasilla() {
            setAlignment(Pos.CENTER);
            casilla.setMouseTransparent(true);
            casilla.setFocusTraversable(false);
            seleccion.escuchar(escucha);
        }

        @Override
        protected void updateItem(Boolean valor, boolean vacio) {
            super.updateItem(valor, vacio);
            pintar();
        }

        private void pintar() {
            T item = (getTableRow() == null) ? null : getTableRow().getItem();
            if (isEmpty() || item == null || (!SIEMPRE_VISIBLES && !seleccion.hayMarcados())) {
                setGraphic(null);
                return;
            }
            casilla.setSelected(seleccion.estaMarcado(item));
            setGraphic(casilla);
        }
    }

    private class CeldaMiniatura extends TableCell<T, Object> {
        private final ImageView vista = new ImageView();
        private final StackPane marco = new StackPane(vista);

        CeldaMiniatura() {
            marco.getStyleClass().add("miniatura-fila");
            int ancho = preferencias.isTablaCompacta() ? 24 : 32;
            int alto = preferencias.isTablaCompacta() ? 30 : 42;
            marco.setMinSize(ancho, alto);
            marco.setPrefSize(ancho, alto);
            marco.setMaxSize(ancho, alto);
            vista.setFitWidth(ancho - 4);
            vista.setFitHeight(alto - 4);
            vista.setPreserveRatio(true);
            setAlignment(Pos.CENTER);
        }

        @Override
        protected void updateItem(Object valor, boolean vacio) {
            super.updateItem(valor, vacio);
            T item = (getTableRow() == null) ? null : getTableRow().getItem();
            if (vacio || item == null) {
                setGraphic(null);
                return;
            }
            vista.setImage(GestorImagenes.imagenDe(item,
                    preferencias.isTablaCompacta() ? 20 : 28,
                    preferencias.isTablaCompacta() ? 26 : 38));
            setGraphic(marco);
        }
    }

    private class FilaTabla extends TableRow<T> {

        FilaTabla() {
            hoverProperty().addListener((obs, antes, ahora) -> pintar());
            setOnMouseClicked(e -> {
                if (isEmpty() || getItem() == null || e.getButton() != MouseButton.PRIMARY) return;
                T item = getItem();
                seleccion.clic(item, e.getClickCount());
            });
            seleccion.escuchar(cambio -> pintar());
            setOnContextMenuRequested(e -> {
                if (isEmpty() || getItem() == null) return;
                seleccion.abrirMenu(getItem(), this, e.getScreenX(), e.getScreenY());
                e.consume();
            });
        }

        @Override
        protected void updateItem(T item, boolean vacio) {
            super.updateItem(item, vacio);
            setTooltip((vacio || item == null) ? null : TooltipoComentario.de(item.getComentario()));
            pintar();
        }

        private void pintar() {
            boolean conItem = !isEmpty() && getItem() != null;
            pseudoClassStateChanged(DESTELLO, conItem && isHover());
            pseudoClassStateChanged(MARCADA, conItem && seleccion.estaMarcado(getItem()));
        }
    }

    private record GenerosCelda(List<ReferenciaGenero> referencias) {
        private GenerosCelda { referencias = List.copyOf(referencias); }
        @Override public String toString() {
            return referencias.stream().map(ReferenciaGenero::nombre).collect(java.util.stream.Collectors.joining(", "));
        }
    }

    private class CeldaGeneros extends TableCell<T, Object> {
        CeldaGeneros() {
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            setAlignment(Pos.CENTER_LEFT);
        }
        @Override protected void updateItem(Object valor, boolean vacio) {
            super.updateItem(valor, vacio);
            if (getGraphic() instanceof ChipsGeneros previo) previo.prefWidthProperty().unbind();
            setText(null);
            setGraphic(null);
            setTooltip(null);
            if (vacio || !(valor instanceof GenerosCelda datos) || datos.referencias().isEmpty()) return;
            ChipsGeneros chips = new ChipsGeneros(datos.referencias());
            chips.prefWidthProperty().bind(Bindings.createDoubleBinding(() -> Math.max(0,
                    getWidth() - getInsets().getLeft() - getInsets().getRight()), widthProperty(), insetsProperty()));
            setGraphic(chips);
            setTooltip(new Tooltip(datos.referencias().stream().map(r -> NombreGenero.mostrar(r.nombre()))
                    .collect(java.util.stream.Collectors.joining("\n"))));
        }
    }

}