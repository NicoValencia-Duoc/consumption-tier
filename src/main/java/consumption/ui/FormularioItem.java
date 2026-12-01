package consumption.ui;

import consumption.data.RegistroErrores;
import consumption.data.BorradorFormulario;
import consumption.model.Estado;
import consumption.model.Formato;
import consumption.model.ItemConsumption;
import consumption.model.Tier;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.WindowEvent;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public abstract class FormularioItem<T extends ItemConsumption> {

    public static class ErrorCampo extends IllegalArgumentException {
        private final transient Node campo;

        public ErrorCampo(Node campo, String mensaje) {
            super(mensaje);
            this.campo = campo;
        }

        public Node getCampo() {
            return campo;
        }
    }

    @FunctionalInterface
    public interface ComprobadorDuplicado {
        boolean existe(String tipo, String titulo, ItemConsumption propio);
    }

    private static final Set<Estado> CON_AVANCE = EnumSet.of(Estado.EN_PROGRESO, Estado.TERMINADO, Estado.ABANDONADO);
    private static final Set<Estado> CON_TERMINO = EnumSet.of(Estado.TERMINADO, Estado.ABANDONADO);

    private static final String TITULO_NUEVO = "THE MAW TIENE HAMBRE";
    private static final String TITULO_EDICION = "REESCRIBIENDO EL REGISTRO";

    private record Fila(String etiqueta, Node campo, VBox caja, Label error, Set<Estado> visibleEn) {
    }

    private final VBox cuerpo = new VBox(14);
    private final ScrollPane scroll = new ScrollPane(cuerpo);
    private final Label mensaje = new Label();
    private final List<Fila> filas = new ArrayList<>();
    private final Map<Node, List<CamposBorrador.Campo>> clavesBorrador = new LinkedHashMap<>();
    private VBox seccionActual;
    private VBox seccionProgreso;
    private VBox seccionCriterios;
    private boolean irACriterios;
    private T resultado;
    private T original;
    private consumption.data.RepositorioJson repositorioGeneros;
    private List<ItemConsumption> itemsGeneros;
    private Runnable refrescarGeneros = () -> {};
    private CampoGeneros campoGeneros;
    private TextField generoLegado;

    void configurarGeneros(consumption.data.RepositorioJson repositorio, List<ItemConsumption> items, Runnable refrescar) {
        if (!repositorio.usaGeneros()) throw new IllegalArgumentException("Modo de generos inactivo.");
        repositorioGeneros = repositorio; itemsGeneros = items; refrescarGeneros = refrescar;
    }

    protected final boolean usaGeneros() { return campoGeneros != null; }
    protected final List<consumption.model.ReferenciaGenero> referenciasGenero() {
        if (!usaGeneros()) throw new IllegalStateException("Campo de generos inactivo.");
        return campoGeneros.referencias();
    }

    protected void agregarCampoGenero(TextField legado) {
        if (repositorioGeneros == null) { agregarFilaBorrador("GENERO", legado, "GENERO#T0"); return; }
        generoLegado = legado;
        consumption.model.AmbitoGenero ambito;
        try {
            ambito = consumption.model.AmbitoGenero.deTipo(nombreTipo().concat("S"));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Tipo sin biblioteca.");
        }
        campoGeneros = new CampoGeneros(repositorioGeneros, itemsGeneros, ambito,
                original == null ? List.of() : original.getGeneros(),
                () -> { modificado = true; guardarBorradorActual(); }, refrescarGeneros);
        HBox.setHgrow(campoGeneros, Priority.ALWAYS);
        agregarFilaVisual("GENERO", campoGeneros);
    }

    private void persistirBorrador() {
        if (campoGeneros == null) BorradorFormulario.guardar(nombreTipo(), capturarCampos());
        else BorradorFormulario.guardar(nombreTipo(), capturarCampos(), campoGeneros.referencias());
    }


    private final TextField titulo = new TextField();
    private final ToggleGroup grupoEstado = new ToggleGroup();
    private final Map<Estado, ToggleButton> chips = new EnumMap<>(Estado.class);
    private DeslizadorAvance avance;
    private final CampoFecha inicio = new CampoFecha("El inicio");
    private final CampoFecha termino = new CampoFecha("El termino");
    private final CheckBox sinInicio = new CheckBox("SIN REGISTRO");
    private final CheckBox sinTermino = new CheckBox("SIN REGISTRO");
    private final Map<String, FilaCriterio> criterios = new LinkedHashMap<>();
    private final HBox notaViva = new HBox(10);
    private final TextField repeticiones = new TextField("0");
    private final TextArea comentario = new TextArea();
    private final TextField conQuien = new TextField();

    private boolean modificado;
    private boolean descarteConfirmado;
    private final GestorBorrador borrador = new GestorBorrador(
            this::nombreTipo, () -> original == null, this::persistirBorrador, mensaje::setText);
    private ComprobadorDuplicado comprobador;
    private Dialog<ButtonType> dialogo;
    private List<String> hojas;

    private final PortadaFormulario portada = new PortadaFormulario(
            () -> modificado = true, this::mostrarError,
            () -> cuerpo.getScene().getWindow(), this::nombreTipo);

    protected abstract String nombreTipo();
    protected abstract List<String> nombresCriterios();
    protected abstract void agregarCamposPropios();
    protected abstract void cargarPropios(T item);
    protected abstract T crear(String titulo, double nota, Estado estado);
    protected abstract void aplicarPropios(T item);
    protected boolean permiteSuperarCien() {
        return false;
    }
    protected boolean avanceAutomaticoAlTerminar() {
        return true;
    }
    public void setComprobadorDuplicado(ComprobadorDuplicado c) {
        this.comprobador = c;
    }
    public void setIrACriterios(boolean valor) {
        this.irACriterios = valor;
    }

    public Optional<T> mostrar(T existente, List<String> hojas) {
        this.original = existente;
        this.hojas = hojas;

        prepararCampos(existente);
        ButtonType guardar = prepararDialogo(existente);
        Optional<ButtonType> respuesta;
        try {
            respuesta = dialogo.showAndWait();
        } finally {
            borrador.cerrar(descarteConfirmado, modificado);
            portada.limpiarTemporalPortada();
            if (resultado == null) revertirPortadaNoGuardada();
        }
        return respuesta.filter(b -> b == guardar).map(b -> resultado);
    }

    private void prepararCampos(T existente) {
        nuevaSeccion("IDENTIDAD");
        agregarFilaBorrador("TITULO", titulo, "TITULO#T0");
        agregarFilaVisual("ESTADO", crearChipsEstado());

        seccionProgreso = nuevaSeccion("PROGRESO");
        Set<Estado> conAvanceManual = avanceAutomaticoAlTerminar()
                ? EnumSet.of(Estado.EN_PROGRESO, Estado.ABANDONADO) : CON_AVANCE;
        registrarFilaBorrador("AVANCE (%)", crearAvance(), conAvanceManual, List.of());
        registrarFilaBorrador("INICIO", conSinRegistro(inicio, sinInicio), CON_AVANCE,
                List.of(new CamposBorrador.Campo("INICIO#T0", inicio.campoBorrador()),
                        new CamposBorrador.Campo("INICIO#C0", sinInicio)));
        registrarFilaBorrador("TERMINO", conSinRegistro(termino, sinTermino), CON_TERMINO,
                List.of(new CamposBorrador.Campo("TERMINO#T0", termino.campoBorrador()),
                        new CamposBorrador.Campo("TERMINO#C0", sinTermino)));
        repeticiones.setPrefColumnCount(5);
        registrarFilaBorrador("VECES CONSUMIDO", repeticiones, CON_AVANCE,
                List.of(new CamposBorrador.Campo("VECES CONSUMIDO#T0", repeticiones)));
        termino.setMinimo(() -> inicio.valorProperty().get());
        inicio.valorProperty().addListener((obs, antes, ahora) -> { modificado = true; revisarFechas(); });
        termino.valorProperty().addListener((obs, antes, ahora) -> { modificado = true; revisarFechas(); });

        nuevaSeccion("DATOS DE " + nombreTipo());
        agregarCamposPropios();

        nuevaSeccion("PORTADA");
        agregarFilaVisual("IMAGEN", portada.crear(original, hojas));

        seccionCriterios = nuevaSeccion("CRITERIOS · 0 A 10 · N/A SI NO APLICA");
        for (String criterio : nombresCriterios()) {
            FilaCriterio fila = new FilaCriterio();
            fila.valorProperty().addListener((obs, antes, ahora) -> {
                modificado = true;
                actualizarNota();
            });
            criterios.put(criterio, fila);
            agregarFilaVisual(criterio, fila);
        }
        agregarFilaVisual("NOTA FINAL", notaViva);
        nuevaSeccion("COMENTARIO");
        conQuien.setPromptText("Opcional · por ejemplo, Mati");
        conQuien.setTextFormatter(new TextFormatter<String>(cambio ->
                cambio.getControlNewText().length() <= ItemConsumption.MAX_CON_QUIEN ? cambio : null));
        agregarFilaBorrador("CON QUIEN", conQuien, "CON QUIEN#T0");
        comentario.setWrapText(true);
        comentario.setPrefRowCount(4);
        comentario.setPromptText("Opcional · hasta " + ItemConsumption.MAX_COMENTARIO + " caracteres");
        comentario.setTextFormatter(new TextFormatter<String>(cambio ->
                cambio.getControlNewText().length() <= ItemConsumption.MAX_COMENTARIO ? cambio : null));
        HBox.setHgrow(comentario, Priority.ALWAYS);
        agregarFilaBorrador("COMENTARIO", comentario, "COMENTARIO#T0");

        Label contadorComentario = new Label();
        contadorComentario.getStyleClass().add("subtitulo");
        contadorComentario.setPadding(new Insets(0, 0, 0, 160));
        contadorComentario.textProperty().bind(
                comentario.textProperty().length().asString("%d/" + ItemConsumption.MAX_COMENTARIO));
        seccionActual.getChildren().add(contadorComentario);

        if (existente != null) cargar(existente);
        if (generoLegado != null) generoLegado.clear();
        aplicarVisibilidad();
        actualizarNota();
        modificado = false;
    }

    private ButtonType prepararDialogo(T existente) {
        cuerpo.setPadding(new Insets(14));
        cuerpo.getStyleClass().add("cuerpo-form");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPrefViewportWidth(700);
        scroll.setMinWidth(0);
        scroll.setMinHeight(0);
        scroll.setPrefViewportHeight(480);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        mensaje.getStyleClass().add("mensaje-error");
        mensaje.setWrapText(true);
        mensaje.setMaxWidth(680);
        VBox raiz = new VBox(8, scroll, mensaje);

        Label atajoGuardar = new Label("GUARDAR : ENTER");
        Label atajoCancelar = new Label("CANCELAR : ESC");

        atajoGuardar.getStyleClass().add("subtitulo");
        atajoCancelar.getStyleClass().add("subtitulo");

        atajoGuardar.setAlignment(Pos.CENTER);
        atajoCancelar.setAlignment(Pos.CENTER);

        HBox indicaciones = new HBox(10, atajoGuardar, atajoCancelar);
        indicaciones.setAlignment(Pos.CENTER_RIGHT);
        indicaciones.setMaxWidth(Double.MAX_VALUE);

        dialogo = new Dialog<>();
        dialogo.setDialogPane(new DialogPane() {
            @Override
            protected Node createButtonBar() {
                Node barraNativa = super.createButtonBar();

                barraNativa.setStyle("-fx-padding: 0 0 0 0;");
                indicaciones.setPadding(Insets.EMPTY);

                VBox pie = new VBox(0, indicaciones, barraNativa);
                pie.setFillWidth(true);

                return pie;
            }
        });
        dialogo.setTitle((existente == null ? "AGREGAR " : "EDITAR ") + nombreTipo());
        dialogo.setHeaderText((existente == null ? TITULO_NUEVO : TITULO_EDICION) + " · " + nombreTipo());
        dialogo.getDialogPane().getStylesheets().setAll(hojas);
        dialogo.getDialogPane().getStyleClass().add("formulario-item-dialogo");
        dialogo.getDialogPane().setContent(raiz);
        dialogo.setOnShowing(ev -> {
            javafx.stage.Screen pantalla = javafx.stage.Screen.getScreensForRectangle(
                            dialogo.getOwner() == null ? 0 : dialogo.getOwner().getX(),
                            dialogo.getOwner() == null ? 0 : dialogo.getOwner().getY(), 1, 1)
                    .stream().findFirst().orElse(javafx.stage.Screen.getPrimary());
            javafx.geometry.Rectangle2D visible = pantalla.getVisualBounds();
            scroll.setPrefViewportWidth(Math.min(700, Math.max(320, visible.getWidth() - 110)));
            scroll.setPrefViewportHeight(Math.min(480, Math.max(180, visible.getHeight() - 240)));
        });
        ButtonType guardar = new ButtonType("GUARDAR", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancelar = new ButtonType("CANCELAR", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialogo.getDialogPane().getButtonTypes().addAll(guardar, cancelar);

        Button botonGuardar = (Button) dialogo.getDialogPane().lookupButton(guardar);
        botonGuardar.getStyleClass().add("a2-button");
        Button botonCancelar = (Button) dialogo.getDialogPane().lookupButton(cancelar);
        botonCancelar.getStyleClass().add("a2-button");
        botonGuardar.getStyleClass().addAll("boton-dialogo", "boton-accion");
        botonCancelar.getStyleClass().add("boton-dialogo");
        Terminal.corchetes(botonGuardar);
        Terminal.corchetes(botonCancelar);
        atajoGuardar.prefWidthProperty().bind(botonGuardar.widthProperty());
        atajoCancelar.prefWidthProperty().bind(botonCancelar.widthProperty());

        configurarAcciones(existente, botonGuardar, botonCancelar);

        Platform.runLater(titulo::requestFocus);
        if (irACriterios) Platform.runLater(() -> Platform.runLater(this::desplazarACriterios));

        dialogo.setOnShown(ev -> {
            dialogo.getDialogPane().getScene().getWindow()
                    .addEventFilter(WindowEvent.WINDOW_CLOSE_REQUEST, cierre -> {
                        if (!puedeDescartar()) cierre.consume();
                    });
            instalarBorrador();
        });

        Terminal.fondoTematico(dialogo);
        Terminal.prepararCentrado(dialogo);
        return guardar;
    }

    private void configurarAcciones(T existente, Button botonGuardar, Button botonCancelar) {
        botonGuardar.addEventFilter(ActionEvent.ACTION, ev -> {
            limpiarErrores();
            try {
                T construido = construir(existente);
                if (construido == null) {
                    ev.consume();
                } else {
                    resultado = construido;
                }
            } catch (ErrorCampo ex) {
                mostrarError(ex.getCampo(), ex.getMessage());
                ev.consume();
            } catch (IllegalArgumentException ex) {
                mostrarErrorDelModelo(ex.getMessage());
                ev.consume();
            }
        });

        botonCancelar.addEventFilter(ActionEvent.ACTION, ev -> {
            if (!puedeDescartar()) ev.consume();
        });
    }

    public void confirmarPortadaGuardada() {
        portada.confirmarPortadaGuardada();
    }

    public void confirmarBorradorGuardado() {
        borrador.confirmarGuardado();
    }

    public void revertirPortadaNoGuardada() {
        portada.revertirPortadaNoGuardada();
    }

    private void instalarBorrador() {
        if (original != null) return;

        for (Fila fila : filas) {
            CamposBorrador.vigilarNodo(fila.campo(), this::guardarBorradorActual);
        }
        inicio.valorProperty().addListener((o, a, b) -> guardarBorradorActual());
        termino.valorProperty().addListener((o, a, b) -> guardarBorradorActual());
        sinInicio.selectedProperty().addListener((o, a, b) -> guardarBorradorActual());
        sinTermino.selectedProperty().addListener((o, a, b) -> guardarBorradorActual());
        avance.valorProperty().addListener((o, a, b) -> guardarBorradorActual());
        grupoEstado.selectedToggleProperty().addListener((o, a, b) -> guardarBorradorActual());
        criterios.values().forEach(f ->
                f.valorProperty().addListener((o, a, b) -> guardarBorradorActual()));

        borrador.instalar(campoGeneros != null,
                () -> preguntar("Hay un borrador de " + nombreTipo()
                                + " sin guardar. ¿Quieres recuperar lo escrito?",
                        "RECUPERAR", "EMPEZAR DE CERO"),
                this::recuperarBorrador, () -> modificado = true, this::avisarBorradorInvalido);
    }

    private boolean recuperarBorrador(BorradorFormulario.Datos datos) {
        if (campoGeneros != null) {
            var plan = BorradorFormulario.prepararGeneros(datos, repositorioGeneros.bibliotecaGeneros(),
                    datos.campos.getOrDefault("GENERO#T0", ""));
            var elegidos = DialogoRecuperacionGeneros.elegir(dialogo.getDialogPane().getScene().getWindow(),
                    hojas, nombreTipo(), plan);
            if (elegidos.isEmpty()) return false;
            campoGeneros.cargar(repositorioGeneros.recuperarGenerosBorrador(plan, elegidos.get(), itemsGeneros));
            try {
                refrescarGeneros.run();
            } catch (RuntimeException ex) {
                RegistroErrores.notificar(RegistroErrores.Codigo.PRESENTACION_POSTCOMMIT, ex);
            }
        }
        aplicarBorrador(datos.campos);
        return true;
    }

    private void avisarBorradorInvalido(RuntimeException ex) {
        Alert alerta = new Alert(Alert.AlertType.WARNING,
                "No se pudo recuperar el borrador: " + ex.getMessage()
                        + "\nEl archivo se conserva para revisarlo; en esta sesion este formulario "
                        + "no guardara borradores para no pisarlo.",
                ButtonType.OK);
        alerta.setHeaderText(null);
        alerta.initOwner(dialogo.getDialogPane().getScene().getWindow());
        DialogPane panel = alerta.getDialogPane();
        panel.getStylesheets().setAll(hojas);
        panel.setPrefWidth(540);
        Label contenido = new Label(alerta.getContentText());
        contenido.getStyleClass().add("content");
        contenido.setWrapText(true);
        contenido.setPrefWidth(490);
        contenido.setMinHeight(Region.USE_PREF_SIZE);
        panel.setContent(contenido);
        Terminal.fondoTematico(alerta);
        Terminal.prepararCentrado(alerta);
        alerta.showAndWait();
    }

    private void guardarBorradorActual() {
        borrador.programar();
    }

    private List<CamposBorrador.Campo> camposBorrador() {
        List<CamposBorrador.Campo> campos = new ArrayList<>();
        for (Fila fila : filas) {
            if (fila.campo() == campoGeneros) continue;
            List<CamposBorrador.Campo> explicitos = clavesBorrador.get(fila.campo());
            campos.addAll(explicitos == null
                    ? CamposBorrador.historicos(fila.etiqueta(), fila.campo()) : explicitos);
        }
        return campos;
    }

    private Map<String, String> capturarCampos() {
        return CamposBorrador.capturar(camposBorrador(), estadoActual(), avance, criterios);
    }

    private void aplicarBorrador(Map<String, String> datos) {
        CamposBorrador.aplicar(datos, camposBorrador(), chips, avance, criterios);
        aplicarVisibilidad();
        actualizarNota();
    }

    private VBox nuevaSeccion(String nombre) {
        Label cabecera = new Label("// " + nombre);
        cabecera.getStyleClass().add("seccion-form");
        cabecera.setMaxWidth(Double.MAX_VALUE);
        Region linea = new Region();
        linea.getStyleClass().add("seccion-linea");

        HBox encabezado = new HBox(10, cabecera, linea);
        encabezado.setAlignment(Pos.CENTER_LEFT);
        encabezado.setFillHeight(false);
        HBox.setHgrow(linea, Priority.ALWAYS);
        linea.setPrefHeight(1);
        linea.setMaxHeight(1);
        VBox seccion = new VBox(8, encabezado);
        cuerpo.getChildren().add(seccion);
        seccionActual = seccion;
        return seccion;
    }

    protected void agregarFila(String etiqueta, Node campo) {
        registrarFila(etiqueta, campo, null);
    }

    final void agregarFilaBorrador(String etiqueta, TextInputControl campo, String clave) {
        registrarFilaBorrador(etiqueta, campo, null, List.of(new CamposBorrador.Campo(clave, campo)));
    }

    private void agregarFilaVisual(String etiqueta, Node campo) {
        registrarFilaBorrador(etiqueta, campo, null, List.of());
    }

    private void registrarFilaBorrador(String etiqueta, Node campo, Set<Estado> visibleEn,
                                       List<CamposBorrador.Campo> claves) {
        registrarFila(etiqueta, campo, visibleEn);
        clavesBorrador.put(campo, claves);
    }


    private void registrarFila(String etiqueta, Node campo, Set<Estado> visibleEn) {
        Label et = new Label(etiqueta);
        et.getStyleClass().add("etiqueta-form");
        et.setMinWidth(150);
        et.setPrefWidth(150);
        if (campo instanceof TextField campoTexto && campoTexto.getPrefColumnCount() == 12) {
            campoTexto.setPrefColumnCount(28);
        }

        HBox linea = new HBox(10, et, campo);
        linea.setAlignment(campo instanceof CampoGeneros ? Pos.TOP_LEFT : Pos.CENTER_LEFT);
        if (campo instanceof CampoGeneros) et.setPadding(new Insets(9, 0, 0, 0));

        Label error = new Label();
        error.getStyleClass().add("error-campo");
        error.setWrapText(true);
        error.setPadding(new Insets(0, 0, 0, 160));
        error.setVisible(false);
        error.setManaged(false);

        VBox caja = new VBox(2, linea, error);
        seccionActual.getChildren().add(caja);

        Fila fila = new Fila(etiqueta, campo, caja, error, visibleEn);
        filas.add(fila);
        if (campo instanceof TextInputControl texto) {
            texto.textProperty().addListener((obs, antes, ahora) -> {
                modificado = true;
                limpiar(fila);
            });
        }
    }

    private Node crearChipsEstado() {
        FlowPane caja = new FlowPane(6, 6);
        for (Estado e : Estado.values()) {
            ToggleButton chip = new ToggleButton(e.getEtiqueta());
            chip.setToggleGroup(grupoEstado);
            chip.setUserData(e);
            Terminal.corchetes(chip);
            chip.getStyleClass().addAll("chip", e.getClaseCss().replace("estado-", "chip-"));
            chips.put(e, chip);
            caja.getChildren().add(chip);
        }
        grupoEstado.selectedToggleProperty().addListener((obs, antes, ahora) -> {
            if (ahora == null && antes != null) {
                antes.setSelected(true);
            } else {
                modificado = true;
                Estado previo = (antes == null) ? null : (Estado) antes.getUserData();
                Estado nuevo = (ahora == null) ? null : (Estado) ahora.getUserData();
                alCambiarEstado(previo, nuevo);
                aplicarVisibilidad();
            }
        });
        chips.get(Estado.PENDIENTE).setSelected(true);
        return caja;
    }
    private void alCambiarEstado(Estado previo, Estado nuevo) {
        if (nuevo == Estado.TERMINADO) {
            int veces;
            try {
                veces = Integer.parseInt(repeticiones.getText().trim());
            } catch (NumberFormatException ex) {
                veces = 0;
            }
            if (veces < 1) repeticiones.setText("1");
        }
        if (avance != null && previo == Estado.TERMINADO && nuevo == Estado.EN_PROGRESO
                && avanceAutomaticoAlTerminar()) {
            avance.setValor(0);
        }
    }

    private Node crearAvance() {
        avance = new DeslizadorAvance(permiteSuperarCien());
        avance.valorProperty().addListener((obs, antes, ahora) -> {
            modificado = true;
            limpiarDe(avance);
        });
        return avance;
    }

    private Node conSinRegistro(CampoFecha campo, CheckBox casilla) {
        casilla.getStyleClass().add("casilla-sin-registro");
        campo.disableProperty().bind(casilla.selectedProperty());
        casilla.selectedProperty().addListener((obs, antes, ahora) -> {
            modificado = true;
            if (ahora) campo.setValor(null);
            revisarFechas();
        });
        HBox caja = new HBox(14, campo, casilla);
        caja.setAlignment(Pos.CENTER_LEFT);
        return caja;
    }

    private Estado estadoActual() {
        return (Estado) grupoEstado.getSelectedToggle().getUserData();
    }

    private void aplicarVisibilidad() {
        if (seccionProgreso == null) return;
        Estado estado = estadoActual();
        for (Fila f : filas) {
            boolean ver = f.visibleEn() == null || f.visibleEn().contains(estado);
            f.caja().setVisible(ver);
            f.caja().setManaged(ver);
            if (!ver) limpiar(f);
        }
        boolean conProgreso = CON_AVANCE.contains(estado);
        seccionProgreso.setVisible(conProgreso);
        seccionProgreso.setManaged(conProgreso);
    }

    private void actualizarNota() {
        List<Double> valores = criterios.values().stream().map(FilaCriterio::getValor).toList();
        Double calculada = ReglasForm.promedio(valores);
        double anterior = (original == null) ? 0 : original.getNota();

        notaViva.getChildren().clear();
        notaViva.setAlignment(Pos.CENTER_LEFT);
        if (calculada == null && anterior <= 0) {
            Label sin = new Label("SIN NOTA");
            sin.getStyleClass().add("subtitulo");
            notaViva.getChildren().add(sin);
            return;
        }
        double nota = (calculada != null) ? calculada : anterior;
        Label numero = new Label(Formato.decimal(nota));
        numero.getStyleClass().add("nota");
        notaViva.getChildren().addAll(numero, new EtiquetaTier(Tier.de(nota), null));
    }

    private void revisarFechas() {
        limpiarDe(inicio);
        limpiarDe(termino);
        LocalDate desde = inicio.valorProperty().get();
        LocalDate hasta = termino.valorProperty().get();
        if (ReglasForm.fechasInvertidas(desde, hasta)) {
            mostrarError(termino, "El termino no puede ser anterior al inicio.");
        }
    }

    private Fila buscarFila(Node nodo) {
        for (Node n = nodo; n != null; n = n.getParent()) {
            for (Fila f : filas) {
                if (f.campo() == n) return f;
            }
        }
        return null;
    }

    private void mostrarError(Node campo, String texto) {
        Fila fila = buscarFila(campo);
        if (fila == null) {
            mensaje.setText(texto);
            return;
        }
        fila.error().setText("!! " + texto);
        fila.campo().getStyleClass().remove("campo-error");
        fila.campo().getStyleClass().add("campo-error");
        fila.error().setVisible(true);
        fila.error().setManaged(true);
        desplazarHasta(fila);
    }

    private void mostrarErrorDelModelo(String texto) {
        List<Fila> visibles = filas.stream().filter(f -> f.caja().isManaged()).toList();
        int indice = ReglasForm.indiceDeCampo(texto, visibles.stream().map(Fila::etiqueta).toList());
        if (indice >= 0) {
            mostrarError(visibles.get(indice).campo(), texto);
        } else {
            mensaje.setText(texto);
        }
    }

    private void limpiar(Fila fila) {
        fila.error().setText("");
        fila.campo().getStyleClass().remove("campo-error");
        fila.error().setVisible(false);
        fila.error().setManaged(false);
    }

    private void limpiarDe(Node campo) {
        Fila fila = buscarFila(campo);
        if (fila != null) limpiar(fila);
    }

    private void limpiarErrores() {
        mensaje.setText("");
        filas.forEach(this::limpiar);
    }

    private void desplazarACriterios() {
        dialogo.getDialogPane().applyCss();
        dialogo.getDialogPane().layout();
        Bounds enEscena = seccionCriterios.localToScene(seccionCriterios.getBoundsInLocal());
        if (enEscena == null) return;
        double y = cuerpo.sceneToLocal(enEscena).getMinY();
        double recorrido = cuerpo.getHeight() - scroll.getViewportBounds().getHeight();
        if (recorrido > 0) scroll.setVvalue(Math.max(0, Math.min(1, (y - 8) / recorrido)));
    }

    private void desplazarHasta(Fila fila) {
        cuerpo.applyCss();
        cuerpo.layout();
        Bounds enEscena = fila.caja().localToScene(fila.caja().getBoundsInLocal());
        if (enEscena == null) return;
        double y = cuerpo.sceneToLocal(enEscena).getMinY();
        double recorrido = cuerpo.getHeight() - scroll.getViewportBounds().getHeight();
        if (recorrido > 0) scroll.setVvalue(Math.max(0, Math.min(1, y / recorrido)));
    }

    private boolean preguntar(String texto, String si, String no) {
        ButtonType botonSi = new ButtonType(si, ButtonBar.ButtonData.OK_DONE);
        ButtonType botonNo = new ButtonType(no, ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alerta = new Alert(Alert.AlertType.CONFIRMATION, texto, botonSi, botonNo);
        alerta.setTitle("CONFIRMAR");
        alerta.setHeaderText(null);
        alerta.initOwner(dialogo.getDialogPane().getScene().getWindow());
        alerta.getDialogPane().getStylesheets().setAll(hojas);

        Button b1 = (Button) alerta.getDialogPane().lookupButton(botonSi);
        b1.getStyleClass().add("a2-button");
        Button b2 = (Button) alerta.getDialogPane().lookupButton(botonNo);
        b2.getStyleClass().add("a2-button");
        b1.getStyleClass().add("boton-dialogo");
        b2.getStyleClass().addAll("boton-dialogo", "boton-accion");
        Terminal.corchetes(b1);
        Terminal.corchetes(b2);
        alerta.setHeaderText("CONFIRMAR");
        b1.setDefaultButton(false);
        b2.setDefaultButton(true);
        Terminal.dialogo(alerta, "CONFIRMAR", null, null);
        Terminal.fondoTematico(alerta);

        return alerta.showAndWait().filter(b -> b == botonSi).isPresent();
    }

    private boolean puedeDescartar() {
        if (descarteConfirmado) return true;

        if (!modificado) {
            try {
                borrador.descartar();
            } catch (RuntimeException ex) {
                RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_BORRADOR, ex);
                mensaje.setText("!! No se pudo borrar el borrador: " + ex.getMessage());
                return false;
            }
            return true;
        }

        if (preguntar("Hay cambios sin guardar. ¿Descartarlos?",
                "DESCARTAR", "SEGUIR EDITANDO")) {
            try {
                borrador.descartar();
            } catch (RuntimeException ex) {
                RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_BORRADOR, ex);
                mensaje.setText("!! No se pudo borrar el borrador: " + ex.getMessage());
                return false;
            }
            descarteConfirmado = true;
            return true;
        }
        return false;
    }

    private boolean tituloIgual(String a, String b) {
        return a != null && b != null && a.trim().equalsIgnoreCase(b.trim());
    }

    private T construir(T existente) {
        String tituloNuevo = titulo.getText().trim();
        Estado estado = estadoActual();
        boolean conAvance = CON_AVANCE.contains(estado);
        boolean conTermino = CON_TERMINO.contains(estado);

        double porcentaje = conAvance ? avance.getValor() : 0;
        if (estado == Estado.TERMINADO && avanceAutomaticoAlTerminar()) porcentaje = 100;
        boolean sinFechaInicio = conAvance && sinInicio.isSelected();
        boolean sinFechaTermino = conTermino && sinTermino.isSelected();
        LocalDate fechaInicio = (conAvance && !sinFechaInicio) ? inicio.getValor() : null;
        LocalDate fechaTermino = (conTermino && !sinFechaTermino) ? termino.getValor() : null;
        if (ReglasForm.fechasInvertidas(fechaInicio, fechaTermino)) {
            throw new ErrorCampo(termino, "El termino no puede ser anterior al inicio.");
        }

        int vecesConsumido = conAvance ? entero(repeticiones, "Las veces consumidas") : 0;
        if (estado == Estado.TERMINADO && vecesConsumido < 1) vecesConsumido = 1;
        String textoComentario = comentario.getText();

        Map<String, Double> notasCriterios = new LinkedHashMap<>();
        criterios.forEach((nombre, fila) -> notasCriterios.put(nombre, fila.getValor()));

        double notaInicial = existente != null && existente.getCriterios().isEmpty()
                && notasCriterios.values().stream().allMatch(java.util.Objects::isNull)
                ? existente.getNota() : 0;
        T registro = crear(tituloNuevo, notaInicial, estado);
        aplicarComunes(registro, tituloNuevo, estado, porcentaje, fechaInicio, fechaTermino, sinFechaInicio, sinFechaTermino, notasCriterios, vecesConsumido, textoComentario);
        if (existente == null && estado == Estado.TERMINADO) {
            if (vecesConsumido == 1) registro.setFechaPrimeraFinalizacion(fechaTermino);
            registro.agregarFechaTermino(fechaTermino);
        }
        registro.validarCoherencia();
        if (!confirmarDuplicado(registro, existente, tituloNuevo)) return null;

        String ruta = portada.rutaParaGuardar(existente);

        if (existente != null) conservarHistorial(registro, existente, estado, fechaTermino, vecesConsumido);
        registro.setRutaImagen(ruta);
        return registro;
    }

    private boolean confirmarDuplicado(T registro, T existente, String tituloNuevo) {
        boolean tituloCambio = existente == null || !tituloIgual(existente.getTitulo(), tituloNuevo);
        if (comprobador != null && tituloCambio && comprobador.existe(registro.getTipo(), tituloNuevo, existente)) {
            String texto = "Ya tienes «" + tituloNuevo + "» en " + registro.getTipo() + ". ¿Guardar de todas formas?";
            if (!preguntar(texto, "GUARDAR IGUAL", "REVISAR")) return false;
        }
        return true;
    }

    private void conservarHistorial(T registro, T existente, Estado estado, LocalDate fechaTermino, int vecesConsumido) {
        LocalDate primera = existente.getFechaPrimeraFinalizacion();
        if (estado == Estado.TERMINADO && vecesConsumido == 1
                && existente.getVecesConsumido() <= 1) primera = fechaTermino;
        registro.setFechaPrimeraFinalizacion(primera);
        List<LocalDate> fechas = new ArrayList<>(existente.getFechasTermino());
        LocalDate terminoAnterior = existente.getFechaTermino();
        if (estado == Estado.TERMINADO && fechaTermino != null && !fechaTermino.equals(terminoAnterior)) {
            if (terminoAnterior != null) fechas.remove(terminoAnterior);
            fechas.add(fechaTermino);
        } else if (estado == Estado.TERMINADO && fechaTermino == null && terminoAnterior != null) {
            fechas.remove(terminoAnterior);
        }
        registro.setFechasTermino(fechas);
        registro.setNumero(existente.getNumero());
        registro.setFavorito(existente.isFavorito());
    }

    private void aplicarComunes(T item, String t, Estado e, double p,
                                LocalDate ini, LocalDate fin, boolean sinIni, boolean sinFin,
                                Map<String, Double> notas,
                                int veces, String textoComentario) {
        item.setTitulo(t);
        item.setEstado(e);
        item.setPorcentaje(p);
        item.setFechaTermino(null);
        item.setFechaInicio(ini);
        item.setFechaTermino(fin);
        item.setSinFechaInicio(sinIni);
        item.setSinFechaTermino(sinFin);
        item.setVecesConsumido(veces);
        item.setComentario(textoComentario);
        item.setConQuien(conQuien.getText());
        notas.forEach(item::setCriterio);
    }

    private void cargar(T item) {
        titulo.setText(item.getTitulo());
        chips.get(item.getEstado()).setSelected(true);
        avance.setValor(item.getPorcentaje());
        inicio.setValor(item.getFechaInicio());
        termino.setValor(item.getFechaTermino());
        sinInicio.setSelected(item.isSinFechaInicio());
        sinTermino.setSelected(item.isSinFechaTermino());
        repeticiones.setText(String.valueOf(item.getVecesConsumido()));
        comentario.setText(item.getComentario());
        conQuien.setText(item.getConQuien());
        item.getCriterios().forEach((nombre, valor) -> {
            FilaCriterio fila = criterios.get(nombre);
            if (fila != null) fila.setValor(valor);
        });
        cargarPropios(item);
    }

    protected String texto(TextField f) {
        return f.getText().trim();
    }

    protected int entero(TextField f, String campo) {
        try {
            return ReglasForm.leerEntero(f.getText());
        } catch (NumberFormatException ex) {
            throw new ErrorCampo(f, campo + " debe ser un numero entero.");
        }
    }

    protected double decimal(TextField f, String campo) {
        try {
            return ReglasForm.leerDecimal(f.getText());
        } catch (NumberFormatException ex) {
            throw new ErrorCampo(f, campo + " debe ser un numero.");
        }
    }

    protected void normalizarDecimal(TextField f) {
        f.focusedProperty().addListener((obs, antes, ahora) -> {
            if (ahora) return;
            String texto = f.getText().trim();
            if (texto.isEmpty()) return;
            try {
                f.setText(ReglasForm.normalizarDecimal(texto));
            } catch (NumberFormatException ex) {}
        });
    }
}