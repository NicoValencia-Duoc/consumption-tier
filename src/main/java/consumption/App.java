package consumption;

import consumption.data.DiarioRestauracion;
import consumption.data.Preferencias;
import consumption.data.RecuperacionDatos;
import consumption.data.RepositorioJson;
import consumption.data.RespaldoAutomatico;
import consumption.model.ItemConsumption;
import consumption.ui.ArranqueTerminal;
import consumption.ui.Efectos;
import consumption.ui.GeometriaVentana;
import consumption.ui.ReproductorMusica;
import consumption.ui.Sonidos;
import consumption.ui.Tema;
import consumption.ui.Terminal;
import consumption.ui.Tipografia;
import consumption.ui.VentanaPrincipal;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.image.Image;
import javafx.stage.Stage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public class App extends Application {

    private Scene scena;
    private Tema tema = Tema.INDUSTRIAL_DIURNO;
    private Preferencias preferencias;
    private ReproductorMusica reproductor;
    private VentanaPrincipal ventana;
    private boolean cargaSegura = false;

    @Override
    public void start(Stage stage) {
        Tipografia.cargar();
        try {
            consumption.data.DiarioZipImagenes.recuperarPendiente();
            DiarioRestauracion.recuperarAntesDeCargar();
        } catch (Exception ex) {
            Alert error = new Alert(Alert.AlertType.ERROR,
                    "Recuperacion A08/A10 incompleta. No se abriran los datos. " + ex.getMessage(), ButtonType.CLOSE);
            error.setTitle("THE MAW — RECUPERACION PENDIENTE");
            prepararRecuperacion(error);
            error.showAndWait();
            Platform.exit();
            return;
        }
        try {
            preferencias = Preferencias.cargar();
        } catch (IllegalStateException ex) {
            Alert error = new Alert(Alert.AlertType.ERROR,
                    "No se pueden cargar las preferencias. El archivo original no se ha "
                            + "sobrescrito. Revise preferencias.json y sus respaldos. "
                            + ex.getMessage(), ButtonType.CLOSE);
            error.setTitle("THE MAW — PREFERENCIAS NO LEGIBLES");
            prepararRecuperacion(error);
            error.showAndWait();
            Platform.exit();
            return;
        }
        tema = Tema.de(preferencias.getTema());

        boolean ensayoGeneros = consumption.data.Rutas.generosAislados();
        if (ensayoGeneros) System.err.println("THE MAW // ENSAYO SINTETICO V2: " + consumption.data.Rutas.BASE);
        RepositorioJson repositorio = consumption.data.Rutas.generosHabilitados()
                ? RepositorioJson.paraGeneros() : new RepositorioJson();
        List<ItemConsumption> items;
        try {
            items = cargarConReconstruccion(repositorio);
        } catch (IllegalStateException errorOriginal) {
            Optional<Path> candidato;
            try {
                candidato = RecuperacionDatos.ultimoRespaldoLegible(repositorio.usaGeneros());
            } catch (IOException ex) {
                candidato = Optional.empty();
            }

            if (candidato.isEmpty()) {
                Alert alerta = new Alert(Alert.AlertType.ERROR,
                        "No se pudo leer datos.json y no se encontro un respaldo "
                                + "automatico legible. NO se modificaron los datos. "
                                + "Cierra THE MAW y conserva la carpeta consumption-personal.",
                        ButtonType.CLOSE);
                alerta.setTitle("THE MAW — RECUPERACION");
                alerta.setHeaderText("NO SE PUDO CARGAR LA BIBLIOTECA");
                prepararRecuperacion(alerta);
                alerta.showAndWait();
                Platform.exit();
                return;
            }

            Path respaldo = candidato.get();
            ButtonType restaurar = new ButtonType("RESTAURAR RESPALDO");
            Alert pregunta = new Alert(Alert.AlertType.CONFIRMATION,
                    "datos.json no se puede leer.\n\n"
                            + "Respaldo disponible: " + respaldo.getFileName() + "\n\n"
                            + "Se guardara una copia del archivo actual y se restaurara "
                            + "solo datos.json. Las imagenes no se tocaran. "
                            + "Los cambios posteriores al respaldo pueden perderse.",
                    restaurar, ButtonType.CANCEL);
            pregunta.setTitle("THE MAW — RECUPERACION");
            pregunta.setHeaderText("RECUPERAR BIBLIOTECA DESDE RESPALDO");

            prepararRecuperacion(pregunta);
            if (pregunta.showAndWait().filter(restaurar::equals).isEmpty()) {
                Platform.exit();
                return;
            }

            Path copia = null;
            try {
                boolean generos = repositorio.usaGeneros();
                try {
                    copia = RecuperacionDatos.restaurarSoloDatos(respaldo, generos);
                } catch (RecuperacionDatos.ConfirmacionMetasRequerida requerida) {
                    Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION,
                            "El respaldo no contiene metas mensuales. Se perderá el historial actual. "
                                    + "Se guardará una copia de emergencia antes de restaurar. ¿Continuar?",
                            ButtonType.OK, ButtonType.CANCEL);
                    confirmar.setTitle("RESTAURAR SIN METAS");
                    confirmar.setHeaderText("RESTAURAR SIN METAS");
                    prepararRecuperacion(confirmar);
                    if (confirmar.showAndWait().filter(b -> b == ButtonType.OK).isEmpty()) {
                        Platform.exit();
                        return;
                    }
                    copia = RecuperacionDatos.restaurarSoloDatos(respaldo, generos, requerida.confirmacion());
                }
                repositorio = generos ? RepositorioJson.paraGeneros() : new RepositorioJson();
                items = repositorio.cargar();
            } catch (IOException | RuntimeException ex) {

                if (copia != null) {
                    try {
                        RecuperacionDatos.revertir(copia);
                    } catch (IOException falloReversion) {
                        ex.addSuppressed(falloReversion);
                    }
                }
                Alert alerta = new Alert(Alert.AlertType.ERROR,
                        "No se completo la recuperacion. Conserva los respaldos "
                                + "y la copia de emergencia. Detalle: " + ex.getMessage(),
                        ButtonType.CLOSE);
                alerta.setTitle("THE MAW — RECUPERACION FALLIDA");
                alerta.setHeaderText("NO SE ABRIRA LA BIBLIOTECA");
                prepararRecuperacion(alerta);
                alerta.showAndWait();
                Platform.exit();
                return;
            }
        }
        cargaSegura = true;

        reproductor = new ReproductorMusica();
        reproductor.volumenProperty().set(preferencias.getVolumen());

        ventana = new VentanaPrincipal(items, repositorio, this::elegirTema, reproductor, preferencias);
        consumption.model.NivelMaw nivelArranque = consumption.model.NivelMaw.de(items);
        int diasArranque = consumption.model.RachaMaw.dias(items, java.time.LocalDate.now());
        ArranqueTerminal.Datos datosArranque = new ArranqueTerminal.Datos(
                (int) items.stream().filter(i -> i.getEstado() != consumption.model.Estado.PENDIENTE).count(),
                (int) items.stream().filter(i -> i.getEstado() == consumption.model.Estado.PENDIENTE).count(),
                nivelArranque.etiqueta(),
                nivelArranque.progreso(consumption.model.NivelMaw.contarTerminados(items)),
                diasArranque, consumption.model.RachaMaw.tier(diasArranque));
        Efectos.configurar(preferencias);
        Sonidos.instalar();
        javafx.scene.layout.StackPane raizArranque = ArranqueTerminal.preparar(
                Efectos.capa(ventana), datosArranque, ventana::notificarIntegridadSiCambio);
        javafx.geometry.Rectangle2D areaInicial = javafx.stage.Screen.getPrimary().getVisualBounds();
        scena = new Scene(raizArranque, areaInicial.getWidth(), areaInicial.getHeight());
        aplicarTema();

        ventana.setAlCambiarEscala(this::aplicarTema);
        ventana.setAlCambiarTitulo(stage::setTitle);
        try (InputStream icono = getClass().getResourceAsStream("/consumption/iconos/icono-app.png")) {
            if (icono != null) stage.getIcons().add(new Image(icono));
        } catch (Exception e) {
            System.err.println("No se pudo cargar el icono de la ventana: " + e.getMessage());
        }
        stage.setScene(scena);
        GeometriaVentana.aplicar(stage, preferencias);
        Terminal.registrarVentanaPrincipal(stage);
        stage.show();
        ArranqueTerminal.iniciar(raizArranque);
        GeometriaVentana.registrar(stage, preferencias);
    }

    private List<ItemConsumption> cargarConReconstruccion(RepositorioJson repositorio) {
        try { return repositorio.cargar(); }
        catch (IllegalStateException original) {
            if (!repositorio.usaGeneros()) throw original;
            final consumption.data.MigracionGeneros.Plan plan;
            try {
                plan = RepositorioJson.prepararReconstruccionGeneros(
                        java.nio.file.Files.readAllBytes(consumption.data.Rutas.DATOS));
            } catch (IOException | RuntimeException fallo) {
                original.addSuppressed(fallo); throw original;
            }
            ButtonType reconstruir = new ButtonType("RECONSTRUIR");
            Alert pregunta = new Alert(Alert.AlertType.CONFIRMATION,
                    "LA BIBLIOTECA DE GENEROS ESTA DAÑADA.\n\n"
                            + "SE PUEDEN RECONSTRUIR LOS TAGS PRESENTES EN REGISTROS VALIDOS. "
                            + "PUEDEN PERDERSE TAGS SIN USO E IDENTIDADES HISTORICAS. "
                            + "SE CONSERVARA UNA COPIA DEL ARCHIVO ORIGINAL. "
                            + "CANCELAR PERMITE EVALUAR UN RESPALDO SIN RECONSTRUIR.",
                    reconstruir, ButtonType.CANCEL);
            pregunta.setTitle("THE MAW // INTEGRIDAD DE GENEROS");
            pregunta.setHeaderText("RECONSTRUCCION AUTORIZADA");
            prepararRecuperacion(pregunta);
            if (pregunta.showAndWait().filter(reconstruir::equals).isEmpty()) throw original;
            try {
                consumption.data.MigracionGeneros.aplicar(plan);
                return repositorio.cargar();
            } catch (RuntimeException fallo) {
                original.addSuppressed(fallo); throw original;
            }
        }
    }

    private void prepararRecuperacion(Alert alerta) {
        alerta.getDialogPane().getStylesheets().setAll(
                getClass().getResource("/consumption/base.css").toExternalForm(),
                getClass().getResource("/consumption/estilo.css").toExternalForm(),
                getClass().getResource(tema.getRecurso()).toExternalForm(),
                getClass().getResource("/consumption/a2.css").toExternalForm());
        Terminal.dialogo(alerta, "RECUPERACION", "boton-accion", null);
    }

    @Override
    public void stop() {
        if (ventana != null) ventana.alCerrar();
        if (reproductor != null) {
            preferencias.setVolumen(reproductor.volumenProperty().get());
            preferencias.guardar();
            reproductor.detener();
        }
        if (cargaSegura) RespaldoAutomatico.crearSiCambio();
    }

    private void elegirTema(Tema nuevo) {
        tema = nuevo;
        aplicarTema();
        preferencias.setTema(nuevo.name());
        preferencias.guardar();
    }

    private void aplicarTema() {
        String base = getClass().getResource("/consumption/base.css").toExternalForm();
        String actual = getClass().getResource(tema.getRecurso()).toExternalForm();
        String estilo = getClass().getResource("/consumption/estilo.css").toExternalForm();
        scena.getStylesheets().setAll(base, estilo, actual, App.class.getResource("/consumption/a2.css").toExternalForm());
        int escala = preferencias.getEscalaTexto();
        if (escala != 100) {
            String recursoEscala = "/consumption/texto-" + escala + ".css";
            java.net.URL cssEscala = getClass().getResource(recursoEscala);

            if (cssEscala != null) {
                scena.getStylesheets().add(cssEscala.toExternalForm());
            } else {
                System.err.println("No se encontro la hoja de escala: " + recursoEscala);
            }
        }
        scena.setFill(javafx.scene.paint.Color.web(tema.getFondo()));
    }

    public static void main(String[] args) {
        launch();
    }
}