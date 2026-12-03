package consumption.ui;

import consumption.data.GestorImagenes;
import consumption.model.Estado;
import consumption.model.Formato;
import consumption.model.ItemConsumption;
import consumption.model.Numeracion;
import consumption.model.ReglasInicio;

import javafx.collections.ListChangeListener;
import javafx.geometry.HPos;
import javafx.geometry.Orientation;
import javafx.geometry.VPos;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.TilePane;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiFunction;

final class GaleriaVirtual extends TilePane {
    private static final int MARGEN_FILAS = 1;
    private final boolean compacta;
    private final BiFunction<ItemConsumption, TarjetaItem.Contenido, TarjetaItem> fabrica;
    private final Map<Integer, TarjetaItem> activas = new TreeMap<>();
    private final ListChangeListener<String> cambioEstilos = cambio -> invalidarMedida();
    private List<ItemConsumption> items = List.of();
    private LocalDate fecha = LocalDate.now();
    private ScrollPane scroll;
    private boolean medir = true;
    private double anchoTile;
    private double altoTile;

    private record Forma(Estado estado, boolean dias, boolean alerta) {}
    private record Sonda(TarjetaItem tarjeta, Label titulo) {}

    GaleriaVirtual(boolean compacta, BiFunction<ItemConsumption, TarjetaItem.Contenido, TarjetaItem> fabrica) {
        super(14, 14);
        this.compacta = compacta;
        this.fabrica = fabrica;
        anchoTile = compacta ? 200 : 235;
        altoTile = compacta ? 155 : 180;
        setPrefColumns(4);
        sceneProperty().addListener((obs, antes, ahora) -> {
            if (antes != null) antes.getStylesheets().removeListener(cambioEstilos);
            if (ahora != null) ahora.getStylesheets().addListener(cambioEstilos);
            invalidarMedida();
        });
    }

    void conectar(ScrollPane scroll) {
        this.scroll = scroll;
        scroll.vvalueProperty().addListener((obs, antes, ahora) -> requestLayout());
        scroll.viewportBoundsProperty().addListener((obs, antes, ahora) -> requestLayout());
    }

    void actualizar(List<ItemConsumption> nuevos, LocalDate fecha) {
        this.items = List.copyOf(nuevos);
        this.fecha = fecha;
        activas.clear();
        getChildren().clear();
        invalidarMedida();
    }

    private void invalidarMedida() {
        medir = true;
        requestLayout();
    }

    private void medirTarjetas() {
        if (!medir || getScene() == null) return;
        medir = false;
        if (items.isEmpty()) return;
        var medidor = new TilePane();
        medidor.setManaged(false);
        medidor.setVisible(false);
        medidor.setMouseTransparent(true);
        getChildren().add(medidor);
        Map<Forma, Sonda> sondas = new HashMap<>();
        double ancho = compacta ? 200 : 235;
        double alto = 0;
        try {
            for (var item : items) {
                String dias = ReglasInicio.textoDias(item, fecha);
                var advertencia = AdvertenciaAbandono.de(item, fecha);
                var forma = new Forma(item.getEstado(), dias != null, advertencia != null);
                var sonda = sondas.get(forma);
                boolean nueva = sonda == null;
                if (nueva) {
                    var contenido = new TarjetaItem.Contenido(item.getTitulo(),
                            Numeracion.etiqueta(item.getNumero()) + " · " + Nombres.singular(item.getTipo()),
                            item.getLetra(), item.getEstado(), Formato.decimal(item.getNota()), item.getTier(),
                            item.isFavorito(), dias, null,
                            GestorImagenes.iconoDeTipo(item.getTipo(), compacta ? 180 : 215, compacta ? 87 : 104),
                            advertencia);
                    var tarjeta = new TarjetaItem(contenido, compacta);
                    medidor.getChildren().add(tarjeta);
                    tarjeta.applyCss();
                    var titulo = (Label) tarjeta.getChildren().get(1);
                    sonda = new Sonda(tarjeta, titulo);
                    sondas.put(forma, sonda);
                }
                if (nueva || compacta || item.getTitulo().indexOf('\n') >= 0 || item.getTitulo().indexOf('\r') >= 0) {
                    sonda.titulo().setText(item.getTitulo());
                    var tarjeta = sonda.tarjeta();
                    ancho = Math.max(ancho, tarjeta.minWidth(-1));
                    alto = Math.max(alto, tarjeta.prefHeight(tarjeta.getContentBias() == Orientation.HORIZONTAL ? ancho : -1));
                }
            }
        } finally {
            getChildren().remove(medidor);
        }
        anchoTile = snapSizeX(ancho);
        altoTile = Math.max(1, snapSizeY(alto));
    }

    private int columnas(double ancho) {
        if (ancho < 0) return getPrefColumns();
        double interior = Math.max(0, ancho - snappedLeftInset() - snappedRightInset());
        return Math.max(1, (int) ((interior + snapSpaceX(getHgap())) / (anchoTile + snapSpaceX(getHgap()))));
    }

    private int filas(int columnas) {
        return (items.size() + columnas - 1) / columnas;
    }

    private double altura(int filas) {
        return filas == 0 ? 0 : filas * altoTile + (filas - 1) * snapSpaceY(getVgap());
    }

    @Override protected double computeMinWidth(double h) {
        return snappedLeftInset() + anchoTile + snappedRightInset();
    }

    @Override protected double computePrefWidth(double h) {
        return snappedLeftInset() + getPrefColumns() * anchoTile
                + (getPrefColumns() - 1) * snapSpaceX(getHgap()) + snappedRightInset();
    }

    @Override protected double computeMinHeight(double w) { return computePrefHeight(w); }

    @Override protected double computePrefHeight(double w) {
        medirTarjetas();
        return snappedTopInset() + altura(filas(columnas(w))) + snappedBottomInset();
    }

    @Override protected void layoutChildren() {
        if (scroll == null || getScene() == null) return;
        medirTarjetas();
        double interior = Math.max(0, getWidth() - snappedLeftInset() - snappedRightInset());
        double ancho = Math.min(interior, anchoTile);
        int cols = columnas(getWidth());
        int filas = filas(cols);
        double paso = altoTile + snapSpaceY(getVgap());
        double vista = scroll.getViewportBounds().getHeight();
        double recorrido = Math.max(0, getHeight() - vista);
        double rango = scroll.getVmax() - scroll.getVmin();
        double fraccion = rango > 0 ? (scroll.getVvalue() - scroll.getVmin()) / rango : 0;
        double y = Math.max(0, Math.min(1, fraccion)) * recorrido;
        int primera = Math.max(0, (int) Math.floor((y - snappedTopInset()) / paso) - MARGEN_FILAS);
        int ultima = Math.min(filas, Math.max(primera + 1,
                (int) Math.ceil((y + Math.max(1, vista) - snappedTopInset()) / paso) + MARGEN_FILAS));
        int desde = Math.min(items.size(), primera * cols);
        int hasta = Math.min(items.size(), ultima * cols);
        var iter = activas.entrySet().iterator();
        while (iter.hasNext()) {
            var e = iter.next();
            if (e.getKey() < desde || e.getKey() >= hasta) {
                getChildren().remove(e.getValue());
                iter.remove();
            }
        }
        var nuevas = new ArrayList<TarjetaItem>();
        for (int i = desde; i < hasta; i++) {
            if (!activas.containsKey(i)) {
                var item = items.get(i);
                var tarjeta = fabrica.apply(item, TarjetaItem.contenidoDe(item, compacta, fecha));
                activas.put(i, tarjeta);
                getChildren().add(i - desde, tarjeta);
                nuevas.add(tarjeta);
            }
        }
        if (!nuevas.isEmpty()) {
            for (var tarjeta : nuevas) tarjeta.applyCss();
        }
        for (var e : activas.entrySet()) {
            int i = e.getKey();
            layoutInArea(e.getValue(), snappedLeftInset() + (i % cols) * (ancho + snapSpaceX(getHgap())),
                    snappedTopInset() + (i / cols) * paso, ancho, altoTile, -1, null, HPos.CENTER, VPos.CENTER);
        }
    }
}