package dev.processplatform.assistance.consumer.adapters.out.inference;

import java.time.Duration;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicBoolean;

import jakarta.enterprise.util.TypeLiteral;

import org.jboss.logging.Logger;

import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceEvent.TurnEnded;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.port.out.TurnInference;
import dev.processplatform.outbox.MetricLines;
import io.smallrye.faulttolerance.api.CircuitBreakerState;
import io.smallrye.faulttolerance.api.TypedGuard;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.subscription.Cancellable;
import io.smallrye.mutiny.subscription.MultiEmitter;

/**
 * O disjuntor de um fornecedor: três falhas seguidas o abrem, e aberto ele
 * responde {@code UNAVAILABLE} sem chamar.
 *
 * <p>
 * NOTE: a guarda do SmallRye só decide abrir, meio abrir e fechar; os eventos da
 * volta passam direto, e o veredito dela chega à guarda à parte.
 *
 * <p>
 * WHY: a guarda só conhece sucesso e falha, então o cancelamento de quem pediu
 * entra como sucesso.
 */
public final class CircuitBreakingTurnInference implements TurnInference {

  private static final Logger LOG = Logger
      .getLogger(CircuitBreakingTurnInference.class);
  private static final int FAILURES_IN_A_ROW = 3;
  private static final double ALL_OF_THEM = 1.0;
  private static final int DEADLINE_PERCENT = 90;

  private final InferenceProvider provider;
  private final TurnInference delegate;
  private final MetricLines metrics;
  private final TypedGuard<CompletionStage<Void>> guard;

  public CircuitBreakingTurnInference(InferenceProvider provider,
      TurnInference delegate, MetricLines metrics, Duration openDelay) {
    this.provider = provider;
    this.delegate = delegate;
    this.metrics = metrics;
    this.guard = TypedGuard.create(new TypeLiteral<CompletionStage<Void>>() {
    }).withCircuitBreaker().requestVolumeThreshold(FAILURES_IN_A_ROW)
        .failureRatio(ALL_OF_THEM)
        .delay(openDelay.toMillis(), ChronoUnit.MILLIS)
        .onStateChange(this::changed).done().build();
  }

  @Override
  public Multi<InferenceEvent> turn(TurnRequest request) {
    return Multi.createFrom().emitter(events -> guarded(request, events));
  }

  @Override
  public long maxCostMicros(TurnRequest request) {
    return delegate.maxCostMicros(request);
  }

  private void guarded(TurnRequest request,
      MultiEmitter<? super InferenceEvent> events) {
    AtomicBoolean admitted = new AtomicBoolean();
    guard.get(() -> {
      admitted.set(true);
      return call(request, events);
    }).whenComplete((done, failure) -> {
      if (!admitted.get()) {
        reject(events);
      }
    });
  }

  // INVARIANT: toda volta admitida dá um veredito; sem ele a tentativa do meio
  // aberto nunca acaba e o disjuntor recusa para sempre.
  private CompletionStage<Void> call(TurnRequest request,
      MultiEmitter<? super InferenceEvent> events) {
    CompletableFuture<Void> verdict = new CompletableFuture<>();
    AtomicBoolean ended = new AtomicBoolean();
    long startedAt = System.nanoTime();
    Cancellable turn = Multi.createFrom()
        .deferred(() -> delegate.turn(request)).subscribe().with(event -> {
          if (event instanceof TurnEnded end) {
            ended.set(true);
            judge(verdict, isFailure(end.status()));
          }
          events.emit(event);
        }, failure -> {
          judge(verdict, true);
          events.fail(failure);
        }, () -> {
          judge(verdict, !ended.get());
          events.complete();
        });
    events.onTermination(() -> {
      judge(verdict, reachedDeadline(startedAt, request.timeout()));
      turn.cancel();
    });
    return verdict;
  }

  private void reject(MultiEmitter<? super InferenceEvent> events) {
    metrics.count("ProviderCircuitOpen", 1,
        Map.of("Provider", provider.value()));
    events.emit(new TurnEnded(TurnStatus.UNAVAILABLE, InferenceUsage.NONE,
        Duration.ZERO));
    events.complete();
  }

  private void changed(CircuitBreakerState state) {
    if (state == CircuitBreakerState.OPEN) {
      LOG.warnf("Provider circuit opened provider=%s", provider.value());
    }
    if (state == CircuitBreakerState.CLOSED) {
      LOG.warnf("Provider circuit closed provider=%s", provider.value());
    }
  }

  private static boolean isFailure(TurnStatus status) {
    return status == TurnStatus.UNAVAILABLE || status == TurnStatus.LIMITED;
  }

  // WHY: o prazo e quem pediu cancelam do mesmo jeito; só o tempo decorrido os
  // separa.
  private static boolean reachedDeadline(long startedAt, Duration timeout) {
    long elapsed = System.nanoTime() - startedAt;
    return elapsed >= timeout.toNanos() / 100 * DEADLINE_PERCENT;
  }

  private static void judge(CompletableFuture<Void> verdict, boolean failed) {
    if (failed) {
      verdict.completeExceptionally(new FailedTurn());
    } else {
      verdict.complete(null);
    }
  }

  private static final class FailedTurn extends RuntimeException {

    private static final long serialVersionUID = 1L;

    FailedTurn() {
      super(null, null, false, false);
    }
  }
}
