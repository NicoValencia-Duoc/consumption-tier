package consumption.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import consumption.model.MetasMensuales.Cantidades;
import consumption.model.MetasMensuales.MotivoNoDisponible;

import java.io.IOException;
import java.io.StringReader;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

final class FormatoMetasMensuales {
    static final String CLAVE = "metasMensuales";
    private static final Gson GSON = new GsonBuilder().serializeNulls().setPrettyPrinting().create();
    private static final Set<String> TIPOS = Set.of("juegos", "libros", "peliculas", "series");

    record Lectura(Map<YearMonth, Cantidades> meses, MotivoNoDisponible motivo, boolean duplicada) {
        Lectura { meses = Map.copyOf(meses); }
    }

    static Lectura vacia() { return new Lectura(Map.of(), null, false); }

    static JsonObject raiz(byte[] bytes) throws IOException {
        return JsonParser.parseString(texto(bytes)).getAsJsonObject();
    }

    private static String texto(byte[] bytes) throws IOException {
        return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
    }

    static Lectura leer(byte[] bytes, JsonObject raiz) throws IOException {
        if (!raiz.has(CLAVE)) return vacia();
        if (duplicadas(bytes)) return new Lectura(Map.of(), MotivoNoDisponible.CONFIGURACION_INVALIDA, true);
        try {
            JsonObject seccion = raiz.getAsJsonObject(CLAVE);
            BigInteger version = entero(seccion.get("version"));
            if (version.compareTo(BigInteger.ONE) > 0)
                return new Lectura(Map.of(), MotivoNoDisponible.VERSION_NO_SOPORTADA, false);
            if (!version.equals(BigInteger.ONE) || !seccion.keySet().equals(Set.of("version", "meses")))
                throw new IllegalArgumentException("Formato de metas invalido.");
            Map<YearMonth, Cantidades> meses = new TreeMap<>();
            for (var entrada : seccion.getAsJsonObject("meses").entrySet()) {
                String clave = entrada.getKey();
                if (!clave.matches("[0-9]{4}-(0[1-9]|1[0-2])")) throw new IllegalArgumentException("Mes invalido.");
                YearMonth mes = YearMonth.parse(clave);
                JsonObject valores = entrada.getValue().getAsJsonObject();
                if (!valores.keySet().equals(TIPOS)) throw new IllegalArgumentException("Cantidades incompletas.");
                meses.put(mes, new Cantidades(cantidad(valores, "juegos"), cantidad(valores, "libros"),
                        cantidad(valores, "peliculas"), cantidad(valores, "series")));
            }
            return new Lectura(meses, null, false);
        } catch (RuntimeException ex) {
            return new Lectura(Map.of(), MotivoNoDisponible.CONFIGURACION_INVALIDA, false);
        }
    }

    private static BigInteger entero(JsonElement elemento) {
        if (elemento == null || !elemento.isJsonPrimitive() || !elemento.getAsJsonPrimitive().isNumber()
                || !elemento.getAsString().matches("0|[1-9][0-9]*")) throw new IllegalArgumentException("Entero invalido.");
        return new BigInteger(elemento.getAsString());
    }

    private static int cantidad(JsonObject objeto, String clave) { return entero(objeto.get(clave)).intValueExact(); }

    static boolean duplicadas(byte[] bytes) throws IOException {
        try (JsonReader lector = new JsonReader(new StringReader(texto(bytes)))) {
            lector.setLenient(true);
            lector.beginObject();
            boolean vista = false, duplicada = false;
            while (lector.hasNext()) {
                String nombre = lector.nextName();
                if (CLAVE.equals(nombre)) {
                    duplicada |= vista;
                    vista = true;
                    lector.setLenient(false);
                    duplicada |= duplicadasValor(lector, 0);
                    lector.setLenient(true);
                } else lector.skipValue();
            }
            lector.endObject();
            return duplicada;
        }
    }

    private static boolean duplicadasValor(JsonReader lector, int profundidad) throws IOException {
        if (profundidad > 128) throw new IOException("Seccion de metas demasiado profunda.");
        boolean duplicada = false;
        if (lector.peek() == JsonToken.BEGIN_OBJECT) {
            lector.beginObject();
            var nombres = new HashSet<String>();
            while (lector.hasNext()) {
                duplicada |= !nombres.add(lector.nextName());
                duplicada |= duplicadasValor(lector, profundidad + 1);
            }
            lector.endObject();
        } else if (lector.peek() == JsonToken.BEGIN_ARRAY) {
            lector.beginArray();
            while (lector.hasNext()) duplicada |= duplicadasValor(lector, profundidad + 1);
            lector.endArray();
        } else lector.skipValue();
        return duplicada;
    }

    static void exigirRaizSinDuplicados(byte[] bytes) throws IOException {
        try (JsonReader lector = new JsonReader(new StringReader(texto(bytes)))) {
            lector.setLenient(true);
            if (duplicadasValor(lector, 0)) throw new IOException("Datos con claves duplicadas; no se puede reescribir la raiz sin perdida.");
        }
    }

    static void exigirRepresentable(byte[] bytes, JsonObject raiz) throws IOException {
        if (raiz.has(CLAVE) && duplicadas(bytes)) throw new IOException("Claves duplicadas en metas mensuales; escritura bloqueada.");
    }

    static void validarRespaldo(byte[] bytes) throws IOException {
        try {
            var lectura = leer(bytes, raiz(bytes));
            if (lectura.motivo() == MotivoNoDisponible.CONFIGURACION_INVALIDA)
                throw new IOException("El respaldo contiene metas mensuales invalidas.");
        } catch (RuntimeException ex) { throw new IOException("No se pudieron validar las metas del respaldo.", ex); }
    }

    static JsonObject escribir(Map<YearMonth, Cantidades> configuraciones) {
        var seccion = new JsonObject();
        var meses = new JsonObject();
        seccion.addProperty("version", 1);
        seccion.add("meses", meses);
        new TreeMap<>(configuraciones).forEach((mes, c) -> {
            if (!mes.toString().matches("[0-9]{4}-(0[1-9]|1[0-2])")) throw new IllegalArgumentException("Mes no representable.");
            var valores = new JsonObject();
            valores.addProperty("juegos", c.juegos());
            valores.addProperty("libros", c.libros());
            valores.addProperty("peliculas", c.peliculas());
            valores.addProperty("series", c.series());
            meses.add(mes.toString(), valores);
        });
        return seccion;
    }

    static byte[] serializar(JsonObject raiz) { return GSON.toJson(raiz).getBytes(StandardCharsets.UTF_8); }
}