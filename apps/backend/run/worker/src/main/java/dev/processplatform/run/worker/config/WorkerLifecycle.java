package dev.processplatform.run.worker.config;

import java.util.concurrent.atomic.AtomicBoolean;

import org.eclipse.microprofile.health.HealthCheck;
import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.Readiness;
import org.jboss.logging.Logger;

import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

/**
 * O ciclo de vida do worker: registra a partida e, no pedido de parada (o
 * {@code ShutdownEvent} que o Quarkus dispara no {@code SIGTERM}), deixa a
 * prontidão em baixa enquanto o trabalho em curso drena.
 *
 * <p>
 * NOTE: cada adaptador do worker (o laço que lê uma fila, o worker de um
 * motor) começa no {@code StartupEvent} e drena o que é dele no
 * {@code ShutdownEvent}.
 */
@Readiness
@ApplicationScoped
public class WorkerLifecycle implements HealthCheck {

  private static final Logger LOG = Logger.getLogger(WorkerLifecycle.class);

  private final AtomicBoolean stopping = new AtomicBoolean(false);

  void started(@Observes StartupEvent event) {
    LOG.info("Worker pronto");
  }

  // NOTE: o primeiro observador da parada (prioridade 1): a prontidão cai
  // antes de os adaptadores começarem a drenar.
  void stopping(@Observes @Priority(1) ShutdownEvent event) {
    stopping.set(true);
    LOG.info("Worker recebeu o pedido de parada e drena o trabalho em curso");
  }

  @Override
  public HealthCheckResponse call() {
    return HealthCheckResponse.named("worker").status(!stopping.get())
        .build();
  }
}
