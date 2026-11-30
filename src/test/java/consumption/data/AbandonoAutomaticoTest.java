package consumption.data;

import consumption.model.Estado;
import consumption.model.ItemConsumption;
import consumption.model.Juego;
import consumption.model.Libro;
import consumption.model.MetasMensuales;
import consumption.model.NivelMaw;
import consumption.model.Pelicula;
import consumption.model.ReglasAbandono;
import consumption.model.RachaMaw;
import consumption.model.Serie;
import consumption.model.Transicion;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class AbandonoAutomaticoTest {
    private static final LocalDate HOY = LocalDate.of(2026, 11, 30);

    @BeforeEach void preparar() throws Exception { PerfilSinteticoMcc.preparar(); }
    @AfterEach void limpiar() throws Exception { PerfilSinteticoMcc.limpiar(); }

    private List<ItemConsumption> cuatro(Estado estado) {
        return List.of(new Juego("Juego", 8, estado, "PC", "Accion", "Estudio", 2024, 4),
                new Libro("Libro", 8, estado, "Autor", "Fantasia", 200, 2024),
                new Pelicula("Pelicula", 8, estado, "Director", "Drama", 100, 2024),
                new Serie("Serie", 8, estado, "Creador", "Drama", 2024, 2, 12, "Origen"));
    }

    private ItemConsumption vencido() {
        var i = cuatro(Estado.EN_PROGRESO).getFirst();
        i.setFechaInicio(HOY.minusDays(45));
        i.setPorcentaje(35);
        i.setComentario("Preservar");
        return i;
    }

    private static class Contador extends RepositorioJson {
        int escrituras;
        Runnable antes = () -> {};
        @Override void guardarAbandonos(List<ItemConsumption> items) {
            escrituras++;
            antes.run();
            super.guardarAbandonos(items);
        }
    }

    @Test void matriz96() {
        int casos = 0;
        for (Estado estado : Estado.values()) for (var item : cuatro(estado)) {
            if (estado != Estado.PENDIENTE) {
                item.setFechaInicio(HOY.minusDays(60));
                item.setPorcentaje(35);
                if (estado == Estado.TERMINADO || estado == Estado.ABANDONADO)
                    item.setFechaTermino(HOY.minusDays(40));
                if (estado == Estado.TERMINADO) item.setPorcentaje(100);
            }
            for (int dias : List.of(0, 20, 21, 29, 30, 31)) {
                item.setFechaUltimoAvance(HOY.minusDays(dias));
                var previo = item.capturarEstado();
                var esperado = estado != Estado.EN_PROGRESO || dias < 21
                        ? ReglasAbandono.Clasificacion.NORMAL : dias < 30
                        ? ReglasAbandono.Clasificacion.ADVERTENCIA : ReglasAbandono.Clasificacion.VENCIDO;
                var evaluado = ReglasAbandono.evaluar(item, HOY);
                assertEquals(esperado, evaluado.clasificacion());
                assertEquals(previo, item.capturarEstado());
                if (esperado == ReglasAbandono.Clasificacion.ADVERTENCIA)
                    assertEquals(30 - dias, evaluado.restantes());
                if (esperado == ReglasAbandono.Clasificacion.VENCIDO)
                    assertEquals(HOY.minusDays(dias).plusDays(30), evaluado.termino());
                System.out.printf("P01\t%s\t%s\t%d\t%s\tPASS%n", item.getTipo(), estado, dias, esperado);
                casos++;
            }
        }
        assertEquals(96, casos);
    }

    @Test void legadoAusenteFuturoAuxiliarYAnomalia() {
        var i = vencido();
        assertEquals(ReglasAbandono.Clasificacion.VENCIDO, ReglasAbandono.evaluar(i, HOY).clasificacion());
        i.setFechaUltimoAvance(HOY.minusDays(21));
        assertEquals(9, ReglasAbandono.evaluar(i, HOY).restantes());
        i.setFechaUltimoAvance(HOY.plusDays(2));
        assertEquals(ReglasAbandono.Clasificacion.NORMAL, ReglasAbandono.evaluar(i, HOY).clasificacion());
        i.setFechaUltimoAvance(HOY.minusDays(90));
        assertEquals(ReglasAbandono.Clasificacion.ANOMALIA, ReglasAbandono.evaluar(i, HOY).clasificacion());
        i.setFechaInicio(null);
        i.setFechaUltimoAvance(null);
        assertEquals(ReglasAbandono.Clasificacion.NORMAL, ReglasAbandono.evaluar(i, HOY).clasificacion());
    }

    @Test void calendarioYRetroceso() {
        var i = vencido();
        for (LocalDate fecha : List.of(LocalDate.of(2024, 1, 31), LocalDate.of(2023, 12, 20),
                LocalDate.of(2024, 2, 29), LocalDate.of(2025, 2, 1))) {
            i.setFechaInicio(fecha);
            i.setFechaUltimoAvance(fecha);
            var evaluacion = ReglasAbandono.evaluar(i, fecha.plusDays(45));
            assertEquals(fecha.plusDays(30), evaluacion.termino());
            Transicion.ABANDONAR.aplicar(i, evaluacion.termino());
            assertEquals(ReglasAbandono.Clasificacion.NORMAL, ReglasAbandono.evaluar(i, fecha).clasificacion());
            i.setEstado(Estado.EN_PROGRESO);
            i.setFechaTermino(null);
        }
    }

    @Test void loteMixtoUnaEscrituraYVacioNinguna() throws Exception {
        var repo = new Contador();
        repo.cargar();
        var items = new ArrayList<>(cuatro(Estado.EN_PROGRESO));
        for (var i : items) {
            i.setFechaInicio(HOY.minusDays(45));
            i.setPorcentaje(35);
            i.setComentario("Preservar");
        }
        var advertido = vencido();
        advertido.setFechaUltimoAvance(HOY.minusDays(21));
        advertido.setTitulo("Aviso");
        var anomalo = vencido();
        anomalo.setTitulo("Anomalia");
        anomalo.setFechaUltimoAvance(HOY.minusDays(90));
        items.add(advertido);
        items.add(anomalo);
        repo.guardar(items);
        var r = AbandonoAutomatico.evaluar(items, repo, HOY);
        assertNull(r.error());
        assertEquals(4, r.confirmados().size());
        assertEquals(1, r.anomalias().size());
        assertEquals(1, repo.escrituras);
        for (var i : r.confirmados()) {
            assertEquals(Estado.ABANDONADO, i.getEstado());
            assertEquals(HOY.minusDays(15), i.getFechaTermino());
            assertEquals(35, i.getPorcentaje());
            assertEquals("Preservar", i.getComentario());
            assertEquals(0, i.getVecesConsumido());
            assertNull(i.getFechaUltimoAvance());
        }
        var disco = new RepositorioJson().cargar();
        assertEquals(4, disco.stream().filter(i -> i.getEstado() == Estado.ABANDONADO).count());
        byte[] bytes = Files.readAllBytes(Rutas.DATOS);
        assertTrue(AbandonoAutomatico.evaluar(items, repo, HOY).confirmados().isEmpty());
        assertEquals(1, repo.escrituras);
        assertArrayEquals(bytes, Files.readAllBytes(Rutas.DATOS));
    }

    @Test void revalidaIdentidadEstadoYFecha() {
        var a = vencido();
        var b = vencido();
        var c = vencido();
        var d = vencido();
        var items = new ArrayList<>(List.of(a, b, c, d));
        var repo = new Contador() {
            boolean primera = true;
            @Override void exigirEvaluacionSegura() {
                super.exigirEvaluacionSegura();
                if (primera) {
                    primera = false;
                    items.remove(a);
                    b.setFechaUltimoAvance(HOY);
                    Transicion.ABANDONAR.aplicar(c, HOY);
                }
            }
        };
        repo.cargar();
        repo.guardar(items);
        var r = AbandonoAutomatico.evaluar(items, repo, HOY);
        assertEquals(List.of(d), r.confirmados());
        assertEquals(Estado.EN_PROGRESO, a.getEstado());
        assertEquals(Estado.EN_PROGRESO, b.getEstado());
        assertEquals(1, repo.escrituras);
    }

    @Test void falloMutacionRestauraLote() throws Exception {
        var primero = vencido();
        var fallo = new Juego("Fallo", 8, Estado.EN_PROGRESO, "PC", "Accion", "Estudio", 2024, 4) {
            @Override public void setFechaTermino(LocalDate fecha) {
                if (fecha != null) throw new IllegalStateException("Mutacion inyectada");
                super.setFechaTermino(fecha);
            }
        };
        fallo.setFechaInicio(HOY.minusDays(45));
        var items = List.<ItemConsumption>of(primero, fallo);
        var repo = new Contador();
        repo.cargar();
        repo.guardar(List.of(primero));
        byte[] previo = Files.readAllBytes(Rutas.DATOS);
        var estados = items.stream().map(ItemConsumption::capturarEstado).toList();
        var r = AbandonoAutomatico.evaluar(items, repo, HOY);
        assertNotNull(r.error());
        assertTrue(r.confirmados().isEmpty());
        assertEquals(0, repo.escrituras);
        assertEquals(estados, items.stream().map(ItemConsumption::capturarEstado).toList());
        assertArrayEquals(previo, Files.readAllBytes(Rutas.DATOS));
        assertFalse(r.recuperacionIncierta());
        assertTrue(r.anteriorVerificado());
    }

    @Test void falloGuardadoYConflictoDuranteLote() throws Exception {
        var repo = new Contador();
        repo.cargar();
        var items = List.of(vencido(), vencido());
        repo.guardar(items);
        byte[] previo = Files.readAllBytes(Rutas.DATOS);
        var estados = items.stream().map(ItemConsumption::capturarEstado).toList();
        repo.antes = () -> { throw new IllegalStateException("Guardado inyectado"); };
        var r = AbandonoAutomatico.evaluar(items, repo, HOY);
        assertNotNull(r.error());
        assertTrue(r.confirmados().isEmpty());
        assertFalse(r.recuperacionIncierta());
        assertEquals(estados, items.stream().map(ItemConsumption::capturarEstado).toList());
        assertArrayEquals(previo, Files.readAllBytes(Rutas.DATOS));
        repo.antes = () -> {
            try { Files.writeString(Rutas.DATOS, "{}"); }
            catch (Exception ex) { throw new IllegalStateException(ex); }
        };
        r = AbandonoAutomatico.evaluar(items, repo, HOY);
        assertTrue(r.recuperacionIncierta());
        assertFalse(r.anteriorVerificado());
        assertTrue(r.confirmados().isEmpty());
        assertEquals(estados, items.stream().map(ItemConsumption::capturarEstado).toList());
        assertEquals("{}", Files.readString(Rutas.DATOS));
        assertThrows(IllegalStateException.class, () -> repo.guardar(items));
    }

    @Test void cargaBarreraYConflictoPrevio() throws Exception {
        var i = vencido();
        var items = List.of(i);
        var repo = new Contador();
        assertNotNull(AbandonoAutomatico.evaluar(items, repo, HOY).error());
        repo.cargar();
        repo.guardar(items);
        byte[] previo = Files.readAllBytes(Rutas.DATOS);
        Files.createDirectory(Rutas.DIARIO_ACTIVO);
        assertNotNull(AbandonoAutomatico.evaluar(items, repo, HOY).error());
        Files.delete(Rutas.DIARIO_ACTIVO);
        var zipActivo = Rutas.BASE.resolve("diario-zip-imagenes-b03/active");
        Files.createDirectories(zipActivo);
        assertNotNull(AbandonoAutomatico.evaluar(items, repo, HOY).error());
        Files.delete(zipActivo);
        assertArrayEquals(previo, Files.readAllBytes(Rutas.DATOS));
        Files.writeString(Rutas.DATOS, "{}");
        assertNotNull(AbandonoAutomatico.evaluar(items, repo, HOY).error());
        assertEquals("{}", Files.readString(Rutas.DATOS));
        assertEquals(Estado.EN_PROGRESO, i.getEstado());
        assertEquals(0, repo.escrituras);
    }

    @Test void formatoDosPersisteAbandono() {
        var legado = new RepositorioJson();
        legado.cargar();
        legado.guardar(List.of(vencido()));
        var repo = RepositorioJson.paraGeneros();
        var items = repo.cargar();
        var r = AbandonoAutomatico.evaluar(items, repo, HOY);
        assertNull(r.error());
        assertEquals(1, r.confirmados().size());
        var leido = RepositorioJson.paraGeneros().cargar().getFirst();
        assertEquals(Estado.ABANDONADO, leido.getEstado());
        assertEquals(HOY.minusDays(15), leido.getFechaTermino());
        assertEquals(items.getFirst().getGeneros(), leido.getGeneros());
    }

    @Test void rechazadosBloqueanAutomatismoSinAlterarArchivo() throws Exception {
        var repo = new Contador();
        repo.cargar();
        repo.guardar(List.of(vencido(), vencido()));
        var raiz = com.google.gson.JsonParser.parseString(Files.readString(Rutas.DATOS)).getAsJsonObject();
        raiz.getAsJsonArray("juegos").get(1).getAsJsonObject()
                .addProperty("fechaUltimoAvance", "2026-02-30");
        Files.writeString(Rutas.DATOS, raiz.toString());
        byte[] previo = Files.readAllBytes(Rutas.DATOS);
        var items = repo.cargar();
        assertEquals(1, items.size());
        assertEquals(1, repo.cantidadRechazados());
        assertNotNull(AbandonoAutomatico.evaluar(items, repo, HOY).error());
        assertEquals(0, repo.escrituras);
        assertEquals(Estado.EN_PROGRESO, items.getFirst().getEstado());
        assertArrayEquals(previo, Files.readAllBytes(Rutas.DATOS));
    }

    @Test void historialMetasRachaNivelYMetadatosIntactos() throws Exception {
        var item = cuatro(Estado.PENDIENTE).getFirst();
        Transicion.EMPEZAR.aplicar(item, HOY.minusDays(75));
        Transicion.TERMINAR.aplicar(item, HOY.minusDays(45));
        Transicion.REPETIR.aplicar(item, HOY.minusDays(40));
        item.setPorcentaje(35);
        item.setNota(7);
        item.setComentario("Historial intacto");
        item.setFavorito(true);
        item.setRutaImagen("sintetica.png");
        var historial = item.getFechasTermino();
        var items = List.of(item);
        var repo = new Contador();
        repo.cargar();
        repo.guardar(items);
        repo.guardarMetas(YearMonth.from(HOY), new MetasMensuales.Cantidades(2, 3, 4, 5), HOY);
        var metas = repo.consultarMetas(HOY, items);
        int racha = RachaMaw.dias(items, HOY);
        var nivel = NivelMaw.de(items);
        var r = AbandonoAutomatico.evaluar(items, repo, HOY);
        assertNull(r.error());
        assertEquals(1, r.confirmados().size());
        assertEquals(1, repo.escrituras);
        var lector = new RepositorioJson();
        var leidos = lector.cargar();
        var i = leidos.getFirst();
        assertEquals(Estado.ABANDONADO, i.getEstado());
        assertEquals(historial, i.getFechasTermino());
        assertEquals(1, i.getVecesConsumido());
        assertEquals(7, i.getNota());
        assertEquals("Historial intacto", i.getComentario());
        assertEquals("sintetica.png", i.getRutaImagen());
        assertTrue(i.isFavorito());
        assertEquals(35, i.getPorcentaje());
        assertEquals(racha, RachaMaw.dias(leidos, HOY));
        assertEquals(nivel, NivelMaw.de(leidos));
        assertEquals(metas, lector.consultarMetas(HOY, leidos));
    }

    @Test void permisosRealesConservanLoteYDisco() throws Exception {
        assumeTrue(Rutas.BASE.getFileSystem().supportedFileAttributeViews().contains("posix"),
                "Prueba de permisos POSIX no disponible.");
        var repo = new Contador();
        repo.cargar();
        var items = List.of(vencido(), vencido());
        repo.guardar(items);
        byte[] previo = Files.readAllBytes(Rutas.DATOS);
        var estados = items.stream().map(ItemConsumption::capturarEstado).toList();
        var permisos = Files.getPosixFilePermissions(Rutas.BASE);
        try {
            Files.setPosixFilePermissions(Rutas.BASE, PosixFilePermissions.fromString("r-x------"));
            assumeTrue(!Files.isWritable(Rutas.BASE), "Usuario con privilegios de escritura extraordinarios.");
            var r = AbandonoAutomatico.evaluar(items, repo, HOY);
            assertNotNull(r.error());
            assertTrue(r.confirmados().isEmpty());
            assertFalse(r.recuperacionIncierta());
            assertEquals(estados, items.stream().map(ItemConsumption::capturarEstado).toList());
            assertArrayEquals(previo, Files.readAllBytes(Rutas.DATOS));
            assertEquals(1, repo.escrituras);
        } finally {
            Files.setPosixFilePermissions(Rutas.BASE, permisos);
        }
    }

}