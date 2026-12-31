package dev.processplatform.assistance.consumer.adapters.out.inference;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.jboss.logging.Logger;

import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceEvent.TurnEnded;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.port.out.TurnInference;
import dev.processplatform.outbox.MetricLines;
import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Context;
import io.smallrye.mutiny.Multi;

/**
 * As voltas de uma sugestão com o que se vê delas: um span, as medidas do
 * fornecedor e o aviso da volta que não completou.
 *
 * <p>
 * INVARIANT: da falha só sai o tipo dela; a mensagem pode trazer o texto da
 * pessoa ou do modelo.
 */
public final class ObservedTurnInference implements TurnInference {

  private static final Logger LOG = Logger
      .getLogger(ObservedTurnInference.class);
  private static final String PROVIDER = "Provider";
  private static final String UNFINISHED = "UNFINISHED";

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
      WatchedTurn watched = new WatchedTurn(request.provider());
      return delegate.turn(request).onItem().invoke(watched::saw)
          .onTermination().invoke(watched::close);
    });
  }

  @Override
  public long maxCostMicros(TurnRequest request) {
    return delegate.maxCostMicros(request);
  }

  private final class WatchedTurn {

    private final InferenceProvider provider;
    private final Span span;
    private final long startedAt = System.nanoTime();
    private final AtomicReference<TurnEnded> ended = new AtomicReference<>();

    WatchedTurn(InferenceProvider provider) {
      this.provider = provider;
      this.span = GlobalOpenTelemetry
          .getTracer("dev.processplatform.assistance")
          .spanBuilder("assistance turn").setParent(parent).startSpan();
      span.setAttribute("gen_ai.provider.name", provider.value());
    }

    void saw(InferenceEvent event) {
      if (event instanceof TurnEnded last) {
        ended.set(last);
      }
    }

    void close(Throwable failure, Boolean cancelled) {
      TurnEnded end = ended.get();
      String status = end == null ? UNFINISHED : end.status().name();
      count("ProviderTurns", 1, "Status", status);
      metrics.milliseconds("ProviderTurnMillis",
          Duration.ofNanos(System.nanoTime() - startedAt), byProvider());
      if (end == null) {
        metrics.count("SpendHeldAtMaximum", 1, byProvider());
      } else if (!InferenceUsage.NONE.equals(end.usage())) {
        consumed(end.usage());
      }
      span.setAttribute("turn.status", status);
      if (isError(failure, cancelled)) {
        span.setStatus(StatusCode.ERROR);
      }
      if (failure != null || !TurnStatus.COMPLETED.name().equals(status)) {
        warn(status, failure);
      }
      span.end();
    }

    // WHY: a volta sem fim que ninguém cancelou é a que o prazo cortou ou o
    // fornecedor interrompeu.
    private boolean isError(Throwable failure, boolean cancelled) {
      TurnEnded end = ended.get();
      if (failure != null) {
        return true;
      }
      if (end == null) {
        return !cancelled;
      }
      return switch (end.status()) {
        case LIMITED, UNAVAILABLE, MISCONFIGURED -> true;
        case COMPLETED, REFUSED, TRUNCATED, OUT_OF_SHAPE -> false;
      };
    }

    private void consumed(InferenceUsage usage) {
      tokens("input", usage.inputTokens());
      tokens("output", usage.outputTokens());
      tokens("cache_read", usage.cacheReadTokens());
      tokens("cache_write", usage.cacheWriteTokens());
      metrics.count("ProviderCostMicros", usage.costMicros(), byProvider());
      span.setAttribute("gen_ai.response.model", usage.modelVersion());
      span.setAttribute("gen_ai.usage.input_tokens", usage.inputTokens());
      span.setAttribute("gen_ai.usage.output_tokens", usage.outputTokens());
    }

    private void tokens(String kind, long tokens) {
      count("ProviderTokens", tokens, "Kind", kind);
    }

    private void count(String metric, long value, String property,
        String propertyValue) {
      metrics.count(metric, value,
          Map.of(PROVIDER, provider.value(), property, propertyValue));
    }

    private Map<String, String> byProvider() {
      return Map.of(PROVIDER, provider.value());
    }

    private void warn(String status, Throwable failure) {
      LOG.warnf(
          "Turn not completed suggestionId=%s provider=%s status=%s cause=%s",
          suggestion.value(), provider.value(), status,
          failure == null ? "none" : failure.getClass().getSimpleName());
    }
  }
}
