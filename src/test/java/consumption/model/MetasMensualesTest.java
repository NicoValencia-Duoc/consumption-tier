package consumption.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static consumption.model.MetasMensuales.Avance;
import static consumption.model.MetasMensuales.Cantidades;
import static consumption.model.MetasMensuales.Categoria;
import static consumption.model.MetasMensuales.EstadoMeta;
import static consumption.model.MetasMensuales.MotivoNoDisponible;
import static consumption.model.MetasMensuales.Resultado;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MetasMensualesTest {
    private static final LocalDate HOY = LocalDate.of(2026, 11, 29);
    private static final YearMonth NOV = YearMonth.from(HOY);
    private static final Cantidades CEROS = new Cantidades(0, 0, 0, 0);

    private static ItemConsumption item(Categoria tipo, Estado estado) {
        return switch (tipo) {
            case JUEGOS -> new Juego("Sintetico", 8, estado, "PC", "Accion", "Estudio", 2020, 0);
            case LIBROS -> new Libro("Sintetico", 8, estado, "Autor", "Fantasia", 100, 2020);
            case PELICULAS -> new Pelicula("Sintetico", 8, estado, "Director", "Drama", 90, 2020);
            case SERIES -> new Serie("Sintetico", 8, estado, "Creador", "Drama", 2020, 1, 8, "Origen");
        };
    }

    private static ItemConsumption terminado(Categoria tipo, LocalDate fecha) {
        var i = item(tipo, Estado.TERMINADO);
        i.setVecesConsumido(1);
        i.setFechaTermino(fecha);
        return i;
    }

    private static Resultado consultar(LocalDate fecha, List<ItemConsumption> items, Cantidades metas) {
        return MetasMensuales.consultar(fecha, Map.of(YearMonth.from(fecha), metas), items);
    }

    private static int cuenta(LocalDate fecha, ItemConsumption... items) {
        return consultar(fecha, List.of(items), CEROS).avances().getFirst().avance();
    }

    private static List<ItemConsumption> juegos(int n, LocalDate fecha) {
        var lista = new ArrayList<ItemConsumption>();
        for (int i = 0; i<n; i++) lista.add(terminado(Categoria.JUEGOS, fecha));
        return lista;
    }

    @Test
    void c01_01() {
        var fechas = List.of(HOY.withDayOfMonth(1).minusDays(1), HOY.withDayOfMonth(1), HOY, HOY.plusDays(1), HOY.plusDays(2));
        int[] esperados = {0, 1, 1, 0, 0};
        for (int i = 0; i<fechas.size(); i++) assertEquals(esperados[i], cuenta(HOY, terminado(Categoria.JUEGOS,
                fechas.get(i))));
    }
    @Test
    void c01_02() {
        assertEquals(1, cuenta(HOY.plusDays(1), terminado(Categoria.JUEGOS, HOY.plusDays(1))));
    }
    @Test
    void c01_03() {
        var enero = LocalDate.of(2027, 1, 1);
        assertEquals(0, cuenta(enero, terminado(Categoria.JUEGOS, enero.minusDays(1))));
        assertEquals(1, cuenta(enero, terminado(Categoria.JUEGOS, enero)));
    }
    @Test
    void c01_04() {
        for (var f : List.of(LocalDate.of(2024, 2, 29), LocalDate.of(2023, 2, 28))) {
            assertEquals(1, cuenta(f, terminado(Categoria.JUEGOS, f)));
            assertEquals(0, cuenta(f, terminado(Categoria.JUEGOS, f.plusDays(1))));
        }
    }
    @Test
    void c01_05() {
        assertEquals(0, cuenta(HOY, terminado(Categoria.JUEGOS, null)));
    }
    @Test
    void c02_01() {
        for (var tipo : Categoria.values()) {
            var a = terminado(tipo, HOY);
            var b = terminado(tipo, HOY);
            a.setNumero(1);
            b.setNumero(2);
            var r = consultar(HOY, List.of(a, b), CEROS);
            assertEquals(2, r.avances().get(tipo.ordinal()).avance());
            for (var otro:r.avances()) if (otro.categoria() != tipo) assertEquals(0, otro.avance());
        }
    }
    @Test
    void c02_02() {
        var i = terminado(Categoria.JUEGOS, HOY.withDayOfMonth(18));
        i.setVecesConsumido(3);
        i.setFechasTermino(List.of(HOY.withDayOfMonth(3), HOY.withDayOfMonth(18), HOY.withDayOfMonth(18)));
        assertEquals(1, cuenta(HOY, i));
        assertEquals(1, cuenta(HOY, i, i));
    }
    @Test
    void c02_03() {
        var i = terminado(Categoria.JUEGOS, HOY);
        i.setVecesConsumido(2);
        i.agregarFechaTermino(HOY.minusMonths(1));
        assertEquals(1, cuenta(HOY, i));
        assertEquals(1, cuenta(HOY.minusMonths(1), i));
    }
    @Test
    void c02_04() {
        var a = terminado(Categoria.JUEGOS, HOY);
        a.setVecesConsumido(99);
        a.setNumero(1);
        var b = terminado(Categoria.JUEGOS, HOY);
        b.setNumero(2);
        assertEquals(1, cuenta(HOY, a));
        assertEquals(2, cuenta(HOY, a, b));
    }
    @Test
    void c03_01() {
        var i = item(Categoria.JUEGOS, Estado.PENDIENTE);
        Transicion.TERMINAR.aplicar(i, HOY.minusMonths(1));
        Transicion.REPETIR.aplicar(i, HOY.minusDays(1));
        assertEquals(1, cuenta(HOY.minusMonths(1), i));
        Transicion.ABANDONAR.aplicar(i, HOY);
        assertEquals(1, cuenta(HOY.minusMonths(1), i));
        assertEquals(0, cuenta(HOY, i));
    }
    @Test
    void c03_02() {
        for (var estado:List.of(Estado.PENDIENTE, Estado.EN_PROGRESO, Estado.ABANDONADO)) {
            var i = item(Categoria.JUEGOS, estado);
            i.setVecesConsumido(0);
            i.setFechaTermino(HOY);
            assertEquals(0, cuenta(HOY, i));
        }
    }
    @Test
    void c03_03() {
        var legado = item(Categoria.JUEGOS, Estado.TERMINADO);
        legado.setFechaTermino(HOY);
        assertEquals(1, cuenta(HOY, legado));
        legado.setVecesConsumido(5);
        assertTrue(legado.getFechasTermino().isEmpty());
        assertEquals(1, cuenta(HOY, legado));
    }
    @Test
    void c03_04() {
        var i = terminado(Categoria.JUEGOS, null);
        i.setSinFechaTermino(true);
        assertEquals(0, cuenta(HOY, i));
        i.setVecesConsumido(9);
        assertEquals(0, cuenta(HOY, i));
    }
    @Test
    void c03_05() {
        for (var estado:Estado.values()) {
            var i = item(Categoria.JUEGOS, estado);
            i.setVecesConsumido(1);
            i.agregarFechaTermino(HOY);
            assertEquals(1, cuenta(HOY, i));
            i.setVecesConsumido(0);
            assertEquals(0, cuenta(HOY, i));
        }
        var i = item(Categoria.JUEGOS, Estado.ABANDONADO);
        i.setVecesConsumido(2);
        i.setFechaTermino(HOY);
        assertEquals(0, cuenta(HOY, i));
    }
    @Test
    void c04_01() {
        for (int c:new int[] {0, 1, 100}) {
            var a = consultar(HOY, juegos(c, HOY), CEROS).avances().getFirst();
            assertEquals(0, a.meta());
            assertEquals(c, a.avance());
            assertEquals(0, a.faltantes());
            assertEquals(EstadoMeta.SIN_META, a.estado());
        }
    }
    @Test
    void c04_02() {
        var estados = List.of(EstadoMeta.PENDIENTE, EstadoMeta.CUMPLIDA, EstadoMeta.SUPERADA);
        for (int c = 0; c<3; c++) {
            var a = consultar(HOY, juegos(c, HOY), new Cantidades(1, 0, 0, 0)).avances().getFirst();
            assertEquals(1, a.meta());
            assertEquals(c, a.avance());
            assertEquals(c == 0 ? 1:0, a.faltantes());
            assertEquals(estados.get(c), a.estado());
        }
    }
    @Test
    void c04_03() {
        int[] cs = {0, 1, 98, 99, 100, 1000};
        int[] fs = {99, 98, 1, 0, 0, 0};
        for (int k = 0; k<cs.length; k++) {
            int c = cs[k];
            var a = consultar(HOY, juegos(c, HOY), new Cantidades(99, 0, 0, 0)).avances().getFirst();
            assertEquals(99, a.meta());
            assertEquals(c, a.avance());
            assertEquals(fs[k], a.faltantes());
            assertEquals(c<99 ? EstadoMeta.PENDIENTE:c == 99 ? EstadoMeta.CUMPLIDA:EstadoMeta.SUPERADA, a.estado());
        }
        assertThrows(IllegalArgumentException.class, () -> new Cantidades(- 1, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new Cantidades(0, 100, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new Cantidades(0, 0, - 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new Cantidades(0, 0, 0, 100));
    }
    @Test
    void c04_04() {
        var items = juegos(8, HOY);
        for (int k = 0; k<2; k++) items.add(terminado(Categoria.LIBROS, HOY));
        for (int k = 0; k<5; k++) items.add(terminado(Categoria.PELICULAS, HOY));
        var metas = new Cantidades(0, 2, 5, 1);
        assertTrue(consultar(HOY, items, metas).visible());
        items.add(terminado(Categoria.SERIES, HOY));
        assertFalse(consultar(HOY, items, metas).visible());
        assertFalse(consultar(HOY, items, CEROS).visible());
    }
    @Test
    void c04_05() {
        var r = consultar(HOY, List.of(), new Cantidades(1, 2, 3, 4));
        assertEquals(List.of(Categoria.values()), r.avances().stream().map(Avance::categoria).toList());
        assertEquals(List.of(1, 2, 3, 4), r.avances().stream().map(Avance::meta).toList());
    }
    @Test
    void c05_01() {
        var mapa = new HashMap<YearMonth, Cantidades>();
        var r = MetasMensuales.consultar(HOY, mapa, juegos(3, HOY));
        assertFalse(r.configurada());
        assertTrue(mapa.isEmpty());
        assertEquals(3, r.avances().getFirst().avance());
        assertEquals(EstadoMeta.SIN_META, r.avances().getFirst().estado());
        mapa.put(NOV, CEROS);
        assertTrue(MetasMensuales.consultar(HOY, mapa, List.of()).configurada());
    }
    @Test
    void c05_02() {
        var mapa = Map.of(NOV, new Cantidades(2, 5, 1, 3), NOV.plusMonths(2), new Cantidades(3, 4, 5, 6));
        assertEquals(List.of(2, 5, 1, 3), MetasMensuales.consultar(HOY, mapa, List.of()).avances().stream().map(Avance::meta).toList());
        var d = MetasMensuales.consultar(HOY.plusMonths(1), mapa, juegos(1, HOY.plusMonths(1)));
        assertEquals(List.of(0, 0, 0, 0), d.avances().stream().map(Avance::meta).toList());
        assertEquals(1, d.avances().getFirst().avance());
        assertEquals(List.of(3, 4, 5, 6), MetasMensuales.consultar(HOY.plusMonths(2), mapa, List.of()).avances().stream().map(Avance::meta).toList());
    }
    @Test
    void c05_03() {
        var mapa = new HashMap<>(Map.of(NOV, new Cantidades(99, 0, 0, 0)));
        var antes = Map.copyOf(mapa);
        var r = MetasMensuales.consultar(HOY.plusMonths(3), mapa, juegos(2, HOY));
        assertFalse(r.configurada());
        assertFalse(r.visible());
        assertEquals(0, r.avances().getFirst().avance());
        assertEquals(99, MetasMensuales.consultar(HOY, mapa, List.of()).avances().getFirst().meta());
        assertEquals(antes, mapa);
    }
    @Test
    void c06_01() {
        var i = terminado(Categoria.JUEGOS, HOY);
        var estado = i.capturarEstado();
        var metas = new Cantidades(2, 5, 1, 3);
        var r = consultar(HOY, List.of(i), metas);
        assertEquals(r, consultar(HOY, List.of(i), metas));
        assertEquals(HOY, r.fecha());
        assertEquals(NOV, r.mes());
        assertEquals(4, r.avances().size());
        assertEquals(estado, i.capturarEstado());
        assertTrue(r.disponible());
    }
    @Test
    void c06_02() {
        var lista = juegos(1, HOY);
        var mapa = new HashMap<>(Map.of(NOV, new Cantidades(2, 0, 0, 0)));
        var r = MetasMensuales.consultar(HOY, mapa, lista);
        assertThrows(UnsupportedOperationException.class, () -> r.avances().clear());
        lista.clear();
        mapa.clear();
        assertEquals(1, r.avances().getFirst().avance());
        assertEquals(2, r.avances().getFirst().meta());
    }
    @Test
    void c06_03() {
        for (var motivo:MotivoNoDisponible.values()) {
            var r = MetasMensuales.noDisponible(HOY, motivo);
            assertFalse(r.disponible());
            assertEquals(motivo, r.motivo());
            assertTrue(r.avances().isEmpty());
            assertFalse(r.visible());
            assertEquals(HOY, r.fecha());
            assertEquals(NOV, r.mes());
            assertNull(r.configurada());
        }
        assertNull(consultar(HOY, List.of(), CEROS).motivo());
    }
    @Test
    void c06_04(@TempDir Path perfil) throws Exception {
        var datos = perfil.resolve("datos.json");
        var preferencias = perfil.resolve("preferencias.json");
        Files.writeString(datos, "{\"juegos\":[],\"libros\":[],\"peliculas\":[],\"series\":[]}");
        Files.writeString(preferencias, "{}");
        var carpeta = Files.createDirectory(perfil.resolve("respaldos"));
        try (var zip = new ZipOutputStream(Files.newOutputStream(carpeta.resolve("sintetico.zip")))) {
            zip.putNextEntry(new ZipEntry("datos.json"));
            Files.copy(datos, zip);
            zip.closeEntry();
        }
        var antes = manifiesto(perfil);
        var items = juegos(2, HOY);
        var estados = items.stream().map(ItemConsumption::capturarEstado).toList();
        for (int i = 0; i<100; i++) consultar(HOY, items, new Cantidades(3, 0, 0, 0));
        assertEquals(antes, manifiesto(perfil));
        assertEquals(estados, items.stream().map(ItemConsumption::capturarEstado).toList());
    }
    private static Map<String, String> manifiesto(Path p) throws Exception {
        var m = new TreeMap<String, String>();
        try (var paths = Files.walk(p)) {
            for (var f:paths.toList()) m.put(p.relativize(f).toString(), Files.isDirectory(f) ? "DIRECTORIO":HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(f))));
        }
        return m;
    }
}