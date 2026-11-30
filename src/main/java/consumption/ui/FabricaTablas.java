package consumption.ui;

import consumption.data.Preferencias;
import consumption.data.RepositorioJson;
import consumption.model.BibliotecaGeneros;
import consumption.model.Estado;
import consumption.model.ItemConsumption;
import consumption.model.Juego;
import consumption.model.Libro;
import consumption.model.Pelicula;
import consumption.model.Serie;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;

final class FabricaTablas {
    private final List<ItemConsumption> items;
    private final RepositorioJson repositorio;
    private final Preferencias preferencias;
    private final Supplier<LocalDate> fechaActividad;

    FabricaTablas(List<ItemConsumption> items, RepositorioJson repositorio, Preferencias preferencias,
                  Supplier<LocalDate> fechaActividad) {
        this.fechaActividad = fechaActividad;
        this.items = items;
        this.repositorio = repositorio;
        this.preferencias = preferencias;
    }

    private BibliotecaGeneros bibliotecaParaVista() {
        return repositorio.usaGeneros() ? repositorio.bibliotecaGeneros() : null;
    }

    PaginaTabla<Juego> paginaJuegos() {
        List<Juego> juegos = items.stream().filter(Juego.class::isInstance).map(Juego.class::cast).toList();
        PaginaTabla<Juego> p = new PaginaTabla<>("JUEGOS", juegos, preferencias, bibliotecaParaVista(), fechaActividad);
        p.agregarColumna("plataforma", "PLATAFORMA", Juego::getPlataforma, true);
        p.agregarColumna("genero", "GENERO", Juego::generosTexto, true);
        p.agregarColumna("desarrollador", "DESARROLLADORA", Juego::getDesarrollador, false);
        p.agregarColumna("anio", "AÑO", Juego::getAnio, false);
        p.agregarColumna("horas", "HORAS", Juego::getHorasJugadas, false);
        return p;
    }

    PaginaTabla<Libro> paginaLibros() {
        List<Libro> libros = items.stream().filter(Libro.class::isInstance).map(Libro.class::cast).toList();
        PaginaTabla<Libro> p = new PaginaTabla<>("LIBROS", libros, preferencias, bibliotecaParaVista(), fechaActividad);
        p.agregarColumna("autor", "AUTORIA", Libro::getAutor, true);
        p.agregarColumna("genero", "GENERO", Libro::generosTexto, true);
        p.agregarColumna("paginas", "PAGINAS", Libro::getPaginas, false);
        p.agregarColumna("anio", "AÑO", Libro::getAnio, false);
        return p;
    }

    PaginaTabla<Pelicula> paginaPeliculas() {
        List<Pelicula> peliculas = items.stream().filter(Pelicula.class::isInstance).map(Pelicula.class::cast).toList();
        PaginaTabla<Pelicula> p = new PaginaTabla<>("PELICULAS", peliculas, preferencias,
                bibliotecaParaVista(), fechaActividad);
        p.agregarColumna("director", "DIRIGIDA POR", Pelicula::getDirector, true);
        p.agregarColumna("genero", "GENERO", Pelicula::generosTexto, true);
        p.agregarColumna("duracion", "DURACION (MIN)", Pelicula::getDuracionMin, false);
        p.agregarColumna("anio", "AÑO", Pelicula::getAnio, false);
        return p;
    }

    PaginaTabla<Serie> paginaSeries() {
        List<Serie> series = items.stream().filter(Serie.class::isInstance).map(Serie.class::cast).toList();
        PaginaTabla<Serie> p = new PaginaTabla<>("SERIES", series, preferencias, bibliotecaParaVista(), fechaActividad);
        p.agregarColumna("creador", "CREADOR", Serie::getCreador, true);
        p.agregarColumna("genero", "GENERO", Serie::generosTexto, true);
        p.agregarColumna("temporadas", "TEMPORADAS", Serie::getTemporadas, false);
        p.agregarColumna("episodios", "EPISODIOS", Serie::getEpisodios, false);
        p.agregarColumna("anio", "AÑO", Serie::getAnio, false);
        p.agregarColumna("origen", "ORIGEN", s -> s.getOrigen().isEmpty() ? "-" : s.getOrigen(), false);
        return p;
    }

    PaginaTabla<ItemConsumption> paginaPendientes() {
        List<ItemConsumption> pendientes = items.stream()
                .filter(i -> i.getEstado() == Estado.PENDIENTE).toList();
        PaginaTabla<ItemConsumption> p = new PaginaTabla<>("PENDIENTES", pendientes, preferencias,
                bibliotecaParaVista(), fechaActividad);
        p.agregarColumna("tipo", "TIPO", i -> Nombres.singular(i.getTipo()), true);
        p.agregarColumna("genero", "GENERO", ItemConsumption::generosTexto, true);
        return p;
    }
}