package consumption.ui;

import consumption.data.GestorImagenes;
import consumption.model.Estado;
import consumption.model.Formato;
import consumption.model.ItemConsumption;
import consumption.model.Numeracion;
import consumption.model.ReglasInicio;
import consumption.model.Tier;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.effect.ColorAdjust;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.LocalDate;

public class TarjetaItem extends VBox {

    private static final ColorAdjust GRISES = new ColorAdjust(0, -1, -0.15, 0);
    private static final double ESQUINA = 10;
    private final Region[] esquinas = new Region[4];
    record Contenido(String titulo, String tipo, String letra, Estado estado, String nota,
                     Tier tier, boolean favorito, String dias, String comentario, Image imagen,
                     AdvertenciaAbandono advertencia) {}

    private final Contenido contenido;

    static Contenido contenidoDe(ItemConsumption item, boolean compacta, LocalDate fecha) {
        return new Contenido(item.getTitulo(), Numeracion.etiqueta(item.getNumero()) + " · " + Nombres.singular(item.getTipo()),
                item.getLetra(), item.getEstado(), Formato.decimal(item.getNota()), item.getTier(), item.isFavorito(),
                ReglasInicio.textoDias(item, fecha), item.getComentario(),
                GestorImagenes.imagenDe(item, compacta ? 180 : 215, compacta ? 87 : 104),
                AdvertenciaAbandono.de(item, fecha));
    }


    boolean coincide(Contenido actual) { return contenido.equals(actual); }

    public TarjetaItem(ItemConsumption item, boolean compacta) {
        this(contenidoDe(item, compacta, LocalDate.now()), compacta);
    }


    TarjetaItem(Contenido contenido, boolean compacta) {
        this.contenido = contenido;
        boolean pendiente = contenido.estado() == Estado.PENDIENTE;

        getStyleClass().add("tarjeta");
        setSpacing(compacta ? 6 : 8);
        setPrefWidth(compacta ? 200 : 235);
        if (compacta) getStyleClass().add("tarjeta-compacta");

        StackPane miniatura = new StackPane();
        miniatura.getStyleClass().add("miniatura");

        Image imagen = contenido.imagen();
        if (imagen != null) {
            miniatura.getChildren().add(new ImageView(imagen));
        } else {
            Label letra = new Label(contenido.letra());
            letra.getStyleClass().add("letra");
            miniatura.getChildren().add(letra);
        }

        Label tipo = new Label(contenido.tipo());
        tipo.getStyleClass().add("tipo");
        StackPane.setAlignment(tipo, Pos.BOTTOM_LEFT);
        miniatura.getChildren().add(tipo);

        if (contenido.favorito()) {
            Label estrella = new Label("★");
            estrella.getStyleClass().add("estrella");
            StackPane.setAlignment(estrella, Pos.TOP_LEFT);
            StackPane.setMargin(estrella, new Insets(2, 0, 0, 6));
            miniatura.getChildren().add(estrella);
        }

        EtiquetaTier tier = contenido.tier() == null ? null : new EtiquetaTier(contenido.tier(), null);
        if (tier != null) {
            StackPane.setAlignment(tier, Pos.TOP_RIGHT);
            StackPane.setMargin(tier, new Insets(5, 5, 0, 0));
            miniatura.getChildren().add(tier);
        }

        AdvertenciaAbandono advertencia = contenido.advertencia();
        if (advertencia != null) {
            setStyle("-fx-border-color: -c-yl;");
            Label alerta = new Label(advertencia.breve());
            alerta.getStyleClass().addAll("dias-en-curso", "abandono-etiqueta");
            alerta.setStyle("-fx-text-fill: -c-yl; -fx-background-color: -c-pn; "
                    + "-fx-border-color: -c-yl; -fx-padding: 2 4;");
            alerta.setMouseTransparent(true);
            alerta.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
            StackPane.setAlignment(alerta, Pos.TOP_CENTER);
            StackPane.setMargin(alerta, new Insets(3, 0, 0, 0));
            miniatura.getChildren().add(alerta);
            setAccessibleHelp(advertencia.ayuda());
        }

        Label titulo = new Label(contenido.titulo());
        titulo.getStyleClass().add("titulo-item");

        Label estado = new Label((pendiente ? "▒ " : "● ") + contenido.estado().getEtiqueta());
        estado.getStyleClass().addAll("estado", contenido.estado().getClaseCss());

        HBox fila;
        if (pendiente) {
            Label vacia = new Label("░.░");
            vacia.getStyleClass().add("nota-vacia");
            Region espacio = new Region();
            HBox.setHgrow(espacio, Priority.ALWAYS);
            fila = new HBox(vacia, espacio, estado);
        } else {
            Label nota = new Label(contenido.nota());
            nota.getStyleClass().add("nota");
            Region espacio = new Region();
            HBox.setHgrow(espacio, Priority.ALWAYS);
            fila = new HBox(nota, espacio, estado);
        }
        fila.setAlignment(Pos.CENTER_LEFT);

        getChildren().addAll(miniatura, titulo, fila);

        String dias = contenido.dias();
        if (dias != null) {
            Label diasEnCurso = new Label(advertencia == null ? dias : "! " + dias);
            diasEnCurso.getStyleClass().add("dias-en-curso");
            getChildren().add(diasEnCurso);
        }

        if (pendiente) {
            getStyleClass().add("tarjeta-pendiente");
            Region trama = new Region();
            trama.getStyleClass().add("trama-pendiente");
            trama.setMouseTransparent(true);
            miniatura.getChildren().add(1, trama);
            trama.visibleProperty().bind(hoverProperty().not());
            miniatura.setEffect(GRISES);
            hoverProperty().addListener((obs, antes, ahora) -> miniatura.setEffect(ahora ? null : GRISES));
        }

        Tooltip globo = TooltipoComentario.de(advertencia == null ? contenido.comentario()
                : advertencia.conComentario(contenido.comentario()));
        if (globo != null) Tooltip.install(this, globo);


        String[] clases = {"esquina-si", "esquina-sd", "esquina-ii", "esquina-id"};
        for (int i = 0; i < esquinas.length; i++) {
            Region esquina = new Region();
            esquina.getStyleClass().addAll("esquina", clases[i]);
            esquina.setManaged(false);
            esquina.setMouseTransparent(true);
            esquinas[i] = esquina;
            getChildren().add(esquina);
        }
    }

    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        double ancho = getWidth();
        double alto = getHeight();
        esquinas[0].resizeRelocate(0, 0, ESQUINA, ESQUINA);
        esquinas[1].resizeRelocate(ancho - ESQUINA, 0, ESQUINA, ESQUINA);
        esquinas[2].resizeRelocate(0, alto - ESQUINA, ESQUINA, ESQUINA);
        esquinas[3].resizeRelocate(ancho - ESQUINA, alto - ESQUINA, ESQUINA, ESQUINA);
    }
}