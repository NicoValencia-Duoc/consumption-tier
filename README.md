# THE MAW

**Versión del proyecto: 1.0.0** (POM vigente; candidato interno); no es una versión publicada ni certificada para distribución.

THE MAW es una aplicación de escritorio para organizar juegos, libros, películas y series, desarrollada con Java 21, JavaFX y Maven. Su interfaz combina estética terminal cyberpunk, efectos CRT y reproductor musical integrado.

## Funciones

- Biblioteca por tipo, estados, progreso, valoraciones, comentarios, favoritos, búsqueda, filtros, ordenamiento y lista de pendientes.
- Géneros múltiples, chips y filtrado por género; búsqueda `genero:`. La configuración habitual permite los géneros por defecto.
- Metas mensuales configurables desde Inicio, estadísticas, niveles de consumo y rachas.
- Ruleta de selección, con modalidad ponderada por metas mensuales; seguimiento de abandono automático según las reglas y opciones existentes.
- Exportación CSV desde el menú de tablas y PNG desde la ficha de detalle.
- Portadas, preferencias persistentes, borradores de formulario, papelera, copias de seguridad y recuperación de registros.
- Seis temas: SOLAR (industrial diurno), ECLIPSE (industrial nocturno), ARCANO (umbral nocturno), ABISAL (máquina abisal), ACERO (acero fantasma) y VECTOR (terminal espectral).

## Desarrollo y ejecución desde fuentes

Se requiere JDK 21 y Maven. El POM usa OpenJFX 21.0.6, Gson 2.10.1 y JUnit 5.11.4 para pruebas. Maven necesita las dependencias y clasificadores adecuados de la plataforma; si ya están en la caché, puede trabajar offline.

Desde la raíz del proyecto:

```sh
mvn javafx:run
mvn clean verify
```

En IntelliJ IDEA, importar el POM, configurar JDK 21 y recargar Maven. El punto de entrada declarado para el plugin JavaFX es `consumption.App` en el módulo `consumption`; `consumption.Launcher` es el lanzador del JAR empaquetado. Maven genera `target/THE-MAW.jar` mediante Shade. El JAR y las bibliotecas nativas deben corresponder a la plataforma en que se ejecuten.

El BAT `empaquetar.bat` requiere Windows, JDK 21 con `jpackage`, PowerShell y el JAR ya construido. Está configurado para generar `THE-MAW.exe`, versión 1.0.0, y copiar LEEME, licencia y avisos a la imagen. No se ha ejecutado en Windows ni se ofrece aquí un instalador validado. El identificador de instalación de referencia es `consumption.themaw`; su mapeo por plataforma corresponde a F5.

## Datos y recuperación

La carpeta habitual es `consumption-personal` dentro del directorio del usuario (`user.home`), por ejemplo `C:\Users\tu-usuario\consumption-personal` en Windows o `~/consumption-personal` en Linux. No es la carpeta del ejecutable.

| Ruta relativa | Contenido |
|---|---|
| `datos.json` | Biblioteca |
| `imagenes/` | Portadas |
| `preferencias.json` | Preferencias de aplicación, incluidas las opciones configurables |
| `respaldos/` | Respaldos automáticos |
| `papelera.json` | Registros enviados a papelera |
| `borrador-<tipo>.json` | Borradores de formularios |
| `descartados/` | Copias de registros rechazados durante lectura |
| `registro/` | Diagnósticos locales y bloqueo de escritor |
| `diario-restauracion-c14/`, `diario-zip-imagenes-b03/` | Diarios internos de recuperación |

En OPCIONES se encuentran CREAR RESPALDO, RESTAURAR RESPALDO, PAPELERA, ABRIR CARPETA DE DATOS e INTEGRIDAD DE DATOS / REVISAR Y RECUPERAR. Un ZIP de respaldo incluye `datos.json` y las imágenes admitidas, no una copia completa de preferencias, borradores, papelera ni registro. Para conservar todo el perfil, cierra la aplicación y copia la carpeta completa a un lugar seguro; no elimines ni edites los diarios ni reemplaces archivos durante una operación. Conserva el original antes de restaurar. La recuperación no garantiza recuperar todos los registros dañados.

La aplicación mantiene hasta cinco respaldos automáticos según su política vigente. Las restauraciones ZIP tienen límites de 64 MiB por entrada, 512 MiB en total y 10.000 entradas; no se garantiza disponibilidad de memoria o disco suficiente. No se certifica protección universal frente a cortes de energía, modificaciones externas o proveedores de archivos no ensayados. La apertura nativa de carpeta no quedó acreditada en el entorno gráfico de pruebas; puede consultarse la ruta manualmente.

El registro propio guarda diagnósticos WARNING/SEVERE, sin mensajes ni trazas de excepciones, títulos o rutas personales; usa tres generaciones `errores-0.log` a `errores-2.log`, de hasta 256 KiB cada una en condiciones normales, y deduplicación de 60 segundos. Ante fallos puede degradar a consola saneada. Esta política no cubre mensajes de frameworks externos. No se afirma que el registro sea una auditoría exhaustiva.

## Música, derechos y estado de distribución

El candidato interno contiene doce MP3 (dos originales y diez nuevos), listados en `src/main/resources/consumption/musica/lista.txt`. Conserva los bytes de las grabaciones. Las cinco originales retiradas siguen en el respaldo histórico. Quedan pendientes la licencia exacta de Bounty at Corpo Plaza, la autenticación independiente de grabaciones y la prueba positiva de MP3 con JavaFX. El diagnóstico Linux identifica dependencias nativas de decodificación no satisfechas; no demuestra un fallo de todos los equipos. No distribuir los materiales cuya autorización no esté acreditada.

El titular público es **Arthych**. La licencia propia aprobada está en `LICENSE.txt`; permite uso gratuito, incluido el profesional interno, conforme a sus condiciones. No es software de código abierto. Los derechos de terceros se mantienen separados: consultar `AVISOS_TERCEROS.txt` y `licencias/`. Los avisos son una preparación para la base actual, no una certificación del futuro paquete. Las cinco fuentes, los iconos y las doce grabaciones incluidas conservan sus bytes originales.

## Estado de validación

Base técnica histórica: 325 pruebas JUnit superadas en la revisión 2.62. La regresión acumulativa del candidato interno 1.0.0 se ejecutó en 2.75 (Linux, Maven offline, UID 1000): 325/325 pruebas superadas, sin fallos, errores ni omisiones, con los mismos identificadores históricos. La aceptación formal de F4 sigue pendiente. OpenJFX 21.0.13.1 se aplaza expresamente a F5–F6 por falta de adquisición legítima; el candidato conserva 21.0.6. También quedan pendientes la verificación positiva de reproducción MP3, los avisos del runtime por plataforma, SBOM, escaneo de vulnerabilidades y certificación de instaladores. No se autoriza publicación por este documento.
