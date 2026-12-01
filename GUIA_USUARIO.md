# THE MAW 1.0.0 — Guía de usuario

THE MAW organiza juegos, libros, películas y series en una biblioteca local. Esta guía corresponde al candidato interno definitivo, aún no publicado.

## Instalación y apertura
- Windows x64 portable: extrae todo el ZIP en una carpeta con permisos de escritura y abre `THE-MAW/THE-MAW.exe`. Mantén todos los archivos juntos.
- Windows x64 MSI: abre el instalador MSI y sigue sus indicaciones; usa el acceso directo instalado. No instales simultáneamente versiones distintas sin respaldo. Si Windows advierte sobre la procedencia, verifica el hash con la lista oficial antes de decidir si ejecutar el archivo; no desactives las protecciones del sistema.
- Linux amd64: en una distribución compatible con las dependencias del DEB, desde su carpeta ejecuta `sudo apt install ./the-maw_1.0.0_amd64.deb`. Abre THE MAW desde el menú de aplicaciones. No fuerces la instalación si faltan dependencias.

Los tres paquetes incluyen Java; no requieren instalar un JDK aparte. El DEB exige, entre otras dependencias, libc6 >= 2.38, libasound2t64 y libgtk-3-0t64. No se certifican versiones mínimas de Windows ni compatibilidad universal de distribuciones Linux. macOS no está incluido; Steam Deck es experimental, sin soporte certificado. El estado de firma digital no está acreditado.

## Uso
Desde Inicio consulta contadores, metas mensuales, estadísticas y rachas. Usa las páginas de juegos, libros, películas y series para añadir y editar registros, indicar progreso y estado, valorar y organizar géneros. Pendientes reúne contenidos por consumir; la búsqueda y los filtros permiten localizar registros (incluida búsqueda `genero:`). La ficha de detalle permite consultar y editar información; las tablas ofrecen exportación CSV y el detalle exportación PNG. El selector de tema ofrece SOLAR, ECLIPSE, ARCANO, ABISAL, ACERO y VECTOR. El reproductor inferior dispone de once pistas.

## Datos y respaldo
Los datos están en `consumption-personal` dentro de la carpeta personal del usuario (`C:\Users\tu-usuario\consumption-personal` o `~/consumption-personal`), no en la carpeta del ejecutable. `datos.json` contiene la biblioteca; `imagenes/` las portadas y `preferencias.json` las preferencias.

En OPCIONES > CREAR RESPALDO, selecciona una carpeta accesible. OPCIONES > RESTAURAR RESPALDO recupera un ZIP compatible. Antes de restaurar, cierra la aplicación y conserva una copia de toda la carpeta del perfil; después abre la aplicación para usar la función de restauración. El ZIP de respaldo incluye biblioteca e imágenes admitidas, no todas las preferencias, borradores o papelera. No edites archivos activos ni elimines diarios internos. Si necesitas conservar el perfil completo, cópialo con THE MAW cerrado. La papelera y la revisión de integridad ofrecen opciones de recuperación, sin garantía universal.

## Actualización y retirada
Antes de actualizar, cierra THE MAW y copia toda la carpeta de datos. Para portable, extrae la nueva versión en una carpeta separada. Para MSI, sigue las indicaciones del instalador; para DEB usa el mismo comando apt con el archivo nuevo. Conserva el respaldo hasta comprobar los datos en la nueva versión. No se ha ensayado el recorrido completo de actualización.

Para retirar portable, cierra la aplicación y elimina solo su carpeta de programa. Para MSI utiliza Aplicaciones instaladas de Windows; para DEB, `sudo apt remove the-maw`. Conserva primero tu respaldo y no presupongas que la desinstalación conserva todos los datos. No borres manualmente el perfil salvo que quieras eliminarlo deliberadamente.

## Limitaciones conocidas y derechos
La regresión definitiva cubrió 640 pruebas superadas y diez omisiones Windows aprobadas. Se comprobó un recorrido gráfico representativo Linux con respaldo, restauración y reinicio. La instalación, actualización y desinstalación nativas no se ensayaron íntegramente; no están certificadas. Audio positivo en evaluación previa Windows; audio Linux no acreditado. Los paquetes no cuentan con certificación de seguridad ni firma acreditada. Consulta LICENSE.txt, AVISOS_TERCEROS.txt y licencias/; los derechos de terceros se conservan. El código propio es de uso gratuito con derechos reservados, no código abierto.
