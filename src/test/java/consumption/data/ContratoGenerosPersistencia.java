package consumption.data;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import consumption.model.AmbitoGenero;
import consumption.model.BibliotecaGeneros;
import consumption.model.Estado;
import consumption.model.ItemConsumption;
import consumption.model.Juego;
import consumption.model.Libro;
import consumption.model.Pelicula;
import consumption.model.ReferenciaGenero;
import consumption.model.Serie;
import consumption.model.TagGenero;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.AccessDeniedException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import static consumption.data.ComprobacionesMcc.exigir;
import static consumption.data.ComprobacionesMcc.igual;
import static consumption.data.ComprobacionesMcc.bytes;
import static consumption.data.ComprobacionesMcc.rechaza;
import static consumption.model.AmbitoGenero.JUEGOS;

final class ContratoGenerosPersistencia {
    private record Entorno(RepositorioJson repo, List<ItemConsumption> items, byte[] original, Path respaldo) {
        ItemConsumption item(String titulo) {
            return items.stream().filter(i -> i.getTitulo().equals(titulo)).findFirst().orElseThrow();
        }
        TagGenero tag(AmbitoGenero ambito, String nombre) {
            return repo.bibliotecaGeneros().buscarActivo(ambito, nombre).orElseThrow();
        }
    }

    private static Entorno migrado() throws Exception {
        PerfilSinteticoMcc.preparar();
        RepositorioJson legado = new RepositorioJson();
        legado.cargar();
        List<ItemConsumption> items = new ArrayList<>();
        items.add(juego("Juego", "Acción", Estado.TERMINADO));
        items.add(juego("Duplicado", "accion", Estado.TERMINADO));
        items.add(juego("Vacio", "Temporal", Estado.TERMINADO));
        items.add(juego("Coma", "Acción, aventura", Estado.TERMINADO));
        items.add(juego("Largo", "Temporal", Estado.TERMINADO));
        items.add(juego("Pendiente", "Acción", Estado.PENDIENTE));
        items.add(new Libro("Libro", 8, Estado.EN_PROGRESO, "Autor", "Acción", 100, 2020));
        items.add(new Pelicula("Pelicula", 8, Estado.EN_PROGRESO, "Director", "Acción", 100, 2020));
        items.add(new Serie("Serie", 8, Estado.ABANDONADO, "Creador", "acción", 2020, 1, 2, "Origen"));
        for (int i = 0; i < items.size(); i++) items.get(i).setNumero(i + 1);
        legado.guardar(items);
        JsonObject raiz = leer();
        raiz.getAsJsonArray("juegos").get(2).getAsJsonObject().addProperty("genero", "");
        raiz.getAsJsonArray("juegos").get(4).getAsJsonObject().addProperty("genero", "X".repeat(65));
        raiz.addProperty("campoDesconocido", "conservar");
        Files.writeString(Rutas.DATOS, raiz.toString());
        byte[] original = Files.readAllBytes(Rutas.DATOS);
        Path respaldo = Rutas.BASE.resolve("historico.zip");
        crearRespaldoDeEnsayo(respaldo);
        RepositorioJson repo = RepositorioJson.paraGeneros();
        return new Entorno(repo, repo.cargar(), original, respaldo);
    }

    static void migracionCompleta() throws Exception {
        Entorno e = migrado();
        igual(9, e.items.size());
        JsonObject antes = JsonParser.parseString(new String(e.original, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject despues = leer();
        igual(2, FormatoGeneros.version(despues));
        igual("conservar", despues.get("campoDesconocido").getAsString());
        for (String categoria : List.of("juegos", "libros", "peliculas", "series")) {
            var original = antes.getAsJsonArray(categoria);
            var migrada = despues.getAsJsonArray(categoria);
            igual(original.size(), migrada.size());
            for (int i = 0; i < original.size(); i++) {
                JsonObject a = original.get(i).getAsJsonObject().deepCopy();
                JsonObject b = migrada.get(i).getAsJsonObject().deepCopy();
                a.remove("genero"); b.remove(FormatoGeneros.REFERENCIAS);
                igual(a, b);
            }
        }
        for (String titulo : List.of("Juego", "Libro", "Pelicula", "Serie")) {
            igual("Acción", e.item(titulo).getGeneros().getFirst().nombre());
        }
        igual(e.item("Juego").getGeneros(), e.item("Duplicado").getGeneros());
        exigir(e.item("Vacio").tieneGenerosMigrados() && e.item("Vacio").getGeneros().isEmpty());
        igual(List.of("Acción, aventura"), e.item("Coma").getGeneros().stream().map(ReferenciaGenero::nombre).toList());
        igual("X".repeat(65), e.item("Largo").getGeneros().getFirst().nombre());
        igual(e.item("Pelicula").getGeneros(), e.item("Serie").getGeneros());
        try (var archivos = Files.list(Rutas.BASE)) {
            List<Path> respaldos = archivos.filter(p -> p.getFileName().toString().startsWith("datos-antes-generos-")).toList();
            igual(1, respaldos.size());
            bytes(e.original, Files.readAllBytes(respaldos.getFirst()));
        }
        byte[] migrado = Files.readAllBytes(Rutas.DATOS);
        igual(9, RepositorioJson.paraGeneros().cargar().size());
        bytes(migrado, Files.readAllBytes(Rutas.DATOS));
        exigir(e.repo.prepararMigracionGeneros(migrado).isEmpty());
    }

    static void formatoInvalido() throws Exception {
        Entorno e = migrado();
        JsonObject raiz = leer();
        JsonObject corrupta = raiz.deepCopy();
        corrupta.addProperty("versionFormato", 2.5);
        rechaza(JsonParseException.class, () -> FormatoGeneros.version(corrupta));
        corrupta.addProperty("versionFormato", "2");
        rechaza(JsonParseException.class, () -> FormatoGeneros.version(corrupta));
        corrupta.addProperty(FormatoGeneros.BIBLIOTECA, "invalida");
        rechaza(JsonParseException.class, () -> FormatoGeneros.leerBiblioteca(corrupta));
        var fila = raiz.getAsJsonArray("juegos").get(0).getAsJsonObject();
        fila.getAsJsonArray(FormatoGeneros.REFERENCIAS).add(fila.getAsJsonArray(FormatoGeneros.REFERENCIAS).get(0).deepCopy());
        rechaza(JsonParseException.class, () -> FormatoGeneros.leerReferencias(fila));
        igual(e.repo.bibliotecaGeneros().registros(), FormatoGeneros.leerBiblioteca(leer()).registros());
    }

    static void altaBajaYGuardado() throws Exception {
        Entorno e = migrado();
        var alta = e.repo.altaGenero(JUEGOS, "Persistente", e.items);
        var recarga = RepositorioJson.paraGeneros();
        recarga.cargar();
        igual(alta.id(), recarga.bibliotecaGeneros().buscarActivo(JUEGOS, "Persistente").orElseThrow().id());
        var id = e.tag(JUEGOS, "Acción").id();
        var antigua = e.item("Juego").getGeneros();
        e.repo.bajaGenero(JUEGOS, id, e.items);
        exigir(e.item("Juego").getGeneros().isEmpty() && e.item("Duplicado").getGeneros().isEmpty());
        exigir(!e.item("Libro").getGeneros().isEmpty());
        e.item("Juego").setGeneros(antigua);
        byte[] guardado = Files.readAllBytes(Rutas.DATOS);
        rechaza(IllegalArgumentException.class, () -> e.repo.guardar(e.items));
        bytes(guardado, Files.readAllBytes(Rutas.DATOS));
        e.item("Juego").setGeneros(List.of());
        e.repo.guardar(e.items);
        var recargado = RepositorioJson.paraGeneros();
        igual(9, recargado.cargar().size());
        exigir(!recargado.bibliotecaGeneros().buscar(id).orElseThrow().activo());
    }

    static void escrituraConInstantaneaObsoleta() throws Exception {
        Entorno e = migrado();
        BibliotecaGeneros biblioteca = e.repo.bibliotecaGeneros();
        var refs = e.item("Juego").getGeneros();
        Files.writeString(Rutas.DATOS, " ", StandardOpenOption.APPEND);
        byte[] alterado = Files.readAllBytes(Rutas.DATOS);
        rechaza(IllegalStateException.class, () -> e.repo.altaGenero(JUEGOS, "Fallo", e.items));
        rechaza(IllegalStateException.class, () -> e.repo.bajaGenero(JUEGOS, refs.getFirst().id(), e.items));
        bytes(alterado, Files.readAllBytes(Rutas.DATOS));
        exigir(e.repo.bibliotecaGeneros() == biblioteca);
        igual(refs, e.item("Juego").getGeneros());
        var plan = e.repo.prepararMigracionGeneros(e.original).orElseThrow();
        rechaza(IllegalStateException.class, () -> MigracionGeneros.aplicar(plan));
        bytes(alterado, Files.readAllBytes(Rutas.DATOS));
    }

    static void bibliotecaDanadaYReconstruccion() throws Exception {
        Entorno e = migrado();
        var raiz = leer();
        raiz.addProperty(FormatoGeneros.BIBLIOTECA, "corrupta");
        Files.writeString(Rutas.DATOS, raiz.toString());
        byte[] corrupto = Files.readAllBytes(Rutas.DATOS);
        var lector = RepositorioJson.paraGeneros();
        rechaza(IllegalStateException.class, lector::cargar);
        rechaza(IllegalStateException.class, () -> lector.guardar(List.of()));
        var plan = RepositorioJson.prepararReconstruccionGeneros(corrupto);
        bytes(corrupto, Files.readAllBytes(Rutas.DATOS));
        Path respaldo = MigracionGeneros.aplicar(plan);
        bytes(corrupto, Files.readAllBytes(respaldo));
        igual(9, lector.cargar().size());
        igual(e.item("Juego").getGeneros().getFirst().id(), lector.bibliotecaGeneros().buscarActivo(JUEGOS, "Acción").orElseThrow().id());
    }

    static void respaldoHistorico() throws Exception {
        Entorno e = migrado();
        RespaldoZip.restaurar(e.respaldo, true);
        igual(9, RepositorioJson.paraGeneros().cargar().size());
        igual(2, FormatoGeneros.version(leer()));
    }

    private static void crearRespaldoDeEnsayo(Path destino) throws IOException {
        Path externo = Rutas.BASE.getParent().resolve("ensayo-" + destino.getFileName());
        try {
            RespaldoZip.crear(externo);
            Files.move(externo, destino);
        } finally {
            Files.deleteIfExists(externo);
        }
    }

    static void respaldoFormatoDos() throws Exception {
        Entorno e = migrado();
        var sinUso = e.repo.altaGenero(JUEGOS, "Sin uso", e.items);
        var accion = e.tag(JUEGOS, "Acción");
        Path zip = Rutas.BASE.resolve("v2.zip");
        crearRespaldoDeEnsayo(zip);
        e.repo.bajaGenero(JUEGOS, sinUso.id(), e.items);
        e.repo.bajaGenero(JUEGOS, accion.id(), e.items);
        RespaldoZip.restaurar(zip, true);
        var recarga = RepositorioJson.paraGeneros();
        var items = recarga.cargar();
        igual(sinUso.id(), recarga.bibliotecaGeneros().buscarActivo(JUEGOS, "Sin uso").orElseThrow().id());
        igual(accion.id(), items.stream().filter(i -> i.getTitulo().equals("Juego")).findFirst().orElseThrow().getGeneros().getFirst().id());
    }

    static void recuperarPapeleraSinAutorizacion() throws Exception {
        recuperarPapelera(Set.of());
    }

    static void recuperarPapeleraConAutorizacion() throws Exception {
        recuperarPapelera(Set.of(0));
    }

    private static void recuperarPapelera(Set<Integer> autorizados) throws Exception {
        Entorno e = migrado();
        var item = e.item("Juego");
        var id = item.getGeneros().getFirst().id();
        Papelera papelera = new Papelera();
        papelera.enviar(List.of(item));
        e.items.remove(item);
        e.repo.guardar(e.items);
        e.repo.bajaGenero(JUEGOS, id, e.items);
        var entrada = papelera.listar().getFirst();
        var restaurado = papelera.recuperarConGeneros(entrada, e.items, e.repo, e.repo.prepararRecuperacion(entrada.item()), autorizados);
        igual(autorizados.size(), restaurado.getGeneros().size());
        if (!autorizados.isEmpty()) exigir(!restaurado.getGeneros().getFirst().id().equals(id));
        exigir(papelera.listar().isEmpty());
        igual(9, RepositorioJson.paraGeneros().cargar().size());
    }

    static void recuperarBorrador() throws Exception {
        Entorno e = migrado();
        var tag = e.tag(JUEGOS, "Acción");
        var refs = List.of(ReferenciaGenero.de(tag));
        BorradorFormulario.guardar("JUEGO", Map.of("titulo", "Borrador"), refs);
        var borrador = BorradorFormulario.leer("JUEGO").orElseThrow();
        igual(refs, borrador.generos);
        e.repo.bajaGenero(JUEGOS, tag.id(), e.items);
        var plan = BorradorFormulario.prepararGeneros(borrador, e.repo.bibliotecaGeneros(), null);
        exigir(plan.resolver(Set.of()).referencias().isEmpty());
        var recuperado = e.repo.recuperarGenerosBorrador(plan, Set.of(0), e.items);
        igual(1, recuperado.size());
        exigir(!recuperado.getFirst().id().equals(tag.id()));
    }

    static void recuperarRechazado() throws Exception {
        migrado();
        JsonObject raiz = leer();
        var fila = raiz.getAsJsonArray("juegos").get(0).getAsJsonObject().deepCopy();
        fila.addProperty("titulo", "");
        raiz.getAsJsonArray("juegos").add(fila);
        Files.writeString(Rutas.DATOS, raiz.toString());
        var repo = RepositorioJson.paraGeneros();
        var items = repo.cargar();
        igual(1, repo.cantidadRechazados());
        var rechazado = repo.getRechazados().getFirst();
        fila.addProperty("titulo", "Recuperado");
        fila.addProperty("numero", 99);
        var item = repo.interpretar(rechazado, fila.toString());
        repo.recuperarRechazado(rechazado, item, items, repo.prepararRecuperacion(item), Set.of());
        var lector = RepositorioJson.paraGeneros();
        igual(10, lector.cargar().size());
        igual(0, lector.cantidadRechazados());
    }

    static void recuperarLote() throws Exception {
        Entorno e = migrado();
        var primero = e.item("Juego");
        var segundo = e.item("Duplicado");
        var historico = primero.getGeneros().getFirst();
        e.items.remove(primero);
        e.items.remove(segundo);
        e.repo.guardar(e.items);
        e.repo.bajaGenero(JUEGOS, historico.id(), e.items);
        var uno = e.repo.prepararRecuperacion(primero);
        var dos = e.repo.prepararRecuperacion(segundo);
        var nuevos = new ArrayList<>(e.items);
        nuevos.add(primero);
        nuevos.add(segundo);
        var solicitudes = List.of(new RepositorioJson.RecuperacionSolicitada(primero, uno, Set.of(0)),
                new RepositorioJson.RecuperacionSolicitada(segundo, dos, Set.of(0)));
        byte[] guardado = Files.readAllBytes(Rutas.DATOS);
        rechaza(IllegalArgumentException.class,
                () -> e.repo.guardarRecuperaciones(nuevos, List.of(solicitudes.getFirst(), solicitudes.getFirst())));
        bytes(guardado, Files.readAllBytes(Rutas.DATOS));
        e.repo.guardarRecuperaciones(nuevos, solicitudes);
        igual(primero.getGeneros(), segundo.getGeneros());
        igual(1, primero.getGeneros().size());
        exigir(!primero.getGeneros().getFirst().id().equals(historico.id()));
        igual(9, RepositorioJson.paraGeneros().cargar().size());
    }

    static void rollbackDatosYPapelera() throws Exception {
        Entorno e = migrado();
        Papelera papelera = new Papelera();
        papelera.enviar(List.of(e.item("Juego")));
        byte[] datos = Files.readAllBytes(Rutas.DATOS);
        byte[] eliminados = Files.readAllBytes(Rutas.PAPELERA);
        rechaza(IOException.class, () -> DiarioRestauracion.ejecutar(() -> {
            e.repo.altaGenero(JUEGOS, "Transitorio", e.items);
            papelera.retirar(Set.of(papelera.listar().getFirst().id()));
            throw new IOException("Fallo sintetico posterior a ambas escrituras");
        }));
        bytes(datos, Files.readAllBytes(Rutas.DATOS));
        bytes(eliminados, Files.readAllBytes(Rutas.PAPELERA));
        exigir(!Files.exists(marcaDiario()));
        var recarga = RepositorioJson.paraGeneros();
        igual(9, recarga.cargar().size());
        exigir(recarga.bibliotecaGeneros().buscarActivo(JUEGOS, "Transitorio").isEmpty());
        igual(1, new Papelera().listar().size());
    }

    static void rollbackPendienteBloqueaEscritura() throws Exception {
        Entorno e = migrado();
        Papelera papelera = new Papelera();
        papelera.enviar(List.of(e.item("Juego")));
        byte[] datos = Files.readAllBytes(Rutas.DATOS);
        byte[] eliminados = Files.readAllBytes(Rutas.PAPELERA);
        String propiedad = "maw.c17.failRollbackSecond";
        String anterior = System.getProperty(propiedad);
        try {
            System.setProperty(propiedad, "true");
            rechaza(IOException.class, () -> DiarioRestauracion.ejecutar(() -> {
                e.repo.altaGenero(JUEGOS, "Transitorio", e.items);
                papelera.retirar(Set.of(papelera.listar().getFirst().id()));
                throw new IOException("Fallo sintetico de transaccion");
            }));
            exigir(Files.exists(marcaDiario()));
            bytes(datos, Files.readAllBytes(Rutas.DATOS));
            byte[] parcial = Files.readAllBytes(Rutas.PAPELERA);
            exigir(!java.util.Arrays.equals(eliminados, parcial));
            rechaza(IllegalStateException.class, () -> e.repo.altaGenero(JUEGOS, "Bloqueado", e.items));
            bytes(datos, Files.readAllBytes(Rutas.DATOS));
            bytes(parcial, Files.readAllBytes(Rutas.PAPELERA));
        } finally {
            if (anterior == null) System.clearProperty(propiedad);
            else System.setProperty(propiedad, anterior);
        }
        DiarioRestauracion.recuperarAntesDeCargar();
        bytes(datos, Files.readAllBytes(Rutas.DATOS));
        bytes(eliminados, Files.readAllBytes(Rutas.PAPELERA));
        exigir(!Files.exists(marcaDiario()));
        DiarioRestauracion.recuperarAntesDeCargar();
        bytes(eliminados, Files.readAllBytes(Rutas.PAPELERA));
    }

    static void recuperacionTrasProcesoInterrumpido() throws Exception {
        Entorno e = migrado();
        Papelera papelera = new Papelera();
        papelera.enviar(List.of(e.item("Juego")));
        byte[] datos = Files.readAllBytes(Rutas.DATOS);
        byte[] eliminados = Files.readAllBytes(Rutas.PAPELERA);
        Path hogar = Rutas.BASE.getParent();
        String token = java.util.UUID.randomUUID().toString();
        Files.writeString(hogar.resolve("marca-proceso-mcc"), token);
        String ejecutable = System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java";
        String comandoJava = Path.of(System.getProperty("java.home"), "bin", ejecutable).toString();
        String clases = Path.of(ProcesoDiarioMcc.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                + java.io.File.pathSeparator
                + Path.of(Rutas.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Process proceso = new ProcessBuilder(comandoJava, "-Duser.home=" + hogar, "-cp", clases,
                ProcesoDiarioMcc.class.getName(), hogar.toString(), token)
                .redirectErrorStream(true).redirectOutput(hogar.resolve("proceso-diario.log").toFile()).start();
        try {
            exigir(proceso.waitFor(30, TimeUnit.SECONDS));
            igual(73, proceso.exitValue());
        } finally {
            if (proceso.isAlive()) {
                proceso.destroyForcibly();
                exigir(proceso.waitFor(10, TimeUnit.SECONDS));
            }
        }
        exigir(Files.exists(marcaDiario()));
        exigir(!java.util.Arrays.equals(datos, Files.readAllBytes(Rutas.DATOS)));
        exigir(!java.util.Arrays.equals(eliminados, Files.readAllBytes(Rutas.PAPELERA)));
        var recarga = RepositorioJson.paraGeneros();
        rechaza(IllegalStateException.class, recarga::cargar);
        exigir(Files.exists(marcaDiario()));
        DiarioRestauracion.recuperarAntesDeCargar();
        igual(9, recarga.cargar().size());
        bytes(datos, Files.readAllBytes(Rutas.DATOS));
        bytes(eliminados, Files.readAllBytes(Rutas.PAPELERA));
        exigir(!Files.exists(marcaDiario()));
        igual(1, new Papelera().listar().size());
    }

    static void recuperacionDeCommitConfirmado() throws Exception {
        Entorno e = migrado();
        DiarioRestauracion.ejecutar(() -> e.repo.altaGenero(JUEGOS, "Confirmado", e.items));
        byte[] datos = Files.readAllBytes(Rutas.DATOS);
        Path directorio = marcaDiario().getParent();
        try (var rutas = Files.list(directorio)) {
            var confirmados = rutas.filter(p -> Files.isRegularFile(p.resolve("committed"))).toList();
            igual(1, confirmados.size());
            Files.writeString(marcaDiario(), confirmados.getFirst().getFileName().toString());
        }
        var recarga = RepositorioJson.paraGeneros();
        rechaza(IllegalStateException.class, recarga::cargar);
        exigir(Files.exists(marcaDiario()));
        DiarioRestauracion.recuperarAntesDeCargar();
        igual(9, recarga.cargar().size());
        exigir(recarga.bibliotecaGeneros().buscarActivo(JUEGOS, "Confirmado").isPresent());
        bytes(datos, Files.readAllBytes(Rutas.DATOS));
        exigir(!Files.exists(marcaDiario()));
    }

    private static Path marcaDiario() {
        return Rutas.BASE.resolve("diario-restauracion-c14").resolve("active");
    }

    @FunctionalInterface
    private interface PermisosTemporales extends AutoCloseable {
        @Override void close() throws IOException;
    }

    private static PermisosTemporales denegarEscritura() throws IOException {
        var almacen = Files.getFileStore(Rutas.BASE);
        if (almacen.supportsFileAttributeView("posix")) {
            var antes = Files.getPosixFilePermissions(Rutas.BASE);
            Files.setPosixFilePermissions(Rutas.BASE, PosixFilePermissions.fromString("r-x------"));
            return () -> Files.setPosixFilePermissions(Rutas.BASE, antes);
        }
        if (!almacen.supportsFileAttributeView("acl")) return null;
        var vista = Files.getFileAttributeView(Rutas.BASE, AclFileAttributeView.class);
        if (vista == null) return null;
        try {
            var antes = List.copyOf(vista.getAcl());
            var denegacion = AclEntry.newBuilder()
                    .setType(AclEntryType.DENY)
                    .setPrincipal(vista.getOwner())
                    .setPermissions(AclEntryPermission.WRITE_DATA, AclEntryPermission.APPEND_DATA)
                    .build();
            var temporal = new ArrayList<AclEntry>();
            temporal.add(denegacion);
            temporal.addAll(antes);
            vista.setAcl(temporal);
            return () -> vista.setAcl(antes);
        } catch (AccessDeniedException | UnsupportedOperationException | SecurityException ex) {
            return null;
        }
    }

    private static boolean creacionDenegada() throws IOException {
        Path temporal;
        try {
            temporal = Files.createTempFile(Rutas.BASE, "prueba-permisos-", ".tmp");
        } catch (AccessDeniedException ex) {
            return true;
        }
        Files.delete(temporal);
        return false;
    }

    static boolean permiteDenegarEscritura() throws Exception {
        PerfilSinteticoMcc.preparar();
        exigir(!creacionDenegada());
        try (var permisos = denegarEscritura()) {
            return permisos != null && creacionDenegada();
        }
    }

    static void falloEscrituraAltaBaja() throws Exception {
        Entorno e = migrado();
        var biblioteca = e.repo.bibliotecaGeneros();
        var referencias = e.item("Juego").getGeneros();
        byte[] bytes = Files.readAllBytes(Rutas.DATOS);
        try (var permisos = denegarEscritura()) {
            exigir(permisos != null && creacionDenegada());
            rechaza(IllegalStateException.class, () -> e.repo.altaGenero(JUEGOS, "Sin permiso", e.items));
            rechaza(IllegalStateException.class, () -> e.repo.bajaGenero(JUEGOS, referencias.getFirst().id(), e.items));
            bytes(bytes, Files.readAllBytes(Rutas.DATOS));
            exigir(e.repo.bibliotecaGeneros() == biblioteca);
            igual(referencias, e.item("Juego").getGeneros());
        }
        exigir(!creacionDenegada());
    }

    static void falloEscrituraMigracion() throws Exception {
        Entorno e = migrado();
        Files.write(Rutas.DATOS, e.original);
        var plan = e.repo.prepararMigracionGeneros(e.original).orElseThrow();
        try (var permisos = denegarEscritura()) {
            exigir(permisos != null && creacionDenegada());
            rechaza(IllegalStateException.class, () -> MigracionGeneros.aplicar(plan));
            bytes(e.original, Files.readAllBytes(Rutas.DATOS));
        }
        exigir(!creacionDenegada());
    }

    private static JsonObject leer() throws Exception {
        return JsonParser.parseString(Files.readString(Rutas.DATOS)).getAsJsonObject();
    }

    private static Juego juego(String titulo, String genero, Estado estado) {
        Juego juego = new Juego(titulo, estado == Estado.PENDIENTE ? 0 : 8, estado, "PC", genero, "Estudio", 2020, 1);
        if (estado == Estado.TERMINADO) {
            juego.setPorcentaje(100);
            juego.setFechaTermino(LocalDate.of(2026, 11, 1));
            juego.setVecesConsumido(1);
        }
        juego.setComentario("Nota sintetica");
        return juego;
    }
}