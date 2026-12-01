package consumption.ui;

import consumption.data.RegistroErrores;
import consumption.data.Rutas;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import javax.sound.sampled.*;
import java.lang.reflect.Proxy;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class F3AudioIntegracionTest {
    @TempDir static Path hogar;
    static final String CANARIO = "CANARIO_AUDIO_PRIVADO\r\n/home/usuario";
    @BeforeAll static void perfil() { System.setProperty("user.home", hogar.toString()); }
    @BeforeEach void abrir() throws Exception {
        Path carpeta = Rutas.BASE.resolve("registro");
        if (Files.isDirectory(carpeta)) try (var rutas = Files.list(carpeta)) {
            for (Path p : rutas.toList()) Files.delete(p);
        }
        RegistroErrores.iniciarSesion();
    }
    @AfterEach void cerrar() { RegistroErrores.cerrarSesion(); }
    String registro() throws Exception {
        RegistroErrores.cerrarSesion();
        Path p = Rutas.BASE.resolve("registro/errores-0.log");
        String s = Files.exists(p) ? Files.readString(p) : "";
        assertFalse(s.contains("CANARIO")); assertFalse(s.contains("/home/usuario"));
        return s;
    }
    static final class ClipPrueba {
        int abiertos, iniciados, cerrados;
        LineListener listener;
        final Clip clip;
        ClipPrueba(String fallo, boolean falloCierre) {
            clip = (Clip) Proxy.newProxyInstance(Clip.class.getClassLoader(), new Class<?>[]{Clip.class}, (p,m,a) -> {
                switch (m.getName()) {
                    case "open" -> abiertos++;
                    case "addLineListener" -> listener = (LineListener) a[0];
                    case "start" -> iniciados++;
                    case "close" -> { cerrados++; if (falloCierre) throw new IllegalStateException(CANARIO); }
                    default -> throw new AssertionError(m.getName());
                }
                if (m.getName().equals(fallo)) throw new IllegalStateException(CANARIO);
                return null;
            });
        }
        void stop() { listener.update(new LineEvent(clip, LineEvent.Type.STOP, 0)); }
    }
    @Test void adquisicionFallida() throws Exception {
        Sonidos.reproducirClip(new byte[2], () -> true, () -> { throw new LineUnavailableException(CANARIO); });
        assertTrue(registro().contains("AUDIO_CLIP_APERTURA AUDIO"));
    }
    @Test void openFallidoLibera() throws Exception {
        ClipPrueba p = new ClipPrueba("open",false);
        Sonidos.reproducirClip(new byte[2], () -> true, () -> p.clip);
        assertEquals(1,p.cerrados); assertEquals(0,p.iniciados);
        assertTrue(registro().contains("AUDIO_CLIP_APERTURA ESTADO"));
    }
    @Test void listenerFallidoLibera() throws Exception {
        ClipPrueba p = new ClipPrueba("addLineListener",false);
        Sonidos.reproducirClip(new byte[2], () -> true, () -> p.clip);
        assertEquals(1,p.cerrados); assertEquals(0,p.iniciados);
        assertTrue(registro().contains("AUDIO_CLIP_APERTURA ESTADO"));
    }
    @Test void startFallidoLiberaUnaVez() throws Exception {
        ClipPrueba p = new ClipPrueba("start",false);
        Sonidos.reproducirClip(new byte[2], () -> true, () -> p.clip);
        p.stop(); assertEquals(1,p.cerrados);
        assertTrue(registro().contains("AUDIO_CLIP_REPRODUCCION ESTADO"));
    }
    @Test void stopNormalSinError() throws Exception {
        ClipPrueba p = new ClipPrueba("",false);
        Sonidos.reproducirClip(new byte[2], () -> true, () -> p.clip);
        assertEquals(1,p.iniciados); assertEquals(0,p.cerrados); p.stop(); p.stop();
        assertEquals(1,p.cerrados); assertEquals("",registro());
    }
    @Test void pierdeVigenciaSinError() throws Exception {
        ClipPrueba p = new ClipPrueba("",false);
        Sonidos.reproducirClip(new byte[2], () -> false, () -> p.clip);
        assertEquals(0,p.iniciados); assertEquals(1,p.cerrados); assertEquals("",registro());
    }
    @Test void cierreFallidoNoReintenta() throws Exception {
        ClipPrueba p = new ClipPrueba("",true);
        Sonidos.reproducirClip(new byte[2], () -> true, () -> p.clip); p.stop(); p.stop();
        assertEquals(1,p.cerrados); assertTrue(registro().contains("AUDIO_CLIP_CIERRE ESTADO"));
    }
    @Test void falloDobleClipNoDuplicaDiagnostico() throws Exception {
        ClipPrueba p = new ClipPrueba("start",true);
        Sonidos.reproducirClip(new byte[2], () -> true, () -> p.clip);
        assertEquals(1,p.cerrados); String log=registro();
        assertTrue(log.contains("AUDIO_CLIP_REPRODUCCION ESTADO")); assertEquals(1,log.lines().count());
    }
    @Test void musicaAgotaColaSinFiltrarDatos() throws Exception {
        AtomicInteger llamadas = new AtomicInteger();
        var r = new ReproductorMusica(url -> { llamadas.incrementAndGet(); throw new IllegalStateException(CANARIO); });
        assertFalse(r.getPistas().isEmpty()); r.iniciar();
        assertEquals(r.getPistas().size(), llamadas.get()); assertNull(r.getActual());
        assertFalse(r.sonandoProperty().get()); assertEquals("NO SE PUDO REPRODUCIR LA MUSICA",r.tituloProperty().get());
        String log=registro(); assertTrue(log.contains("AUDIO_MUSICA_APERTURA ESTADO"));
        assertTrue(log.contains("repetidas="+(llamadas.get()-1))); assertEquals(2,log.lines().count());
    }
    @Test void musicaStopDisposeDobleFallo() throws Exception {
        var orden = new ArrayList<String>(); var primero = new IllegalStateException(CANARIO); var segundo = new RuntimeException(CANARIO);
        var error=assertThrows(IllegalStateException.class, () -> ReproductorMusica.liberarJugador(
                () -> orden.add("desvincular"), () -> {orden.add("stop"); throw primero;},
                () -> {orden.add("dispose"); throw segundo;}));
        assertSame(primero,error); assertArrayEquals(new Throwable[]{segundo},error.getSuppressed());
        assertEquals(List.of("desvincular","stop","dispose"),orden);
        assertEquals(1,registro().lines().filter(s->s.contains("AUDIO_MUSICA_CIERRE")).count());
    }
    @Test void musicaDesvinculacionFallidaIntentaAmbos() throws Exception {
        var orden=new ArrayList<String>(); var error=new IllegalStateException(CANARIO);
        assertSame(error,assertThrows(IllegalStateException.class,()->ReproductorMusica.liberarJugador(
                ()->{throw error;},()->orden.add("stop"),()->orden.add("dispose"))));
        assertEquals(List.of("stop","dispose"),orden); assertTrue(registro().contains("AUDIO_MUSICA_CIERRE"));
    }
}
