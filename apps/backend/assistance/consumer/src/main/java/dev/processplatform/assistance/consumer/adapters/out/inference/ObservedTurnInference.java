package dev.processplatform.assistance.consumer.adapters.out.inference;

import dev.processplatform.inference.domain.model.InferenceEvent.TurnEnded;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.Map;

import org.jboss.logging.Logger;

import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.port.out.TurnInference;
import dev.processplatform.outbox.MetricLines;
import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.context.Context;
import io.smallrye.mutiny.Multi;

/**
 * As voltas de uma sugestão com o que se vê delas: um span por volta, a causa da
 * volta quebrada e a reserva que fica contada pelo máximo.
 *
 * <p>
 * INVARIANT: da falha só sai o tipo dela; a mensagem pode trazer o texto da
 * pessoa ou do modelo.
 */
public final class ObservedTurnInference implements TurnInference {

  private static final Logger LOG = Logger
      .getLogger(ObservedTurnInference.class);
  private static final String HELD_AT_MAXIMUM = "SpendHeldAtMaximum";

  private final TurnInference delegate;
  private final MetricLines metrics;
  private final SuggestionId suggestion;
  private final Context parent;

  public ObservedTurnInference(TurnInference delegate, MetricLines metrics,
      SuggestionId suggestion, Context parent) {
    this.delegate = delegate;
    this.metrics = metrics;
    this.suggestion = suggestion;
    this.parent = parent;
  }

  @Override
  public Multi<InferenceEvent> turn(TurnRequest request) {
    return Multi.createFrom().deferred(() -> {
      Span span = GlobalOpenTelemetry
          .getTracer("dev.processplatform.assistance")
          .spanBuilder("assistance turn").setParent(parent).startSpan();
      AtomicBoolean closed = new AtomicBoolean();
      Runnable closeSpan = span::end;
      return delegate.turn(request).onItem()
          .invoke(event -> closed.compareAndSet(false,
              event instanceof TurnEnded))
          .onFailure().invoke(this::broken).onCancellation()
          .invoke(() -> heldUnless(closed)).onCompletion()
          .invoke(() -> heldUnless(closed)).onTermination()
          .invoke(closeSpan);
    });
  }

  @Override
  public long maxCostMicros(TurnRequest request) {
    return delegate.maxCostMicros(request);
  }

  private void broken(Throwable failure) {
    LOG.warnf("Turn broken suggestionId=%s cause=%s", suggestion.value(),
        failure.getClass().getSimpleName());
    held();
  }

  // WHY: a volta sem fim não diz o que consumiu, e a reserva fica pelo máximo.
  private void heldUnless(AtomicBoolean closed) {
    if (!closed.get()) {
      held();
    }
  }

  private void held() {
    metrics.count(HELD_AT_MAXIMUM, 1, Map.of());
  }
}
