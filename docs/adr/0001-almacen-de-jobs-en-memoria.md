# 1. Almacén de jobs en memoria

- **Estado:** Aceptada
- **Fecha:** 2026-09-22

## Contexto

Quartz guarda jobs, triggers y el estado de cada disparo en un *job store*. Las rutinas de este proyecto se definen por completo en `routines.yml` y se vuelven a registrar en cada arranque, así que no hay información que deba sobrevivir a un reinicio. La aplicación corre en una sola máquina.

## Decisión

Usar el almacén por defecto de Quartz, en memoria (`RAMJobStore`). `quartz.properties` solo configura el nombre del scheduler y el número de hilos.

## Alternativas consideradas

- **Almacén en base de datos (`JobStoreTX` / `JDBCJobStore`):** conserva el estado entre reinicios y permite un clúster de varias instancias con un solo disparo por rutina. Se descartó porque exige una base de datos con el esquema de Quartz, un *driver* JDBC y credenciales, para un beneficio que este proyecto no necesita.

## Consecuencias

- Arrancar no depende de ningún servicio externo, y la configuración es la única fuente de verdad.
- Lo que pasó mientras la aplicación estaba detenida no se conoce al arrancar: los disparos perdidos se tratan según el [ADR 2](0002-disparos-perdidos-se-ignoran.md).
- Ejecutar dos instancias a la vez duplica las ejecuciones. Si alguna vez hace falta alta disponibilidad, hay que revisar esta decisión.
