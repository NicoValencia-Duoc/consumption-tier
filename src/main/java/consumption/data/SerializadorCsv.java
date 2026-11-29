package consumption.data;

import consumption.model.Estado;

final class SerializadorCsv {
    private static final String SEPARADOR = ";";
    private final StringBuilder csv = new StringBuilder("\uFEFF");
    private boolean primero = true;

    void agregarCampo(String valor) {
        if (!primero) csv.append(SEPARADOR);
        csv.append(campo(valor));
        primero = false;
    }

    void agregarValor(Object valor) {
        agregarCampo(texto(valor));
    }

    void cerrarFila() {
        csv.append("\r\n");
        primero = true;
    }

    String contenido() {
        return csv.toString();
    }

    private static String texto(Object valor) {
        if (valor == null) return "";
        if (valor instanceof Estado e) return e.getEtiqueta();
        if (valor instanceof Double d) return String.valueOf(d).replace('.', ',');
        return valor.toString();
    }

    private static String campo(String texto) {
        String t = texto;
        boolean pareceFormula = !t.isEmpty() && "=+-@".indexOf(t.charAt(0)) >= 0 && !t.equals("-");
        if (pareceFormula) {
            t = "'" + t;
        }
        if (t.contains(SEPARADOR) || t.contains("\"") || t.contains("\n") || t.contains("\r")) {
            t = "\"" + t.replace("\"", "\"\"") + "\"";
        }
        return t;
    }
}