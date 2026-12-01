package consumption.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import consumption.model.AmbitoGenero;
import consumption.model.Estado;
import consumption.model.Juego;
import consumption.model.MetasMensuales;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class MetasPersistenciaTest {
    private static final LocalDate NOV = LocalDate.of(2026, 11, 29), DIC = NOV.plusMonths(1), ENE = DIC.plusMonths(1);
    private static final MetasMensuales.Cantidades META = new MetasMensuales.Cantidades(2, 5, 1, 0), LIM = new MetasMensuales.Cantidades(0,
            99, 98, 1), CERO = new MetasMensuales.Cantidades(0, 0, 0, 0);
    private static final String CANT = "{\"juegos\":2,\"libros\":5,\"peliculas\":1,\"series\":0}";
    private static final String SECCION = "{\"version\":1,\"meses\":{\"2026-11\":" + CANT + "}}";
    @BeforeEach
    void preparar() throws IOException {
        PerfilSinteticoMcc.preparar();
    }
    @AfterEach
    void limpiar() throws IOException {
        System.clearProperty("maw.b03.autoFail");
        System.clearProperty("maw.b03.failAfterImage");
        PerfilSinteticoMcc.limpiar();
    }
    private RepositorioJson repo(boolean v2) {
        return v2 ? RepositorioJson.paraGeneros() : new RepositorioJson();
    }
    private void escribir(String s) throws IOException {
        Files.writeString(Rutas.DATOS, s);
    }
    private void seccion(String s) throws IOException {
        escribir("{\"versionFormato\":1,\"metasMensuales\":" + s + "}");
    }
    private byte[] bytes() throws IOException {
        return Files.readAllBytes(Rutas.DATOS);
    }
    private JsonObject raiz() throws IOException {
        return JsonParser.parseString(Files.readString(Rutas.DATOS)).getAsJsonObject();
    }
    private RepositorioJson nuevo(boolean v2) {
        var r = repo(v2);
        r.cargar();
        return r;
    }
    private void guardar(RepositorioJson r, LocalDate fecha, MetasMensuales.Cantidades c) {
        r.guardarMetas(YearMonth.from(fecha), c, fecha);
    }
    private MetasMensuales.Resultado consultar(RepositorioJson r, LocalDate f) {
        return r.consultarMetas(f, List.of());
    }
    private void meta(RepositorioJson r, LocalDate f, MetasMensuales.Cantidades c, boolean configurada) {
        var q = consultar(r, f);
        assertTrue(q.disponible());
        assertEquals(configurada, q.configurada());
        for (var a:q.avances()) assertEquals(c.de(a.categoria()), a.meta());
    }
    private Path zip(String nombre) throws IOException {
        Path p = Rutas.BASE.resolve(nombre);
        Path externo = Rutas.BASE.getParent().resolve("ensayo-" + nombre);
        try {
            RespaldoZip.crear(externo);
            Files.move(externo, p);
            return p;
        } finally {
            Files.deleteIfExists(externo);
        }
    }
    private byte[] contenido(Path p, String n) throws IOException {
        try (var z = new ZipFile(p.toFile())) {
            return z.getInputStream(z.getEntry(n)).readAllBytes();
        }
    }
    private Path zipCrudo(String nombre, String datos) throws IOException {
        Path p = Rutas.BASE.resolve(nombre);
        try (var z = new ZipOutputStream(Files.newOutputStream(p))) {
            z.putNextEntry(new ZipEntry("datos.json"));
            z.write(datos.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            z.closeEntry();
        }
        return p;
    }
    private Juego juego() {
        var j = new Juego("Sintetico", 8, Estado.PENDIENTE, "PC", "Accion", "Estudio", 2020, 0);
        j.setNumero(1);
        return j;
    }
    private Juego juegoTerminado() {
        var j = new Juego("Terminado sintetico", 8, Estado.TERMINADO, "PC", "Accion", "Estudio", 2020, 1);
        j.setNumero(1);
        j.setPorcentaje(100);
        j.setFechaTermino(NOV);
        j.setVecesConsumido(1);
        return j;
    }
    @Test
    void p0101_ausencia() throws Exception {
        for (int v:List.of(0, 1, 2)) {
            PerfilSinteticoMcc.preparar();
            if (v == 2) {
                var r = nuevo(true);
                r.guardar(List.of());
            } else escribir("{\"versionFormato\":" + v + "}");
            byte[] antes = bytes();
            meta(nuevo(v == 2), NOV, CERO, false);
            assertArrayEquals(antes, bytes());
        }
    }
    @Test
    void p0102_meses() throws Exception {
        for (boolean v:List.of(false, true)) {
            PerfilSinteticoMcc.preparar();
            var r = nuevo(v);
            guardar(r, NOV, META);
            guardar(r, DIC, LIM);
            guardar(r, ENE, CERO);
            r = nuevo(v);
            meta(r, NOV, META, true);
            meta(r, DIC, LIM, true);
            meta(r, ENE, CERO, true);
            meta(r, ENE.plusMonths(1), CERO, false);
        }
    }
    @Test
    void p0103_edicion() throws Exception {
        seccion(SECCION);
        var r = nuevo(false);
        guardar(r, DIC, LIM);
        guardar(r, DIC, CERO);
        assertThrows(IllegalArgumentException.class, () -> r.guardarMetas(YearMonth.from(NOV), CERO, DIC));
        meta(r, NOV, META, true);
        meta(r, DIC, CERO, true);
        assertEquals(1, raiz().get("versionFormato").getAsInt());
        assertEquals(Set.of("juegos", "libros", "peliculas", "series"), raiz().getAsJsonObject("metasMensuales").getAsJsonObject("meses").getAsJsonObject("2026-12").keySet());
    }
    @Test
    void p0201_valida() throws Exception {
        seccion("{\"version\":1,\"meses\":{\"2026-11\":" + CANT + ",\"2027-01\":" + CANT + "}}");
        var r = nuevo(false);
        meta(r, NOV, META, true);
        meta(r, ENE, META, true);
    }
    @Test
    void p0202_formas() throws Exception {
        for (String s:List.of("null", "[]", "\"x\"", "{}", "{\"version\":0,\"meses\":{}}", "{\"version\":1.5,\"meses\":{}}",
                "{\"version\":\"1\",\"meses\":{}}", "{\"version\":2,\"meses\":{},\"opaco\":null}")) {
            seccion(s);
            byte[] antes = bytes();
            var r = nuevo(false);
            assertFalse(consultar(r, NOV).disponible(), s);
            assertFalse(r.getAvisosCarga().isEmpty());
            assertThrows(IllegalStateException.class, () -> guardar(r, NOV, META));
            assertArrayEquals(antes, bytes());
        }
    }
    @Test
    void p0203_mesesDuplicados() throws Exception {
        for (String mes:List.of("2026-00", "2026-13", "2026-1")) {
            seccion(SECCION.replace("2026-11", mes));
            assertFalse(consultar(nuevo(false), NOV).disponible());
        }
        for (String s:List.of("{\"metasMensuales\":" + SECCION + ",\"metasMensuales\":" + SECCION + "}", "{\"metasMensuales\":{\"version\":1,\"meses\":{\"2026-11\":" + CANT + ",\"2026-11\":" + CANT + "}}}",
                "{\"metasMensuales\":" + SECCION.replace("\"juegos\":2", "\"juegos\":1,\"juegos\":2") + "}")) {
            escribir(s);
            byte[] antes = bytes();
            var r = nuevo(false);
            assertFalse(consultar(r, NOV).disponible());
            assertThrows(IllegalStateException.class, () -> r.guardar(List.of()));
            assertArrayEquals(antes, bytes());
        }
    }
    @Test
    void p0204_cantidadesInvalidas() throws Exception {
        for (String n:List.of("-1", "100", "1.5", "\"2\"", "null", "true", "2.0", "2e0")) {
            seccion(SECCION.replace("\"juegos\":2", "\"juegos\":" + n));
            assertFalse(consultar(nuevo(false), NOV).disponible(), n);
        }
        for (String s:List.of(SECCION.replace("\"juegos\":2,", ""), SECCION.replace("\"juegos\":2", "\"juegos\":2,\"otra\":1"))) {
            seccion(s);
            assertFalse(consultar(nuevo(false), NOV).disponible());
        }
    }
    @Test
    void p0205_extremos() throws Exception {
        seccion(SECCION.replace(CANT, "{\"juegos\":0,\"libros\":1,\"peliculas\":98,\"series\":99}"));
        meta(nuevo(false), NOV, new MetasMensuales.Cantidades(0, 1, 98, 99), true);
    }
    @Test
    void p0301_operaciones() throws Exception {
        for (boolean v:List.of(false, true)) {
            PerfilSinteticoMcc.preparar();
            var l = nuevo(false);
            l.guardar(List.of(juego()));
            var r = nuevo(v);
            var items = r.cargar();
            guardar(r, NOV, META);
            var s = raiz().get("metasMensuales");
            items.getFirst().setFavorito(true);
            r.guardar(items);
            assertEquals(s, raiz().get("metasMensuales"));
            r.guardar(List.of());
            assertEquals(s, raiz().get("metasMensuales"));
            r.guardar(items);
            assertEquals(s, raiz().get("metasMensuales"));
        }
    }
    @Test
    void p0302_migracionYGeneros() throws Exception {
        seccion(SECCION);
        var antes = raiz().get("metasMensuales");
        var root = raiz();
        root.addProperty("otro", "conservar");
        escribir(root.toString());
        var r = nuevo(true);
        assertEquals(antes, raiz().get("metasMensuales"));
        assertEquals("conservar", raiz().get("otro").getAsString());
        var tag = r.altaGenero(AmbitoGenero.JUEGOS, "Accion", List.of());
        r.bajaGenero(AmbitoGenero.JUEGOS, tag.id(), List.of());
        assertEquals(antes, raiz().get("metasMensuales"));
    }
    @Test
    void p0303_opaco() throws Exception {
        for (boolean v:List.of(false, true))for (String s:List.of("null", "{\"version\":2,\"opaco\":null,\"meses\":{}}",
                "{\"version\":1,\"meses\":{\"2026-11\":null}}")) {
            PerfilSinteticoMcc.preparar();
            seccion(s);
            var esperado = raiz().get("metasMensuales");
            var r = nuevo(v);
            assertEquals(esperado, raiz().get("metasMensuales"));
            r.guardar(List.of());
            assertEquals(esperado, raiz().get("metasMensuales"));
            assertFalse(consultar(r, NOV).disponible());
        }
    }
    @Test
    void p0401_publicacion() throws Exception {
        var r = nuevo(false);
        guardar(r, NOV, META);
        meta(r, NOV, META, true);
        meta(nuevo(false), NOV, META, true);
        try (var f = Files.list(Rutas.BASE)) {
            assertFalse(f.anyMatch(p -> p.toString().endsWith(".tmp")));
        }
    }
    @Test
    void p0402_conflicto() throws Exception {
        for (boolean v:List.of(false, true)) {
            PerfilSinteticoMcc.preparar();
            var a = nuevo(v);
            guardar(a, NOV, META);
            var b = nuevo(v);
            guardar(b, NOV, LIM);
            byte[] externo = bytes();
            assertThrows(IllegalStateException.class, () -> guardar(a, NOV, CERO));
            assertArrayEquals(externo, bytes());
            meta(a, NOV, META, true);
            assertThrows(IllegalStateException.class, () -> a.guardar(List.of()));
            assertArrayEquals(externo, bytes());
        }
    }
    @Test
    void p0403_permisos() throws Exception {
        var r = nuevo(false);
        guardar(r, NOV, META);
        byte[] antes = bytes();
        if (Files.getFileStore(Rutas.BASE).supportsFileAttributeView("posix")) {
            var permisos = Files.getPosixFilePermissions(Rutas.BASE);
            try {
                Files.setPosixFilePermissions(Rutas.BASE, PosixFilePermissions.fromString("r-x------"));
                assertThrows(IllegalStateException.class, () -> guardar(r, NOV, LIM));
                assertArrayEquals(antes, bytes());
                meta(r, NOV, META, true);
            } finally {
                Files.setPosixFilePermissions(Rutas.BASE, permisos);
            }
        }
    }
    @Test
    void p0404_diario() throws Exception {
        var r = nuevo(false);
        guardar(r, NOV, META);
        byte[] antes = bytes();
        Files.writeString(Rutas.DIARIO_ACTIVO, "pendiente");
        assertThrows(IllegalStateException.class, () -> guardar(r, NOV, LIM));
        assertArrayEquals(antes, bytes());
        meta(r, NOV, META, true);
        Files.delete(Rutas.DIARIO_ACTIVO);
        Files.delete(Rutas.DIARIO_BLOQUEO);
        Files.createDirectory(Rutas.DIARIO_BLOQUEO);
        assertThrows(IllegalStateException.class, () -> guardar(r, NOV, LIM));
        assertArrayEquals(antes, bytes());
        meta(r, NOV, META, true);
        Files.delete(Rutas.DIARIO_BLOQUEO);
        assertThrows(IllegalStateException.class, () -> DiarioRestauracion.ejecutar(() -> guardar(r, NOV, LIM)));
        assertArrayEquals(antes, bytes());
        meta(r, NOV, META, true);
    }
    @Test
    void p0501_zip() throws Exception {
        var r = nuevo(false);
        guardar(r, NOV, META);
        Files.createDirectories(Rutas.IMAGENES);
        Files.write(Rutas.IMAGENES.resolve("a.png"), new byte[] {1, 2, 3});
        Files.write(Rutas.IMAGENES.resolve("no.txt"), new byte[] {4});
        var z = zip("manual.zip");
        assertArrayEquals(bytes(), contenido(z, "datos.json"));
        assertArrayEquals(new byte[] {1, 2, 3}, contenido(z, "imagenes/a.png"));
        try (var f = new ZipFile(z.toFile())) {
            assertNull(f.getEntry("imagenes/no.txt"));
        }
    }
    @Test
    void p0502_zipHistorico() throws Exception {
        escribir("{}");
        byte[] a = bytes();
        assertArrayEquals(a, contenido(zip("historico.zip"), "datos.json"));
        assertArrayEquals(a, bytes());
        var r = nuevo(false);
        guardar(r, NOV, META);
        assertArrayEquals(bytes(), contenido(zip("nuevo.zip"), "datos.json"));
    }
    @Test
    void p0601_cambios() throws Exception {
        var r = nuevo(false);
        guardar(r, NOV, META);
        var t = NOV.atStartOfDay();
        assertTrue(RespaldoAutomatico.crearSiCambio(t));
        guardar(r, NOV, LIM);
        assertTrue(RespaldoAutomatico.crearSiCambio(t));
        assertEquals(2, RespaldoAutomatico.listar().size());
        assertArrayEquals(bytes(), contenido(RespaldoAutomatico.listar().getLast(), "datos.json"));
    }
    @Test
    void p0602_retencion() throws Exception {
        var r = nuevo(false);
        var t = NOV.atStartOfDay();
        for (int n = 1; n <= 6; n++) {
            guardar(r, NOV, new MetasMensuales.Cantidades(n, 0, 0, 0));
            assertTrue(RespaldoAutomatico.crearSiCambio(t));
            consultar(r, NOV);
            assertFalse(RespaldoAutomatico.crearSiCambio(t));
        }
        assertEquals(5, RespaldoAutomatico.listar().size());
    }
    @Test
    void p0603_fallos() throws Exception {
        var r = nuevo(false);
        var t = NOV.atStartOfDay();
        guardar(r, NOV, META);
        assertTrue(RespaldoAutomatico.crearSiCambio(t));
        guardar(r, NOV, LIM);
        byte[] antes = bytes();
        for (String f:List.of("afterCreate", "afterPublish")) {
            System.setProperty("maw.b03.autoFail", f);
            assertFalse(RespaldoAutomatico.crearSiCambio(t));
            assertArrayEquals(antes, bytes());
        }
        System.clearProperty("maw.b03.autoFail");
        for (int n = 1; n <= 3; n++) {
            guardar(r, NOV, new MetasMensuales.Cantidades(n, 0, 0, 0));
            assertTrue(RespaldoAutomatico.crearSiCambio(t));
        }
        guardar(r, NOV, CERO);
        System.setProperty("maw.b03.autoFail", "duringPrune");
        assertFalse(RespaldoAutomatico.crearSiCambio(t));
        System.clearProperty("maw.b03.autoFail");
        assertFalse(RespaldoAutomatico.crearSiCambio(t));
        assertEquals(5, RespaldoAutomatico.listar().size());
        assertArrayEquals(bytes(), contenido(RespaldoAutomatico.listar().getLast(), "datos.json"));
    }
    @Test
    void p0701_restaurar() throws Exception {
        for (boolean v:List.of(false, true)) {
            PerfilSinteticoMcc.preparar();
            var l = nuevo(false);
            l.guardar(List.of(juegoTerminado()));
            var r = nuevo(v);
            guardar(r, NOV, META);
            byte[] anterior = bytes();
            var z = zip("nuevo.zip");
            r.guardar(List.of());
            guardar(r, NOV, LIM);
            RespaldoZip.restaurar(z, v);
            assertArrayEquals(anterior, bytes());
            r = repo(v);
            var items = r.cargar();
            assertEquals(1, items.size());
            meta(r, NOV, META, true);
            assertEquals(1, r.consultarMetas(NOV, items).avances().getFirst().avance());
        }
    }
    @Test
    void p0702_soloDatos() throws Exception {
        var r = nuevo(false);
        guardar(r, NOV, META);
        var z = zip("solo.zip");
        guardar(r, NOV, LIM);
        Files.createDirectories(Rutas.IMAGENES);
        var p = Rutas.IMAGENES.resolve("a.png");
        Files.write(p, new byte[] {7});
        RecuperacionDatos.restaurarSoloDatos(z);
        assertArrayEquals(new byte[] {7}, Files.readAllBytes(p));
        meta(nuevo(false), NOV, META, true);
    }
    @Test
    void p0703_migracionRestaurada() throws Exception {
        var r = nuevo(false);
        r.guardar(List.of(juegoTerminado()));
        guardar(r, NOV, META);
        var z = zip("legado.zip");
        var v = nuevo(true);
        guardar(v, NOV, LIM);
        v.guardar(List.of());
        RespaldoZip.restaurar(z, true);
        assertEquals(2, raiz().get("versionFormato").getAsInt());
        var restaurado = repo(true);
        var items = restaurado.cargar();
        meta(restaurado, NOV, META, true);
        assertEquals(1, restaurado.consultarMetas(NOV, items).avances().getFirst().avance());
    }
    @Test
    void p0801_aviso() throws Exception {
        escribir("{}");
        var z = zip("antiguo.zip");
        var r = nuevo(false);
        guardar(r, NOV, META);
        byte[] antes = bytes();
        assertThrows(RecuperacionDatos.ConfirmacionMetasRequerida.class, () -> RespaldoZip.restaurar(z));
        assertThrows(RecuperacionDatos.ConfirmacionMetasRequerida.class, () -> RecuperacionDatos.restaurarSoloDatos(z));
        assertArrayEquals(antes, bytes());
    }
    @Test
    void p0802_confirmar() throws Exception {
        for (boolean v:List.of(false, true))for (boolean solo:List.of(false, true)) {
            PerfilSinteticoMcc.preparar();
            var legado = nuevo(false);
            legado.guardar(List.of(juegoTerminado()));
            var z = zip("antiguo.zip");
            var r = nuevo(v);
            guardar(r, NOV, META);
            r.guardar(List.of());
            byte[] antes = bytes();
            var aviso = assertThrows(RecuperacionDatos.ConfirmacionMetasRequerida.class, () -> {
                if (solo)RecuperacionDatos.restaurarSoloDatos(z, v);
                else RespaldoZip.restaurar(z, v);
            });
            assertArrayEquals(antes, bytes());
            Path p = solo ? RecuperacionDatos.restaurarSoloDatos(z, v, aviso.confirmacion()):RespaldoZip.restaurar(z,
                    v, aviso.confirmacion());
            assertArrayEquals(antes, Files.readAllBytes(p));
            var restaurado = repo(v);
            var items = restaurado.cargar();
            meta(restaurado, NOV, CERO, false);
            assertEquals(1, restaurado.consultarMetas(NOV, items).avances().getFirst().avance());
            assertFalse(raiz().has("metasMensuales"));
        }
    }
    @Test
    void p0803_sinMetas() throws Exception {
        escribir("{}");
        var z = zip("antiguo.zip");
        RespaldoZip.restaurar(z);
        assertFalse(raiz().has("metasMensuales"));
    }
    @Test
    void p0901_danado() throws Exception {
        var r = nuevo(false);
        guardar(r, NOV, META);
        byte[] antes = bytes();
        int n = 0;
        for (String s:List.of("{\"metasMensuales\":null}", "{\"metasMensuales\":" + SECCION.replace("\"juegos\":2",
                "\"juegos\":1,\"juegos\":2") + "}")) {
            var z = zipCrudo("malo" + (n++) + ".zip", s);
            assertThrows(IOException.class, () -> RespaldoZip.restaurar(z));
            assertThrows(IOException.class, () -> RecuperacionDatos.restaurarSoloDatos(z));
            assertArrayEquals(antes, bytes());
        }
    }
    @Test
    void p0902_diarioZip() throws Exception {
        var r = nuevo(false);
        guardar(r, NOV, META);
        Files.createDirectories(Rutas.IMAGENES);
        Path img = Rutas.IMAGENES.resolve("a.png");
        Files.write(img, new byte[] {1});
        var z = zip("nuevo.zip");
        guardar(r, NOV, LIM);
        byte[] antes = bytes();
        Files.write(img, new byte[] {2});
        System.setProperty("maw.b03.failAfterImage", "true");
        assertThrows(IOException.class, () -> RespaldoZip.restaurar(z));
        assertArrayEquals(antes, bytes());
        assertArrayEquals(new byte[] {2}, Files.readAllBytes(img));
        System.clearProperty("maw.b03.failAfterImage");
        DiarioZipImagenes.iniciar(List.of(Rutas.DATOS, Rutas.PAPELERA));
        Files.write(Rutas.DATOS, contenido(z, "datos.json"));
        DiarioZipImagenes.recuperarPendiente();
        assertArrayEquals(antes, bytes());
    }
    @Test
    void p0903_revertir() throws Exception {
        var r = nuevo(false);
        guardar(r, NOV, META);
        var z = zip("nuevo.zip");
        guardar(r, NOV, LIM);
        r.guardar(List.of(juegoTerminado()));
        byte[] antes = bytes();
        Path p = RecuperacionDatos.restaurarSoloDatos(z);
        RecuperacionDatos.revertir(p);
        assertArrayEquals(antes, bytes());
        var restaurado = repo(false);
        var items = restaurado.cargar();
        meta(restaurado, NOV, LIM, true);
        assertEquals(1, restaurado.consultarMetas(NOV, items).avances().getFirst().avance());
    }
    @Test
    void p1001_cargaCorrupta() throws Exception {
        for (boolean v:List.of(false, true)) {
            PerfilSinteticoMcc.preparar();
            escribir("{corrupto");
            byte[] antes = bytes();
            var r = repo(v);
            assertThrows(IllegalStateException.class, r::cargar);
            assertThrows(IllegalStateException.class, () -> guardar(r, NOV, META));
            assertArrayEquals(antes, bytes());
            Path aislado = Files.createTempDirectory("maw-32c-").toRealPath();
            try {
                Files.writeString(aislado.resolve(".maw-32c-sintetico"), "MAW32C_SYNTHETIC_ONLY\n");
                String ejecutable = Path.of(System.getProperty("java.home"), "bin", System.getProperty("os.name").startsWith("Windows") ? "java.exe":"java").toString();
                String cp = System.getProperty("java.class.path") + javaSeparator() + System.getProperty("jdk.module.path",
                        "");
                var proceso = new ProcessBuilder(ejecutable, "-Dmaw.generos.aislado=" + aislado, "-cp", cp, MetasPersistenciaTest.class.getName(),
                        aislado.toString(), Boolean.toString(v)).redirectErrorStream(true).start();
                try {
                    assertTrue(proceso.waitFor(25, java.util.concurrent.TimeUnit.SECONDS));
                    assertEquals(0, proceso.exitValue(), new String(proceso.getInputStream().readAllBytes()));
                }
                finally {
                    if (proceso.isAlive())proceso.destroyForcibly();
                }
            } finally {
                try (var rutas = Files.walk(aislado)) {
                    for (Path p:rutas.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);
                }
            }
        }
    }
    private static String javaSeparator() {
        return java.io.File.pathSeparator;
    }
    public static void main(String[] args) throws Exception {
        if (args.length != 2 || !Rutas.generosAislados() || !Rutas.BASE.equals(Path.of(args[0]).toRealPath()) || !Rutas.BASE.getFileName().toString().startsWith("maw-32c-")) throw new IllegalStateException("Perfil sintetico obligatorio.");
        var r = Boolean.parseBoolean(args[1]) ? RepositorioJson.paraGeneros():new RepositorioJson();
        r.cargar();
        r.guardarMetas(YearMonth.from(NOV), META, NOV);
        byte[] antes = Files.readAllBytes(Rutas.DATOS);
        Files.writeString(Rutas.BASE.resolve(".maw-32c-sintetico"), "marca alterada");
        assertThrows(IllegalStateException.class, () -> r.guardarMetas(YearMonth.from(NOV), LIM, NOV));
        assertArrayEquals(antes, Files.readAllBytes(Rutas.DATOS));
        assertEquals(2, r.consultarMetas(NOV, List.of()).avances().getFirst().meta());
    }
    @Test
    void p1002_contratos() throws Exception {
        escribir("{}");
        var r = nuevo(false);
        r.guardar(List.of(juego()));
        assertFalse(raiz().has("metasMensuales"));
        var v = nuevo(true);
        var otro = nuevo(true);
        otro.guardar(List.of());
        assertThrows(IllegalStateException.class, () -> v.guardar(List.of()));
    }
    @Test
    void p1003_arranque() throws Exception {
        for (boolean v:List.of(false, true)) {
            PerfilSinteticoMcc.preparar();
            var r = nuevo(v);
            meta(r, NOV, CERO, false);
            assertFalse(Files.exists(Rutas.DATOS));
            r.guardar(List.of());
            assertFalse(raiz().has("metasMensuales"));
            assertEquals(v ? 2:1, raiz().get("versionFormato").getAsInt());
        }
    }

    @Test
    void p0301_transaccionReal() throws Exception {
        for (boolean v:List.of(false, true)) {
            PerfilSinteticoMcc.preparar();
            var l = nuevo(false);
            l.guardar(List.of(juego()));
            var r = repo(v);
            var items = r.cargar();
            guardar(r, NOV, META);
            var seccion = raiz().get("metasMensuales");
            var papelera = new Papelera();
            EliminacionTransaccional.ejecutar(items, List.of(items.getFirst()), r, papelera);
            assertTrue(items.isEmpty());
            assertEquals(seccion, raiz().get("metasMensuales"));
            var entrada = papelera.listar().getFirst();
            if (v) {
                var plan = r.prepararRecuperacion(entrada.item());
                papelera.recuperarConGeneros(entrada, items, r, plan, Set.of());
            }
            else {
                var nuevos = List.of(entrada.item());
                DiarioRestauracion.ejecutar(() -> {
                    r.guardar(nuevos);
                    papelera.retirar(Set.of(entrada.id()));
                });
            }
            assertEquals(seccion, raiz().get("metasMensuales"));
            assertTrue(papelera.listar().isEmpty());
            assertEquals(1, repo(v).cargar().size());
        }
    }
    @Test
    void p0302_reconstruccion() throws Exception {
        seccion(SECCION);
        var r = nuevo(true);
        var raiz = raiz();
        var seccion = raiz.get("metasMensuales");
        raiz.addProperty(FormatoGeneros.BIBLIOTECA, "danada");
        escribir(raiz.toString());
        MigracionGeneros.aplicar(RepositorioJson.prepararReconstruccionGeneros(bytes()));
        assertEquals(seccion, raiz().get("metasMensuales"));
        meta(nuevo(true), NOV, META, true);
    }
    @Test
    void p0402_conflictoDurante() throws Exception {
        var r = nuevo(false);
        guardar(r, NOV, META);
        byte[] antes = bytes();
        byte[] externo = "{}".getBytes();
        assertThrows(IllegalStateException.class, () -> EscrituraRepositorioJson.guardarMetas(Rutas.DATOS, "{\"nuevo\":1}".getBytes(),
                antes,
                (temporal, destino) -> Files.write(destino, externo), (temporal, destino) -> fail("No debe publicar")));
        assertArrayEquals(externo, bytes());
        meta(r, NOV, META, true);
        try (var f = Files.list(Rutas.BASE)) {
            assertFalse(f.anyMatch(p -> p.toString().endsWith(".tmp")));
        }
    }
    @Test
    void p0403_verificacionYAtomicidad() throws Exception {
        var r = nuevo(false);
        guardar(r, NOV, META);
        byte[] antes = bytes(), nuevos = "{}".getBytes();
        assertThrows(IllegalStateException.class, () -> EscrituraRepositorioJson.guardarMetas(Rutas.DATOS, nuevos,
                antes,
                (temporal, destino) -> Files.writeString(temporal, "corrupto"), (temporal, destino) -> fail("No debe publicar")));
        assertArrayEquals(antes, bytes());
        assertThrows(IllegalStateException.class, () -> EscrituraRepositorioJson.guardarMetas(Rutas.DATOS, nuevos,
                antes,
                (temporal, destino) -> {
                }, (temporal, destino) -> {
                    throw new AtomicMoveNotSupportedException(temporal.toString(), destino.toString(), "Simulado");
                }));
        assertArrayEquals(antes, bytes());
        meta(r, NOV, META, true);
        try (var f = Files.list(Rutas.BASE)) {
            assertFalse(f.anyMatch(p -> p.toString().endsWith(".tmp")));
        }
    }
    @Test
    void p0404_diarioZipActivo() throws Exception {
        var r = nuevo(false);
        guardar(r, NOV, META);
        byte[] antes = bytes();
        DiarioZipImagenes.iniciar(List.of(Rutas.DATOS, Rutas.PAPELERA));
        assertThrows(IllegalStateException.class, () -> guardar(r, NOV, LIM));
        assertArrayEquals(antes, bytes());
        meta(r, NOV, META, true);
        DiarioZipImagenes.recuperarPendiente();
    }
    @Test
    void p0802_confirmacionObsoleta() throws Exception {
        escribir("{}");
        var z = zip("antiguo.zip");
        var r = nuevo(false);
        guardar(r, NOV, META);
        var a = assertThrows(RecuperacionDatos.ConfirmacionMetasRequerida.class, () -> RespaldoZip.restaurar(z));
        guardar(r, NOV, LIM);
        byte[] antes = bytes();
        assertThrows(RecuperacionDatos.ConfirmacionMetasRequerida.class, () -> RespaldoZip.restaurar(z, false, a.confirmacion()));
        assertArrayEquals(antes, bytes());
        var b = assertThrows(RecuperacionDatos.ConfirmacionMetasRequerida.class, () -> RespaldoZip.restaurar(z));
        Files.delete(z);
        zipCrudo("antiguo.zip", "{\"versionFormato\":1}");
        assertThrows(RecuperacionDatos.ConfirmacionMetasRequerida.class, () -> RespaldoZip.restaurar(z, false, b.confirmacion()));
        assertArrayEquals(antes, bytes());
    }
    @Test
    void p0901_rechazoV2() throws Exception {
        var r = nuevo(true);
        guardar(r, NOV, META);
        byte[] antes = bytes();
        var z = zipCrudo("invalido.zip", "{\"metasMensuales\":null}");
        assertThrows(IOException.class, () -> RespaldoZip.restaurar(z, true));
        assertThrows(IOException.class, () -> RecuperacionDatos.restaurarSoloDatos(z, true));
        assertArrayEquals(antes, bytes());
    }
    @Test
    void p1001_rechazadosYCamposAjenos() throws Exception {
        escribir("{\"versionFormato\":0,\"juegos\":[17],\"extra\":{\"nulo\":null}}");
        var r = nuevo(false);
        var anterior = raiz();
        guardar(r, NOV, META);
        var despues = raiz();
        despues.remove("metasMensuales");
        assertEquals(anterior, despues);
        assertEquals(1, r.cantidadRechazados());
        escribir("{\"juegos\":[],\"extra\":1,\"extra\":2}");
        var d = nuevo(false);
        byte[] antes = bytes();
        assertThrows(IllegalStateException.class, () -> guardar(d, NOV, META));
        assertArrayEquals(antes, bytes());
    }
    @Test
    void p1002_metasExternasEnLegado() throws Exception {
        escribir("{}");
        var a = nuevo(false);
        var b = nuevo(false);
        guardar(b, NOV, META);
        byte[] antes = bytes();
        assertThrows(IllegalStateException.class, () -> a.guardar(List.of()));
        assertArrayEquals(antes, bytes());
    }
}