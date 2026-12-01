package consumption.ui;

import consumption.data.RegistroErrores;
import consumption.data.RepositorioJson;
import consumption.model.Estado;
import consumption.model.ItemConsumption;
import consumption.model.Juego;
import consumption.model.Libro;
import consumption.model.Numeracion;
import consumption.model.Serie;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class OperacionesFormulario {
    private final List<ItemConsumption> items;
    private final RepositorioJson repositorio;

    OperacionesFormulario(List<ItemConsumption> items, RepositorioJson repositorio) {
        this.items = items;
        this.repositorio = repositorio;
    }

    FormularioItem<? extends ItemConsumption> formularioPara(String tipo) {
        return switch (tipo) {
            case "JUEGO" -> new FormularioJuego();
            case "LIBRO" -> new FormularioLibro();
            case "SERIE" -> new FormularioSerie();
            default -> new FormularioPelicula();
        };
    }

    FormularioItem<? extends ItemConsumption> formularioPara(ItemConsumption item) {
        if (item instanceof Juego) return new FormularioJuego();
        if (item instanceof Libro) return new FormularioLibro();
        if (item instanceof Serie) return new FormularioSerie();
        return new FormularioPelicula();
    }

    boolean existeDuplicado(String tipo, String titulo, ItemConsumption propio) {
        String buscado = titulo.trim();
        return items.stream().anyMatch(i -> i != propio
                && i.getTipo().equals(tipo)
                && i.getTitulo().equalsIgnoreCase(buscado));
    }

    <T extends ItemConsumption> Optional<T> abrir(FormularioItem<T> formulario, T existente,
                                                  Supplier<List<String>> hojas, Runnable refrescar) {
        formulario.setComprobadorDuplicado(this::existeDuplicado);
        if (repositorio.usaGeneros()) formulario.configurarGeneros(repositorio, items, refrescar);
        return formulario.mostrar(existente, hojas.get());
    }

    <T extends ItemConsumption> boolean guardar(FormularioItem<T> formulario, T anterior, T nuevo,
                                                Consumer<String> avisarError) {
        int indice = anterior == null ? -1 : items.indexOf(anterior);
        if (anterior != null && indice < 0) {
            formulario.revertirPortadaNoGuardada();
            avisarError.accept("No se encontro el registro original.");
            return false;
        }

        int numeroNuevo = 0;
        if (anterior == null) {
            try {
                numeroNuevo = Numeracion.siguiente(items);
            } catch (IllegalStateException ex) {
                formulario.revertirPortadaNoGuardada();
                avisarError.accept(ex.getMessage());
                return false;
            }
        }

        LocalDate actividadAnterior = nuevo.getFechaUltimoAvance();
        if (nuevo.getEstado() != Estado.EN_PROGRESO) {
            nuevo.setFechaUltimoAvance(null);
        } else if (anterior == null || anterior.getEstado() != Estado.EN_PROGRESO
                || anterior.getPorcentaje() != nuevo.getPorcentaje()) {
            nuevo.setFechaUltimoAvance(LocalDate.now());
        } else {
            nuevo.setFechaUltimoAvance(anterior.getFechaUltimoAvance());
        }

        if (anterior == null) {
            nuevo.setNumero(numeroNuevo);
            items.add(nuevo);
        } else {
            items.set(indice, nuevo);
        }

        try {
            repositorio.guardar(items);
        } catch (RuntimeException ex) {
            RegistroErrores.notificar(RegistroErrores.Codigo.PERSISTENCIA_GUARDADO, ex);
            nuevo.setFechaUltimoAvance(actividadAnterior);
            if (anterior == null) {
                items.remove(nuevo);
            } else {
                items.set(indice, anterior);
            }

            formulario.revertirPortadaNoGuardada();

            avisarError.accept(
                    "No se pudo guardar el registro. Se conservaron los datos anteriores: "
                            + ex.getMessage());
            return false;
        }

        formulario.confirmarPortadaGuardada();
        formulario.confirmarBorradorGuardado();
        return true;
    }
}