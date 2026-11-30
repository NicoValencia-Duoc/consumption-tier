package consumption.model;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import consumption.model.MetasMensuales.Avance;
import consumption.model.MetasMensuales.Cantidades;
import consumption.model.MetasMensuales.Categoria;
import consumption.model.MetasMensuales.MotivoNoDisponible;
import consumption.model.MetasMensuales.Resultado;
import consumption.model.ReglasRuleta.Modalidad;
import consumption.model.ReglasRuleta.Sorteo;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class ReglasRuletaTest {
    private static final LocalDate FECHA = LocalDate.of(2026, 11, 29);
    private static final Set<Categoria> TODOS = Set.copyOf(EnumSet.allOf(Categoria.class));

    private ItemConsumption item(Categoria categoria, Estado estado, String titulo) {
        return switch (categoria) {
            case JUEGOS -> new Juego(titulo, 5, estado, "PC", "Accion", "Estudio", 2020, 0);
            case LIBROS -> new Libro(titulo, 5, estado, "Autor", "Fantasia", 100, 2020);
            case PELICULAS -> new Pelicula(titulo, 5, estado, "Director", "Drama", 90, 2020);
            case SERIES -> new Serie(titulo, 5, estado, "Creador", "Drama", 2020, 1, 10, "Chile");
        };
    }

    private ItemConsumption pendiente(Categoria categoria) {
        return item(categoria, Estado.PENDIENTE, "Igual");
    }

    private Resultado metas(int juegos, int libros, int peliculas, int series) {
        return MetasMensuales.consultar(FECHA, Map.of(YearMonth.from(FECHA),
                new Cantidades(juegos, libros, peliculas, series)), List.of());
    }

    private Set<Categoria> mascara(int bits) {
        Set<Categoria> tipos = EnumSet.noneOf(Categoria.class);
        for (Categoria categoria : Categoria.values())
            if ((bits & (1 << categoria.ordinal())) != 0) tipos.add(categoria);
        return tipos;
    }

    private void tickets(Sorteo sorteo, List<? extends ItemConsumption> esperados, int... pesos) {
        assertEquals(esperados.size(), sorteo.candidatos().size());
        long ticket = 0;
        for (int i = 0; i < pesos.length; i++) {
            assertSame(esperados.get(i), sorteo.candidatos().get(i).item());
            assertEquals(pesos[i], sorteo.candidatos().get(i).peso());
            for (int j = 0; j < pesos[i]; j++) {
                long actual = ticket++;
                assertSame(esperados.get(i), sorteo.elegir(limite -> {
                    assertEquals(sorteo.pesoTotal(), limite);
                    return actual;
                }).orElseThrow());
            }
        }
        assertEquals(ticket, sorteo.pesoTotal());
    }

    @Test
    void C01Elegibilidad256() {
        for (Categoria categoria : Categoria.values()) {
            for (Estado estado : Estado.values()) {
                var registro = item(categoria, estado, "Fixture");
                for (int bits = 0; bits < 16; bits++) {
                    Set<Categoria> tipos = mascara(bits);
                    boolean elegible = estado == Estado.PENDIENTE && tipos.contains(categoria);
                    var sorteo = ReglasRuleta.preparar(List.of(registro), tipos, metas(1, 1, 1, 1));
                    assertEquals(elegible ? 1 : 0, sorteo.candidatos().size());
                    assertEquals(elegible, ReglasRuleta.sigueElegible(registro, List.of(registro), tipos, metas(0, 0, 0, 0)));
                }
            }
        }
    }

    @Test
    void C02VaciosYUnico() {
        var juego = pendiente(Categoria.JUEGOS);
        var fin = item(Categoria.JUEGOS, Estado.TERMINADO, "Terminado");
        var metas = metas(1, 0, 0, 0);
        for (var sorteo : List.of(ReglasRuleta.preparar(List.of(), TODOS, metas),
                ReglasRuleta.preparar(List.of(fin), TODOS, metas),
                ReglasRuleta.preparar(List.of(juego), Set.of(Categoria.LIBROS), metas),
                ReglasRuleta.preparar(List.of(juego), Set.of(), metas))) {
            assertEquals(0, sorteo.pesoTotal());
            assertTrue(sorteo.elegir(n -> fail("No debe usar azar")).isEmpty());
        }
        var unico = ReglasRuleta.preparar(List.of(juego), TODOS, metas);
        assertSame(juego, unico.elegir(n -> fail("No debe usar azar")).orElseThrow());
    }

    @Test
    void C03IdentidadYOrden() {
        var a = pendiente(Categoria.JUEGOS);
        var b = pendiente(Categoria.JUEGOS);
        var c = pendiente(Categoria.LIBROS);
        var metas = metas(0, 0, 0, 0);
        tickets(ReglasRuleta.preparar(List.of(a, a), TODOS, metas), List.of(a), 1);
        tickets(ReglasRuleta.preparar(List.of(a, b), TODOS, metas), List.of(a, b), 1, 1);
        tickets(ReglasRuleta.preparar(List.of(a, a, b, c, b), TODOS, metas), List.of(a, b, c), 1, 1, 1);
        tickets(ReglasRuleta.preparar(List.of(c, b, a, c), TODOS, metas), List.of(c, b, a), 1, 1, 1);
        assertFalse(ReglasRuleta.sigueElegible(a, List.of(b), TODOS, metas));
        assertTrue(ReglasRuleta.sigueElegible(a, List.of(b, a), TODOS, metas));
    }

    @Test
    void C04Pesos16() {
        for (Categoria categoria : Categoria.values()) {
            for (int estado = 0; estado < 4; estado++) {
                List<Avance> avances = new ArrayList<>();
                for (Categoria actual : Categoria.values()) {
                    int meta = actual == categoria && estado != 0 ? 1 : 0;
                    int avance = actual == categoria ? Math.max(0, estado - 1) : 0;
                    avances.add(new Avance(actual, meta, avance));
                }
                var metas = new Resultado(FECHA, true, null, avances);
                var sorteo = ReglasRuleta.preparar(List.of(pendiente(categoria)), TODOS, metas);
                assertEquals(estado == 1 ? 2 : 1, sorteo.pesoTotal());
            }
        }
        var sinCandidatosConPrioridad = metas(1, 0, 0, 0);
        assertTrue(sinCandidatosConPrioridad.visible());
        assertEquals(1, ReglasRuleta.preparar(List.of(pendiente(Categoria.LIBROS)), TODOS,
                sinCandidatosConPrioridad).pesoTotal());
    }

    @Test
    void C05Tickets16() {
        List<ItemConsumption> registros = new ArrayList<>();
        for (Categoria categoria : Categoria.values())
            for (int i = 0; i < (categoria == Categoria.JUEGOS ? 4 : 2); i++) registros.add(pendiente(categoria));
        var sorteo = ReglasRuleta.preparar(registros, TODOS, metas(2, 1, 0, 0));
        tickets(sorteo, registros, 2, 2, 2, 2, 2, 2, 1, 1, 1, 1);
        assertEquals(16, sorteo.pesoTotal());
    }

    @Test
    void C06DistribucionesEspeciales() {
        var a = pendiente(Categoria.JUEGOS);
        var b = pendiente(Categoria.LIBROS);
        var c = pendiente(Categoria.JUEGOS);
        var registros = List.of(a, b, c);
        tickets(ReglasRuleta.preparar(registros, TODOS, metas(0, 0, 0, 0)), registros, 1, 1, 1);
        tickets(ReglasRuleta.preparar(registros, TODOS, metas(1, 1, 1, 1)), registros, 2, 2, 2);
        tickets(ReglasRuleta.preparar(registros, TODOS, metas(0, 0, 1, 0)), registros, 1, 1, 1);
        tickets(ReglasRuleta.preparar(registros, Set.of(Categoria.JUEGOS), metas(1, 0, 0, 0)), List.of(a, c), 2, 2);
    }

    @Test
    void C07MesYLimite() {
        var juego = pendiente(Categoria.JUEGOS);
        var registros = List.of(juego);
        var configuraciones = Map.of(YearMonth.from(FECHA), new Cantidades(99, 0, 0, 0),
                YearMonth.from(FECHA.plusMonths(1)), new Cantidades(0, 1, 0, 0));
        var noviembre = MetasMensuales.consultar(FECHA, configuraciones, registros);
        var diciembre = MetasMensuales.consultar(FECHA.plusMonths(1), configuraciones, registros);
        var noConfigurada = MetasMensuales.consultar(FECHA.minusMonths(1), configuraciones, registros);
        var sorteoAnterior = ReglasRuleta.preparar(registros, TODOS, noviembre);
        assertEquals(99, noviembre.avances().getFirst().faltantes());
        assertEquals(2, sorteoAnterior.pesoTotal());
        assertEquals(1, ReglasRuleta.preparar(registros, TODOS, diciembre).pesoTotal());
        assertFalse(noConfigurada.configurada());
        assertEquals(1, ReglasRuleta.preparar(registros, TODOS, noConfigurada).pesoTotal());
        assertEquals(2, sorteoAnterior.pesoTotal());
    }

    @Test
    void C08Disponibilidad() {
        var juego = pendiente(Categoria.JUEGOS);
        var libro = pendiente(Categoria.LIBROS);
        var registros = List.of(juego, libro);
        for (MotivoNoDisponible motivo : MotivoNoDisponible.values()) {
            var metas = MetasMensuales.noDisponible(FECHA, motivo);
            var sorteo = ReglasRuleta.preparar(registros, TODOS, metas);
            boolean bloqueo = motivo == MotivoNoDisponible.DATOS_NO_FIABLES;
            assertEquals(bloqueo ? Modalidad.BLOQUEADA : Modalidad.SIN_PRIORIDAD, sorteo.modalidad());
            assertEquals(bloqueo ? 0 : 2, sorteo.pesoTotal());
            assertEquals(!bloqueo, ReglasRuleta.sigueElegible(juego, registros, TODOS, metas));
            if (bloqueo) assertTrue(sorteo.elegir(n -> fail("Biblioteca no fiable")).isEmpty());
            else tickets(sorteo, registros, 1, 1);
        }
        var disponible = ReglasRuleta.preparar(registros, TODOS, metas(1, 0, 0, 0));
        assertEquals(Modalidad.PONDERADA, disponible.modalidad());
        tickets(disponible, registros, 2, 1);
    }

    @Test
    void C09AzarYEscala() {
        var registros = IntStream.range(0, 5000).mapToObj(i -> pendiente(Categoria.JUEGOS)).toList();
        var metas = metas(99, 0, 0, 0);
        var sorteo = ReglasRuleta.preparar(registros, TODOS, metas);
        assertEquals(5000, sorteo.candidatos().size());
        assertEquals(10000L, sorteo.pesoTotal());
        var llamadas = new AtomicInteger();
        for (int giro = 0; giro < 2; giro++) {
            var nuevo = ReglasRuleta.preparar(registros, TODOS, metas);
            assertSame(registros.getLast(), nuevo.elegir(n -> {
                llamadas.incrementAndGet();
                assertEquals(10000L, n);
                return n - 1;
            }).orElseThrow());
        }
        assertEquals(2, llamadas.get());
        assertThrows(IllegalArgumentException.class, () -> sorteo.elegir(n -> -1));
        assertThrows(IllegalArgumentException.class, () -> sorteo.elegir(n -> n));
        assertSame(registros.getFirst(), sorteo.elegir(n -> 0).orElseThrow());
        assertSame(registros.get(1), sorteo.elegir(n -> 2).orElseThrow());
    }

    @Test
    void C10SinMutacionesNiFactoresAjenos() {
        Juego juego = (Juego) pendiente(Categoria.JUEGOS);
        var otro = pendiente(Categoria.JUEGOS);
        var registros = new ArrayList<>(List.of(juego, otro));
        var tipos = EnumSet.of(Categoria.JUEGOS);
        var metas = metas(1, 0, 0, 0);
        var anterior = ReglasRuleta.preparar(registros, tipos, metas);
        List<Runnable> cambios = List.of(() -> juego.setNota(5.5), () -> juego.setNota(10),
                () -> juego.setFavorito(true), () -> juego.setGenero("Estrategia"),
                () -> { juego.setVecesConsumido(1); juego.setFechasTermino(List.of(FECHA.minusMonths(1))); });
        for (Runnable cambio : cambios) {
            cambio.run();
            var estado = juego.capturarEstado();
            var snapshot = List.of(juego.getTitulo(), juego.getNota(), juego.getTier(), juego.isFavorito(), juego.getGenero());
            var sorteo = ReglasRuleta.preparar(registros, tipos, metas);
            assertEquals(anterior.candidatos(), sorteo.candidatos());
            assertSame(juego, sorteo.elegir(n -> 0).orElseThrow());
            assertEquals(estado, juego.capturarEstado());
            assertEquals(snapshot, List.of(juego.getTitulo(), juego.getNota(), juego.getTier(), juego.isFavorito(), juego.getGenero()));
            assertEquals(List.of(juego, otro), registros);
            assertEquals(Set.of(Categoria.JUEGOS), tipos);
            assertThrows(UnsupportedOperationException.class, () -> sorteo.candidatos().clear());
        }
        juego.setEstado(Estado.EN_PROGRESO);
        assertFalse(ReglasRuleta.sigueElegible(juego, registros, tipos, metas));
    }
}
