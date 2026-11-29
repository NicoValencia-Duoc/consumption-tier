package consumption.ui;

import consumption.data.DiarioRestauracion;
import consumption.data.Papelera;
import consumption.data.RepositorioJson;
import consumption.model.ItemConsumption;

import javafx.stage.Window;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class OperacionesRegistros {
    private final List<ItemConsumption> items;
    private final RepositorioJson repositorio;
    private final Papelera papelera;

    OperacionesRegistros(List<ItemConsumption> items, RepositorioJson repositorio, Papelera papelera) {
        this.items = items;
        this.repositorio = repositorio;
        this.papelera = papelera;
    }

    void alternarFavorito(ItemConsumption item) {
        alternarFavoritosEnLote(List.of(item));
    }

    void alternarFavoritosEnLote(List<? extends ItemConsumption> lote) {
        if (lote.isEmpty()) return;
        Map<ItemConsumption, Boolean> anteriores = new LinkedHashMap<>();
        for (ItemConsumption item : lote) {
            anteriores.putIfAbsent(item, item.isFavorito());
            item.setFavorito(!item.isFavorito());
        }
        try {
            repositorio.guardar(items);
        } catch (RuntimeException ex) {
            anteriores.forEach(ItemConsumption::setFavorito);
            throw ex;
        }
    }

    boolean deshacer(List<ItemConsumption> lote, Set<String> nuevosIds,
                     Window propietario, List<String> hojas) throws Exception {
        if (repositorio.usaGeneros()) {
            List<Papelera.RecuperacionLote> recuperaciones = new ArrayList<>();
            for (var entrada : papelera.listar()) {
                if (!nuevosIds.contains(entrada.id())) continue;
                var plan = repositorio.prepararRecuperacion(entrada.item());
                var autorizados = DialogoRecuperacionGeneros.elegir(
                        propietario, hojas, entrada.item().getTitulo(), plan);
                if (autorizados.isEmpty()) return false;
                recuperaciones.add(new Papelera.RecuperacionLote(entrada, plan, autorizados.get()));
            }
            if (recuperaciones.size() != nuevosIds.size())
                throw new IllegalStateException("El lote de papelera cambio.");
            papelera.recuperarLoteConGeneros(recuperaciones, items, repositorio);
        } else {
            DiarioRestauracion.ejecutar(() -> {
                List<ItemConsumption> nuevos = new ArrayList<>(items);
                nuevos.addAll(lote);
                repositorio.guardar(nuevos);
                papelera.retirar(nuevosIds);
            });
            items.addAll(lote);
        }
        return true;
    }
}