package consumption.ui;

import consumption.data.RegistroErrores;
import consumption.data.GestorImagenes;
import consumption.data.Rutas;
import consumption.model.ItemConsumption;

import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.input.Clipboard;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Screen;
import javafx.stage.Window;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import javax.imageio.ImageIO;

final class PortadaFormulario {

    private final Runnable marcarModificado;
    private final BiConsumer<Node, String> comunicarError;
    private final Supplier<Window> ventana;
    private final Supplier<String> tipo;
    private ItemConsumption original;
    private List<String> hojas;

    private File archivoNuevo;
    private Path imagenTemporalPortapapeles;
    private boolean quitarImagen;
    private String portadaNuevaPendiente;
    private final Label nombreImagen = new Label("SIN IMAGEN");
    private final ImageView vistaPrevia = new ImageView();
    private HBox filaPortada;

    PortadaFormulario(Runnable marcarModificado, BiConsumer<Node, String> comunicarError,
                      Supplier<Window> ventana, Supplier<String> tipo) {
        this.marcarModificado = marcarModificado;
        this.comunicarError = comunicarError;
        this.ventana = ventana;
        this.tipo = tipo;
    }

    HBox crear(ItemConsumption original, List<String> hojas) {
        this.original = original;
        this.hojas = hojas;
        filaPortada = crearPortada();
        return filaPortada;
    }

    void confirmarPortadaGuardada() {
        portadaNuevaPendiente = null;
    }

    void revertirPortadaNoGuardada() {
        if (portadaNuevaPendiente != null) {
            GestorImagenes.eliminar(portadaNuevaPendiente);
            portadaNuevaPendiente = null;
        }
    }

    String rutaParaGuardar(ItemConsumption existente) {
        String rutaAnterior = (existente == null) ? null : existente.getRutaImagen();
        String ruta = rutaAnterior;
        if (archivoNuevo != null) {
            ruta = GestorImagenes.copiar(archivoNuevo);
            portadaNuevaPendiente = ruta;
        } else if (quitarImagen) {
            ruta = null;
        }

        return ruta;
    }

    void limpiarTemporalPortada() {
        if (imagenTemporalPortapapeles == null) return;
        try {
            Files.deleteIfExists(imagenTemporalPortapapeles);
        } catch (IOException ex) {
            RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_TEMPORAL, ex);
        }
        imagenTemporalPortapapeles = null;
    }

    private void pegarImagenDelPortapapeles(Image imagen) {
        if (imagen == null || imagen.isError()
                || imagen.getWidth() <= 0 || imagen.getHeight() <= 0) {
            throw new IllegalArgumentException("La imagen copiada no es valida.");
        }
        if (imagen.getWidth() > 6000 || imagen.getHeight() > 6000) {
            throw new IllegalArgumentException("La imagen supera 6000 pixeles por lado.");
        }

        Path temporal = null;
        try {
            BufferedImage buffered = SwingFXUtils.fromFXImage(imagen, null);
            if (buffered == null) {
                throw new IllegalArgumentException("No se pudo convertir la imagen copiada.");
            }
            temporal = Files.createTempFile("the-maw-portada-", ".png");
            if (!ImageIO.write(buffered, "png", temporal.toFile())) {
                throw new IOException("No se pudo codificar el PNG.");
            }

            GestorImagenes.validar(temporal.toFile());
            Path anterior = imagenTemporalPortapapeles;
            imagenTemporalPortapapeles = temporal;
            archivoNuevo = temporal.toFile();
            quitarImagen = false;
            nombreImagen.setText("IMAGEN PEGADA");
            refrescarVistaPrevia();
            marcarModificado.run();

            if (anterior != null && !anterior.equals(temporal)) {
                try {
                    Files.deleteIfExists(anterior);
                } catch (IOException ex) {
                    RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_TEMPORAL, ex);
                }
            }
        } catch (IOException | IllegalArgumentException ex) {
            if (temporal != null && !temporal.equals(imagenTemporalPortapapeles)) {
                try {
                    Files.deleteIfExists(temporal);
                } catch (IOException limpieza) {
                    if (ex instanceof IOException) ex.addSuppressed(limpieza);
                    else RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_TEMPORAL, limpieza);
                }
            }
            if (ex instanceof IOException) RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_GUARDADO, ex);
            throw new IllegalArgumentException("No se pudo pegar la imagen: " + ex.getMessage(), ex);
        }
    }

    private void usarArchivoPortada(File archivo) {
        GestorImagenes.validar(archivo);

        Image imagen = new Image(archivo.toURI().toString(), false);
        if (imagen.isError() || imagen.getWidth() <= 0 || imagen.getHeight() <= 0) {
            throw new IllegalArgumentException("El archivo no es una imagen valida.");
        }

        limpiarTemporalPortada();
        archivoNuevo = archivo;
        quitarImagen = false;
        nombreImagen.setText(archivo.getName());
        refrescarVistaPrevia();
        marcarModificado.run();
    }

    private void abrirEditorEncuadre() {
        File archivo;
        if (archivoNuevo != null) {
            archivo = archivoNuevo;
        } else if (!quitarImagen && original != null
                && original.getRutaImagen() != null) {
            archivo = Rutas.IMAGENES.resolve(original.getRutaImagen()).toFile();
        } else {
            comunicarError.accept(filaPortada, "Primero elige o pega una portada.");
            return;
        }

        if (!archivo.isFile()) {
            comunicarError.accept(filaPortada, "No se encontro el archivo de portada.");
            return;
        }
        if (archivo.getName().toLowerCase(Locale.ROOT).endsWith(".gif")) {
            comunicarError.accept(filaPortada, "El encuadre de GIF animados no esta disponible.");
            return;
        }

        Image fuente = new Image(archivo.toURI().toString(), false);
        if (fuente.isError() || fuente.getPixelReader() == null
                || fuente.getWidth() <= 0 || fuente.getHeight() <= 0) {
            comunicarError.accept(filaPortada, "No se pudo abrir la portada para encuadrarla.");
            return;
        }

        final double proporcion = 104.0 / 134.0;
        final double anchoFuente = fuente.getWidth();
        final double altoFuente = fuente.getHeight();
        final double anchoBase = Math.min(anchoFuente, altoFuente * proporcion);
        final double altoBase = anchoBase / proporcion;

        ImageView vista = new ImageView(fuente);
        vista.setFitWidth(260);
        vista.setFitHeight(335);
        vista.setPreserveRatio(false);

        Slider zoom = new Slider(1, 3, 1);
        zoom.setShowTickLabels(true);
        zoom.setShowTickMarks(true);
        zoom.setMajorTickUnit(1);
        zoom.setBlockIncrement(0.1);
        zoom.setPrefWidth(260);

        final double[] posicion = {0.5, 0.5};
        final double[] ultimoRaton = {0, 0};
        final Runnable actualizar = () -> {
            double anchoRecorte = anchoBase / zoom.getValue();
            double altoRecorte = altoBase / zoom.getValue();
            double x = (anchoFuente - anchoRecorte) * posicion[0];
            double y = (altoFuente - altoRecorte) * posicion[1];
            vista.setViewport(new Rectangle2D(x, y, anchoRecorte, altoRecorte));
        };
        zoom.valueProperty().addListener((obs, antes, ahora) -> actualizar.run());
        vista.setOnMousePressed(e -> {
            ultimoRaton[0] = e.getX();
            ultimoRaton[1] = e.getY();
        });
        vista.setOnMouseDragged(e -> {
            double anchoRecorte = anchoBase / zoom.getValue();
            double altoRecorte = altoBase / zoom.getValue();
            double recorridoX = anchoFuente - anchoRecorte;
            double recorridoY = altoFuente - altoRecorte;
            if (recorridoX > 0) {
                posicion[0] = Math.max(0, Math.min(1,
                        posicion[0] - (e.getX() - ultimoRaton[0])
                                * anchoRecorte / vista.getFitWidth() / recorridoX));
            }
            if (recorridoY > 0) {
                posicion[1] = Math.max(0, Math.min(1,
                        posicion[1] - (e.getY() - ultimoRaton[1])
                                * altoRecorte / vista.getFitHeight() / recorridoY));
            }
            ultimoRaton[0] = e.getX();
            ultimoRaton[1] = e.getY();
            actualizar.run();
        });
        vista.setOnScroll(e -> {
            zoom.setValue(Math.max(zoom.getMin(),
                    Math.min(zoom.getMax(), zoom.getValue() + Math.signum(e.getDeltaY()) * 0.1)));
            e.consume();
        });
        actualizar.run();

        Button restablecer = Terminal.corchetes(new Button("RESTABLECER"));
        restablecer.getStyleClass().add("a2-button");
        restablecer.getStyleClass().add("pestana");
        restablecer.setOnAction(e -> {
            posicion[0] = 0.5;
            posicion[1] = 0.5;
            zoom.setValue(1);
            actualizar.run();
        });

        VBox contenido = new VBox(12, vista, new Label("ZOOM"), zoom, restablecer);
        contenido.setAlignment(Pos.CENTER);
        contenido.setPadding(new Insets(12));

        ButtonType aplicar = new ButtonType("APLICAR", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelar = new ButtonType("CANCELAR", ButtonBar.ButtonData.CANCEL_CLOSE);
        Dialog<ButtonType> editor = new Dialog<>();
        editor.setTitle("ENCUADRAR PORTADA");
        editor.setHeaderText("ARRASTRA LA IMAGEN O AJUSTA EL ZOOM");
        editor.getDialogPane().getStylesheets().setAll(hojas);
        editor.getDialogPane().setContent(contenido);
        editor.getDialogPane().getButtonTypes().addAll(aplicar, cancelar);
        Terminal.dialogo(editor, "ENCUADRAR PORTADA", "boton-accion", "APLICAR");
        Terminal.fondoTematico(editor);
        ajustarVistaEncuadre(editor, vista);


        if (editor.showAndWait().filter(b -> b == aplicar).isEmpty()) return;

        Rectangle2D recorte = vista.getViewport();
        int x = (int) Math.floor(recorte.getMinX());
        int y = (int) Math.floor(recorte.getMinY());
        int ancho = Math.max(1, Math.min((int) fuente.getWidth() - x,
                (int) Math.floor(recorte.getWidth())));
        int alto = Math.max(1, Math.min((int) fuente.getHeight() - y,
                (int) Math.floor(recorte.getHeight())));
        try {
            WritableImage resultadoEncuadre = new WritableImage(
                    fuente.getPixelReader(), x, y, ancho, alto);
            pegarImagenDelPortapapeles(resultadoEncuadre);
            nombreImagen.setText("PORTADA ENCUADRADA");
        } catch (RuntimeException ex) {
            comunicarError.accept(filaPortada, "No se pudo aplicar el encuadre: " + ex.getMessage());
        }
    }

    private void ajustarVistaEncuadre(Dialog<?> editor, ImageView vista) {
        Window propietaria = ventana.get();
        var pantalla = Screen.getScreensForRectangle(
                        propietaria.getX() + propietaria.getWidth() / 2,
                        propietaria.getY() + propietaria.getHeight() / 2, 1, 1)
                .stream().findFirst().orElse(Screen.getPrimary());
        var panel = editor.getDialogPane();
        panel.applyCss();
        double limite = pantalla.getVisualBounds().getHeight() - 36;
        double alturaNecesaria = panel.prefHeight(panel.getPrefWidth());
        double alto = Math.min(335, Math.max(80, 335 - Math.max(0, alturaNecesaria - limite)));
        vista.setFitHeight(alto);
        vista.setFitWidth(260 * alto / 335);
    }

    private HBox crearPortada() {
        StackPane marco = new StackPane(vistaPrevia);
        marco.getStyleClass().add("vista-previa");
        marco.setMinSize(112, 142);
        marco.setPrefSize(112, 142);
        marco.setMaxSize(112, 142);
        vistaPrevia.setFitWidth(104);
        vistaPrevia.setFitHeight(134);
        vistaPrevia.setPreserveRatio(true);

        Button elegir = Terminal.corchetes(new Button("ELEGIR..."));
        elegir.getStyleClass().add("a2-button");
        elegir.getStyleClass().add("pestana");
        Button pegar = Terminal.corchetes(new Button("PEGAR"));
        pegar.getStyleClass().add("a2-button");
        pegar.getStyleClass().add("pestana");
        pegar.setOnAction(e -> {
            Clipboard portapapeles = Clipboard.getSystemClipboard();
            try {
                if (portapapeles.hasImage()) {
                    pegarImagenDelPortapapeles(portapapeles.getImage());
                } else if (portapapeles.hasFiles()
                        && portapapeles.getFiles().size() == 1) {
                    usarArchivoPortada(portapapeles.getFiles().get(0));
                } else {
                    throw new IllegalArgumentException(
                            "Copia una imagen o un unico archivo de imagen.");
                }
            } catch (IllegalArgumentException ex) {
                comunicarError.accept(filaPortada, ex.getMessage());
            }
        });
        Button encuadrar = Terminal.corchetes(new Button("ENCUADRAR"));
        encuadrar.getStyleClass().add("a2-button");
        encuadrar.getStyleClass().add("pestana");
        encuadrar.setOnAction(e -> abrirEditorEncuadre());
        Button quitar = Terminal.corchetes(new Button("QUITAR"));
        quitar.getStyleClass().add("a2-button");
        quitar.getStyleClass().addAll("pestana", "boton-peligro");
        nombreImagen.getStyleClass().add("subtitulo");
        if (original != null && original.getRutaImagen() != null) nombreImagen.setText("IMAGEN ACTUAL");

        elegir.setOnAction(e -> {
            FileChooser selector = new FileChooser();
            selector.setTitle("Elige una imagen");
            selector.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                    "Imagenes", "*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp"));
            File archivo = selector.showOpenDialog(ventana.get());
            if (archivo == null) return;
            try {
                usarArchivoPortada(archivo);
            } catch (IllegalArgumentException ex) {
                comunicarError.accept(filaPortada, ex.getMessage());
            }
        });
        quitar.setOnAction(e -> {
            limpiarTemporalPortada();
            archivoNuevo = null;
            quitarImagen = true;
            nombreImagen.setText("SIN IMAGEN");
            refrescarVistaPrevia();
            marcarModificado.run();
        });

        marco.setOnDragOver(evento -> {
            Dragboard arrastre = evento.getDragboard();
            if (evento.getGestureSource() != marco
                    && arrastre.hasFiles()
                    && arrastre.getFiles().size() == 1) {
                evento.acceptTransferModes(TransferMode.COPY);
            }
            evento.consume();
        });

        marco.setOnDragDropped(evento -> {
            Dragboard arrastre = evento.getDragboard();
            boolean aceptado = false;
            if (arrastre.hasFiles() && arrastre.getFiles().size() == 1) {
                try {
                    usarArchivoPortada(arrastre.getFiles().get(0));
                    aceptado = true;
                } catch (IllegalArgumentException ex) {
                    comunicarError.accept(filaPortada, ex.getMessage());
                }
            }
            evento.setDropCompleted(aceptado);
            evento.consume();
        });

        VBox lado = new VBox(8, new HBox(8, elegir, pegar, quitar), encuadrar, nombreImagen);
        refrescarVistaPrevia();
        return new HBox(14, marco, lado);
    }

    private void refrescarVistaPrevia() {
        Image imagen = null;
        if (archivoNuevo != null) {
            Image candidata = new Image(archivoNuevo.toURI().toString(), 104, 134, true, true);
            if (!candidata.isError()) imagen = candidata;
        } else if (!quitarImagen && original != null) {
            imagen = GestorImagenes.imagenDe(original, 104, 134);
        }
        if (imagen == null) imagen = GestorImagenes.iconoDeTipo(tipo.get() + "S", 104, 134);
        vistaPrevia.setImage(imagen);
    }

}