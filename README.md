# JavaQuartzScheduler

[![build](https://github.com/carlosalbertoxw/JavaQuartzScheduler/actions/workflows/build.yml/badge.svg)](https://github.com/carlosalbertoxw/JavaQuartzScheduler/actions/workflows/build.yml)

Ejemplo de automatización de tareas (rutinas) con [Quartz Scheduler](https://www.quartz-scheduler.org/)
sobre **Java 25**, con configuración externa en YAML, validación al arrancar y logging con SLF4J + Logback.
Está pensado como plantilla base para automatizar trabajos periódicos en Java.

Proyecto hermano en .NET: [CSharpQuartzScheduler](https://github.com/carlosalbertoxw/CSharpQuartzScheduler).
Ambos tienen la misma estructura, las mismas rutinas de ejemplo y el mismo comportamiento.

## Características

- **Varias rutinas desde configuración**: cada entrada de `routines` en `routines.yml` crea un job y un trigger.
- **Validación al arrancar**: cron, zona horaria, servicio registrado, identidad única y sección `reports`; un
  error de configuración detiene la aplicación con todos los errores juntos y código de salida `1`.
- **Job desacoplado de la lógica de negocio**: `RoutineJob` resuelve por clave el `RoutineService` a ejecutar,
  lo que permite probar cada rutina de forma aislada.
- **Tres rutinas de ejemplo**: una mínima y dos de reportes que muestran cómo una rutina recibe su propia
  configuración y dependencias.
- `@DisallowConcurrentExecution` para evitar que una ejecución de una misma rutina se solape con la siguiente.
- Los disparos perdidos (aplicación detenida) se ignoran: se espera al siguiente disparo programado.
- **Apagado ordenado**: con `Ctrl+C` o al detener el servicio deja de disparar rutinas, interrumpe las que
  están en curso y espera a que terminen.
- **Logs** en consola y en archivo con rotación diaria, en `logs/` junto al jar (también al correr como servicio);
  cada línea de una ejecución lleva la rutina y el identificador de esa ejecución, y al terminar se registra la
  duración.
- Se puede ejecutar como servicio de Windows (WinSW) o de Linux (systemd) con una cuenta sin privilegios, o en un
  contenedor (`Dockerfile`).
- Pruebas con JUnit 6 + Mockito, incluidas las que ejecutan rutinas con un scheduler real.
- CI en GitHub Actions (Linux y Windows) que compila con `-Xlint:all`, valida `.editorconfig` y prueba; Dependabot
  propone actualizaciones mensuales y las de parche o menores se fusionan solas con el CI en verde.

## Estructura

```
src/main/java/com/carlosalbertoxw/jqs/
├── Main.java                         # Carga y valida la configuración y programa las rutinas
├── AppDirectory.java                 # Carpeta del jar (para logs/, reports/ y routines.yml)
├── LogDirPropertyDefiner.java        # Carpeta de logs para logback.xml
├── config/
│   ├── AppConfig.java                # Raíz de routines.yml (rutinas + reports)
│   ├── RoutineConfig.java            # Configuración de una rutina
│   ├── ReportsConfig.java            # Configuración de las rutinas de reportes (sección "reports")
│   ├── RoutinesLoader.java           # Lectura de routines.yml
│   └── RoutinesValidator.java        # Validación de cron, zona horaria, servicio, etc.
├── jobs/
│   ├── RoutineJob.java               # Job de Quartz: resuelve el servicio y maneja errores/interrupción
│   └── RoutineJobFactory.java        # Crea los RoutineJob con el registro de servicios
└── services/
    ├── RoutineService.java           # Contrato de la lógica de negocio
    ├── RoutineServices.java          # Registro de servicios por clave
    ├── ExampleRoutineService.java    # Rutina mínima de ejemplo ("Example")
    ├── DailyReportService.java       # Genera un reporte de texto ("DailyReport")
    └── ReportCleanupService.java     # Borra reportes antiguos ("ReportCleanup")
src/main/resources/
├── routines.yml                      # Rutinas y configuración de reportes por defecto
├── quartz.properties                 # Configuración del scheduler
└── logback.xml                       # Configuración de logging
src/test/                             # Pruebas (JUnit 6 + Mockito) y logback-test.xml
deploy/
├── windows/JavaQuartzScheduler.xml   # Servicio de Windows con WinSW
└── linux/javaquartzscheduler.service # Unidad de systemd
docs/adr/                             # Decisiones de arquitectura
.github/
├── workflows/build.yml               # CI: compilación, formato y pruebas en Linux y Windows
├── workflows/dependabot-automerge.yml # Auto-merge de parches y menores de Dependabot
└── dependabot.yml                    # Actualizaciones mensuales de Maven y GitHub Actions
mvnw, mvnw.cmd, .mvn/                 # Maven Wrapper
Dockerfile, .dockerignore             # Imagen para ejecutar en Linux
LICENSE                               # Licencia MIT
```

## Requisitos

- Java 25 o superior (el build lo verifica con `maven-enforcer-plugin`)
- Maven no es necesario: el proyecto incluye Maven Wrapper (`mvnw` / `mvnw.cmd`), que descarga Maven 3.10.2
  la primera vez y verifica su SHA-256 (`distributionSha256Sum` en `.mvn/wrapper/maven-wrapper.properties`).
  En Linux y macOS necesita `unzip`: sin él, `mvnw` descarga Maven en `.tar.gz` y la verificación falla, porque
  el checksum es el del `.zip`.

## Compilación y pruebas

```bash
./mvnw clean package
```

En Windows usa `mvnw.cmd` en lugar de `./mvnw`. Se genera el jar ejecutable (con todas las dependencias
incluidas) en `target/JavaQuartzScheduler.jar`. El nombre no lleva la versión, así que los archivos de `deploy/`
no cambian entre versiones.

Solo las pruebas:

```bash
./mvnw test
```

| Clase de prueba          | Qué cubre                                                                   |
|--------------------------|-----------------------------------------------------------------------------|
| `MainTest`               | Job y trigger de una rutina; el `routines.yml` incluido es válido.          |
| `RoutinesLoaderTest`     | Lectura del YAML, valores por defecto y claves desconocidas.                |
| `RoutinesValidatorTest`  | Cron, zona horaria, servicio, identidad duplicada y campos obligatorios.    |
| `RoutineJobTest`         | Ejecución del servicio, manejo de errores e interrupción por apagado.       |
| `RoutineServicesTest`    | Registro de servicios por clave.                                            |
| `ReportServicesTest`     | Generación de reportes y limpieza de los vencidos (con `Clock` fijo).       |
| `SchedulerIntegrationTest` | Una rutina disparada corre su servicio con un scheduler real; el apagado ordenado la interrumpe sin error. |

`javac` compila con `-Xlint:all` y cualquier advertencia rompe el build. El workflow `.github/workflows/build.yml`
ejecuta `./mvnw -B verify` en Linux y Windows; sus dos jobs (`build (ubuntu-latest)` y `build (windows-latest)`)
son checks obligatorios para fusionar en `master`.

### Dependencias

- Dependabot propone una vez al mes un PR con los parches y versiones menores (Maven, incluido el Maven Wrapper,
  y GitHub Actions). `dependabot-automerge.yml` activa el auto-merge en esos PR, que se fusionan solos cuando el CI
  está en verde; cada versión mayor llega en su propio PR para revisarla a mano.
- Al actualizar Maven, Dependabot regenera `mvnw.cmd` con finales CRLF. Por eso `.gitattributes` guarda los
  `.cmd` tal cual, sin normalizarlos a LF.

## Ejecución

```bash
java -jar target/JavaQuartzScheduler.jar
```

La configuración se lee del primer archivo que se encuentre:

1. La ruta indicada como primer argumento: `java -jar JavaQuartzScheduler.jar C:\config\routines.yml`
2. `routines.yml` junto al jar.
3. El `routines.yml` incluido en el jar (las rutinas descritas abajo).

Para detener la aplicación usa `Ctrl+C`: espera a que las rutinas en curso terminen antes de salir.

Si la configuración tiene errores, la aplicación no arranca y los muestra todos juntos:

```
ERROR c.c.j.Main - Configuracion de rutinas invalida:
  - routines[0] (A): no hay un RoutineService registrado con la clave 'NoExiste'.
  - routines[0] (A): la expresion cron 'esto-no-es-cron' no es valida.
  - routines[0] (A): la zona horaria 'Marte/Olympus' no existe.
  - routines[1] (A): ya existe otra rutina con el mismo group/name.
```

## Rutinas incluidas

Son las mismas que en CSharpQuartzScheduler:

| Rutina          | Servicio (`service`)                      | Cuándo corre                                      | Qué hace                                                         |
|-----------------|-------------------------------------------|---------------------------------------------------|------------------------------------------------------------------|
| `Example`       | `ExampleRoutineService` (`Example`)       | Cada minuto (UTC)                                 | Ejemplo mínimo: registra inicio y fin.                           |
| `DailyReport`   | `DailyReportService` (`DailyReport`)      | Lunes a viernes a las 7:00, `America/Mexico_City` | Escribe `reports/report-<fecha>.txt` con un resumen del equipo.  |
| `ReportCleanup` | `ReportCleanupService` (`ReportCleanup`)  | Todos los días a las 3:30 (UTC)                   | Borra los `report-*.txt` con más de `retentionDays` días.        |

Las dos rutinas de reportes muestran cómo un servicio recibe su propia configuración (`ReportsConfig`) y otras
dependencias (`java.time.Clock`, que permite fijar la hora en las pruebas). La fecha del nombre del reporte
está en UTC (`report-yyyyMMdd-HHmmss.txt`), y la limpieza solo borra archivos con el prefijo `report-`.

Ejemplo de reporte:

```
Reporte generado: 2026-09-22T13:00:00.0040593Z
Equipo:           MI-EQUIPO
Sistema:          Windows 10 10.0
Procesadores:     4
Memoria en uso:   5885 KB
```

Para verlas correr sin esperar, copia `src/main/resources/routines.yml` junto al jar y cambia sus crons, por
ejemplo `"0/5 * * ? * *"` para `DailyReport` y `"2/5 * * ? * *"` para `ReportCleanup`.

## Configuración

Ejemplo de `routines.yml`:

```yaml
routines:
  - name: DailyReport
    group: Reports
    service: DailyReport
    cronExpression: "0 0 7 ? * MON-FRI"
    timeZone: America/Mexico_City
    enabled: true

reports:
  directory: reports
  retentionDays: 7
```

Cada elemento de `routines` es una rutina:

| Clave            | Descripción                                                            |
|------------------|------------------------------------------------------------------------|
| `name`           | Nombre lógico del job (único dentro de su grupo). Obligatorio.         |
| `group`          | Grupo de Quartz para job y trigger. Por defecto `Routines`.            |
| `service`        | Clave del `RoutineService` registrado en `Main.registerServices()`.    |
| `cronExpression` | Cron de Quartz (6-7 campos). `0 * * ? * *` = cada minuto.              |
| `timeZone`       | Zona horaria IANA (p. ej. `America/Mexico_City`). Vacío = UTC.         |
| `enabled`        | `false` para no programar la rutina. Por defecto `true`.               |

La sección `reports` configura las rutinas de reportes:

| Clave           | Descripción                                                     |
|-----------------|-----------------------------------------------------------------|
| `directory`     | Carpeta de reportes. Relativa = junto al jar. Por defecto `reports`. |
| `retentionDays` | Días que se conservan los reportes antes de borrarlos (1-3650). Por defecto `7`. |

Una clave desconocida (por ejemplo `cron` en lugar de `cronExpression`) se reporta como error al arrancar.

> El cron de Quartz usa el formato `segundo minuto hora díaMes mes díaSemana [año]`, distinto del cron de
> Unix. Prueba expresiones en
> [freeformatter.com/cron-expression-generator-quartz](https://www.freeformatter.com/cron-expression-generator-quartz.html).

El scheduler (nombre y número de hilos) se configura en `src/main/resources/quartz.properties`; lo demás usa los
valores por defecto de Quartz (`RAMJobStore` y umbral de *misfire* de 60 s).

## Agregar una rutina

1. Crea una clase que implemente `RoutineService` con tu lógica en `run()` y una constante `KEY`:
   ```java
   public class MiRutinaService implements RoutineService {

       public static final String KEY = "MiRutina";

       @Override
       public void run() throws Exception {
           // Tu lógica: llamadas a API, consultas a BD, etc.
       }
   }
   ```
   Si el trabajo es largo, revisa `Thread.currentThread().isInterrupted()` o deja propagar la
   `InterruptedException` para respetar el apagado (ver `ReportCleanupService`). Si lanza una excepción, se
   registra en el log y la rutina se reintenta en su siguiente disparo.
2. Regístrala con su clave en `Main.registerServices()`. Se crea una instancia nueva en cada ejecución; si
   necesita dependencias, pásalas en la lambda, como las rutinas de reportes:
   ```java
   return new RoutineServices()
           .register(ExampleRoutineService.KEY, ExampleRoutineService::new)
           .register(DailyReportService.KEY, () -> new DailyReportService(reports, clock))
           .register(ReportCleanupService.KEY, () -> new ReportCleanupService(reports, clock))
           .register(MiRutinaService.KEY, MiRutinaService::new);
   ```
3. Agrega una entrada en `routines.yml`:
   ```yaml
   - name: MiRutina
     group: Routines
     service: MiRutina
     cronExpression: "0 0 7 ? * MON-FRI"
     timeZone: America/Mexico_City
   ```
4. Agrega sus pruebas en `src/test/java` (ver `ReportServicesTest` como guía).

## Logging

El logging usa **SLF4J + Logback** (`src/main/resources/logback.xml`). Los logs se escriben en consola y en
`logs/application.log` junto al jar, con rotación diaria y por tamaño (5 MB por archivo, 14 días, 100 MB
máximo). Puedes cambiar la carpeta con la propiedad del sistema `log.dir`:

```bash
java -Dlog.dir=/var/log/jqs -jar target/JavaQuartzScheduler.jar
```

Al ejecutar desde el IDE o con Maven (sin jar), `logs/` y `reports/` se crean en el directorio de trabajo; ambos
están excluidos del repositorio en `.gitignore`.

Cada línea escrita durante una ejecución incluye la rutina que la generó (`%X{routine}` en el patrón, p. ej.
`Reports.DailyReport`) y el identificador de esa ejecución (`%X{fireInstanceId}`), útil cuando varias rutinas
corren a la vez o para seguir una ejecución concreta. Al terminar, `RoutineJob` registra la duración (también
si la rutina falla o se interrumpe):

```
2026-11-10 07:00:00 INFO  c.c.j.s.DailyReportService Reports.DailyReport 1797491006913 - Reporte diario generado en ...
2026-11-10 07:00:00 INFO  c.c.j.j.RoutineJob Reports.DailyReport 1797491006913 - Rutina completada en 35 ms.
```

## Instalar como servicio

El servicio corre con una cuenta sin privilegios de administrador, y la carpeta de instalación solo la pueden
modificar los administradores. La aplicación escribe únicamente en `logs/` y `reports/`, junto al jar, así que
solo esas dos carpetas dan permiso de escritura a la cuenta del servicio. Para cambiar las rutinas sin recompilar,
copia también tu `routines.yml` junto al jar.

### Windows (WinSW)

El servicio corre como `LocalService` (ver `<serviceaccount>` en
[`deploy/windows/JavaQuartzScheduler.xml`](deploy/windows/JavaQuartzScheduler.xml)). Instálalo en `C:\Program Files`:
una carpeta creada en la raíz de `C:` (por ejemplo `C:\Scheduler`) hereda permisos que dejan a cualquier usuario
del equipo modificar el jar o la configuración.

En una consola de PowerShell como administrador, con el ejecutable de [WinSW 2.x](https://github.com/winsw/winsw/releases)
descargado (`WinSW-x64.exe`):

```powershell
$dir = "C:\Program Files\JavaQuartzScheduler"
New-Item -ItemType Directory -Force $dir, "$dir\logs", "$dir\reports" | Out-Null
Copy-Item target\JavaQuartzScheduler.jar, deploy\windows\JavaQuartzScheduler.xml $dir
Copy-Item WinSW-x64.exe "$dir\JavaQuartzScheduler.exe"
icacls "$dir\logs" /grant "*S-1-5-19:(OI)(CI)M"
icacls "$dir\reports" /grant "*S-1-5-19:(OI)(CI)M"
& "$dir\JavaQuartzScheduler.exe" install
& "$dir\JavaQuartzScheduler.exe" start
```

- `*S-1-5-19` es el SID de `LocalService`; se usa el SID porque el nombre de la cuenta cambia según el idioma de
  Windows.
- Al detener el servicio, WinSW envía `Ctrl+C` y espera hasta 30 segundos a que terminen las rutinas en curso.
- Si el proceso falla, WinSW lo reinicia a los 10 s y luego a los 60 s; si vuelve a fallar (por ejemplo, por una
  configuración inválida), el servicio queda detenido. Los logs de WinSW también van a `logs/`.

### Linux (systemd)

La unidad corre como el usuario `jqs`, no se reinicia si la configuración es inválida (código de salida `1`) y
ve el sistema de archivos en solo lectura salvo `logs/` y `reports/`, que deben existir antes de arrancar:

```bash
sudo useradd --system --no-create-home --shell /usr/sbin/nologin jqs
sudo mkdir -p /opt/javaquartzscheduler/logs /opt/javaquartzscheduler/reports
sudo cp target/JavaQuartzScheduler.jar /opt/javaquartzscheduler/
sudo chown jqs /opt/javaquartzscheduler/logs /opt/javaquartzscheduler/reports
sudo cp deploy/linux/javaquartzscheduler.service /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now javaquartzscheduler
```

## Ejecutar en Docker

El `Dockerfile` compila el jar en una etapa con el JDK y lo ejecuta con la imagen JRE de Eclipse Temurin, como el
usuario sin privilegios `jqs`:

```bash
docker build -t javaquartzscheduler .
docker run --rm --name scheduler javaquartzscheduler
docker stop -t 30 scheduler
```

- Los logs se ven con `docker logs scheduler`. Dentro del contenedor también se escriben en `/app/logs`, y los
  reportes en `/app/reports`; monta volúmenes en esas rutas si quieres conservarlos.
- `docker stop` envía `SIGTERM`: el hook de apagado interrumpe las rutinas en curso y espera a que terminen. `-t 30`
  les da hasta 30 s (por defecto Docker espera 10 s).
- Para usar otras rutinas, monta tu archivo y pasa su ruta como argumento:
  `docker run -v ./routines.yml:/config/routines.yml:ro javaquartzscheduler /config/routines.yml`.

## Importar en Eclipse

Es un proyecto Maven estándar, así que se importa directamente con el plugin m2e (incluido en Eclipse):

1. *File → Import… → Maven → Existing Maven Projects*.
2. Selecciona la carpeta raíz del proyecto (la que contiene `pom.xml`).
3. Finaliza. Eclipse descargará las dependencias y configurará el classpath solo.

Para ejecutar, clic derecho sobre `Main.java` → *Run As → Java Application*. Para las pruebas: clic derecho
sobre el proyecto → *Run As → JUnit Test*. Los archivos específicos de Eclipse (`.project`, `.classpath`,
`.settings/`) están excluidos del repositorio mediante `.gitignore`.

## Decisiones de diseño

Las decisiones de arquitectura (almacén en memoria, disparos perdidos, job genérico) están en
[`docs/adr/`](docs/adr/).

## Licencia

[MIT](LICENSE).
