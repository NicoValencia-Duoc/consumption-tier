package consumption.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import consumption.model.Estado;
import consumption.model.ItemConsumption;
import consumption.model.Juego;
import consumption.model.Libro;
import consumption.model.Pelicula;
import consumption.model.Serie;
import consumption.model.Transicion;
import consumption.model.TransicionPersistida;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActividadAvanceTest {
    private static final LocalDate HOY = LocalDate.of(2026, 11, 30);
    private static final LocalDate INICIO = HOY.minusDays(45);

    @BeforeEach void preparar() throws Exception {
        PerfilSinteticoMcc.preparar();
    }

    @AfterEach void limpiar() throws Exception {
        PerfilSinteticoMcc.limpiar();
    }

    private List<ItemConsumption> cuatro(Estado estado) {
        return List.of(new Juego("Juego", 8, estado, "PC", "Accion", "Estudio", 2024, 4),
                new Libro("Libro", 8, estado, "Autor", "Fantasia", 200, 2024),
                new Pelicula("Pelicula", 8, estado, "Director", "Drama", 100, 2024),
                new Serie("Serie", 8, estado, "Creador", "Drama", 2024, 2, 12, "Origen"));
    }

    @Test void lecturaLegadaNoInventaFechaNiEscribe() throws Exception {
        var registros = cuatro(Estado.EN_PROGRESO);
        registros.getFirst().setFechaInicio(INICIO);
        var repo = new RepositorioJson();
        repo.cargar();
        repo.guardar(registros);
        byte[] antes = Files.readAllBytes(Rutas.DATOS);
        assertFalse(Files.readString(Rutas.DATOS).contains("fechaUltimoAvance"));
        var leidos = new RepositorioJson().cargar();
        assertEquals(4, leidos.size());
        assertEquals(INICIO, leidos.getFirst().getFechaReferenciaAvance());
        assertTrue(leidos.stream().allMatch(i -> i.getFechaUltimoAvance() == null));
        assertNull(leidos.get(1).getFechaReferenciaAvance());
        assertArrayEquals(antes, Files.readAllBytes(Rutas.DATOS));
    }

    @Test void fechaOpcionalRoundTripCuatroTiposYFormatoDos() throws Exception {
        var registros = cuatro(Estado.EN_PROGRESO);
        for (var i : registros) {
            i.setFechaInicio(INICIO);
            i.setFechaUltimoAvance(HOY);
            i.setPorcentaje(35);
        }
        var legado = new RepositorioJson();
        legado.cargar();
        legado.guardar(registros);
        var leidos = new RepositorioJson().cargar();
        comprobarFechas(leidos);
        var migrado = RepositorioJson.paraGeneros();
        var convertidos = migrado.cargar();
        comprobarFechas(convertidos);
        migrado.guardar(convertidos);
        byte[] antes = Files.readAllBytes(Rutas.DATOS);
        comprobarFechas(RepositorioJson.paraGeneros().cargar());
        assertArrayEquals(antes, Files.readAllBytes(Rutas.DATOS));
    }

    private void comprobarFechas(List<ItemConsumption> leidos) {
        assertEquals(4, leidos.size());
        for (var i : leidos) {
            assertEquals(INICIO, i.getFechaInicio());
            assertEquals(HOY, i.getFechaUltimoAvance());
            assertEquals(HOY, i.getFechaReferenciaAvance());
            assertEquals(35, i.getPorcentaje());
        }
    }

    @Test void fechaInvalidaConservaRegistroRechazado() throws Exception {
        var repo = new RepositorioJson();
        repo.cargar();
        repo.guardar(cuatro(Estado.EN_PROGRESO));
        JsonObject raiz = JsonParser.parseString(Files.readString(Rutas.DATOS)).getAsJsonObject();
        var fila = raiz.getAsJsonArray("juegos").get(0).getAsJsonObject();
        fila.addProperty("fechaUltimoAvance", "2026-02-30");
        Files.writeString(Rutas.DATOS, raiz.toString());
        byte[] antes = Files.readAllBytes(Rutas.DATOS);
        var lector = new RepositorioJson();
        var leidos = lector.cargar();
        assertEquals(3, leidos.size());
        assertEquals(1, lector.cantidadRechazados());
        assertArrayEquals(antes, Files.readAllBytes(Rutas.DATOS));
        lector.guardar(leidos);
        var guardado = JsonParser.parseString(Files.readString(Rutas.DATOS)).getAsJsonObject();
        assertEquals(fila, guardado.getAsJsonArray("juegos").get(0));
    }

    @Test void empezarYAbandonarConservanContrato() {
        for (var i : cuatro(Estado.PENDIENTE)) {
            Transicion.EMPEZAR.aplicar(i, HOY);
            assertEquals(HOY, i.getFechaInicio());
            assertEquals(HOY, i.getFechaUltimoAvance());
            i.setPorcentaje(35);
            i.setComentario("Comentario");
            Transicion.ABANDONAR.aplicar(i, HOY.plusDays(1));
            assertNull(i.getFechaUltimoAvance());
            assertEquals(35, i.getPorcentaje());
            assertEquals("Comentario", i.getComentario());
            assertEquals(0, i.getVecesConsumido());
            assertEquals(HOY.plusDays(1), i.getFechaTermino());
        }
    }

    @Test void repetirMantieneHistorialEInicioNulo() {
        for (var i : cuatro(Estado.PENDIENTE)) {
            Transicion.EMPEZAR.aplicar(i, INICIO);
            Transicion.TERMINAR.aplicar(i, INICIO.plusDays(1));
            assertNull(i.getFechaUltimoAvance());
            var historial = i.getFechasTermino();
            Transicion.REPETIR.aplicar(i, HOY);
            assertNull(i.getFechaInicio());
            assertNull(i.getFechaTermino());
            assertEquals(HOY, i.getFechaUltimoAvance());
            assertEquals(0, i.getPorcentaje());
            assertEquals(1, i.getVecesConsumido());
            assertEquals(historial, i.getFechasTermino());
        }
    }

    @Test void rollbackDeTransicionRestauraFechaYDisco() throws Exception {
        var i = cuatro(Estado.PENDIENTE).getFirst();
        Transicion.EMPEZAR.aplicar(i, INICIO);
        i.setPorcentaje(35);
        var repo = new RepositorioJson();
        repo.cargar();
        repo.guardar(List.of(i));
        var anterior = i.capturarEstado();
        byte[] antes = Files.readAllBytes(Rutas.DATOS);
        assertThrows(IllegalStateException.class, () -> TransicionPersistida.ejecutar(i,
                Transicion.ABANDONAR, HOY, () -> { throw new IllegalStateException("Inyectado"); }));
        assertEquals(anterior, i.capturarEstado());
        assertArrayEquals(antes, Files.readAllBytes(Rutas.DATOS));
        assertThrows(IllegalArgumentException.class, () -> TransicionPersistida.ejecutar(i,
                Transicion.TERMINAR, INICIO.minusDays(1), () -> repo.guardar(List.of(i))));
        assertEquals(anterior, i.capturarEstado());
        assertArrayEquals(antes, Files.readAllBytes(Rutas.DATOS));
    }

    @Test void settersDeLecturaYMetadatosNoRegistranActividad() {
        for (var i : cuatro(Estado.EN_PROGRESO)) {
            i.setFechaInicio(INICIO);
            i.setEstado(i.getEstado());
            i.setPorcentaje(40);
            ValidadorRegistroJson.validar(i);
            assertNull(i.getFechaUltimoAvance());
            i.setFechaUltimoAvance(HOY.minusDays(5));
            i.setTitulo("Editado");
            i.setNota(7);
            i.setComentario("Otro");
            i.setFavorito(true);
            i.setRutaImagen("portada.png");
            ValidadorRegistroJson.validar(i);
            assertEquals(HOY.minusDays(5), i.getFechaUltimoAvance());
        }
    }

    @Test void fechaFuturaSeConservaSinNormalizacion() throws Exception {
        var i = cuatro(Estado.EN_PROGRESO).getFirst();
        i.setFechaInicio(INICIO);
        i.setFechaUltimoAvance(HOY.plusDays(2));
        var repo = new RepositorioJson();
        repo.cargar();
        repo.guardar(List.of(i));
        byte[] antes = Files.readAllBytes(Rutas.DATOS);
        var leido = new RepositorioJson().cargar().getFirst();
        assertEquals(HOY.plusDays(2), leido.getFechaReferenciaAvance());
        assertArrayEquals(antes, Files.readAllBytes(Rutas.DATOS));
    }
}