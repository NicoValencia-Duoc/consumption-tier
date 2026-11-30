package consumption.data;

import consumption.model.ItemConsumption;
import consumption.model.ReglasAbandono;
import consumption.model.Transicion;

import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class AbandonoAutomatico {
    public record Resultado(List<ItemConsumption> confirmados, List<Integer> anomalias,
                            RuntimeException error, boolean recuperacionIncierta, boolean anteriorVerificado) {
        public Resultado(List<ItemConsumption> confirmados, List<Integer> anomalias,
                         RuntimeException error, boolean recuperacionIncierta) {
            this(confirmados, anomalias, error, recuperacionIncierta, false);
        }
        public Resultado {
            confirmados = List.copyOf(confirmados);
            anomalias = List.copyOf(anomalias);
        }
    }

    private record Candidato(ItemConsumption item, ReglasAbandono.Evaluacion evaluacion) {}

    private AbandonoAutomatico() {}

    public static Resultado evaluar(List<ItemConsumption> items, RepositorioJson repositorio, LocalDate hoy) {
        List<Candidato> candidatos = new ArrayList<>();
        List<Integer> anomalias = new ArrayList<>();
        for (ItemConsumption item : items) {
            var evaluacion = ReglasAbandono.evaluar(item, hoy);
            switch (evaluacion.clasificacion()) {
                case ANOMALIA -> anomalias.add(item.getNumero());
                case VENCIDO -> candidatos.add(new Candidato(item, evaluacion));
                default -> { }
            }
        }
        if (candidatos.isEmpty()) return new Resultado(List.of(), anomalias, null, false);
        Map<ItemConsumption, ItemConsumption.EstadoAnterior> anteriores = new IdentityHashMap<>();
        List<ItemConsumption> confirmados = new ArrayList<>();
        boolean[] inicioMutacion = {false};
        boolean[] commit = {false};
        boolean[] incierta = {false};
        boolean[] anteriorVerificado = {false};
        try {
            BarreraEscritura.escritura(() -> {
                repositorio.exigirEvaluacionSegura();
                var activos = new IdentityHashMap<ItemConsumption, Boolean>();
                for (ItemConsumption item : items) {
                    if (activos.put(item, Boolean.TRUE) != null)
                        throw new IllegalStateException("Registro activo duplicado.");
                }
                List<Candidato> vigentes = candidatos.stream()
                        .filter(c -> activos.containsKey(c.item()))
                        .filter(c -> c.evaluacion().equals(ReglasAbandono.evaluar(c.item(), hoy)))
                        .toList();
                if (vigentes.isEmpty()) return;
                for (Candidato candidato : vigentes)
                    anteriores.put(candidato.item(), candidato.item().capturarEstado());
                byte[] datosAntes;
                try {
                    datosAntes = leerDatos();
                } catch (IOException ex) {
                    throw new IllegalStateException("No se pudo verificar la instantanea anterior.", ex);
                }
                inicioMutacion[0] = true;
                try {
                    for (Candidato candidato : vigentes)
                        Transicion.ABANDONAR.aplicar(candidato.item(), candidato.evaluacion().termino());
                    repositorio.guardarAbandonos(items);
                    commit[0] = true;
                    for (Candidato candidato : vigentes) confirmados.add(candidato.item());
                } catch (RuntimeException ex) {
                    anteriores.forEach(ItemConsumption::restaurarEstado);
                    try {
                        incierta[0] = !Arrays.equals(datosAntes, leerDatos());
                        anteriorVerificado[0] = !incierta[0];
                    } catch (IOException verificacion) {
                        ex.addSuppressed(verificacion);
                        incierta[0] = true;
                    }
                    if (incierta[0]) repositorio.bloquearCargaAutomatica();
                    throw ex;
                }
            });
            return new Resultado(confirmados, anomalias, null, false);
        } catch (RuntimeException ex) {
            return new Resultado(confirmados, anomalias, ex,
                    !commit[0] && inicioMutacion[0] && incierta[0], !commit[0] && anteriorVerificado[0]);
        }
    }

    private static byte[] leerDatos() throws IOException {
        return Files.exists(Rutas.DATOS) ? Files.readAllBytes(Rutas.DATOS) : null;
    }
}