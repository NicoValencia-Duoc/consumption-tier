package consumption.data;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static consumption.data.ComprobacionesMcc.exigir;
import static consumption.data.ComprobacionesMcc.igual;
import static consumption.data.ComprobacionesMcc.bytes;
import static consumption.data.ComprobacionesMcc.rechaza;

final class ContratoExportacionCsv {
    private static final String CSV = "\uFEFFTITULO\r\nSintetico\r\n";
    private static final String ORIGINAL = "{\"versionFormato\":1,\"juegos\":[]}";

    static void extensionInvalida() throws Exception {
        Path hogar = PerfilSinteticoMcc.preparar();
        Path destino = hogar.resolve("biblioteca.json");
        Files.writeString(destino, ORIGINAL);
        rechaza(IOException.class, () -> ExportadorCsv.escribir(CSV, destino));
        igual(ORIGINAL, Files.readString(destino));
    }

    static void archivosInternos() throws Exception {
        PerfilSinteticoMcc.preparar();
        for (Path destino : List.of(Rutas.DATOS, Rutas.PREFERENCIAS, Rutas.PAPELERA,
                Rutas.BASE.resolve("borrador-juego.json"), Rutas.RESPALDOS.resolve("copia.zip"),
                Rutas.BASE.resolve("diario-restauracion-c14/operation.lock"),
                Rutas.IMAGENES.resolve("portada.png"), Rutas.BASE.resolve("interno.csv"))) {
            Files.createDirectories(destino.getParent());
            if (!Files.exists(destino)) Files.writeString(destino, ORIGINAL);
            byte[] antes = Files.readAllBytes(destino);
            rechaza(IOException.class, () -> ExportadorCsv.escribir(CSV, destino));
            bytes(antes, Files.readAllBytes(destino));
        }
        sinTemporales(Rutas.BASE);
    }

    static void rutaNormalizada() throws Exception {
        Path hogar = PerfilSinteticoMcc.preparar();
        Path carpeta = Files.createDirectory(hogar.resolve("externa"));
        Path destino = carpeta.resolve("../consumption-personal/archivo.csv");
        rechaza(IOException.class, () -> ExportadorCsv.escribir(CSV, destino));
        exigir(!Files.exists(destino));
    }

    static void enlaceArchivo() throws Exception {
        Path hogar = PerfilSinteticoMcc.preparar();
        Files.writeString(Rutas.DATOS, ORIGINAL);
        Path enlace = hogar.resolve("enlace.csv");
        Files.createSymbolicLink(enlace, Rutas.DATOS);
        rechaza(IOException.class, () -> ExportadorCsv.escribir(CSV, enlace));
        exigir(Files.isSymbolicLink(enlace));
        igual(ORIGINAL, Files.readString(Rutas.DATOS));
    }

    static void enlaceCarpeta() throws Exception {
        Path hogar = PerfilSinteticoMcc.preparar();
        Path enlace = Files.createSymbolicLink(hogar.resolve("enlace"), Rutas.BASE);
        rechaza(IOException.class, () -> ExportadorCsv.escribir(CSV, enlace.resolve("interno.csv")));
        exigir(!Files.exists(Rutas.BASE.resolve("interno.csv")));
    }

    static void enlaceDuro() throws Exception {
        Path hogar = PerfilSinteticoMcc.preparar();
        Files.writeString(Rutas.DATOS, ORIGINAL);
        Path enlace = Files.createLink(hogar.resolve("alias.csv"), Rutas.DATOS);
        rechaza(IOException.class, () -> ExportadorCsv.escribir(CSV, enlace));
        exigir(Files.isSameFile(enlace, Rutas.DATOS));
        igual(ORIGINAL, Files.readString(Rutas.DATOS));
    }

    static void csvExterno() throws Exception {
        Path hogar = PerfilSinteticoMcc.preparar();
        Path destino = hogar.resolve("exportacion.CSV");
        ExportadorCsv.escribir(CSV, destino);
        igual(CSV, Files.readString(destino));
        ExportadorCsv.escribir(CSV + "Nueva fila\r\n", destino);
        igual(CSV + "Nueva fila\r\n", Files.readString(destino));
        sinTemporales(hogar);
    }

    static void directorioYRecuperacionPendiente() throws Exception {
        Path hogar = PerfilSinteticoMcc.preparar();
        Path destino = Files.createDirectory(hogar.resolve("carpeta.csv"));
        rechaza(IOException.class, () -> ExportadorCsv.escribir(CSV, destino));
        exigir(Files.isDirectory(destino));
        Path activo = Rutas.BASE.resolve("diario-restauracion-c14/active");
        Files.createDirectories(activo.getParent());
        Files.writeString(activo, "sintetico");
        Path externo = hogar.resolve("externo.csv");
        rechaza(IOException.class, () -> ExportadorCsv.escribir(CSV, externo));
        exigir(!Files.exists(externo));
        igual("sintetico", Files.readString(activo));
        sinTemporales(hogar);
    }

    private static void sinTemporales(Path raiz) throws IOException {
        try (var archivos = Files.walk(raiz)) {
            exigir(archivos.noneMatch(p -> p.getFileName().toString().startsWith("the-maw-export-")));
        }
    }
}