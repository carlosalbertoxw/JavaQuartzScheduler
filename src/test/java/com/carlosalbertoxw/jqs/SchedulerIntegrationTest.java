package com.carlosalbertoxw.jqs;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.quartz.JobKey;
import org.quartz.Scheduler;
import org.quartz.SchedulerException;
import org.quartz.impl.StdSchedulerFactory;
import org.quartz.impl.matchers.KeyMatcher;
import org.quartz.listeners.JobListenerSupport;

import com.carlosalbertoxw.jqs.config.RoutineConfig;
import com.carlosalbertoxw.jqs.jobs.RoutineJobFactory;
import com.carlosalbertoxw.jqs.services.RoutineService;
import com.carlosalbertoxw.jqs.services.RoutineServices;

/**
 * Ejecuta rutinas a traves de un scheduler real de Quartz con {@link RoutineJobFactory}, y
 * comprueba el apagado ordenado de {@link Main#stop(Scheduler)}.
 */
class SchedulerIntegrationTest {

    private static final String SERVICE_KEY = "Test";
    private static final long TIMEOUT_SECONDS = 10;

    private final RoutineConfig routine = new RoutineConfig();
    private final ResultListener listener = new ResultListener();

    private Scheduler scheduler;

    @BeforeEach
    void setUp() throws SchedulerException {
        // Cron en 2099: la rutina nunca se dispara sola, las pruebas la disparan a mano.
        routine.setName("Job");
        routine.setGroup("Tests");
        routine.setService(SERVICE_KEY);
        routine.setCronExpression("0 0 0 1 1 ? 2099");

        final Properties properties = new Properties();
        properties.setProperty(StdSchedulerFactory.PROP_SCHED_INSTANCE_NAME, "IntegrationTest-" + UUID.randomUUID());
        properties.setProperty("org.quartz.threadPool.threadCount", "1");
        scheduler = new StdSchedulerFactory(properties).getScheduler();
    }

    @AfterEach
    void tearDown() throws SchedulerException {
        if (!scheduler.isShutdown()) {
            scheduler.shutdown(true);
        }
    }

    private JobKey start(RoutineService service) throws SchedulerException {
        scheduler.setJobFactory(new RoutineJobFactory(new RoutineServices().register(SERVICE_KEY, () -> service)));
        scheduler.scheduleJob(Main.buildJob(routine), Main.buildTrigger(routine));
        final JobKey jobKey = new JobKey(routine.getName(), routine.getGroup());
        scheduler.getListenerManager().addJobListener(listener, KeyMatcher.keyEquals(jobKey));
        scheduler.start();
        scheduler.triggerJob(jobKey);
        return jobKey;
    }

    @Test
    @DisplayName("Una rutina disparada ejecuta su servicio sin error")
    void triggeredRoutineRunsItsService() throws Exception {
        final CountDownLatch ran = new CountDownLatch(1);

        start(ran::countDown);

        assertTrue(ran.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertNull(listener.result.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
    }

    @Test
    @DisplayName("El apagado ordenado interrumpe la rutina en curso sin registrarla como fallo")
    void stopInterruptsRunningRoutineWithoutFailure() throws Exception {
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch interrupted = new CountDownLatch(1);

        start(() -> {
            started.countDown();
            try {
                Thread.sleep(TimeUnit.MINUTES.toMillis(1));
            } catch (InterruptedException e) {
                interrupted.countDown();
                throw e;
            }
        });
        assertTrue(started.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));

        Main.stop(scheduler);

        assertTrue(interrupted.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertNull(listener.result.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertTrue(scheduler.isShutdown());
    }

    /** Entrega la excepcion con la que termino el job ({@code null} si termino bien). */
    private static final class ResultListener extends JobListenerSupport {

        private final CompletableFuture<JobExecutionException> result = new CompletableFuture<>();

        @Override
        public String getName() {
            return "ResultListener";
        }

        @Override
        public void jobWasExecuted(JobExecutionContext context, JobExecutionException jobException) {
            result.complete(jobException);
        }
    }
}
