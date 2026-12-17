# Imagen para ejecutar el scheduler en Linux. Desde la raíz del repositorio:
#   docker build -t javaquartzscheduler .
#   docker run --rm --name scheduler javaquartzscheduler
# Detén el contenedor con "docker stop -t 30 scheduler": así las rutinas en curso tienen
# hasta 30 s para terminar (docker stop espera 10 s por defecto).

FROM eclipse-temurin:25-jdk AS build
# Sin unzip, mvnw descarga Maven en .tar.gz y no coincide con distributionSha256Sum, que es el del .zip.
RUN apt-get update \
    && apt-get install -y --no-install-recommends unzip \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /src
COPY .mvn/ .mvn/
COPY mvnw pom.xml .editorconfig ./
COPY src/ src/
# La caché de ~/.m2 (Maven y dependencias) se conserva entre builds. Las pruebas corren en el CI.
RUN --mount=type=cache,target=/root/.m2 sh ./mvnw -B package -DskipTests

FROM eclipse-temurin:25-jre
WORKDIR /app

# Usuario sin privilegios. La aplicación solo escribe en logs/ y reports/, junto al jar;
# el resto de /app queda de solo lectura para ella.
RUN groupadd --system jqs \
    && useradd --system --gid jqs --home-dir /app --shell /usr/sbin/nologin jqs \
    && mkdir logs reports \
    && chown jqs:jqs logs reports
COPY --from=build /src/target/JavaQuartzScheduler.jar ./
USER jqs

# Forma exec: la JVM recibe SIGTERM directamente y ejecuta el hook de apagado ordenado.
ENTRYPOINT ["java", "-jar", "/app/JavaQuartzScheduler.jar"]
