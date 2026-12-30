package dev.processplatform.run.worker.adapters.in.engine;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import org.jboss.logging.Logger;

import jakarta.enterprise.context.ApplicationScoped;

/**
 * As execuções que esta instância vê à espera do {@code access}. Enquanto houver
 * alguma, a linha da indisponibilidade volta no máximo uma vez a cada
 * {@link #REPEAT}, para o alerta não se apagar com a etapa ainda parada.
 *
 * <p>
 * WHY: a execução cancelada não avisa que saiu; por isso quem passa um
 * {@link #REPEAT} sem tentar deixa a conta.
 */
@ApplicationScoped
class AccessWaits {

  private static final Duration REPEAT = Duration.ofMinutes(4);
  private static final Logger LOG = Logger.getLogger(AccessWaits.class);

  private final Clock clock;
  private final Map<String, Instant> lastAttempts = new ConcurrentHashMap<>();
  private final AtomicReference<Instant> nextLine = new AtomicReference<>(
      Instant.MAX);

  AccessWaits(Clock clock) {
    this.clock = clock;
  }

  void unanswered(String runId, String reason) {
    Instant now = clock.instant();
    Instant stale = now.minus(REPEAT);
    lastAttempts.values().removeIf(last -> !last.isAfter(stale));
    if (lastAttempts.isEmpty()) {
      nextLine.set(now.plus(REPEAT));
    }
    lastAttempts.put(runId, now);

    Instant due = nextLine.get();
    if (!now.isBefore(due) && nextLine.compareAndSet(due, now.plus(REPEAT))) {
      LOG.warnf("Access unavailable service=run-worker reason=%s"
          + " action=waiting waitingRuns=%d", reason, lastAttempts.size());
    }
  }

  void answered(String runId) {
    lastAttempts.remove(runId);
  }
}
