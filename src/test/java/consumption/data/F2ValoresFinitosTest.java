package consumption.data;

import consumption.model.Estado;
import consumption.model.Juego;
import consumption.model.Libro;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class F2ValoresFinitosTest {
    @BeforeEach void preparar() throws IOException { PerfilSinteticoMcc.preparar(); }
    @AfterEach void limpiar() throws IOException { PerfilSinteticoMcc.limpiar(); }

    @Test void modeloRechazaSinMutacionYConservaLimites() {
        var juego = new Juego("Juego", 8, Estado.EN_PROGRESO, "PC", "Accion", "Estudio", 2026, 12.5);
        juego.setPorcentaje(150);
        var criterio = juego.getNombresCriterios().getFirst();
        juego.setCriterio(criterio, 7.5);
        var estado = juego.capturarEstado();
        for (double valor : List.of(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertThrows(IllegalArgumentException.class, () -> juego.setNota(valor));
            assertThrows(IllegalArgumentException.class, () -> juego.setPorcentaje(valor));
            assertThrows(IllegalArgumentException.class, () -> juego.setCriterio(criterio, valor));
            assertThrows(IllegalArgumentException.class, () -> juego.setHorasJugadas(valor));
            assertEquals(estado, juego.capturarEstado());
            assertEquals(12.5, juego.getHorasJugadas());
            assertEquals(7.5, juego.getCriterios().get(criterio));
        }
        juego.setCriterio(criterio, null);
        assertTrue(juego.getCriterios().isEmpty());
        juego.setNota(10);
        juego.setPorcentaje(200);
        juego.setHorasJugadas(Double.MAX_VALUE);
        assertEquals(10, juego.getNota());
        assertEquals(200, juego.getPorcentaje());
        assertEquals(Double.MAX_VALUE, juego.getHorasJugadas());
        var libro = new Libro("Libro", 8, Estado.EN_PROGRESO, "Autor", "Genero", 100, 2026);
        libro.setPorcentaje(100);
        assertThrows(IllegalArgumentException.class, () -> libro.setPorcentaje(101));
        assertEquals(100, libro.getPorcentaje());
    }

    @Test void rechazoNoCambiaDatosPersistidos() throws IOException {
        var repositorio = new RepositorioJson();
        repositorio.cargar();
        var juego = new Juego("Juego", 8, Estado.EN_PROGRESO, "PC", "Accion", "Estudio", 2026, 12.5);
        juego.setSinFechaInicio(true);
        juego.setPorcentaje(30);
        repositorio.guardar(List.of(juego));
        byte[] antes = Files.readAllBytes(Rutas.DATOS);
        assertThrows(IllegalArgumentException.class, () -> juego.setHorasJugadas(Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> juego.setNota(Double.NaN));
        assertArrayEquals(antes, Files.readAllBytes(Rutas.DATOS));
        var recargado = (Juego) new RepositorioJson().cargar().getFirst();
        assertEquals(8, recargado.getNota());
        assertEquals(12.5, recargado.getHorasJugadas());
        assertEquals(30, recargado.getPorcentaje());
    }
}
