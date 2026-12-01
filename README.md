# THE MAW

**Your media. Your progress. Feed the machine.**

THE MAW es una aplicación de escritorio para gestionar y registrar tu consumo de videojuegos, libros, películas y series.

Combina una biblioteca cultural personal con una interfaz inspirada en terminales retro, estética cyberpunk y elementos industriales.

## Características

- Biblioteca de videojuegos, libros, películas y series.
- Gestión de estados, progreso, valoraciones y favoritos.
- Géneros múltiples, etiquetas, filtros y búsquedas.
- Lista de contenido pendiente.
- Metas mensuales y estadísticas de consumo.
- Sistema de niveles y rachas.
- Ruleta de selección de contenido.
- Exportación de registros en CSV y fichas en PNG.
- Portadas personalizadas.
- Reproductor musical integrado.
- Efectos visuales CRT.
- Almacenamiento local de datos.
- Respaldos, papelera y recuperación de registros.

## Temas visuales

| Tema | Estética |
|---|---|
| SOLAR | Industrial diurna |
| ECLIPSE | Industrial nocturna |
| ARCANO | Neón |
| ABISAL | Abismo |
| ACERO | Industrial mecánica |
| VECTOR | Terminal retro |

## Descargar

Visita la sección [Releases](../../releases) para obtener los instaladores disponibles.

Las distribuciones incluyen un entorno Java integrado. No necesitas instalar Java ni Maven para utilizar la aplicación.

### Windows

Instalador MSI y versión portable para equipos x64.

### Linux

Paquete DEB amd64 para distribuciones compatibles.

### macOS

Distribución mediante paquetes DMG independientes para Intel y Apple Silicon, sujetos a disponibilidad y compatibilidad.

## Datos personales

THE MAW almacena localmente la información de tu biblioteca en la carpeta `consumption-personal` del directorio de usuario.

Se recomienda crear respaldos periódicos y conservar una copia completa de los datos antes de actualizar.

## Desarrollo

Tecnologías utilizadas:

- Java 21.
- JavaFX 21.
- Maven.
- Gson.
- JUnit.
- JPackage.

Para ejecutar desde el código fuente:

```bash
mvn javafx:run
```

Para compilar:

```bash
mvn clean verify
```

Consulta `distribucion/LEEME.md` para obtener instrucciones de empaquetado nativo.

## Licencia

Copyright © 2026 Arthych. Todos los derechos reservados.

THE MAW es software de uso gratuito sujeto a las condiciones de `LICENSE.txt`. La disponibilidad pública del código no constituye una licencia de código abierto.

Las bibliotecas, tipografías y grabaciones musicales conservan sus respectivas licencias. Consulta `AVISOS_TERCEROS.txt` y el directorio `licencias/`.

## Compatibilidad

Los paquetes pueden presentar advertencias del sistema operativo por falta de firma comercial o notarización.

La reproducción musical en Linux depende de las bibliotecas disponibles en el sistema. La compatibilidad con Steam Deck y macOS debe considerarse experimental cuando no exista validación nativa suficiente.

## Reportar errores

Utiliza la sección [Issues](../../issues) para informar de problemas reproducibles.

Incluye el sistema operativo, la versión del programa, los pasos para reproducir el problema y el comportamiento esperado.

---

**THE MAW — Feed the machine.**

Developed by Arthych.