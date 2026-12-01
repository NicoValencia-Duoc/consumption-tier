package consumption.data;

import consumption.model.Estado;
import consumption.model.ItemConsumption;
import consumption.model.Juego;
import consumption.model.Numeracion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import java.nio.file.Files;
import java.io.IOException;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class F2NumeracionPersistenciaTest {
    private Juego juego(String titulo, int numero) {
        Juego j = new Juego(titulo, 0, Estado.PENDIENTE, "PC", "OTRO", "AUTOR", 2020, 0);
        j.setNumero(numero);
        return j;
    }

    @AfterEach void limpiar() throws Exception { PerfilSinteticoMcc.limpiar(); }

    @Test void extremoPersisteEnAmbosFormatos() throws Exception {
        for (boolean v2 : List.of(false, true)) {
            PerfilSinteticoMcc.preparar();
            var legado = new RepositorioJson();
            legado.cargar();
            legado.guardar(List.of(juego("Ultimo", Integer.MAX_VALUE - 1)));
            var repo = v2 ? RepositorioJson.paraGeneros() : new RepositorioJson();
            var items = repo.cargar();
            var nuevo = repo.copiarParaRecuperacion(items.getFirst());
            nuevo.setNumero(0);
            nuevo.setTitulo("Nuevo");
            var lote = new ArrayList<ItemConsumption>(items);
            lote.add(nuevo);
            assertTrue(Numeracion.asignar(lote));
            repo.guardar(lote);
            var lector = v2 ? RepositorioJson.paraGeneros() : new RepositorioJson();
            var guardados = lector.cargar();
            assertEquals(List.of(Integer.MAX_VALUE - 1, Integer.MAX_VALUE), guardados.stream().map(ItemConsumption::getNumero).toList());
            var antes = Files.readAllBytes(Rutas.DATOS);
            assertFalse(Numeracion.asignar(guardados));
            assertThrows(IllegalStateException.class, () -> Numeracion.siguiente(guardados));
            assertArrayEquals(antes, Files.readAllBytes(Rutas.DATOS));
        }
    }

    @Test void recuperacionLoteAgotadoNoCambiaDatosNiPapelera() throws Exception {
        PerfilSinteticoMcc.preparar();
        var legado = new RepositorioJson();
        legado.cargar();
        legado.guardar(List.of(juego("Existente", Integer.MAX_VALUE - 1), juego("Uno", 0), juego("Dos", 0)));
        var repo = RepositorioJson.paraGeneros();
        var items = new ArrayList<>(repo.cargar());
        var papelera = new Papelera();
        var retirados = new ArrayList<>(items.subList(1, 3));
        papelera.enviar(retirados);
        items.subList(1, 3).clear();
        repo.guardar(items);
        var entradas = papelera.listar();
        var lote = entradas.stream().map(e -> new Papelera.RecuperacionLote(e, repo.prepararRecuperacion(e.item()), Set.of())).toList();
        var datos = Files.readAllBytes(Rutas.DATOS);
        var borrados = Files.readAllBytes(Rutas.PAPELERA);
        assertThrows(IllegalStateException.class, () -> papelera.recuperarLoteConGeneros(lote, items, repo));
        assertArrayEquals(datos, Files.readAllBytes(Rutas.DATOS));
        assertArrayEquals(borrados, Files.readAllBytes(Rutas.PAPELERA));
        assertEquals(List.of(Integer.MAX_VALUE - 1), items.stream().map(ItemConsumption::getNumero).toList());
        assertEquals(List.of(0, 0), papelera.listar().stream().map(e -> e.item().getNumero()).toList());
    }

    @Test void restauracionAgotadaRechazaAntesDePublicarEnAmbosFormatos() throws Exception {
        for (boolean v2 : List.of(false, true)) {
            PerfilSinteticoMcc.preparar();
            var legado = new RepositorioJson();
            legado.cargar();
            legado.guardar(List.of(juego("Maximo", Integer.MAX_VALUE), juego("Pendiente", 0)));
            var repo = v2 ? RepositorioJson.paraGeneros() : new RepositorioJson();
            repo.cargar();
            var invalido = Files.readAllBytes(Rutas.DATOS);
            repo.guardar(List.of());
            var datos = Files.readAllBytes(Rutas.DATOS);
            Files.createDirectories(Rutas.IMAGENES);
            var portada = Rutas.IMAGENES.resolve("existente.png");
            Files.writeString(portada, "anterior");
            var zip = Rutas.BASE.resolve("numeracion.zip");
            try (var z = new ZipOutputStream(Files.newOutputStream(zip))) {
                z.putNextEntry(new ZipEntry("datos.json")); z.write(invalido); z.closeEntry();
                z.putNextEntry(new ZipEntry("imagenes/existente.png")); z.write(new byte[]{1}); z.closeEntry();
                z.putNextEntry(new ZipEntry("imagenes/nueva.png")); z.write(new byte[]{2}); z.closeEntry();
            }
            var error = assertThrows(IOException.class, () -> RespaldoZip.restaurar(zip, v2));
            assertTrue(error.getMessage().contains("identificadores"));
            assertThrows(IOException.class, () -> RecuperacionDatos.restaurarSoloDatos(zip, v2));
            assertArrayEquals(datos, Files.readAllBytes(Rutas.DATOS));
            assertEquals("anterior", Files.readString(portada));
            assertFalse(Files.exists(Rutas.IMAGENES.resolve("nueva.png")));
            assertFalse(DiarioZipImagenes.pendiente());
            try (var archivos = Files.walk(Rutas.BASE)) {
                assertFalse(archivos.anyMatch(f -> f.getFileName().toString().startsWith("datos-antes-restaurar-") || f.getFileName().toString().startsWith("datos-antes-recuperacion-") || f.getFileName().toString().startsWith("maw-restaurar-zip-")));
            }
        }
    }
}
