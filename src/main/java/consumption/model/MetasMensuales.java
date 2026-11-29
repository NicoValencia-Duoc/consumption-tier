package consumption.model;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class MetasMensuales {
    private MetasMensuales() {}

    public enum Categoria { JUEGOS, LIBROS, PELICULAS, SERIES }
    public enum EstadoMeta { SIN_META, PENDIENTE, CUMPLIDA, SUPERADA }
    public enum MotivoNoDisponible { CONFIGURACION_INVALIDA, VERSION_NO_SOPORTADA, DATOS_NO_FIABLES }

    public record Cantidades(int juegos, int libros, int peliculas, int series) {
        public Cantidades {
            validarMeta(juegos);
            validarMeta(libros);
            validarMeta(peliculas);
            validarMeta(series);
        }

        public int de(Categoria categoria) {
            return switch (categoria) {
                case JUEGOS -> juegos;
                case LIBROS -> libros;
                case PELICULAS -> peliculas;
                case SERIES -> series;
            };
        }
    }

    public record Avance(Categoria categoria, int meta, int avance) {
        public Avance {
            Objects.requireNonNull(categoria);
            validarMeta(meta);
            if (avance < 0) throw new IllegalArgumentException("Avance negativo.");
        }

        public int faltantes() { return Math.max(0, meta - avance); }

        public EstadoMeta estado() {
            if (meta == 0) return EstadoMeta.SIN_META;
            if (avance < meta) return EstadoMeta.PENDIENTE;
            return avance == meta ? EstadoMeta.CUMPLIDA : EstadoMeta.SUPERADA;
        }
    }

    public record Resultado(LocalDate fecha, Boolean configurada, MotivoNoDisponible motivo,
                            List<Avance> avances) {
        public Resultado {
            Objects.requireNonNull(fecha);
            avances = List.copyOf(avances);
            if (motivo == null) {
                if (configurada == null || avances.size() != Categoria.values().length)
                    throw new IllegalArgumentException("Resultado de metas incompleto.");
                for (Categoria categoria : Categoria.values()) {
                    Avance avance = avances.get(categoria.ordinal());
                    if (avance.categoria() != categoria || (!configurada && avance.meta() != 0))
                        throw new IllegalArgumentException("Resultado de metas incoherente.");
                }
            } else if (configurada != null || !avances.isEmpty()) {
                throw new IllegalArgumentException("Las metas no disponibles no contienen cantidades.");
            }
        }

        public YearMonth mes() { return YearMonth.from(fecha); }
        public boolean disponible() { return motivo == null; }
        public boolean visible() {
            return disponible() && avances.stream().anyMatch(a -> a.estado() == EstadoMeta.PENDIENTE);
        }
    }

    public static Resultado consultar(LocalDate fecha, Map<YearMonth, Cantidades> configuraciones,
                                      Collection<? extends ItemConsumption> biblioteca) {
        Objects.requireNonNull(fecha);
        Objects.requireNonNull(biblioteca);
        YearMonth mes = YearMonth.from(fecha);
        Cantidades metas = Map.copyOf(configuraciones).get(mes);
        boolean configurada = metas != null;
        if (!configurada) metas = new Cantidades(0, 0, 0, 0);
        int[] conteos = new int[Categoria.values().length];
        var vistos = Collections.newSetFromMap(new IdentityHashMap<ItemConsumption, Boolean>());
        for (ItemConsumption item : biblioteca) {
            Objects.requireNonNull(item);
            if (vistos.add(item) && finalizadoEnMes(item, fecha, mes))
                conteos[categoria(item).ordinal()]++;
        }
        List<Avance> avances = new ArrayList<>();
        for (Categoria categoria : Categoria.values())
            avances.add(new Avance(categoria, metas.de(categoria), conteos[categoria.ordinal()]));
        return new Resultado(fecha, configurada, null, avances);
    }

    public static Resultado noDisponible(LocalDate fecha, MotivoNoDisponible motivo) {
        return new Resultado(fecha, null, Objects.requireNonNull(motivo), List.of());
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

    private static boolean finalizadoEnMes(ItemConsumption item, LocalDate fecha, YearMonth mes) {
        if (item.getVecesConsumido() <= 0) return false;
        for (LocalDate termino : item.getFechasTermino())
            if (pertenece(termino, fecha, mes)) return true;
        return item.getEstado() == Estado.TERMINADO && pertenece(item.getFechaTermino(), fecha, mes);
    }

    private static boolean pertenece(LocalDate termino, LocalDate fecha, YearMonth mes) {
        return termino != null && !termino.isAfter(fecha) && YearMonth.from(termino).equals(mes);
    }

    private static void validarMeta(int meta) {
        if (meta < 0 || meta > 99) throw new IllegalArgumentException("La meta debe estar entre 0 y 99.");
    }
}