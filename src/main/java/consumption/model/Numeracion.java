package consumption.model;

import java.util.List;

public final class Numeracion {

    private Numeracion() {
    }

    public static int siguiente(List<? extends ItemConsumption> items) {
        int maximo = maximo(items);
        comprobarCapacidad(maximo, 1);
        return maximo + 1;
    }

    public static boolean asignar(List<? extends ItemConsumption> items) {
        int maximo = maximo(items);
        long pendientes = items.stream().filter(i -> i.getNumero() <= 0).count();
        comprobarCapacidad(maximo, pendientes);
        for (ItemConsumption i : items) {
            if (i.getNumero() <= 0) i.setNumero(++maximo);
        }
        return pendientes > 0;
    }

    public static void comprobarAsignacion(List<? extends ItemConsumption> items) {
        comprobarCapacidad(maximo(items), items.stream().filter(i -> i.getNumero() <= 0).count());
    }

    private static int maximo(List<? extends ItemConsumption> items) {
        int maximo = 0;
        for (ItemConsumption i : items) maximo = Math.max(maximo, i.getNumero());
        return maximo;
    }

    private static void comprobarCapacidad(int maximo, long pendientes) {
        if (pendientes > (long) Integer.MAX_VALUE - maximo)
            throw new IllegalStateException("No quedan identificadores disponibles para numerar los registros.");
    }

    public static String etiqueta(int numero) {
        return numero > 0 ? String.format("#%03d", numero) : "#---";
    }
}