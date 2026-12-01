package consumption.ui;

import consumption.data.RegistroErrores;
import consumption.data.ExportadorFichaPng;
import consumption.data.GestorImagenes;
import consumption.model.Estado;
import consumption.model.Formato;
import consumption.model.ItemConsumption;
import consumption.model.Numeracion;
import consumption.model.ReglasInicio;
import consumption.model.ReglasTermino;
import consumption.model.Transicion;

import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.Locale;
import java.util.function.Consumer;

public class PaginaDetalle extends VBox{

    private final ItemConsumption registro;
    private final TextArea comentario;
    private DeslizadorAvance controlAvance;

    ItemConsumption registro() {
        return registro;
    }

    boolean tieneCambiosPendientes() {
        return !comentario.getText().equals(registro.getComentario())
                || (controlAvance != null && controlAvance.getValor() != registro.getPorcentaje());
    }

    public PaginaDetalle(ItemConsumption item, Runnable alGuardar, Runnable alVolver,
                         Consumer<Transicion> alCambiarEstado, Runnable alEditar){

        registro = item;
        setSpacing(12);
        Label titulo = new Label("> " + item.getTitulo());
        titulo.getStyleClass().add("titulo-detalle");
        Efectos.glitchAlPasar(titulo);
        Label resumen = new Label("// " + Nombres.singular(item.getTipo()) + " · " + item.getEstado().getEtiqueta());
        resumen.getStyleClass().add("subtitulo");
        Label nota = new Label("NOTA FINAL " + Formato.decimal(item.getNota()));
        nota.getStyleClass().add("nota");
        EtiquetaTier tier = EtiquetaTier.de(item, "tier-grande");
        HBox filaNota = new HBox(12, nota);
        filaNota.setAlignment(Pos.CENTER_LEFT);
        if (tier != null) filaNota.getChildren().add(tier);

        GridPane criterios = new GridPane();
        criterios.setHgap(24);
        criterios.setVgap(4);

        int fila = 0;
        for (String nombre : item.getNombresCriterios()){

            Double valor = item.getCriterios().get(nombre);
            Label numero = new Label(valor == null ? "N/A" : Formato.decimal(valor));
            numero.getStyleClass().add("valor-criterio");
            Label nombreCriterio = new Label(nombre);
            nombreCriterio.getStyleClass().add("nombre-criterio");
            criterios.add(nombreCriterio, 0, fila);
            criterios.add(new BarraLed(valor), 1, fila);
            criterios.add(numero, 2, fila);
            fila++;
        }

        String conQuien = item.getConQuien();
        Label tituloComentario = new Label(conQuien.isEmpty()
                ? "COMENTARIO.LOG" : "COMENTARIO.LOG · CON " + conQuien.toUpperCase(Locale.ROOT));
        tituloComentario.getStyleClass().add("subtitulo");

        comentario = new TextArea(item.getComentario());
        comentario.setWrapText(true);
        comentario.setPromptText("Escribe lo que te parecio...");
        comentario.setPrefRowCount(6);
        comentario.setTextFormatter(new TextFormatter<String>(cambio -> cambio.getControlNewText().length() <= ItemConsumption.MAX_COMENTARIO ? cambio : null));

        Label contador = new Label();
        contador.getStyleClass().add("subtitulo");
        contador.textProperty().bind(comentario.textProperty().length().asString("%d/" + ItemConsumption.MAX_COMENTARIO));

        Label aviso = new Label();
        aviso.getStyleClass().add("valor-criterio");
        comentario.textProperty().addListener((obs, antes, ahora) -> aviso.setText(""));

        Button volver = Terminal.corchetes(new Button("← VOLVER"));
        volver.getStyleClass().add("a2-button");
        volver.getStyleClass().add("pestana");
        volver.setOnAction(e -> alVolver.run());

        Button guardar = Terminal.corchetes(new Button("GUARDAR COMENTARIO"));
        guardar.getStyleClass().add("a2-button");
        guardar.getStyleClass().addAll("pestana", "boton-accion");
        guardar.setOnAction(e -> {
            String comentarioAnterior = item.getComentario();
            try {
                item.setComentario(comentario.getText());
                alGuardar.run();
                aviso.setText("GUARDADO");
            } catch (RuntimeException ex) {
                RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_GUARDADO, ex);
                item.setComentario(comentarioAnterior);
                aviso.setText("NO SE PUDO GUARDAR");
            }
        });

        Button editar = Terminal.corchetes(new Button("EDITAR"));
        editar.getStyleClass().add("a2-button");
        editar.getStyleClass().add("pestana");
        editar.setOnAction(e -> alEditar.run());
        Button compartir = Terminal.corchetes(new Button("COMPARTIR FICHA ▾"));
        compartir.getStyleClass().addAll("a2-button", "pestana");
        MenuItem copiar = new MenuItem("COPIAR TEXTO");
        copiar.setOnAction(e -> {
            if (compartir.isDisabled()) return;
            ClipboardContent portapapeles = new ClipboardContent();
            portapapeles.putString(textoParaCopiar(item));
            boolean correcto = Clipboard.getSystemClipboard().setContent(portapapeles);
            aviso.setTooltip(null);
            aviso.setText(correcto ? "FICHA COPIADA" : "NO SE PUDO COPIAR");
        });
        MenuItem exportar = new MenuItem("EXPORTAR PNG");
        exportar.setOnAction(e -> exportarFicha(item, compartir, aviso));
        ContextMenu menuCompartir = new ContextMenu(copiar, exportar);
        compartir.setContextMenu(menuCompartir);
        compartir.setOnAction(e -> {
            if (menuCompartir.isShowing()) menuCompartir.hide();
            else menuCompartir.show(compartir, Side.BOTTOM, 0, 4);
        });
        sceneProperty().addListener((obs, antes, ahora) -> {
            if (ahora == null) menuCompartir.hide();
        });
        HBox botones = new HBox(10, volver, editar, guardar, compartir, contador, aviso);
        botones.setAlignment(Pos.CENTER_LEFT);


        ImageView portada = new ImageView();
        Image imagen = GestorImagenes.imagenDe(item, 220, 300);
        if (imagen != null) portada.setImage(imagen);

        VBox datos = new VBox(8, titulo, resumen);
        if (item.tieneGenerosMigrados()) {
            Label etiqueta = new Label("GENEROS");
            etiqueta.getStyleClass().add("subtitulo");
            datos.setMinWidth(0);
            HBox.setHgrow(datos, Priority.ALWAYS);
            datos.getChildren().add(etiqueta);
            if (item.getGeneros().isEmpty()) {
                Label sinGeneros = new Label("SIN GENEROS");
                sinGeneros.getStyleClass().add("subtitulo");
                datos.getChildren().add(sinGeneros);
            } else datos.getChildren().add(ChipsGeneros.detalle(item.getGeneros()));
        }
        String textoDias = ReglasInicio.textoDias(item, LocalDate.now());
        if (textoDias != null) {
            Label dias = new Label(textoDias);
            dias.getStyleClass().add("dias-en-curso");
            datos.getChildren().add(dias);
        }
        String textoTermino = ReglasTermino.textoDias(item, LocalDate.now());
        if (textoTermino != null) {
            Label tiempoTerminado = new Label(textoTermino);
            tiempoTerminado.getStyleClass().add("subtitulo");
            datos.getChildren().add(tiempoTerminado);
        }
        int veces = item.getVecesConsumido();
        if (veces > 0) {
            Label consumido = new Label("CONSUMIDO " + veces + (veces == 1 ? " VEZ" : " VECES"));
            consumido.getStyleClass().add("subtitulo");
            datos.getChildren().add(consumido);
        }

        HBox estados = new HBox(8);
        for (Transicion transicion : Transicion.values()) {
            if (!transicion.permitidaDesde(item.getEstado())) continue;
            Button boton = Terminal.corchetes(new Button(transicion.getEtiqueta()));
            boton.getStyleClass().add("a2-button");
            boton.getStyleClass().add("pestana");
            if (transicion == Transicion.TERMINAR) boton.getStyleClass().add("boton-accion");
            if (transicion == Transicion.ABANDONAR) boton.getStyleClass().add("boton-peligro");
            boton.setOnAction(e -> alCambiarEstado.accept(transicion));
            estados.getChildren().add(boton);
        }
        if (!estados.getChildren().isEmpty()) datos.getChildren().add(estados);

        boolean avanceFijo = item.getEstado() == Estado.TERMINADO && item.getPorcentajeMaximo() <= 100;
        if (item.getEstado() != Estado.PENDIENTE && !avanceFijo) {
            Label etiquetaAvance = new Label("AVANCE");
            etiquetaAvance.getStyleClass().add("subtitulo");

            DeslizadorAvance avance = new DeslizadorAvance(item.getPorcentajeMaximo() > 100);
            controlAvance = avance;
            avance.setValor(item.getPorcentaje());


            Label avisoAvance = new Label();
            avisoAvance.getStyleClass().add("valor-criterio");
            avance.valorProperty().addListener((obs, antes, ahora) -> avisoAvance.setText(""));
            avance.setAlConfirmar(() -> {
                double porcentajeAnterior = item.getPorcentaje();
                LocalDate actividadAnterior = item.getFechaUltimoAvance();
                try {
                    item.setPorcentaje(avance.getValor());
                    if (item.getEstado() == Estado.EN_PROGRESO && item.getPorcentaje() != porcentajeAnterior) {
                        item.setFechaUltimoAvance(LocalDate.now());
                    }
                    alGuardar.run();
                    avisoAvance.setText("AVANCE GUARDADO");
                } catch (IllegalArgumentException ex) {
                    item.setPorcentaje(porcentajeAnterior);
                    item.setFechaUltimoAvance(actividadAnterior);
                    avance.setValor(porcentajeAnterior);
                    avisoAvance.setText(ex.getMessage());
                } catch (RuntimeException ex) {
                    RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_GUARDADO, ex);
                    item.setPorcentaje(porcentajeAnterior);
                    item.setFechaUltimoAvance(actividadAnterior);
                    avance.setValor(porcentajeAnterior);
                    avisoAvance.setText("NO SE PUDO GUARDAR AVANCE");
                }
            });
            datos.getChildren().add(new HBox(10, etiquetaAvance, avance, avisoAvance));
        }
        if (avanceFijo) {
            Label etiquetaFija = new Label("AVANCE");
            etiquetaFija.getStyleClass().add("subtitulo");
            BarraAvance fija = new BarraAvance();
            fija.setPorcentaje(item.getPorcentaje());
            datos.getChildren().add(new HBox(10, etiquetaFija, fija));
        }
        datos.getChildren().addAll(filaNota, Terminal.panel("CRITERIOS", criterios));
        HBox cabeza = new HBox(24, portada, datos);
        VBox cuerpo = new VBox(12,
                Terminal.panel("FICHA " + Numeracion.etiqueta(item.getNumero()).replace("#", ""), cabeza),
                Terminal.panel(tituloComentario.getText(), comentario));
        cuerpo.setMinHeight(Region.USE_PREF_SIZE);
        ScrollPane desplazamiento = new ScrollPane(cuerpo);
        desplazamiento.setFitToWidth(true);
        desplazamiento.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        desplazamiento.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        desplazamiento.setMinHeight(0);
        desplazamiento.setMaxHeight(Region.USE_PREF_SIZE);
        desplazamiento.setStyle("-fx-padding: 0; -fx-border-width: 0;");
        setMinHeight(0);
        getChildren().addAll(desplazamiento, botones);
    }

    private void exportarFicha(ItemConsumption item, Button compartir, Label aviso) {
        if (compartir.isDisabled() || getScene() == null) return;
        Window propietaria = getScene().getWindow();
        if (propietaria == null || !propietaria.isShowing()) return;
        compartir.setDisable(true);
        try {
            FileChooser selector = new FileChooser();
            selector.setTitle("Exportar ficha PNG");
            selector.setInitialFileName(ExportadorFichaPng.nombreSugerido(item.getTitulo()));
            selector.getExtensionFilters().add(new FileChooser.ExtensionFilter("Imagen PNG (*.png)", "*.png"));
            File archivo = selector.showSaveDialog(propietaria);
            if (archivo == null || !fichaActiva(propietaria)) return;
            var destino = ExportadorFichaPng.preparar(archivo.toPath());
            if (destino.existe()) {
                Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION,
                        "Reemplazar " + destino.archivo().getFileName() + "?", ButtonType.OK, ButtonType.CANCEL);
                confirmar.setTitle("REEMPLAZAR PNG");
                confirmar.setHeaderText("REEMPLAZAR PNG");
                confirmar.initOwner(propietaria);
                confirmar.getDialogPane().getStylesheets().setAll(getScene().getStylesheets());
                Terminal.dialogo(confirmar, "REEMPLAZAR PNG", "boton-accion", "REEMPLAZAR");
                if (confirmar.showAndWait().filter(b -> b == ButtonType.OK).isEmpty()) return;
            }
            if (!fichaActiva(propietaria)) return;
            ExportadorFichaPng.exportar(item, destino, destino.existe());
            aviso.setTooltip(null);
            aviso.setText("TARJETA EXPORTADA");
        } catch (IOException | RuntimeException ex) {
            aviso.setText("NO SE PUDO EXPORTAR");
            aviso.setTooltip(new Tooltip(ex.getMessage() == null ? "Error de exportacion PNG" : ex.getMessage()));
        } finally {
            compartir.setDisable(false);
        }
    }

    private boolean fichaActiva(Window propietaria) {
        return getScene() != null && getScene().getWindow() == propietaria && propietaria.isShowing();
    }


    private static String textoParaCopiar(ItemConsumption item) {
        StringBuilder texto = new StringBuilder();
        texto.append("THE MAW · ").append(item.getTipo()).append('\n');
        texto.append("TITULO: ").append(item.getTitulo()).append('\n');
        if (item.tieneGenerosMigrados()) texto.append("GENEROS: ").append(item.generosTexto()).append('\n');
        texto.append("ESTADO: ").append(item.getEstado().getEtiqueta()).append('\n');
        texto.append("NOTA: ").append(Formato.decimal(item.getNota())).append('\n');
        if (item.getTier() != null) {
            texto.append("TIER: ").append(item.getTier().getLetra()).append('\n');
        }
        texto.append("AVANCE: ").append(Formato.decimal(item.getPorcentaje())).append("%\n");
        texto.append("VECES CONSUMIDO: ").append(item.getVecesConsumido()).append('\n');
        if (item.getFechaInicio() != null) {
            texto.append("INICIO: ").append(item.getFechaInicio()).append('\n');
        }
        if (item.getFechaTermino() != null) {
            texto.append("TERMINO: ").append(item.getFechaTermino()).append('\n');
        }
        if (item.getConQuien() != null && !item.getConQuien().isBlank()) {
            texto.append("CON QUIEN: ").append(item.getConQuien()).append('\n');
        }
        texto.append("\nCRITERIOS\n");
        for (String nombre : item.getNombresCriterios()) {
            Double valor = item.getCriterios().get(nombre);
            texto.append("- ").append(nombre).append(": ")
                    .append(valor == null ? "N/A" : Formato.decimal(valor)).append('\n');
        }
        if (item.getComentario() != null && !item.getComentario().isBlank()) {
            texto.append("\nCOMENTARIO\n").append(item.getComentario()).append('\n');
        }
        return texto.toString();
    }
}