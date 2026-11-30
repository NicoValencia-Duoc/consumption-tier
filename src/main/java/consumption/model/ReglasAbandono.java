package consumption.model;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public final class ReglasAbandono {
    public enum Clasificacion { NORMAL, ADVERTENCIA, VENCIDO, ANOMALIA }

    public record Evaluacion(Clasificacion clasificacion, LocalDate referencia, LocalDate termino, long dias) {
        public int restantes() {
            return clasificacion == Clasificacion.ADVERTENCIA ? (int) (30 - dias) : 0;
        }
    }

    private ReglasAbandono() {}

    public static Evaluacion evaluar(ItemConsumption item, LocalDate hoy) {
        if (item.getEstado() != Estado.EN_PROGRESO)
            return new Evaluacion(Clasificacion.NORMAL, null, null, 0);
        LocalDate referencia = item.getFechaReferenciaAvance();
        if (referencia == null || referencia.isAfter(hoy))
            return new Evaluacion(Clasificacion.NORMAL, referencia, null, 0);
        long dias = ChronoUnit.DAYS.between(referencia, hoy);
        if (item.getFechaInicio() != null && referencia.isBefore(item.getFechaInicio()))
            return new Evaluacion(Clasificacion.ANOMALIA, referencia, null, dias);
        if (dias >= 30)
            return new Evaluacion(Clasificacion.VENCIDO, referencia, referencia.plusDays(30), dias);
        return new Evaluacion(dias >= 21 ? Clasificacion.ADVERTENCIA : Clasificacion.NORMAL,
                referencia, null, dias);
    }
}