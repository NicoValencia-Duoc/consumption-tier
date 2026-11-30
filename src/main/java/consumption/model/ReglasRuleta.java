package consumption.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongUnaryOperator;

import consumption.model.MetasMensuales.Categoria;
import consumption.model.MetasMensuales.MotivoNoDisponible;
import consumption.model.MetasMensuales.Resultado;

public final class ReglasRuleta {
    private ReglasRuleta() {}

    public enum Modalidad { PONDERADA, SIN_PRIORIDAD, BLOQUEADA }

    public record Candidato(ItemConsumption item, int peso) {}

    public static final class Sorteo {
        private final Modalidad modalidad;
        private final List<Candidato> candidatos;
        private final long pesoTotal;

        private Sorteo(Modalidad modalidad, List<Candidato> candidatos, long pesoTotal) {
            this.modalidad = modalidad;
            this.candidatos = List.copyOf(candidatos);
            this.pesoTotal = pesoTotal;
        }

        public Modalidad modalidad() { return modalidad; }
        public List<Candidato> candidatos() { return candidatos; }
        public long pesoTotal() { return pesoTotal; }

        public Optional<ItemConsumption> elegir(LongUnaryOperator azar) {
            if (candidatos.isEmpty()) return Optional.empty();
            if (candidatos.size() == 1) return Optional.of(candidatos.getFirst().item());
            long ticket = azar.applyAsLong(pesoTotal);
            if (ticket < 0 || ticket >= pesoTotal) throw new IllegalArgumentException("Ticket fuera de rango.");
            for (Candidato candidato : candidatos) {
                if (ticket < candidato.peso()) return Optional.of(candidato.item());
                ticket -= candidato.peso();
            }
            throw new IllegalStateException("Peso de sorteo incoherente.");
        }
    }

    public static Sorteo preparar(Collection<? extends ItemConsumption> biblioteca,
                                  Set<Categoria> tipos, Resultado metas) {
        Objects.requireNonNull(biblioteca);
        Objects.requireNonNull(tipos);
        Modalidad modalidad = modalidad(metas);
        if (modalidad == Modalidad.BLOQUEADA || tipos.isEmpty())
            return new Sorteo(modalidad, List.of(), 0);
        int[] pesos = new int[Categoria.values().length];
        for (Categoria categoria : Categoria.values()) {
            pesos[categoria.ordinal()] = metas.disponible()
                    && metas.avances().get(categoria.ordinal()).faltantes() > 0 ? 2 : 1;
        }
        var vistos = Collections.newSetFromMap(new IdentityHashMap<ItemConsumption, Boolean>());
        List<Candidato> candidatos = new ArrayList<>();
        long total = 0;
        for (ItemConsumption item : biblioteca) {
            if (item.getEstado() != Estado.PENDIENTE) continue;
            Categoria categoria = categoria(item);
            if (!tipos.contains(categoria) || !vistos.add(item)) continue;
            int peso = pesos[categoria.ordinal()];
            candidatos.add(new Candidato(item, peso));
            total += peso;
        }
        return new Sorteo(modalidad, candidatos, total);
    }

    public static boolean sigueElegible(ItemConsumption elegido, Collection<? extends ItemConsumption> biblioteca,
                                        Set<Categoria> tipos, Resultado metas) {
        if (modalidad(metas) == Modalidad.BLOQUEADA || elegido == null
                || elegido.getEstado() != Estado.PENDIENTE || !tipos.contains(categoria(elegido))) return false;
        for (ItemConsumption item : biblioteca)
            if (item == elegido) return true;
        return false;
    }

    private static Modalidad modalidad(Resultado metas) {
        if (metas.disponible()) return Modalidad.PONDERADA;
        return metas.motivo() == MotivoNoDisponible.DATOS_NO_FIABLES
                ? Modalidad.BLOQUEADA : Modalidad.SIN_PRIORIDAD;
    }

    private static Categoria categoria(ItemConsumption item) {
        return switch (item) {
            case Juego juego -> Categoria.JUEGOS;
            case Libro libro -> Categoria.LIBROS;
            case Pelicula pelicula -> Categoria.PELICULAS;
            case Serie serie -> Categoria.SERIES;
            default -> throw new IllegalArgumentException("Categoria de consumo desconocida.");
        };
    }
}