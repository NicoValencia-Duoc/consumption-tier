package consumption.ui;

import consumption.data.RegistroErrores;
import javafx.scene.text.Font;

import java.io.IOException;
import java.io.InputStream;

public class Tipografia {

    private static final String[] ARCHIVOS = {
            "Orbitron-Regular.ttf", "Orbitron-Bold.ttf",
            "Rajdhani-Regular.ttf", "Rajdhani-Bold.ttf",
            "ShareTechMono-Regular.ttf"};

    public static void cargar() {
        for (String archivo : ARCHIVOS) {
            try (InputStream in = Tipografia.class.getResourceAsStream("/consumption/fuentes/" + archivo)) {
                if (in == null) {
                    RegistroErrores.notificar(RegistroErrores.Codigo.RECURSO_FUENTE, null);
                    continue;
                }
                Font fuente = Font.loadFont(in, 12);
                if (fuente == null) RegistroErrores.notificar(RegistroErrores.Codigo.RECURSO_FUENTE, null);
                else System.out.println("Fuente cargada: " + fuente.getFamily() + " " + fuente.getStyle());
            } catch (IOException e) {
                RegistroErrores.notificar(RegistroErrores.Codigo.RECURSO_FUENTE, e);
            }
        }
    }
}