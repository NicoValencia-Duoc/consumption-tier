package consumption.ui;

import consumption.data.AbandonoAutomatico;
import javafx.scene.control.Alert;

record NotificacionAbandono(Alert.AlertType tipo, String titulo, String texto) {
    static NotificacionAbandono de(AbandonoAutomatico.Resultado resultado) {
        int cantidad = resultado.confirmados().size();
        if (resultado.error() != null) {
            if (cantidad > 0) {
                return new NotificacionAbandono(Alert.AlertType.ERROR, "!! ERROR POSTERIOR AL GUARDADO",
                        "Abandonos guardados: " + cantidad + ". Se produjo un error posterior al guardado.");
            }
            String detalle;
            if (resultado.recuperacionIncierta()) {
                detalle = "No se pudo verificar la recuperacion de los datos. La escritura permanece bloqueada.";
            } else if (resultado.anteriorVerificado()) {
                detalle = "Se restauraron los estados anteriores y se verificaron los datos guardados.";
            } else {
                detalle = "No se confirmo ningun abandono. Revise los datos y vuelva a cargar la biblioteca.";
            }
            return new NotificacionAbandono(Alert.AlertType.ERROR, "!! NO SE GUARDO", detalle);
        }
        if (cantidad == 0) return null;
        String texto = cantidad == 1 ? "1 registro paso a ABANDONADO por inactividad."
                : cantidad + " registros pasaron a ABANDONADO por inactividad.";
        return new NotificacionAbandono(Alert.AlertType.INFORMATION, "ABANDONO AUTOMATICO", texto);
    }

    static NotificacionAbandono errorPresentacion(int cantidad) {
        String texto = cantidad > 0 ? "Abandonos guardados: " + cantidad + ". No se pudo actualizar la interfaz."
                : "No se pudo actualizar la interfaz de abandono automatico.";
        return new NotificacionAbandono(Alert.AlertType.ERROR, "!! ERROR DE PRESENTACION", texto);
    }
}