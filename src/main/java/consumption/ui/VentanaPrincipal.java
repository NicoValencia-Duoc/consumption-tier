package consumption.ui;

import consumption.data.RegistroErrores;
import consumption.data.AbandonoAutomatico;
import consumption.data.EliminacionTransaccional;
import consumption.data.Papelera;
import consumption.data.Preferencias;
import consumption.data.RepositorioJson;
import consumption.model.Estado;
import consumption.model.GraficosEstadisticas;
import consumption.model.ItemConsumption;
import consumption.model.Juego;
import consumption.model.Libro;
import consumption.model.NivelMaw;
import consumption.model.Numeracion;
import consumption.model.Pelicula;
import consumption.model.RachaMaw;
import consumption.model.Serie;
import consumption.model.Transicion;
import consumption.model.TransicionPersistida;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import javafx.stage.Window;
import javafx.stage.Modality;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class VentanaPrincipal extends VBox {

    private final List<ItemConsumption> items;
    private final RepositorioJson repositorio;
    private final Preferencias preferencias;
    private final FabricaTablas fabricaTablas;
    private final OperacionesFormulario operacionesFormulario;
    private final Cabecera cabecera;
    private final StackPane contenido = new StackPane();
    private String pestanaActual = "INICIO";
    private GraficosEstadisticas.FiltroGenero filtroRanking = GraficosEstadisticas.FiltroGenero.TODOS;
    private final Aviso aviso = new Aviso();
    private final Papelera papelera = new Papelera();
    private final OperacionesRegistros operacionesRegistros;
    private final AccionesDatos datos;
    private final Pane capaEfectos = new Pane();
    private AccionesVisuales acciones;
    private NivelMaw nivelMostrado;
    private boolean celebrarNivel;
    private final PieMaw pie;
    private Runnable alCambiarEscala = () -> {};
    private final Timeline relojRacha = new Timeline(new KeyFrame(Duration.seconds(30), e -> verificarCambioDeDia()));
    private LocalDate fechaRachaMostrada;
    private LocalDate fechaAdvertenciaMostrada;
    private final CoordinadorAbandono abandono;
    private final Deque<NotificacionAbandono> avisosAbandono = new ArrayDeque<>();
    private boolean arranqueFinalizado;
    private boolean cerrada;
    private Alert dialogoAbandono;
    private final Supplier<LocalDate> fechaMetas;
    private int diasRachaMostrados;
    private Consumer<String> alCambiarTitulo = titulo -> {};

    public void setAlCambiarTitulo(Consumer<String> accion) {
        alCambiarTitulo = java.util.Objects.requireNonNull(accion);
        actualizarTitulo();
    }

    private void actualizarTitulo() {
        alCambiarTitulo.accept("THE MAW · " + consumption.model.NivelMaw.de(items).etiqueta()
                + " · " + diasRachaMostrados + " " + (diasRachaMostrados == 1 ? "DIA" : "DIAS"));
    }

    public void setAlCambiarEscala(Runnable accion) { alCambiarEscala = accion; }

    public VentanaPrincipal(List<ItemConsumption> items, RepositorioJson repositorio,
                            Consumer<Tema> alElegirTema, ReproductorMusica reproductor,
                            Preferencias preferencias) {
        this(items, repositorio, alElegirTema, reproductor, preferencias, LocalDate::now);
    }

    VentanaPrincipal(List<ItemConsumption> items, RepositorioJson repositorio,
                     Consumer<Tema> alElegirTema, ReproductorMusica reproductor,
                     Preferencias preferencias, Supplier<LocalDate> fechaMetas) {
        this.fechaMetas = java.util.Objects.requireNonNull(fechaMetas);
        this.items = items;
        this.repositorio = repositorio;
        this.abandono = new CoordinadorAbandono(fecha -> AbandonoAutomatico.evaluar(items, repositorio, fecha),
                this::resultadoAbandono, ex -> errorPresentacionAbandono(ex, 0));
        this.preferencias = preferencias;
        this.fabricaTablas = new FabricaTablas(items, repositorio, preferencias, fechaMetas);
        this.operacionesFormulario = new OperacionesFormulario(items, repositorio);
        this.operacionesRegistros = new OperacionesRegistros(items, repositorio, papelera);
        this.datos = new AccionesDatos(items, repositorio, papelera, aviso,
                () -> getScene().getWindow(), this::hojas, this::recuperacionCompletada);
        if (Numeracion.asignar(items)) repositorio.guardar(items);
        setSpacing(14);
        setPadding(new Insets(20, 28, 20, 28));

        cabecera = new Cabecera(this::mostrar, alElegirTema, preferencias, this::abrirOpciones);
        cabecera.setViewOrder(-1);

        capaEfectos.setMouseTransparent(true);
        capaEfectos.setPickOnBounds(false);
        acciones = new AccionesVisuales(capaEfectos, contenido);
        StackPane zona = new StackPane(contenido, capaEfectos, aviso);
        zona.setMinHeight(0);
        contenido.setMinHeight(0);
        VBox.setVgrow(zona, Priority.ALWAYS);
        pie = new PieMaw(reproductor);
        pie.setMaxWidth(Double.MAX_VALUE);
        getChildren().addAll(cabecera, zona, pie);

        aviso.alOcultarse(() -> Platform.runLater(this::presentarAvisoAbandono));
        abandono.pulso(fechaMetas.get(), true);
        String inicial = preferencias.getUltimaPestana();
        cabecera.marcarActiva(inicial);
        mostrar(inicial);
        relojRacha.setCycleCount(Timeline.INDEFINITE);
        relojRacha.play();
    }

    public void finalizarArranque() {
        notificarIntegridadSiCambio();
        arranqueFinalizado = true;
        Platform.runLater(this::presentarAvisoAbandono);
    }

    private void encolarAvisoAbandono(NotificacionAbandono notificacion) {
        if (notificacion == null || cerrada) return;
        avisosAbandono.addLast(notificacion);
        Platform.runLater(this::presentarAvisoAbandono);
    }

    private void presentarAvisoAbandono() {
        if (cerrada || !arranqueFinalizado || avisosAbandono.isEmpty() || dialogoAbandono != null
                || aviso.estaVisible() || !interaccionSegura()) return;
        NotificacionAbandono notificacion = avisosAbandono.getFirst();
        Alert alerta = new Alert(notificacion.tipo(), notificacion.texto(), ButtonType.OK);
        alerta.setTitle(notificacion.titulo());
        alerta.setHeaderText(null);
        alerta.initOwner(getScene().getWindow());
        alerta.initModality(Modality.WINDOW_MODAL);
        alerta.getDialogPane().getStylesheets().setAll(hojas());
        Terminal.dialogo(alerta, notificacion.titulo(), "boton-accion", null);
        Terminal.fondoTematico(alerta);
        alerta.setOnHidden(e -> {
            dialogoAbandono = null;
            Platform.runLater(this::presentarAvisoAbandono);
        });
        dialogoAbandono = alerta;
        try {
            alerta.show();
            avisosAbandono.removeFirst();
        } catch (RuntimeException ex) {
            dialogoAbandono = null;
            RegistroErrores.notificar(RegistroErrores.Codigo.PRESENTACION_POSTCOMMIT, ex);
        }
    }

    private void errorPresentacionAbandono(RuntimeException ex, int cantidad) {
        RegistroErrores.notificar(RegistroErrores.Codigo.PRESENTACION_POSTCOMMIT, ex);
        encolarAvisoAbandono(NotificacionAbandono.errorPresentacion(cantidad));
    }


    public void notificarIntegridadSiCambio() {
        if (!repositorio.tieneRechazados()) return;
        String huella = repositorio.huellaRechazados();
        if (preferencias.rechazadosYaVistos(huella)) return;
        aviso.mostrar("DATOS PARA REVISAR // CONSULTA OPCIONES");
        try {
            preferencias.marcarRechazadosVistos(huella);
            preferencias.guardar();
        } catch (RuntimeException ex) {
            RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_PREFERENCIAS, ex);
        }
    }

    private void abrirOpciones() {
        DialogoOpciones.mostrar(getScene().getWindow(), getScene().getStylesheets(),
                preferencias, () -> mostrar(pestanaActual), alCambiarEscala,
                datos::abrirPapelera, datos::abrirCarpetaDatos, datos::revisarPortadasHuerfanas,
                datos::crearRespaldo, datos::restaurarRespaldo, this::abrirRechazados, repositorio);
    }

    private void abrirRechazados() {
        DialogoRechazados.mostrar(getScene().getWindow(), getScene().getStylesheets(),
                repositorio, items, this::recuperacionCompletada);
    }


    private void mostrar(String pestana) {
        pestanaActual = pestana;

        if (!pestana.equals(preferencias.getUltimaPestana())) {
            preferencias.setUltimaPestana(pestana);
            preferencias.guardar();
        }

        Node pagina = switch (pestana) {
            case "JUEGOS" -> paginaJuegos();
            case "LIBROS" -> paginaLibros();
            case "PELICULAS" -> paginaPeliculas();
            case "SERIES" -> paginaSeries();
            case "PENDIENTES" -> paginaPendientes();
            case "ESTADISTICAS" -> new PaginaEstadisticas(items, preferencias.getEscalaTexto(), repositorio.usaGeneros(),
                    filtroRanking, f -> filtroRanking = f);
            default -> paginaInicio();
        };
        contenido.getChildren().setAll(pagina);
        fechaAdvertenciaMostrada = fechaMetas.get();
        actualizarContadores();
        actualizarRacha();
        actualizarTitulo();
        verificarNivel();
    }

    private void verificarNivel() {
        NivelMaw actual = NivelMaw.de(items);
        NivelMaw anterior = nivelMostrado;
        nivelMostrado = actual;
        if (celebrarNivel && anterior != null && actual.ordinal() > anterior.ordinal()) {
            acciones.subirNivel(anterior, actual);
        }
    }

    private void actualizarRacha() {
        fechaRachaMostrada = LocalDate.now();
        diasRachaMostrados = RachaMaw.dias(items, fechaRachaMostrada);
        cabecera.actualizarTierRacha(RachaMaw.tier(diasRachaMostrados));
    }

    private void verificarCambioDeDia() {
        LocalDate fecha = fechaMetas.get();
        boolean seguro = interaccionSegura();
        abandono.pulso(fecha, seguro);
        if (seguro && !fecha.equals(fechaAdvertenciaMostrada)) actualizarAdvertencias(fecha);
        if (contenido.getChildren().getFirst() instanceof PaginaInicio inicio) {
            actualizarMetas(inicio);
        }
        presentarAvisoAbandono();
        if (!LocalDate.now().equals(fechaRachaMostrada)) {
            actualizarRacha();
            actualizarTitulo();
        }
    }

    private void actualizarAdvertencias(LocalDate fecha) {
        if (contenido.getChildren().getFirst() instanceof PaginaInicio inicio) inicio.actualizarActividad();
        else if (contenido.getChildren().getFirst() instanceof PaginaTabla<?> tabla) tabla.actualizarActividad();
        fechaAdvertenciaMostrada = fecha;
    }

    private boolean interaccionSegura() {
        if (getScene() == null || getScene().getWindow() == null || !getScene().getWindow().isShowing()
                || Platform.isNestedLoopRunning() || aviso.tieneDeshacerPendiente()) return false;
        if (Window.getWindows().stream().anyMatch(w -> w != getScene().getWindow() && w.isShowing()))
            return false;
        return !(contenido.getChildren().getFirst() instanceof PaginaDetalle detalle)
                || !detalle.tieneCambiosPendientes();
    }

    private void recuperacionCompletada() {
        abandono.solicitar();
        mostrar(pestanaActual);
        Platform.runLater(() -> abandono.pulso(fechaMetas.get(), interaccionSegura()));
    }

    private void resultadoAbandono(AbandonoAutomatico.Resultado resultado) {
        if (!resultado.anomalias().isEmpty())
            RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_ABANDONO, null);
        if (resultado.error() != null)
            RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_ABANDONO, null);
        if (resultado.confirmados().isEmpty() || contenido.getChildren().isEmpty()) {
            encolarAvisoAbandono(NotificacionAbandono.de(resultado));
            return;
        }
        try {
            refrescarAbandonos(resultado);
            encolarAvisoAbandono(NotificacionAbandono.de(resultado));
        } catch (RuntimeException ex) {
            errorPresentacionAbandono(ex, resultado.confirmados().size());
        }
    }

    private void refrescarAbandonos(AbandonoAutomatico.Resultado resultado) {
        Node pagina = contenido.getChildren().getFirst();
        if (pagina instanceof PaginaInicio inicio) inicio.actualizarActividad();
        else if (pagina instanceof PaginaTabla<?> tabla) tabla.actualizarActividad();
        else if (pagina instanceof PaginaDetalle detalle) {
            if (resultado.confirmados().contains(detalle.registro())) verDetalle(detalle.registro());
        } else mostrar(pestanaActual);
        fechaAdvertenciaMostrada = fechaMetas.get();
        actualizarContadores();
        actualizarRacha();
        actualizarTitulo();
    }


    private void actualizarContadores() {
        Map<String, Integer> cantidades = new LinkedHashMap<>();
        cantidades.put("INICIO", items.size());
        cantidades.put("JUEGOS", contar(Juego.class));
        cantidades.put("LIBROS", contar(Libro.class));
        cantidades.put("PELICULAS", contar(Pelicula.class));
        cantidades.put("SERIES", contar(Serie.class));
        cantidades.put("PENDIENTES", (int) items.stream().filter(i -> i.getEstado() == Estado.PENDIENTE).count());
        cabecera.setContadores(cantidades);

        int sinDevorar = cantidades.get("PENDIENTES");
        int devorados = Math.toIntExact(consumption.model.NivelMaw.contarTerminados(items));
        pie.actualizar(devorados, sinDevorar);
    }

    private int contar(Class<? extends ItemConsumption> tipo) {
        return (int) items.stream().filter(tipo::isInstance).count();
    }

    private Node paginaJuegos() {
        PaginaTabla<Juego> p = fabricaTablas.paginaJuegos();
        conectar(p, FormularioJuego::new);
        return p;
    }

    private Node paginaLibros() {
        PaginaTabla<Libro> p = fabricaTablas.paginaLibros();
        conectar(p, FormularioLibro::new);
        return p;
    }

    private Node paginaPeliculas() {
        PaginaTabla<Pelicula> p = fabricaTablas.paginaPeliculas();
        conectar(p, FormularioPelicula::new);
        return p;
    }

    private Node paginaSeries() {
        PaginaTabla<Serie> p = fabricaTablas.paginaSeries();
        conectar(p, FormularioSerie::new);
        return p;
    }

    private Node paginaPendientes() {
        PaginaTabla<ItemConsumption> p = fabricaTablas.paginaPendientes();
        conectarComunes(p);
        p.setAlAgregar(this::agregarPendiente);
        p.setAlEditar(this::editarPendiente);
        return p;
    }

    private <T extends ItemConsumption> void conectarComunes(PaginaTabla<T> pagina) {
        pagina.setAlVerDetalle(this::verDetalle);
        pagina.setAlFavorito(this::alternarFavorito);
        pagina.setAlFavoritosEnLote(this::alternarFavoritosEnLote);
        pagina.setAlEliminar(this::eliminarLote);
        pagina.setAlCambiarEstado((item, transicion) -> cambiarEstado(item, transicion, false));
        pagina.montar();
    }

    private <T extends ItemConsumption> void conectar(PaginaTabla<T> pagina, Supplier<FormularioItem<T>> formulario) {
        conectarComunes(pagina);
        pagina.setAlAgregar(() -> agregarCon(formulario.get()));
        pagina.setAlEditar(seleccionado -> editarCon(formulario.get(), seleccionado));
    }

    private void agregarPendiente() {
        ChoiceDialog<String> eleccion = new ChoiceDialog<>("JUEGO", "JUEGO", "LIBRO", "PELICULA", "SERIE");
        eleccion.setTitle("AGREGAR PENDIENTE");
        eleccion.setHeaderText(null);
        eleccion.setContentText("¿Que quieres agregar?");
        eleccion.getDialogPane().getStylesheets().setAll(hojas());
        Terminal.dialogo(eleccion, "AGREGAR PENDIENTE", "boton-accion", null);

        eleccion.showAndWait().ifPresent(this::agregarDeTipo);
    }

    private void agregarDeTipo(String tipo) {
        agregarCon(operacionesFormulario.formularioPara(tipo));
    }

    private <T extends ItemConsumption> void agregarCon(FormularioItem<T> formulario) {
        abrir(formulario, null).ifPresent(nuevo -> {
            if (guardarFormulario(formulario, null, nuevo)) {
                avisarGuardado(nuevo);
            }
        });
    }

    private void avisarGuardado(ItemConsumption item) {
        acciones.destacar(item, item.getEstado() == Estado.TERMINADO);
        if (item.getEstado() == Estado.PENDIENTE) {
            aviso.mostrar("PENDIENTE GUARDADO");
            return;
        }
        aviso.mostrar(switch (item.getTipo()) {
            case "JUEGOS" -> "JUEGO DEVORADO";
            case "LIBROS" -> "LIBRO DEVORADO";
            case "SERIES" -> "SERIE DEVORADA";
            default -> "PELICULA DEVORADA";
        });
    }

    private void editarPendiente(ItemConsumption item) {
        editarCon(formularioPara(item), item);
    }

    private FormularioItem<? extends ItemConsumption> formularioPara(ItemConsumption item) {
        return operacionesFormulario.formularioPara(item);
    }

    @SuppressWarnings("unchecked")
    private <T extends ItemConsumption> void editarCon(FormularioItem<T> formulario, ItemConsumption item) {
        T anterior = (T) item;
        abrir(formulario, anterior).ifPresent(editado -> {
            if (guardarFormulario(formulario, anterior, editado)) {
                aviso.mostrar("REGISTRO ACTUALIZADO");
                acciones.destacar(editado, false);
            }
        });
    }

    private PaginaInicio paginaInicio() {
        PaginaInicio inicio = new PaginaInicio(items, this::verDetalle, this::agregarDeTipo,
                preferencias.isTarjetasCompactas(), repositorio.usaGeneros(), fechaMetas);
        inicio.configurarMetas(this::abrirMetas, this::abrirRuleta,
                repositorio.consultarMetas(fechaMetas.get(), items));
        inicio.setAlEditar(item -> editarCon(formularioPara(item), item));
        inicio.setAlFavorito(this::alternarFavorito);
        inicio.setAlEliminar(this::eliminarLote);
        inicio.setAlCambiarEstado((item, transicion) -> cambiarEstado(item, transicion, false));
        return inicio;
    }

    private void actualizarMetas(PaginaInicio inicio) {
        inicio.actualizarMetas(repositorio.consultarMetas(fechaMetas.get(), items));
    }

    private void abrirMetas() {
        DialogoMetas.mostrar(hojas(), repositorio.consultarMetas(fechaMetas.get(), items), fechaMetas,
                (mes, cantidades) -> repositorio.guardarMetas(mes, cantidades, fechaMetas.get()));
        if (contenido.getChildren().getFirst() instanceof PaginaInicio inicio) actualizarMetas(inicio);
    }

    private void abrirRuleta() {
        DialogoRuleta.mostrar(hojas(), items,
                        () -> repositorio.consultarMetas(fechaMetas.get(), items), this::empezarDesdeRuleta)
                .ifPresent(this::verDetalle);
        if (contenido.getChildren().getFirst() instanceof PaginaInicio inicio) {
            Node boton = inicio.lookup("#maw-decide");
            if (boton != null) boton.requestFocus();
        }
    }

    private void empezarDesdeRuleta(ItemConsumption item) {
        persistirTransicion(item, Transicion.EMPEZAR, fechaMetas.get());
        try {
            mostrar(pestanaActual);
            aviso.mostrar(ReglasAcciones.textoAviso(Transicion.EMPEZAR));
        } catch (RuntimeException ex) {
            RegistroErrores.notificar(RegistroErrores.Codigo.PRESENTACION_POSTCOMMIT, ex);
            avisar(Alert.AlertType.WARNING,
                    "El cambio de estado se guardo correctamente, pero no se pudo "
                            + "completar la actualizacion de pantalla: " + ex.getMessage());
        }
    }

    private void persistirTransicion(ItemConsumption item, Transicion transicion, LocalDate fecha) {
        TransicionPersistida.ejecutar(item, transicion, fecha, () -> repositorio.guardar(items));
    }


    private void verDetalle(ItemConsumption item) {
        cabecera.marcarActiva("DETALLE");
        contenido.getChildren().setAll(new PaginaDetalle(item,
                () -> repositorio.guardar(items),
                () -> {
                    cabecera.marcarActiva(pestanaActual);
                    mostrar(pestanaActual);
                },
                transicion -> cambiarEstado(item, transicion, true),
                () -> editarDesdeDetalle(item)));
    }

    private void editarDesdeDetalle(ItemConsumption item) {
        int numero = item.getNumero();
        editarCon(formularioPara(item), item);
        ItemConsumption actual = items.stream()
                .filter(i -> i.getNumero() == numero)
                .findFirst().orElse(item);
        verDetalle(actual);
    }
    private void alternarFavoritosEnLote(List<? extends ItemConsumption> lote) {
        try {
            operacionesRegistros.alternarFavoritosEnLote(lote);
        } catch (RuntimeException ex) {
            RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_GUARDADO, ex);
            avisar(Alert.AlertType.ERROR,
                    "No se pudo guardar el lote de favoritos. Se restauraron los estados anteriores: "
                            + ex.getMessage());
        }
    }

    private void alternarFavorito(ItemConsumption item) {
        try {
            operacionesRegistros.alternarFavorito(item);
        } catch (RuntimeException ex) {
            RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_GUARDADO, ex);
            avisar(Alert.AlertType.ERROR,
                    "No se pudo guardar el favorito. Se restauro su estado anterior: "
                            + ex.getMessage());
        }
    }

    private void avisar(Alert.AlertType tipo, String texto) {
        Avisos.mostrar(hojas(), tipo, texto);
    }

    private <T extends ItemConsumption> boolean guardarFormulario(
            FormularioItem<T> formulario, T anterior, T nuevo) {
        if (!operacionesFormulario.guardar(formulario, anterior, nuevo,
                texto -> avisar(Alert.AlertType.ERROR, texto))) return false;
        celebrarNivel = true;
        try {
            mostrar(pestanaActual);
        } catch (RuntimeException ex) {
            RegistroErrores.notificar(RegistroErrores.Codigo.PRESENTACION_POSTCOMMIT, ex);
            avisar(Alert.AlertType.WARNING,
                    "El registro se guardo correctamente, pero no se pudo "
                            + "actualizar la pantalla: " + ex.getMessage());
        } finally {
            celebrarNivel = false;
        }

        return true;
    }

    private boolean confirmarEliminar(List<ItemConsumption> lote) {
        List<String> titulos = lote.stream().map(ItemConsumption::getTitulo).toList();
        Alert alerta = new Alert(Alert.AlertType.CONFIRMATION,
                ReglasAcciones.textoConfirmarEliminar(titulos),
                ButtonType.OK, ButtonType.CANCEL);
        alerta.setTitle("CONFIRMAR");
        alerta.setHeaderText(null);
        alerta.getDialogPane().getStylesheets().setAll(hojas());
        Terminal.dialogo(alerta, "CONFIRMAR ELIMINACION", "boton-peligro", "ELIMINAR");
        return alerta.showAndWait().filter(b -> b == ButtonType.OK).isPresent();
    }
    private void eliminarLote(List<? extends ItemConsumption> seleccion) {
        List<ItemConsumption> lote = new ArrayList<>(seleccion);
        if (lote.isEmpty() || !confirmarEliminar(lote)) return;

        List<javafx.geometry.Bounds> zonasEliminadas = acciones.capturar(lote);
        Set<String> nuevosIds;
        try {
            nuevosIds = EliminacionTransaccional.ejecutar(items, lote, repositorio, papelera);
        } catch (Exception ex) {
            RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_ELIMINACION, ex);
            avisar(Alert.AlertType.ERROR,
                    "No se completo la eliminacion. Si persiste el problema, "
                            + "cierra THE MAW antes de realizar otras operaciones: " + ex.getMessage());
            return;
        }
        try {
            mostrar(pestanaActual);
        } catch (RuntimeException ex) {
            RegistroErrores.notificar(RegistroErrores.Codigo.PRESENTACION_POSTCOMMIT, ex);
            avisar(Alert.AlertType.WARNING,
                    "Los registros se eliminaron, pero no se pudo actualizar la pantalla: "
                            + ex.getMessage());
        }
        acciones.corromper(zonasEliminadas);
        aviso.mostrarConDeshacer(
                ReglasAcciones.textoEliminado(lote.size()),
                () -> {
                    try {
                        if (!operacionesRegistros.deshacer(lote, nuevosIds,
                                getScene().getWindow(), hojas())) return;
                    } catch (Exception ex) {
                        RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_PAPELERA, ex);
                        avisar(Alert.AlertType.ERROR,
                                "No se completo DESHACER. Cierra THE MAW para evitar operaciones "
                                        + "sobre datos posiblemente desactualizados: " + ex.getMessage());
                        javafx.application.Platform.exit();
                        return;
                    }
                    try {
                        recuperacionCompletada();
                        aviso.mostrar(ReglasAcciones.textoRestaurado(lote.size()));
                    } catch (RuntimeException ex) {
                        RegistroErrores.notificar(RegistroErrores.Codigo.PRESENTACION_POSTCOMMIT, ex);
                        avisar(Alert.AlertType.WARNING,
                                "Los registros se recuperaron, pero no se pudo actualizar la pantalla: "
                                        + ex.getMessage());
                    }
                },
                null);
    }

    private void cambiarEstado(ItemConsumption item,
                               Transicion transicion,
                               boolean desdeDetalle) {
        int numero = item.getNumero();
        try {
            persistirTransicion(item, transicion, LocalDate.now());
        } catch (IllegalArgumentException ex) {
            avisar(Alert.AlertType.ERROR, ex.getMessage());
            return;
        } catch (RuntimeException ex) {
            RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_GUARDADO, ex);
            avisar(Alert.AlertType.ERROR,
                    "No se pudo guardar el cambio de estado. Se restauro el estado anterior: "
                            + ex.getMessage());
            return;
        }

        celebrarNivel = transicion == Transicion.TERMINAR;
        try {
            if (transicion == Transicion.TERMINAR) {
                editarParaCalificar(item);
                avisarGuardado(vigente(item, numero));
            } else {
                aviso.mostrar(ReglasAcciones.textoAviso(transicion));
            }

            if (desdeDetalle) {
                verDetalle(vigente(item, numero));
            } else {
                mostrar(pestanaActual);
                if (transicion == Transicion.ABANDONAR) acciones.abandonar(vigente(item, numero));
            }
        } catch (RuntimeException ex) {
            RegistroErrores.notificar(RegistroErrores.Codigo.PRESENTACION_POSTCOMMIT, ex);
            avisar(Alert.AlertType.WARNING,
                    "El cambio de estado se guardo correctamente, pero no se pudo "
                            + "completar la actualizacion de pantalla: " + ex.getMessage());
        } finally {
            celebrarNivel = false;
        }
    }

    private ItemConsumption vigente(ItemConsumption item, int numero) {
        if (items.contains(item)) return item;
        return items.stream()
                .filter(i -> i.getNumero() == numero)
                .findFirst().orElse(item);
    }

    @SuppressWarnings("unchecked")
    private <T extends ItemConsumption> void editarParaCalificar(ItemConsumption item) {
        FormularioItem<T> formulario = (FormularioItem<T>) formularioPara(item);
        formulario.setIrACriterios(true);
        T anterior = (T) item;
        abrir(formulario, anterior).ifPresent(editado ->
                guardarFormulario(formulario, anterior, editado));
    }

    public void alCerrar() {
        cerrada = true;
        avisosAbandono.clear();
        if (dialogoAbandono != null) dialogoAbandono.close();
        abandono.cerrar();
        relojRacha.stop();
        aviso.confirmarPendiente();
    }

    private List<String> hojas() {
        return getScene().getStylesheets();
    }

    private boolean existeDuplicado(String tipo, String titulo, ItemConsumption propio) {
        return operacionesFormulario.existeDuplicado(tipo, titulo, propio);
    }

    private <T extends ItemConsumption> Optional<T> abrir(FormularioItem<T> formulario, T existente) {
        return operacionesFormulario.abrir(formulario, existente, this::hojas, () -> mostrar(pestanaActual));
    }
}