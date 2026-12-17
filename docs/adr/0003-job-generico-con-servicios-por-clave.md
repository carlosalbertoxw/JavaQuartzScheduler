# 3. Un job genérico que ejecuta servicios por clave

- **Estado:** Aceptada
- **Fecha:** 2026-09-22

## Contexto

Cada rutina tiene su propia lógica de negocio y su propio horario, y se quiere agregar o desactivar rutinas cambiando solo la configuración. La lógica debe poder probarse sin levantar Quartz, y algunas rutinas necesitan dependencias (configuración, `Clock`), mientras que Quartz crea los jobs con su constructor sin argumentos.

## Decisión

Usar un único `Job`, `RoutineJob`, que lee del `JobDataMap` la clave de un `RoutineService` y lo crea desde el registro `RoutineServices`, donde cada clave se asocia a un `Supplier` (`Main.registerServices()`). `RoutineJobFactory` crea los `RoutineJob` con ese registro. Cada entrada de `routines.yml` indica en `service` qué clave ejecutar.

## Alternativas consideradas

- **Una clase `Job` por rutina:** es el uso más directo de Quartz. Se descartó porque cada rutina repetiría el manejo de errores, de interrupción y de logging (MDC), y la lógica de negocio quedaría acoplada a la API de Quartz, lo que dificulta probarla de forma aislada. Además, cada job con dependencias necesitaría su propio caso en la `JobFactory`.
- **Un contenedor de inyección de dependencias (Spring, Guice):** resolvería la creación de servicios, pero agrega una dependencia grande para tres rutinas. El registro por `Supplier` cubre lo necesario en pocas líneas.

## Consecuencias

- Los servicios son clases simples que se prueban con una llamada a `run()`, y `RoutineJob` concentra el comportamiento común: concurrencia, interrupción, logging y conversión de errores.
- Una clave mal escrita en la configuración solo se detectaría al disparar la rutina. Por eso `RoutinesValidator` comprueba al arrancar que cada `service` esté registrado.
- Agregar una rutina requiere dos pasos: registrar el servicio en `Main.registerServices()` y añadir la entrada en `routines.yml`.
