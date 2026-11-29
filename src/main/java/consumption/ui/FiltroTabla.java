package consumption.ui;

import consumption.data.EstadoTabla;
import consumption.data.Preferencias;
import consumption.model.AmbitoGenero;
import consumption.model.BibliotecaGeneros;
import consumption.model.ConsultaGeneros;
import consumption.model.Estado;
import consumption.model.ItemConsumption;
import consumption.model.NombreGenero;
import consumption.model.TagGenero;

import javafx.collections.transformation.FilteredList;
import javafx.geometry.Pos;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

final class FiltroTabla<T extends ItemConsumption> {
    private final String nombreTipo;
    private final Preferencias preferencias;
    private final EstadoTabla recordado;
    private final FilteredList<T> filtrada;
    private final BooleanSupplier restaurando;
    private final Runnable alFiltrar;
    private final HBox controles;

    private final CampoBusqueda buscador = new CampoBusqueda();
    private final ComboBox<String> filtroEstado = new ComboBox<>();
    private final ComboBox<String> filtroGenero = new ComboBox<>();
    private final MenuButton filtroGeneros = new MenuButton("TODOS");
    private final boolean modoGeneros;
    private final Map<String, CheckBox> opcionesGeneros = new LinkedHashMap<>();
    private final Map<String, TagGenero> tagsFiltro = new LinkedHashMap<>();
    private final Set<String> seleccionGeneros = new HashSet<>();
    private final CheckBox soloFavoritos = new CheckBox("★ SOLO FAVORITOS");

    FiltroTabla(String nombreTipo, List<T> items, Preferencias preferencias,
                EstadoTabla recordado, BibliotecaGeneros biblioteca, FilteredList<T> filtrada,
                BooleanSupplier restaurando, Runnable alFiltrar) {
        this.nombreTipo = nombreTipo;
        this.preferencias = preferencias;
        this.recordado = recordado;
        this.modoGeneros = biblioteca != null;
        this.filtrada = filtrada;
        this.restaurando = restaurando;
        this.alFiltrar = alFiltrar;
        buscador.setPromptText("buscar --titulo");
        HBox.setHgrow(buscador, Priority.ALWAYS);

        filtroEstado.getItems().add("TODOS");
        for (Estado e : Estado.values()) filtroEstado.getItems().add(e.getEtiqueta());
        filtroEstado.setValue("TODOS");

        if (modoGeneros) prepararFiltroGeneros(biblioteca);
        else {
            filtroGenero.getItems().add("TODOS");
            items.stream().map(ItemConsumption::getGenero).distinct()
                    .sorted(String.CASE_INSENSITIVE_ORDER).forEach(filtroGenero.getItems()::add);
            filtroGenero.setValue("TODOS");
        }

        buscador.textProperty().addListener((obs, antes, ahora) -> aplicarFiltros());
        filtroEstado.setOnAction(e -> {
            aplicarFiltros();
            guardarFiltros();
        });
        filtroGenero.setOnAction(e -> {
            aplicarFiltros();
            guardarFiltros();
        });
        soloFavoritos.setOnAction(e -> {
            aplicarFiltros();
            guardarFiltros();
        });

        controles = new HBox(10, buscador, new Label("ESTADO"), filtroEstado,
                new Label("GENERO"), modoGeneros ? filtroGeneros : filtroGenero, soloFavoritos);
        controles.setAlignment(Pos.CENTER_LEFT);
    }

    HBox controles() {
        return controles;
    }

    boolean modoGeneros() {
        return modoGeneros;
    }

    void restaurar() {
        if (filtroEstado.getItems().contains(recordado.getFiltroEstado())) {
            filtroEstado.setValue(recordado.getFiltroEstado());
        }
        if (modoGeneros) restaurarFiltroGeneros();
        else if (filtroGenero.getItems().contains(recordado.getFiltroGenero())) {
            filtroGenero.setValue(recordado.getFiltroGenero());
        }
        soloFavoritos.setSelected(recordado.isSoloFavoritos());
        aplicarFiltros();
    }

    void guardarSiSaneado() {
        if (modoGeneros && (recordado.getFiltrosGeneros() == null
                || !new HashSet<>(recordado.getFiltrosGeneros()).equals(seleccionGeneros))) guardarFiltros();
    }

    private void guardarFiltros() {
        if (restaurando.getAsBoolean()) return;
        recordado.setFiltroEstado(filtroEstado.getValue());
        if (modoGeneros) recordado.setFiltrosGeneros(seleccionGeneros.stream().sorted().toList());
        else recordado.setFiltroGenero(filtroGenero.getValue());
        recordado.setSoloFavoritos(soloFavoritos.isSelected());
        preferencias.guardar();
    }

    private void prepararFiltroGeneros(BibliotecaGeneros biblioteca) {
        filtroGeneros.getStyleClass().addAll("filtro", "a2-button");
        filtroGeneros.setMinWidth(Region.USE_PREF_SIZE);
        Terminal.corchetes(filtroGeneros);
        MenuItem limpiar = new MenuItem("TODOS (LIMPIAR)");
        limpiar.setOnAction(e -> {
            seleccionGeneros.clear();
            opcionesGeneros.values().forEach(c -> c.setSelected(false));
            cambioFiltroGeneros();
        });
        filtroGeneros.getItems().add(limpiar);
        boolean mixto = "PENDIENTES".equals(nombreTipo);
        for (AmbitoGenero ambito : AmbitoGenero.values()) {
            if (!mixto && ambito != AmbitoGenero.deTipo(nombreTipo)) continue;
            for (TagGenero tag : biblioteca.activos(ambito)) {
                String id = tag.id().toString();
                String nombre = NombreGenero.mostrar(tag.nombre());
                CheckBox opcion = new CheckBox(mixto ? nombre + " · " + ambito.etiqueta() : nombre);
                opcion.setWrapText(true);
                opcion.setMaxWidth(300);
                opcion.setOnAction(e -> {
                    if (opcion.isSelected()) seleccionGeneros.add(id);
                    else seleccionGeneros.remove(id);
                    cambioFiltroGeneros();
                });
                filtroGeneros.getItems().add(new CustomMenuItem(opcion, false));
                opcionesGeneros.put(id, opcion);
                tagsFiltro.put(id, tag);
            }
        }
    }

    private void restaurarFiltroGeneros() {
        seleccionGeneros.clear();
        List<String> ids = recordado.getFiltrosGeneros();
        if (ids != null) ids.stream().filter(tagsFiltro::containsKey).forEach(seleccionGeneros::add);
        else if (!"TODOS".equals(recordado.getFiltroGenero())) {
            String clave = NombreGenero.clave(recordado.getFiltroGenero());
            var compatibles = tagsFiltro.values().stream().filter(t -> t.clave().equals(clave)).toList();
            if (compatibles.size() == 1) seleccionGeneros.add(compatibles.getFirst().id().toString());
        }
        opcionesGeneros.forEach((id, c) -> c.setSelected(seleccionGeneros.contains(id)));
        actualizarTextoFiltroGeneros();
    }

    private void actualizarTextoFiltroGeneros() {
        filtroGeneros.setText(seleccionGeneros.isEmpty() ? "TODOS" : seleccionGeneros.size() + " SEL.");
        filtroGeneros.setTooltip(seleccionGeneros.isEmpty() ? null : new Tooltip(tagsFiltro.entrySet().stream()
                .filter(e -> seleccionGeneros.contains(e.getKey()))
                .map(e -> NombreGenero.mostrar(e.getValue().nombre()) + " · " + e.getValue().ambito().etiqueta())
                .collect(Collectors.joining("\n"))));
    }

    private void cambioFiltroGeneros() {
        actualizarTextoFiltroGeneros();
        aplicarFiltros();
        guardarFiltros();
    }

    void aplicarFiltros() {
        String texto = buscador.getText().trim().toLowerCase(Locale.ROOT);
        String estado = filtroEstado.getValue();
        String genero = filtroGenero.getValue();
        ConsultaGeneros consulta = ConsultaGeneros.analizar(modoGeneros ? buscador.getText() : "");
        buscador.consultaInvalida(modoGeneros && !consulta.valida());
        Set<UUID> idsSeleccionados = seleccionGeneros.stream().map(tagsFiltro::get)
                .map(TagGenero::id).collect(Collectors.toSet());

        filtrada.setPredicate(i ->
                (modoGeneros ? consulta.coincideTabla(i) : (texto.isEmpty() || i.getTitulo().toLowerCase(Locale.ROOT).contains(texto)))
                        && (estado == null || estado.equals("TODOS") || i.getEstado().getEtiqueta().equals(estado))
                        && (modoGeneros ? (idsSeleccionados.isEmpty() || i.getGeneros().stream()
                        .anyMatch(r -> idsSeleccionados.contains(r.id())))
                        : (genero == null || genero.equals("TODOS") || i.getGenero().equals(genero)))
                        && (!soloFavoritos.isSelected() || i.isFavorito()));

        alFiltrar.run();
    }

}