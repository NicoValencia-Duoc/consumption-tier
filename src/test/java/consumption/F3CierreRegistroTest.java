package consumption;

import consumption.data.Preferencias;
import consumption.data.RegistroErrores;
import consumption.data.RespaldoAutomatico;
import consumption.data.Rutas;
import consumption.ui.ReproductorMusica;
import org.junit.jupiter.api.Test;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class F3CierreRegistroTest {
    @Test void falloPreferenciasRegistraYCierraSesion() throws Exception {
        Path hogar = Files.createTempDirectory("maw-f3-cierre-");
        System.setProperty("user.home", hogar.toString());
        assertEquals(hogar.resolve("consumption-personal"), Rutas.BASE);
        Files.createDirectories(Rutas.BASE);
        Files.writeString(Rutas.DATOS, "{\"juegos\":[],\"libros\":[],\"peliculas\":[],\"series\":[]}");
        byte[] previo = Files.readAllBytes(Rutas.DATOS);
        Files.createDirectory(Rutas.PREFERENCIAS);
        Files.writeString(Rutas.PREFERENCIAS.resolve("marker"), "sintetico");
        class Player extends ReproductorMusica {
            boolean detenido;
            @Override public void detener() { detenido = true; super.detener(); }
        }
        Player player = new Player();
        App app = new App();
        asignar(app, "preferencias", new Preferencias());
        asignar(app, "reproductor", player);
        asignar(app, "cargaSegura", true);
        RegistroErrores.iniciarSesion();
        try {
            RegistroErrores.notificar(RegistroErrores.Codigo.RECURSO_CSS, null);
            RegistroErrores.notificar(RegistroErrores.Codigo.RECURSO_CSS, null);
            var error = assertThrows(IllegalStateException.class, app::stop);
            assertTrue(error.getMessage().contains("preferencias"));
            assertTrue(player.detenido);
            assertArrayEquals(previo, Files.readAllBytes(Rutas.DATOS));
            assertEquals("sintetico", Files.readString(Rutas.PREFERENCIAS.resolve("marker")));
            assertTrue(RespaldoAutomatico.listar().isEmpty());
            Path carpeta = Rutas.BASE.resolve("registro");
            Path archivo = carpeta.resolve("errores-0.log");
            String registro = Files.readString(archivo);
            assertEquals(1, registro.lines().filter(l -> l.contains("PERSISTENCIA_PREFERENCIAS ESTADO")).count());
            assertTrue(registro.contains("RECURSO_CSS SIN_CAUSA repetidas=1"));
            assertFalse(registro.contains(hogar.toString()));
            assertFalse(registro.contains(error.getMessage()));
            try (var canal = FileChannel.open(carpeta.resolve("registro.lock"), StandardOpenOption.WRITE);
                 var bloqueo = canal.tryLock()) { assertNotNull(bloqueo); }
            RegistroErrores.notificar(RegistroErrores.Codigo.RECURSO_CSS, null);
            RegistroErrores.cerrarSesion();
            assertEquals(registro, Files.readString(archivo));
        } finally { RegistroErrores.cerrarSesion(); }
    }
    private static void asignar(App app, String nombre, Object valor) throws Exception {
        var campo = App.class.getDeclaredField(nombre);
        campo.setAccessible(true);
        campo.set(app, valor);
    }
}
