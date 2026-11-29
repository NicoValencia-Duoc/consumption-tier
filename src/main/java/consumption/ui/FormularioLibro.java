package consumption.ui;

import consumption.model.Estado;
import consumption.model.Libro;

import javafx.scene.control.TextField;

import java.util.List;


public class FormularioLibro extends FormularioItem<Libro> {

    private final TextField autor = new TextField();
    private final TextField genero = new TextField();
    private final TextField paginas = new TextField();
    private final TextField anio = new TextField();

    @Override protected List<String> nombresCriterios() { return Libro.CRITERIOS; }

    @Override protected String nombreTipo() { return "LIBRO"; }

    @Override protected void agregarCamposPropios() {
        agregarFilaBorrador("AUTORIA", autor, "AUTORIA#T0");
        agregarCampoGenero(genero);
        agregarFilaBorrador("PAGINAS", paginas, "PAGINAS#T0");
        agregarFilaBorrador("AÑO", anio, "AÑO#T0");
    }

    @Override protected void cargarPropios(Libro l) {
        autor.setText(l.getAutor());
        if (!usaGeneros()) genero.setText(l.getGenero());
        paginas.setText(String.valueOf(l.getPaginas()));
        anio.setText(String.valueOf(l.getAnio()));
    }

    @Override protected Libro crear(String titulo, double nota, Estado estado) {
        if (usaGeneros()) return Libro.conGeneros(titulo, nota, estado, texto(autor), referenciasGenero(),
                entero(paginas, "Las paginas"), entero(anio, "El año"));
        return new Libro(titulo, nota, estado, texto(autor), texto(genero),
                entero(paginas, "Las paginas"), entero(anio, "El año"));
    }

    @Override protected void aplicarPropios(Libro l) {
        l.setAutor(texto(autor));
        if (usaGeneros()) l.setGeneros(referenciasGenero());
        else l.setGenero(texto(genero));
        l.setPaginas(entero(paginas, "Las paginas"));
        l.setAnio(entero(anio, "El año"));
    }
}