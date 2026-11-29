package consumption.data;

import consumption.model.ItemConsumption;
import consumption.model.Juego;
import consumption.model.Libro;
import consumption.model.Pelicula;
import consumption.model.Serie;

final class ValidadorRegistroJson {
    private ValidadorRegistroJson() {
    }

    static void validar(ItemConsumption i) {
        validar(i, true);
    }

    static void validar(ItemConsumption i, boolean generoLegado) {
        if (i == null) throw new IllegalArgumentException("Registro vacio");
        i.setTitulo(i.getTitulo());
        i.setEstado(i.getEstado());
        i.setNota(i.getNota());
        i.setPorcentaje(i.getPorcentaje());
        i.setComentario(i.getComentario());
        i.setConQuien(i.getConQuien());
        if (i.getVecesConsumido() < 0 || i.getVecesConsumido() > ItemConsumption.MAX_VECES) {
            throw new IllegalArgumentException("Contador fuera de rango");
        }
        for (var criterio : i.getCriterios().entrySet()) {
            String nombre = criterio.getKey();
            Double valor = criterio.getValue();
            if (!i.getNombresCriterios().contains(nombre) || valor == null
                    || !Double.isFinite(valor) || valor < 0 || valor > 10) {
                throw new IllegalArgumentException("Criterio invalido: " + nombre);
            }
        }
        if (!Double.isFinite(i.getNota()) || !Double.isFinite(i.getPorcentaje())) {
            throw new IllegalArgumentException("Nota o avance no finito");
        }
        if (i instanceof Juego j) {
            j.setPlataforma(j.getPlataforma());
            if (generoLegado) j.setGenero(j.getGenero());
            j.setDesarrollador(j.getDesarrollador());
            j.setAnio(j.getAnio());
            j.setHorasJugadas(j.getHorasJugadas());
            if (!Double.isFinite(j.getHorasJugadas()))
                throw new IllegalArgumentException("Horas no finitas");
        } else if (i instanceof Libro l) {
            l.setAutor(l.getAutor());
            if (generoLegado) l.setGenero(l.getGenero());
            l.setPaginas(l.getPaginas());
            l.setAnio(l.getAnio());
        } else if (i instanceof Pelicula p) {
            p.setDirector(p.getDirector());
            if (generoLegado) p.setGenero(p.getGenero());
            p.setDuracionMin(p.getDuracionMin());
            p.setAnio(p.getAnio());
        } else if (i instanceof Serie s) {
            s.setCreador(s.getCreador());
            if (generoLegado) s.setGenero(s.getGenero());
            s.setAnio(s.getAnio());
            s.setTemporadas(s.getTemporadas());
            s.setEpisodios(s.getEpisodios());
            s.setOrigen(s.getOrigen());
        }
        i.validarCoherencia();
    }
}
