package consumption.data;

import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

public class ExportadorCsv {

    public static <T> void exportar(TableView<T> tabla, Path destino) throws IOException {
        List<TableColumn<T, ?>> columnas = tabla.getColumns().stream()
                .filter(c -> !"casillas".equals(c.getId()) && !"portada".equals(c.getId()))
                .toList();
        SerializadorCsv csv = new SerializadorCsv();
        for (TableColumn<T, ?> columna : columnas) {
            csv.agregarCampo(columna.getText());
        }
        csv.cerrarFila();
        for (T fila : tabla.getItems()) {
            for (TableColumn<T, ?> columna : columnas) {
                csv.agregarValor(columna.getCellData(fila));
            }
            csv.cerrarFila();
        }
        escribir(csv.contenido(), destino);
    }

    static void escribir(String csv, Path destino) throws IOException {
        EscrituraCsv.escribir(csv, destino);
    }
}