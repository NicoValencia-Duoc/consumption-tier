package consumption.ui;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class F2ReglasFormTest {
    @Test void decimalFinitoYComa() {
        for (String valor : List.of("NaN", "Infinity", "+Infinity", "-Infinity", "1e309", "-1e309")) {
            assertThrows(NumberFormatException.class, () -> ReglasForm.leerDecimal(valor));
            assertThrows(NumberFormatException.class, () -> ReglasForm.normalizarDecimal(valor));
        }
        assertEquals(12.5, ReglasForm.leerDecimal(" 12,5 "));
        assertEquals(0, ReglasForm.leerDecimal("0"));
        assertEquals(Double.MAX_VALUE, ReglasForm.leerDecimal(Double.toString(Double.MAX_VALUE)));
        assertEquals("12,5", ReglasForm.normalizarDecimal(" 12.5 "));
    }
}
