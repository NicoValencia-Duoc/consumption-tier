package consumption.model;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class F2NumeracionTest {
    private Juego juego(String titulo, int numero) {
        Juego j = new Juego(titulo, 0, Estado.PENDIENTE, "PC", "OTRO", "AUTOR", 2020, 0);
        j.setNumero(numero);
        return j;
    }

    @Test void agotadoNoDesborda() {
        Juego maximo = juego("Maximo", Integer.MAX_VALUE);
        assertThrows(IllegalStateException.class, () -> Numeracion.siguiente(List.of(maximo)));
        assertEquals(Integer.MAX_VALUE, maximo.getNumero());
    }

    @Test void ultimoIdentificadorDisponible() {
        Juego anterior = juego("Anterior", Integer.MAX_VALUE - 1), nuevo = juego("Nuevo", 0);
        assertEquals(Integer.MAX_VALUE, Numeracion.siguiente(List.of(anterior)));
        assertTrue(Numeracion.asignar(List.of(anterior, nuevo)));
        assertEquals(Integer.MAX_VALUE - 1, anterior.getNumero());
        assertEquals(Integer.MAX_VALUE, nuevo.getNumero());
        assertEquals("#2147483647", Numeracion.etiqueta(nuevo.getNumero()));
        assertFalse(Numeracion.asignar(List.of(anterior, nuevo)));
    }

    @Test void loteAgotadoNoMutaNingunRegistro() {
        Juego uno = juego("Uno", 0), existente = juego("Existente", 7), dos = juego("Dos", 0), maximo = juego("Maximo", Integer.MAX_VALUE - 1);
        var items = List.of(uno, existente, dos, maximo);
        assertThrows(IllegalStateException.class, () -> Numeracion.asignar(items));
        assertEquals(List.of(0, 7, 0, Integer.MAX_VALUE - 1), items.stream().map(ItemConsumption::getNumero).toList());
    }

    @Test void maximoSinPendientesNoFallaNiRenumeracion() {
        var items = List.of(juego("Maximo", Integer.MAX_VALUE), juego("Anterior", 17));
        assertFalse(Numeracion.asignar(items));
        assertEquals(List.of(Integer.MAX_VALUE, 17), items.stream().map(ItemConsumption::getNumero).toList());
        assertFalse(Numeracion.asignar(List.of()));
        assertEquals(1, Numeracion.siguiente(List.of()));
    }

    @Test void maximoConPendienteNoMuta() {
        var items = List.of(juego("Maximo", Integer.MAX_VALUE), juego("Pendiente", 0));
        assertThrows(IllegalStateException.class, () -> Numeracion.asignar(items));
        assertEquals(List.of(Integer.MAX_VALUE, 0), items.stream().map(ItemConsumption::getNumero).toList());
    }
}
