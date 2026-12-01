package consumption.ui;

import consumption.model.Estado;

import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.CheckBox;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class CamposBorrador {
    private CamposBorrador() {}

    record Campo(String clave, Node campo) {}

    static void vigilarNodo(Node nodo, Runnable cambio) {
        if (nodo instanceof TextInputControl entrada) {
            entrada.textProperty().addListener((o, a, b) -> cambio.run());
        } else if (nodo instanceof CheckBox casilla) {
            casilla.selectedProperty().addListener((o, a, b) -> cambio.run());
        }
        if (nodo instanceof Parent padre) {
            for (Node hijo : padre.getChildrenUnmodifiable()) {
                vigilarNodo(hijo, cambio);
            }
        }
    }

    static Map<String, String> capturar(List<Campo> campos, Estado estado,
                                        DeslizadorAvance avance, Map<String, FilaCriterio> criterios) {
        Map<String, String> datos = new LinkedHashMap<>();
        for (Campo campo : campos) {
            if (campo.campo() instanceof TextInputControl entrada) {
                datos.put(campo.clave(), entrada.getText());
            } else if (campo.campo() instanceof CheckBox casilla) {
                datos.put(campo.clave(), Boolean.toString(casilla.isSelected()));
            }
        }
        datos.put("@ESTADO", estado.name());
        datos.put("@AVANCE", Double.toString(avance.getValor()));
        for (Map.Entry<String, FilaCriterio> e : criterios.entrySet()) {
            Double valor = e.getValue().getValor();
            datos.put("@CRITERIO:" + e.getKey(),
                    valor == null ? "N/A" : Double.toString(valor));
        }
        return datos;
    }

    static List<Campo> historicos(String etiqueta, Node nodo) {
        List<TextInputControl> entradas = new ArrayList<>();
        List<CheckBox> casillas = new ArrayList<>();
        buscarControles(nodo, entradas, casillas);
        List<Campo> campos = new ArrayList<>();
        for (int i = 0; i < entradas.size(); i++) {
            campos.add(new Campo(etiqueta + "#T" + i, entradas.get(i)));
        }
        for (int i = 0; i < casillas.size(); i++) {
            campos.add(new Campo(etiqueta + "#C" + i, casillas.get(i)));
        }
        return campos;
    }

    private static void buscarControles(Node nodo, List<TextInputControl> textos,
                                        List<CheckBox> casillas) {
        if (nodo instanceof TextInputControl texto) textos.add(texto);
        if (nodo instanceof CheckBox casilla) casillas.add(casilla);
        if (nodo instanceof Parent padre) {
            for (Node hijo : padre.getChildrenUnmodifiable()) {
                buscarControles(hijo, textos, casillas);
            }
        }
    }

    static void aplicar(Map<String, String> datos, List<Campo> campos,
                        Map<Estado, ToggleButton> chips, DeslizadorAvance avance,
                        Map<String, FilaCriterio> criterios) {
        String estado = datos.get("@ESTADO");
        if (estado != null) {
            try {
                chips.get(Estado.valueOf(estado)).setSelected(true);
            } catch (IllegalArgumentException ignorado) {
            }
        }

        for (Campo campo : campos) {
            String valor = datos.get(campo.clave());
            if (valor == null) continue;
            if (campo.campo() instanceof TextInputControl entrada) {
                entrada.setText(valor);
            } else if (campo.campo() instanceof CheckBox casilla) {
                casilla.setSelected(Boolean.parseBoolean(valor));
            }
        }

        String porcentaje = datos.get("@AVANCE");
        if (porcentaje != null) {
            try {
                avance.setValor(ReglasForm.leerDecimal(porcentaje));
            } catch (NumberFormatException ignorado) {
            }
        }

        for (Map.Entry<String, FilaCriterio> e : criterios.entrySet()) {
            String valor = datos.get("@CRITERIO:" + e.getKey());
            if (valor == null) continue;
            try {
                e.getValue().setValor("N/A".equals(valor)
                        ? null : ReglasForm.leerDecimal(valor));
            } catch (NumberFormatException ignorado) {
            }
        }
    }

}
