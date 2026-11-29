package consumption.data;

import consumption.model.BibliotecaGeneros;
import consumption.model.ConsultaGeneros;
import consumption.model.Estado;
import consumption.model.GraficosEstadisticas;
import consumption.model.ItemConsumption;
import consumption.model.Juego;
import consumption.model.Libro;
import consumption.model.NombreGenero;
import consumption.model.Pelicula;
import consumption.model.ReferenciaGenero;
import consumption.model.ReglasInicio;
import consumption.model.Serie;
import consumption.model.TagGenero;
import consumption.ui.ReglasForm;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import static consumption.data.ComprobacionesMcc.exigir;
import static consumption.data.ComprobacionesMcc.igual;
import static consumption.data.ComprobacionesMcc.rechaza;
import static consumption.model.AmbitoGenero.AUDIOVISUAL;
import static consumption.model.AmbitoGenero.JUEGOS;
import static consumption.model.AmbitoGenero.LIBROS;
import static consumption.model.GraficosEstadisticas.FiltroGenero.TODOS;

final class ContratoGenerosModelo {
    static void normalizacion() throws Exception {
        igual("ACCION", NombreGenero.clave("aCCion"));
        igual("ACCION", NombreGenero.clave("Acción"));
        exigir(!NombreGenero.clave("Diseño").equals(NombreGenero.clave("Diseno")));
        igual("Ñ", NombreGenero.clave("N\u0303"));
        igual("Acción", NombreGenero.nuevo("  Acción  "));
        igual(40, NombreGenero.nuevo("a".repeat(40)).length());
        rechaza(IllegalArgumentException.class, () -> NombreGenero.nuevo("a".repeat(41)));
    }

    static void duplicadosYAmbitos() throws Exception {
        var juegos = BibliotecaGeneros.vacia().alta(JUEGOS, "Acción");
        var duplicado = juegos.biblioteca().alta(JUEGOS, "accion");
        igual(juegos.tag(), duplicado.tag());
        exigir(juegos.biblioteca() == duplicado.biblioteca());
        var libros = duplicado.biblioteca().alta(LIBROS, "Acción");
        var audiovisual = libros.biblioteca().alta(AUDIOVISUAL, "Acción");
        igual(3, Set.of(juegos.tag().id(), libros.tag().id(), audiovisual.tag().id()).size());
        var etiquetas = List.of(juegos.tag(), libros.tag(), audiovisual.tag());
        for (TagGenero origen : etiquetas) {
            for (TagGenero destino : etiquetas) {
                if (origen.ambito() != destino.ambito()) {
                    rechaza(IllegalArgumentException.class,
                            () -> audiovisual.biblioteca().baja(destino.ambito(), origen.id()));
                }
            }
        }
        rechaza(IllegalArgumentException.class, () -> audiovisual.biblioteca().resolver(JUEGOS, List.of(ReferenciaGenero.de(libros.tag()))));
    }

    static void bajaYRecuperacionExplicita() throws Exception {
        var alta = BibliotecaGeneros.vacia().alta(JUEGOS, "Acción");
        var baja = alta.biblioteca().baja(JUEGOS, alta.tag().id());
        exigir(!baja.buscar(alta.tag().id()).orElseThrow().activo());
        rechaza(IllegalArgumentException.class, () -> baja.resolver(JUEGOS, List.of(ReferenciaGenero.de(alta.tag()))));
        var plan = RecuperacionGeneros.preparar(baja, JUEGOS, List.of(ReferenciaGenero.de(alta.tag())), null, true);
        exigir(plan.resolver(Set.of()).referencias().isEmpty());
        rechaza(IllegalArgumentException.class, () -> plan.resolver(Set.of(1)));
        var recuperado = plan.resolver(Set.of(0));
        igual(1, recuperado.referencias().size());
        exigir(!recuperado.referencias().getFirst().id().equals(alta.tag().id()));
        exigir(!recuperado.biblioteca().buscar(alta.tag().id()).orElseThrow().activo());
        var nueva = baja.alta(JUEGOS, "Acción");
        var mismoNombre = RecuperacionGeneros.preparar(nueva.biblioteca(), JUEGOS,
                List.of(ReferenciaGenero.de(alta.tag())), null, true);
        igual(nueva.tag().id(), mismoNombre.resolver(Set.of(0)).referencias().getFirst().id());
    }

    static void referenciasInvalidas() throws Exception {
        var alta = BibliotecaGeneros.vacia().alta(JUEGOS, "Acción");
        var ref = ReferenciaGenero.de(alta.tag());
        rechaza(IllegalArgumentException.class, () -> alta.biblioteca().resolver(JUEGOS, List.of(ref, ref)));
        rechaza(IllegalArgumentException.class, () -> alta.biblioteca().resolver(JUEGOS,
                List.of(new ReferenciaGenero(ref.id(), "Otra"))));
        rechaza(IllegalArgumentException.class, () -> new BibliotecaGeneros(List.of(alta.tag(), alta.tag())));
        rechaza(IllegalArgumentException.class, () -> new BibliotecaGeneros(List.of(alta.tag(),
                new TagGenero(UUID.randomUUID(), JUEGOS, "accion", true))));
        rechaza(IllegalArgumentException.class, () -> RecuperacionGeneros.preparar(alta.biblioteca(), LIBROS,
                List.of(ref), null, true));
    }

    static void consultaExactaYLibre() {
        Juego juego = juego("Titulo sintético", Estado.EN_PROGRESO);
        juego.setGeneros(List.of(ref("Acción"), ref("Mundo abierto"), ref("Diseño")));
        for (String consulta : List.of("genero:accion", "genero:\"Mundo abierto\"", "genero:acción genero:diseño", "Titulo genero:accion", "abierto")) {
            var analizada = ConsultaGeneros.analizar(consulta);
            exigir(analizada.valida() && analizada.coincideTabla(juego) && analizada.coincideInicio(juego));
        }
        for (String consulta : List.of("genero:acci", "genero:diseno", "genero:accion genero:terror", "ausente genero:accion")) {
            var analizada = ConsultaGeneros.analizar(consulta);
            exigir(analizada.valida() && !analizada.coincideTabla(juego) && !analizada.coincideInicio(juego));
        }
    }

    static void consultaMalformada() {
        Juego juego = juego("Titulo", Estado.EN_PROGRESO);
        juego.setGeneros(List.of(ref("Acción")));
        for (String consulta : List.of("genero:", "genero: accion", "genero:\"sin cerrar", "genero:\"\"", "genero:\"accion\"x", "genero:a\\b")) {
            var analizada = ConsultaGeneros.analizar(consulta);
            exigir(!analizada.valida() && !analizada.coincideTabla(juego) && !analizada.coincideInicio(juego));
        }
    }

    static void rankingE2() {
        Juego juego = juego("Juego", Estado.EN_PROGRESO);
        juego.setGeneros(List.of(ref("Acción"), ref("Terror")));
        Juego pendiente = juego("Pendiente", Estado.PENDIENTE);
        pendiente.setGeneros(List.of(ref("Acción")));
        Juego sinGenero = juego("Sin genero", Estado.EN_PROGRESO);
        sinGenero.setGeneros(List.of());
        Libro libro = Libro.conGeneros("Libro", 8, Estado.ABANDONADO, "Autor", List.of(), 100, 2020);
        libro.setGeneros(List.of(ref("Acción")));
        Pelicula pelicula = Pelicula.conGeneros("Pelicula", 8, Estado.EN_PROGRESO, "Director", List.of(), 100, 2020);
        Serie serie = Serie.conGeneros("Serie", 8, Estado.EN_PROGRESO, "Creador", List.of(), 2020, 1, 2, "Origen");
        var audiovisual = BibliotecaGeneros.vacia().alta(AUDIOVISUAL, "Acción");
        pelicula.setGeneros(List.of(ReferenciaGenero.de(audiovisual.tag())));
        serie.setGeneros(pelicula.getGeneros());
        List<ItemConsumption> items = List.of(juego, juego, pendiente, sinGenero, libro, pelicula, serie);
        var ranking = GraficosEstadisticas.rankingGeneros(items, TODOS);
        igual(4, ranking.totalElegibles());
        igual(3L, ranking.barras().stream().filter(b -> b.nombre().equals("ACCION")).count());
        igual(5, ranking.barras().stream().mapToInt(GraficosEstadisticas.BarraGenero::cantidad).sum());
        igual(2, ranking.barras().getFirst().cantidad());
        igual(AUDIOVISUAL, ranking.barras().getFirst().ambito());
        for (var filtro : GraficosEstadisticas.FiltroGenero.values()) {
            if (filtro != TODOS) igual(1, GraficosEstadisticas.rankingGeneros(items, filtro).totalElegibles());
        }
        igual(0, GraficosEstadisticas.rankingGeneros(List.of(pendiente, sinGenero), TODOS).totalElegibles());
        exigir(GraficosEstadisticas.rankingGeneros(List.of(), TODOS).barras().isEmpty());
        juego.setVecesConsumido(5);
        igual(ranking, GraficosEstadisticas.rankingGeneros(items, TODOS));
        igual(new BibliotecaGeneros.Uso(2, 1, 1), audiovisual.biblioteca().uso(AUDIOVISUAL, audiovisual.tag().id(), items));
    }

    static void rankingSinTope() {
        Juego juego = juego("Juego", Estado.EN_PROGRESO);
        juego.setGeneros(java.util.stream.IntStream.range(0, 24).mapToObj(i -> ref("Genero " + i)).toList());
        igual(24, GraficosEstadisticas.rankingGeneros(List.of(juego), TODOS).barras().size());
    }

    static void configuracionRegional() {
        Locale anterior = Locale.getDefault();
        try {
            for (Locale locale : List.of(Locale.forLanguageTag("es-CL"), Locale.forLanguageTag("tr-TR"))) {
                Locale.setDefault(locale);
                igual("inicio", ReglasInicio.normalizar("INICIO"));
                igual("diseno", ReglasInicio.normalizar("DISEÑO"));
                igual(0, ReglasForm.indiceDeCampo("TITULO invalido", List.of("TÍTULO", "NOTA")));
                igual("ACCION", NombreGenero.clave("acción"));
                exigir(!NombreGenero.clave("Diseño").equals(NombreGenero.clave("Diseno")));
                Juego registro = juego("INICIO", Estado.EN_PROGRESO);
                registro.setGeneros(List.of(ref("Diseño")));
                exigir(ConsultaGeneros.analizar("inicio genero:diseño").coincideInicio(registro));
                exigir(!ConsultaGeneros.analizar("genero:diseno").coincideTabla(registro));
            }
        } finally {
            Locale.setDefault(anterior);
        }
    }

    private static Juego juego(String titulo, Estado estado) {
        return Juego.conGeneros(titulo, 8, estado, "PC", List.of(), "Estudio", 2020, 1);
    }

    private static ReferenciaGenero ref(String nombre) {
        return new ReferenciaGenero(UUID.randomUUID(), nombre);
    }
}