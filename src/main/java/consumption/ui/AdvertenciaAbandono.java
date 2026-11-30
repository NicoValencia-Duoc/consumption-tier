package consumption.ui;

import consumption.model.ItemConsumption;
import consumption.model.ReglasAbandono;

import java.time.LocalDate;

record AdvertenciaAbandono(String texto, String breve, String ayuda) {
    static AdvertenciaAbandono de(ItemConsumption item, LocalDate fecha) {
        var evaluacion = ReglasAbandono.evaluar(item, fecha);
        return switch (evaluacion.clasificacion()) {
            case ADVERTENCIA -> new AdvertenciaAbandono("ABANDONO EN " + evaluacion.restantes() + "D",
                    "ABANDONO " + evaluacion.restantes() + "D",
                    "Abandono inminente: faltan " + evaluacion.restantes() + " dias naturales.");
            case VENCIDO -> new AdvertenciaAbandono("VENCIDO", "VENCIDO",
                    "Plazo vencido: evaluacion o guardado pendiente. Sigue EN PROGRESO.");
            default -> null;
        };
    }

    String conComentario(String comentario) {
        return comentario == null || comentario.isBlank() ? ayuda : comentario + "\n\n" + ayuda;
    }
}