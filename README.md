# oracle-s3-downloader

Herramienta para buscar y descargar los archivos adjuntos de una inscripción
(persona, instancia sede o inscripción completa) **directo contra Oracle + S3**,
sin pasar por el backend HTTP (`servicios-externos-inscripciones`) ni necesitar
un token de sesión. Pensada como parche operativo para cuando ese backend está
caído, lento o devolviendo error, y para entregarla como un programa que una
persona no técnica puede ejecutar con doble clic.

## Qué tiene el proyecto

- **`DownloadResource`**: los endpoints HTTP originales (`/download/instanciaSede/{id}`,
  `/download/inscripcion/{id}`), pensados para correr con `mvnw quarkus:dev` y
  probarlos por navegador/curl. Siguen funcionando igual que antes.
- **`ConsoleMain` + `ConsoleQueryService`**: un modo consola (sin HTTP) con un
  menú de texto para buscar por persona (CUIL+Instancia+Inscripción), por
  Instancia Sede, por Inscripción, o por **múltiples CUIL** (misma Instancia +
  Inscripción), y bajar el resultado como `.zip`. Es el modo pensado para
  distribuir.
  - La opción 4 (múltiples CUIL) acepta pegar los CUIL separados por coma,
    espacio, o uno por renglón (como queda al copiar una columna de Excel);
    se sigue leyendo hasta que se deja una línea vacía. Si alguno no tiene
    archivos para esa Instancia + Inscripción, se lista en la consola y
    además se guarda un `errores-<nombre-del-zip>.json` al lado del zip
    (en el Escritorio, carpeta `ArchivosInscripcion`) con el detalle.
  - Fuera de un request HTTP no hay transacción ni contexto CDI activo, y
    Hibernate/Panache lo necesitan para consultar — por eso las consultas del
    modo consola pasan por `ConsoleQueryService`, cuyos métodos están anotados
    `@jakarta.enterprise.context.control.ActivateRequestContext` (el patrón
    estándar de Quarkus para esto). Ver `ConsoleQueryServiceTest` para la prueba
    que reproduce el escenario sin HTTP.
- **`AmazonClient`**: el cliente S3 ahora tiene timeouts de conexión (8s) y de
  socket (20s) explícitos. Sin esto, si el endpoint de S3 no responde por red
  (VPN caída, firewall), el SDK se queda colgado varios minutos sin avisar nada
  en vez de fallar rápido con un error claro.
- **`AmazonS3Facade.streamZipFromS3`**: dentro del `.zip` se crea una carpeta
  por cada CUIL distinto, con sus archivos adentro (en vez de todos los
  archivos sueltos en la raíz del zip). Si una misma persona tiene dos
  registros con el mismo nombre de archivo (subido dos veces, o para distinta
  inscripción/instancia), al repetido se le agrega " (1)", " (2)", etc. antes
  de la extensión —igual que al descargar un archivo repetido desde el
  navegador— para no pisar al anterior dentro del zip
  (`ZipException: duplicate entry`). También muestra progreso en la consola
  (`Descargando... 1234/10279 archivos`, actualizado en la misma línea) para
  que no parezca colgado cuando son miles de archivos.
- **`Descargar Archivos.ps1` / `Descargar Archivos.bat`**: el lanzador que usa
  la gente final. La primera vez pide host/usuario/password de Oracle y
  endpoint/keys/bucket de S3, los guarda en `conexion.json` (al lado del script,
  **gitignored**, nunca se commitea) y arranca la app pasándolos como variables
  de entorno (pisan lo que haya en `application.properties`). Las próximas
  veces pregunta si usar esos datos guardados o volver a pedirlos.
  - También pregunta si el identificador de la base es un **Service Name** o
    un **SID** (cambia la sintaxis de la URL JDBC: `host:puerto/service` vs
    `host:puerto:SID`), y opcionalmente el **esquema de las tablas**. El
    esquema solo hace falta completarlo si el usuario con el que te conectás
    no es el dueño de las tablas (p.ej. en dev `INSCRIPCION2` es dueño de sus
    propias tablas y por eso nunca hizo falta; si en producción el esquema es
    `INSCRIPCION` pero te logueas con otro usuario con permisos de lectura,
    hay que indicarlo o las consultas fallan con `ORA-00942`). Se mapea a
    `quarkus.hibernate-orm.database.default-schema` vía la variable de entorno
    `QUARKUS_HIBERNATE_ORM_DATABASE_DEFAULT_SCHEMA`.
- **`runtime/`** (no versionado): un Java recortado a medida, generado con
  `jlink`, para que la persona que recibe la herramienta no necesite instalar
  Java. El lanzador lo usa automáticamente si existe (`runtime\bin\java.exe`);
  si no está, cae al `java` del sistema.

## Usarlo en desarrollo

```shell
.\mvnw.cmd quarkus:dev
```

Usa los valores de `src/main/resources/application.properties` (que en este
repo están vacíos a propósito — completalos localmente, nunca los commitees:
el repo es público).

## Armar el paquete para repartir (sin Java/IDE/código fuente del lado de quien lo recibe)

Esto genera una carpeta que se puede comprimir y mandar tal cual; la otra
persona la descomprime donde quiera y corre `Descargar Archivos.bat`.

1. **Compilar la app:**

   ```powershell
   .\mvnw.cmd package -DskipTests
   ```

   Genera `target\quarkus-app\quarkus-run.jar` (con sus dependencias en
   `target\quarkus-app\lib`).

2. **Generar el Java a medida** (una sola vez, o cuando cambie el JDK usado
   para compilar). Necesita un JDK 17+ instalado en la máquina donde se
   compila — no hace falta en la máquina de destino:

   ```powershell
   jlink --module-path "$env:JAVA_HOME\jmods" --add-modules ALL-MODULE-PATH --output runtime --strip-debug --no-header-files --no-man-pages
   ```

   Esto crea la carpeta `runtime\` (pesa ~150 MB; incluye *todos* los módulos
   del JDK para no arriesgarse a que falte alguno — no es el runtime más chico
   posible, pero es el que no se rompe).

3. **Armar el zip**, juntando solo estos 4 elementos (nada de `src`, `pom.xml`,
   `mvnw`, ni `conexion.json`):

   ```powershell
   $proj = "." # raiz del proyecto
   $staging = "$env:TEMP\DescargaArchivosInscripcion"
   $zipPath = "$env:TEMP\DescargaArchivosInscripcion.zip"

   Remove-Item -Recurse -Force $staging -ErrorAction SilentlyContinue
   Remove-Item -Force $zipPath -ErrorAction SilentlyContinue
   New-Item -ItemType Directory -Path $staging | Out-Null

   Copy-Item "$proj\runtime" "$staging\runtime" -Recurse
   Copy-Item "$proj\target\quarkus-app" "$staging\target\quarkus-app" -Recurse
   Copy-Item "$proj\Descargar Archivos.bat" $staging
   Copy-Item "$proj\Descargar Archivos.ps1" $staging

   Compress-Archive -Path "$staging\*" -DestinationPath $zipPath -CompressionLevel Optimal
   ```

4. Mandar `DescargaArchivosInscripcion.zip` (pesa ~110 MB). Quien lo reciba:
   descomprime, doble clic en **"Descargar Archivos.bat"**, y la primera vez
   va a pedir los datos de conexión a Oracle y S3 (los de su propio ambiente —
   cada uno pone los suyos, nunca se comparten por este medio).

## Nota de seguridad

- `application.properties` tiene los campos de conexión vacíos a propósito.
  Nunca commitear ahí credenciales reales: el repo es público.
- `conexion.json` (lo que genera el lanzador) y `runtime/` están en
  `.gitignore` y no deben subirse nunca.
