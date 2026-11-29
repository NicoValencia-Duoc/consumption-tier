package consumption.ui;

import consumption.model.Estado;
import consumption.model.Formato;
import consumption.model.Juego;

import javafx.scene.control.TextField;

import java.util.List;

public class FormularioJuego extends FormularioItem<Juego> {

    private final TextField plataforma = new TextField();
    private final TextField genero = new TextField();
    private final TextField desarrollador = new TextField();
    private final TextField anio = new TextField();
    private final TextField horas = new TextField();

    @Override protected List<String> nombresCriterios() { return Juego.CRITERIOS; }

    @Override protected String nombreTipo() { return "JUEGO"; }
    @Override protected boolean permiteSuperarCien() { return true; }
    @Override protected boolean avanceAutomaticoAlTerminar() { return false; }

    @Override protected void agregarCamposPropios() {
        agregarFilaBorrador("PLATAFORMA", plataforma, "PLATAFORMA#T0");
        agregarCampoGenero(genero);
        agregarFilaBorrador("DESARROLLADOR", desarrollador, "DESARROLLADOR#T0");
        agregarFilaBorrador("AÑO", anio, "AÑO#T0");
        agregarFilaBorrador("HORAS JUGADAS", horas, "HORAS JUGADAS#T0");
        normalizarDecimal(horas);
    }

    @Override protected void cargarPropios(Juego j) {
        plataforma.setText(j.getPlataforma());
        if (!usaGeneros()) genero.setText(j.getGenero());
        desarrollador.setText(j.getDesarrollador());
        anio.setText(String.valueOf(j.getAnio()));
        horas.setText(Formato.decimal(j.getHorasJugadas()));
    }

    @Override protected Juego crear(String titulo, double nota, Estado estado) {
        if (usaGeneros()) return Juego.conGeneros(titulo, nota, estado, texto(plataforma), referenciasGenero(), texto(desarrollador),
                entero(anio, "El año"), decimal(horas, "Las horas"));
        return new Juego(titulo, nota, estado, texto(plataforma), texto(genero), texto(desarrollador),
                entero(anio, "El año"), decimal(horas, "Las horas"));
    }

    @Override protected void aplicarPropios(Juego j) {
        j.setPlataforma(texto(plataforma));
        if (usaGeneros()) j.setGeneros(referenciasGenero());
        else j.setGenero(texto(genero));
        j.setDesarrollador(texto(desarrollador));
        j.setAnio(entero(anio, "El año"));
        j.setHorasJugadas(decimal(horas, "Las horas"));
    }
}