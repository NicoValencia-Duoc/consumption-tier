package consumption.data;

import org.junit.jupiter.api.*;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import static org.junit.jupiter.api.Assertions.*;

class F3PersistenciaIntegracionTest {
    Path hogar;
    @BeforeEach void abrir() throws Exception {
        hogar=PerfilSinteticoMcc.preparar();
        Files.createDirectories(Rutas.IMAGENES);
        Files.writeString(Rutas.DATOS,"{\"juegos\":[]}");
        Files.writeString(Rutas.IMAGENES.resolve("prueba.png"),"portada");
        RegistroErrores.iniciarSesion();
    }
    @AfterEach void cerrar() throws Exception { RegistroErrores.cerrarSesion(); PerfilSinteticoMcc.limpiar(); }
    void intacto() throws Exception {
        assertEquals("{\"juegos\":[]}",Files.readString(Rutas.DATOS));
        assertEquals("portada",Files.readString(Rutas.IMAGENES.resolve("prueba.png")));
    }
    String registro() throws Exception {
        RegistroErrores.cerrarSesion();
        Path p=Rutas.BASE.resolve("registro/errores-0.log");
        String s=Files.exists(p)?Files.readString(p):"";
        assertFalse(s.contains("CANARIO"));assertFalse(s.contains(hogar.toString()));return s;
    }
    @Test void csvFalloRealNoAlteraDatos() throws Exception {
        Path carpeta=Files.createDirectory(hogar.resolve("CANARIO_CSV"));
        Files.setPosixFilePermissions(carpeta,PosixFilePermissions.fromString("r-x------"));
        try {assertThrows(IOException.class,()->ExportadorCsv.escribir("texto",carpeta.resolve("prueba.csv")));}
        finally {Files.setPosixFilePermissions(carpeta,PosixFilePermissions.fromString("rwx------"));}
        intacto();assertTrue(registro().contains("EXPORTACION_CSV ACCESO"));
    }
    @Test void pngFalloCodificadorConservaDestino() throws Exception {
        Path destino=Files.writeString(hogar.resolve("CANARIO.png"),"anterior");
        var preparado=ExportadorFichaPng.preparar(destino);
        assertThrows(IOException.class,()->ExportadorFichaPng.escribir(preparado,true,temporal->{
            Files.writeString(temporal,"parcial");throw new IOException("CANARIO");}));
        assertEquals("anterior",Files.readString(destino));intacto();
        assertTrue(registro().contains("EXPORTACION_PNG IO"));
    }
    @Test void validacionesOrdinariasNoRegistradas() throws Exception {
        assertThrows(IOException.class,()->ExportadorCsv.escribir("x",hogar.resolve("invalido.txt")));
        assertThrows(IOException.class,()->ExportadorFichaPng.preparar(hogar.resolve("invalido.txt")));
        assertThrows(IOException.class,()->RespaldoZip.prepararManual(Rutas.DATOS));
        intacto();assertEquals("",registro());
    }
    @Test void respaldoAutomaticoFalloControlado() throws Exception {
        System.setProperty("maw.b03.autoFail","afterCreate");
        try {assertFalse(RespaldoAutomatico.crearSiCambio());}
        finally {System.clearProperty("maw.b03.autoFail");}
        assertTrue(RespaldoAutomatico.listar().isEmpty());intacto();
        assertTrue(registro().contains("PERSISTENCIA_RESPALDO IO"));
    }
}