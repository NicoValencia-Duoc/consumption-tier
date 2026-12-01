package consumption.ui;

import consumption.data.RegistroErrores;
import consumption.data.Preferencias;
import consumption.data.RepositorioJson;

import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Slider;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.Duration;

import java.util.List;

public final class DialogoOpciones {
    private DialogoOpciones() { }

    public static void mostrar(Window propietario, List<String> hojas,
                               Preferencias preferencias, Runnable refrescarPagina,
                               Runnable refrescarEscala, Runnable abrirPapelera,
                               Runnable abrirDatos, Runnable revisarPortadas,
                               Runnable crearRespaldo, Runnable restaurarRespaldo,
                               Runnable abrirRechazados, RepositorioJson repositorio) {
        Dialog<Void> dialogo = new Dialog<>();
        dialogo.initOwner(propietario);
        dialogo.setTitle("THE MAW — OPCIONES");
        dialogo.setHeaderText("OPCIONES // THE MAW");
        dialogo.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        Label visual = new Label("// VISUALIZACION");
        visual.getStyleClass().add("opciones-seccion");
        CheckBox tabla = new CheckBox("TABLA COMPACTA");
        tabla.setSelected(preferencias.isTablaCompacta());
        tabla.setOnAction(e -> {
            boolean anterior = preferencias.isTablaCompacta();
            boolean publicado = false;
            try {
                preferencias.setTablaCompacta(tabla.isSelected());
                preferencias.guardar();
                publicado = true;
                refrescarPagina.run();
            } catch (RuntimeException ex) {
                preferencias.setTablaCompacta(anterior);
                tabla.setSelected(anterior);
                errorGuardado(propietario, hojas, ex, publicado);
            }
        });
        CheckBox tarjetas = new CheckBox("TARJETAS COMPACTAS EN INICIO");
        tarjetas.setSelected(preferencias.isTarjetasCompactas());
        tarjetas.setOnAction(e -> {
            boolean anterior = preferencias.isTarjetasCompactas();
            boolean publicado = false;
            try {
                preferencias.setTarjetasCompactas(tarjetas.isSelected());
                preferencias.guardar();
                publicado = true;
                refrescarPagina.run();
            } catch (RuntimeException ex) {
                preferencias.setTarjetasCompactas(anterior);
                tarjetas.setSelected(anterior);
                errorGuardado(propietario, hojas, ex, publicado);
            }
        });

        Label texto = new Label("TAMAÑO GENERAL DEL TEXTO");
        Label porcentaje = new Label(preferencias.getEscalaTexto() + " %");
        porcentaje.getStyleClass().add("opciones-valor");
        javafx.scene.effect.DropShadow brilloEscala = new javafx.scene.effect.DropShadow();
        brilloEscala.setRadius(9);
        brilloEscala.setSpread(0.12);
        porcentaje.setEffect(brilloEscala);
        PauseTransition limpiarGlitch = new PauseTransition(Duration.millis(250));
        limpiarGlitch.setOnFinished(e -> {
            porcentaje.setTranslateX(0);
            porcentaje.setOpacity(1);
            porcentaje.setEffect(null);
            porcentaje.getStyleClass().remove("opciones-valor-glitch");
        });
        final AnimationTimer[] glitchActual = {null};
        final int[] generacion = {0};
        Slider escala = new Slider(90, 115, preferencias.getEscalaTexto());
        escala.setMajorTickUnit(5);
        escala.setMinorTickCount(0);
        escala.setSnapToTicks(true);
        escala.setShowTickMarks(true);
        escala.setShowTickLabels(false);
        escala.setBlockIncrement(5);
        final boolean[] revirtiendoEscala = {false};
        escala.valueProperty().addListener((obs, anterior, nuevo) -> {
            if (revirtiendoEscala[0]) return;
            int valor = (int) Math.round(nuevo.doubleValue() / 5.0) * 5;
            if (valor == preferencias.getEscalaTexto()) return;
            int previo = preferencias.getEscalaTexto();
            try {
                preferencias.setEscalaTexto(valor);
                preferencias.guardar();
            } catch (RuntimeException ex) {
                preferencias.setEscalaTexto(previo);
                revirtiendoEscala[0] = true;
                try { escala.setValue(previo); }
                finally { revirtiendoEscala[0] = false; }
                porcentaje.setText(previo + " %");
                errorGuardado(propietario, hojas, ex);
                return;
            }
            limpiarGlitch.stop();
            if (glitchActual[0] != null) {
                glitchActual[0].stop();
            }
            final int gen = ++generacion[0];
            porcentaje.getStyleClass().remove("opciones-valor-glitch");
            porcentaje.getStyleClass().add("opciones-valor-glitch");
            porcentaje.setText(previo + " %");
            porcentaje.setOpacity(0.22);
            porcentaje.setTranslateX(0);
            glitchActual[0] = new AnimationTimer() {
                final int[] posiciones = {-3, 3, -2, 2, 0};
                final long[] esperas = {35, 40, 40, 50, 50, 35};
                int paso = 0;
                long ultimo = -1;
                @Override public void handle(long now) {
                    long efectivo = System.nanoTime();
                    if (gen != generacion[0]) { stop(); return; }
                    if (ultimo < 0) { ultimo = efectivo; return; }
                    if (efectivo - ultimo < esperas[paso] * 1_000_000L) return;
                    if (paso == 0) {
                        porcentaje.setText(valor + " %");
                        porcentaje.setOpacity(1);
                    }
                    if (paso < posiciones.length) {
                        porcentaje.setTranslateX(posiciones[paso++]);
                        ultimo = System.nanoTime();
                    } else {
                        porcentaje.setOpacity(1);
                        porcentaje.setEffect(null);
                        porcentaje.getStyleClass().remove("opciones-valor-glitch");
                        stop();
                    }
                }
            };
            refrescarEscala.run();
            refrescarPagina.run();
            if (dialogo.getDialogPane().getScene() != null) {
                dialogo.getDialogPane().getStylesheets().setAll(
                        ((Scene) propietario.getScene()).getStylesheets());
            }
            AnimationTimer secuencia = glitchActual[0];
            javafx.application.Platform.runLater(() -> {
                if (glitchActual[0] == secuencia) {
                    secuencia.start();
                }
            });
        });
        Label explicacion = new Label("100 % = TAMAÑO ORIGINAL · CAMBIOS EN TIEMPO REAL");
        explicacion.getStyleClass().add("subtitulo");
        explicacion.setWrapText(true);
        HBox filaTexto = new HBox(12, texto, porcentaje);
        filaTexto.setAlignment(Pos.CENTER_LEFT);
        Region flexible = new Region();
        HBox.setHgrow(flexible, Priority.ALWAYS);
        filaTexto.getChildren().add(1, flexible);

        Label efectos = new Label("// EFECTOS");
        efectos.getStyleClass().add("opciones-seccion");
        CheckBox efectosGeneral = casillaEfecto("EFECTOS VISUALES (GENERAL)", propietario, hojas, preferencias,
                preferencias::isEfectosActivos, preferencias::setEfectosActivos);
        CheckBox efectoCrt = casillaEfecto("FILTRO CRT (VIÑETA Y LINEAS)", propietario, hojas, preferencias,
                preferencias::isEfectoCrt, preferencias::setEfectoCrt);
        CheckBox efectoEscaneo = casillaEfecto("ESCANEO PERIODICO", propietario, hojas, preferencias,
                preferencias::isEfectoEscaneo, preferencias::setEfectoEscaneo);
        CheckBox efectoGlitch = casillaEfecto("GLITCH AL PASAR EL MOUSE", propietario, hojas, preferencias,
                preferencias::isEfectoGlitch, preferencias::setEfectoGlitch);
        CheckBox efectoArranque = casillaEfecto("PANTALLA DE ARRANQUE", propietario, hojas, preferencias,
                preferencias::isEfectoArranque, preferencias::setEfectoArranque);
        CheckBox efectoAcciones = casillaEfecto("ANIMACIONES DE ACCIONES", propietario, hojas, preferencias,
                preferencias::isEfectoAcciones, preferencias::setEfectoAcciones);
        CheckBox efectoSonidos = casillaEfecto("SONIDOS DE INTERFAZ", propietario, hojas, preferencias,
                preferencias::isEfectoSonidos, preferencias::setEfectoSonidos);
        VBox partesEfectos = new VBox(8, efectoCrt, efectoEscaneo, efectoGlitch, efectoArranque, efectoAcciones);
        partesEfectos.setPadding(new Insets(0, 0, 0, 22));
        partesEfectos.disableProperty().bind(efectosGeneral.selectedProperty().not());
        Label avisoEfectos = new Label("LA PANTALLA DE ARRANQUE SE APLICA LA PROXIMA VEZ QUE ABRAS THE MAW");
        avisoEfectos.getStyleClass().add("subtitulo");
        avisoEfectos.setWrapText(true);

        Label mantenimiento = new Label("// DATOS Y MANTENIMIENTO");
        mantenimiento.getStyleClass().add("opciones-seccion");
        Button papelera = accion("PAPELERA", dialogo, abrirPapelera);
        Button carpeta = accion("ABRIR CARPETA DE DATOS", dialogo, abrirDatos);
        Button portadas = accion("REVISAR PORTADAS HUERFANAS", dialogo, revisarPortadas);
        Button respaldar = accion("CREAR RESPALDO", dialogo, crearRespaldo);
        Button restaurar = accion("RESTAURAR RESPALDO", dialogo, restaurarRespaldo);
        restaurar.getStyleClass().add("boton-peligro");
        FlowPane herramientas = new FlowPane(8, 8, papelera, carpeta, portadas,
                respaldar, restaurar);
        herramientas.setAlignment(Pos.CENTER_LEFT);

        Label integridad = new Label("// INTEGRIDAD DE DATOS");
        integridad.getStyleClass().add("opciones-seccion");
        int rechazados = repositorio.cantidadRechazados();
        Label estado = new Label(rechazados == 0
                ? "SIN REGISTROS RECHAZADOS"
                : rechazados + " REGISTROS CONSERVADOS SIN CARGAR");
        estado.setWrapText(true);
        Label aclaracion = new Label("Los registros rechazados permanecen en datos.json. "
                + "Exportar no modifica el archivo original. Desde REVISAR Y RECUPERAR puedes "
                + "corregir un registro o descartarlo (se guarda antes una copia).");
        aclaracion.getStyleClass().add("subtitulo");
        aclaracion.setWrapText(true);
        Button detalles = accion("REVISAR Y RECUPERAR", dialogo, abrirRechazados);
        detalles.setDisable(rechazados == 0);
        Button exportar = Terminal.corchetes(new Button("EXPORTAR JSON"));
        exportar.getStyleClass().add("a2-button");
        exportar.getStyleClass().addAll("pestana", "boton-accion");
        exportar.setDisable(rechazados == 0);
        exportar.setOnAction(e -> {
            javafx.stage.FileChooser selector = new javafx.stage.FileChooser();
            selector.setTitle("EXPORTAR REGISTROS RECHAZADOS");
            selector.setInitialFileName("registros-rechazados.json");
            selector.getExtensionFilters().add(
                    new javafx.stage.FileChooser.ExtensionFilter("JSON", "*.json"));
            java.io.File destino = selector.showSaveDialog(propietario);
            if (destino == null) return;
            try {
                repositorio.exportarRechazados(destino.toPath());
                Alert exito = new Alert(Alert.AlertType.INFORMATION,
                        "Copia exportada. datos.json no fue modificado.", ButtonType.OK);
                exito.initOwner(propietario);
                exito.getDialogPane().getStylesheets().setAll(hojas);
                Terminal.dialogo(exito, "EXPORTACION COMPLETA", null, null);
                exito.showAndWait();
            } catch (RuntimeException ex) {
                Alert error = new Alert(Alert.AlertType.ERROR,
                        "No se pudo exportar. No se modificaron los registros: "
                                + ex.getMessage(), ButtonType.OK);
                error.initOwner(propietario);
                error.getDialogPane().getStylesheets().setAll(hojas);
                Terminal.dialogo(error, "EXPORTACION FALLIDA", null, null);
                error.showAndWait();
            }
        });
        HBox accionesIntegridad = new HBox(8, detalles, exportar);
        accionesIntegridad.setAlignment(Pos.CENTER_LEFT);

        HBox contenedorEscala = new HBox(escala);
        contenedorEscala.setPadding(new Insets(3, 8, 0, 8));
        HBox.setHgrow(escala, Priority.ALWAYS);
        escala.setMaxWidth(Double.MAX_VALUE);
        HBox marcasEscala = new HBox();
        marcasEscala.setAlignment(Pos.CENTER_LEFT);
        marcasEscala.setPadding(new Insets(0, 8, 0, 8));
        for (int valorMarca = 90; valorMarca <= 115; valorMarca += 5) {
            Label marca = new Label(Integer.toString(valorMarca));
            marca.getStyleClass().add("subtitulo");
            marca.setMinWidth(Region.USE_PREF_SIZE);
            if (valorMarca == 90) {
                marcasEscala.getChildren().add(marca);
            } else {
                Region espacio = new Region();
                HBox.setHgrow(espacio, Priority.ALWAYS);
                marcasEscala.getChildren().addAll(espacio, marca);
            }
        }
        VBox controlEscala = new VBox(2, contenedorEscala, marcasEscala);
        controlEscala.setMinWidth(0);
        VBox cuerpo = new VBox(13, visual, tabla, tarjetas, filaTexto, controlEscala,
                explicacion, new Separator(), efectos, efectosGeneral, partesEfectos, efectoSonidos, avisoEfectos,
                new Separator(), mantenimiento, herramientas,
                new Separator(), integridad, estado, aclaracion, accionesIntegridad);
        cuerpo.setPadding(new Insets(14));
        ScrollPane scroll = new ScrollPane(cuerpo);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportWidth(540);
        scroll.setPrefViewportHeight(330);
        dialogo.getDialogPane().setContent(scroll);
        dialogo.getDialogPane().getStylesheets().setAll(hojas);
        Terminal.dialogo(dialogo, "OPCIONES // THE MAW", null, null);
        Terminal.prepararCentrado(dialogo);
        Button cerrar = (Button) dialogo.getDialogPane().lookupButton(ButtonType.CLOSE);
        cerrar.getStyleClass().add("a2-button");
        if (cerrar != null) {
            cerrar.getStyleClass().add("opciones-cerrar-fijo");
            cerrar.setMinWidth(140);
            cerrar.setPrefWidth(140);
            cerrar.setMaxWidth(140);
        }
        dialogo.showAndWait();
    }

    private static void errorGuardado(Window propietario, List<String> hojas, RuntimeException ex) {
        errorGuardado(propietario, hojas, ex, false);
    }

    private static void errorGuardado(Window propietario, List<String> hojas, RuntimeException ex, boolean publicado) {
        RegistroErrores.notificar(publicado ? RegistroErrores.Codigo.PRESENTACION_POSTCOMMIT
                : RegistroErrores.Codigo.PERSISTENCIA_PREFERENCIAS, ex);
        Alert error = new Alert(Alert.AlertType.ERROR,
                "No se guardaron los cambios de OPCIONES. Se ha restaurado el valor anterior. "
                        + ex.getMessage(), ButtonType.CLOSE);
        error.initOwner(propietario);
        error.setTitle("THE MAW — ERROR DE PREFERENCIAS");
        error.setHeaderText(null);
        error.getDialogPane().getStylesheets().setAll(hojas);
        error.showAndWait();
    }

    private static CheckBox casillaEfecto(String texto, Window propietario, List<String> hojas,
                                          Preferencias preferencias,
                                          java.util.function.BooleanSupplier leer,
                                          java.util.function.Consumer<Boolean> escribir) {
        CheckBox casilla = new CheckBox(texto);
        casilla.setSelected(leer.getAsBoolean());
        casilla.setOnAction(e -> {
            boolean anterior = leer.getAsBoolean();
            try {
                escribir.accept(casilla.isSelected());
                preferencias.guardar();
            } catch (RuntimeException ex) {
                escribir.accept(anterior);
                casilla.setSelected(anterior);
                errorGuardado(propietario, hojas, ex);
            }
            Efectos.actualizar();
        });
        return casilla;
    }

    private static Button accion(String nombre, Dialog<?> dialogo, Runnable accion) {
        Button boton = Terminal.corchetes(new Button(nombre));
        boton.getStyleClass().add("a2-button");
        boton.getStyleClass().addAll("pestana", "boton-accion");
        boton.setOnAction(e -> {
            dialogo.close();
            javafx.application.Platform.runLater(accion);
        });
        return boton;
    }
}