package consumption;
import consumption.data.*;
import consumption.ui.ReproductorMusica;
import org.junit.jupiter.api.*;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class F2CierreTest {
    static Path hogar;
    @BeforeAll static void aislar() throws Exception { hogar=Files.createTempDirectory("maw-f2-cierre-"); System.setProperty("user.home",hogar.toString()); assertEquals(hogar.resolve("consumption-personal"),Rutas.BASE); }
    @BeforeEach void preparar() throws Exception {try(var s=Files.walk(hogar)){for(Path p:s.sorted(Comparator.reverseOrder()).toList())if(!p.equals(hogar))Files.delete(p);} Files.createDirectories(Rutas.BASE); Files.writeString(Rutas.DATOS,"{\"juegos\":[],\"libros\":[],\"peliculas\":[],\"series\":[]}");}
    static class Player extends ReproductorMusica {boolean stopped; RuntimeException fallo; @Override public void detener(){stopped=true;super.detener();if(fallo!=null)throw fallo;}}
    static void set(App a,String n,Object v)throws Exception{var f=App.class.getDeclaredField(n);f.setAccessible(true);f.set(a,v);}
    App app(Player p,boolean segura)throws Exception{App a=new App();set(a,"preferencias",new Preferencias());set(a,"reproductor",p);set(a,"cargaSegura",segura);return a;}
    @Test void falloPreferencias()throws Exception{Files.createDirectory(Rutas.PREFERENCIAS);Files.writeString(Rutas.PREFERENCIAS.resolve("marker"),"synthetic");byte[] antes=Files.readAllBytes(Rutas.DATOS);Player p=new Player();App a=app(p,true);var e=assertThrows(IllegalStateException.class,a::stop);assertTrue(e.getMessage().contains("preferencias"));assertTrue(p.stopped);assertEquals("synthetic",Files.readString(Rutas.PREFERENCIAS.resolve("marker")));assertArrayEquals(antes,Files.readAllBytes(Rutas.DATOS));assertTrue(RespaldoAutomatico.listar().isEmpty());}
    @Test void cierreNormal()throws Exception{Player p=new Player();p.volumenProperty().set(.37);app(p,true).stop();assertTrue(p.stopped);assertEquals(.37,Preferencias.cargar().getVolumen(),.001);assertEquals(1,RespaldoAutomatico.listar().size());}
    @Test void cargaInsegura()throws Exception{Player p=new Player();app(p,false).stop();assertTrue(p.stopped);assertTrue(RespaldoAutomatico.listar().isEmpty());}
    @Test void diarioZipPendiente()throws Exception{Path activo=Rutas.BASE.resolve("diario-zip-imagenes-b03/active");Files.createDirectories(activo.getParent());Files.writeString(activo,"synthetic");Player p=new Player();app(p,true).stop();assertTrue(p.stopped);assertEquals("synthetic",Files.readString(activo));assertTrue(RespaldoAutomatico.listar().isEmpty());}
    @Test void ordenYErrores(){List<String> o=new ArrayList<>();var a=new IllegalStateException("ventana");var b=new IllegalStateException("preferencias");var c=new IllegalStateException("reproductor");var e=assertThrows(IllegalStateException.class,()->App.cerrarRecursos(()->{o.add("ventana");throw a;},()->{o.add("preferencias");throw b;},()->{o.add("reproductor");throw c;},()->o.add("respaldo")));assertSame(a,e);assertArrayEquals(new Throwable[]{b,c},e.getSuppressed());assertEquals(List.of("ventana","preferencias","reproductor"),o);o.clear();App.cerrarRecursos(()->o.add("ventana"),()->o.add("preferencias"),()->o.add("reproductor"),()->o.add("respaldo"));assertEquals(List.of("ventana","preferencias","reproductor","respaldo"),o);}
    @Test void errorLimpiezaReal()throws Exception{Files.createDirectory(Rutas.PREFERENCIAS);Player p=new Player();p.fallo=new IllegalStateException("limpieza");App a=app(p,true);var e=assertThrows(IllegalStateException.class,a::stop);assertTrue(e.getMessage().contains("preferencias"));assertTrue(p.stopped);assertArrayEquals(new Throwable[]{p.fallo},e.getSuppressed());assertTrue(RespaldoAutomatico.listar().isEmpty());}
}
