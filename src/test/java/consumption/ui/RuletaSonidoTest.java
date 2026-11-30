package consumption.ui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuletaSonidoTest {
    @Test void pulsoOriginalBreveDeterministaYAcotado() {
        byte[] datos = SintesisSonidos.ruleta();
        assertEquals((int) (SintesisSonidos.TASA * 32 / 1000.0) * 2, datos.length);
        assertArrayEquals(datos, SintesisSonidos.ruleta());
        assertFalse(java.util.Arrays.equals(datos, SintesisSonidos.tecla(32, 0.23, 1170)));
        int pico = 0;
        for (int i = 0; i < datos.length; i += 2) {
            short muestra = (short) ((datos[i] & 0xFF) | (datos[i + 1] << 8));
            pico = Math.max(pico, Math.abs(muestra));
        }
        assertTrue(pico > 500 && pico < 0.23 * Short.MAX_VALUE);
        assertEquals(0, datos[0]);
        assertEquals(0, datos[1]);
    }
}