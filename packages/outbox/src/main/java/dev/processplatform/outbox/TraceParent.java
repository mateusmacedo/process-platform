package dev.processplatform.outbox;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.propagation.TextMapGetter;

/**
 * O {@code traceparent} W3C que acompanha o fato e a mensagem (ADR 0055). O
 * {@code tracestate} nunca é escrito nem lido, e um valor inválido vale como
 * ausente.
 */
public final class TraceParent {

  public static final String FIELD = "traceparent";

  private static final TextMapGetter<String> ONLY_THE_PARENT = new TextMapGetter<>() {
    @Override
    public Iterable<String> keys(String traceparent) {
      return List.of(FIELD);
    }

    @Override
    public String get(String traceparent, String key) {
      return FIELD.equals(key) ? traceparent : null;
    }
  };

  private TraceParent() {
  }

  /** O contexto do span em andamento, vazio sem span amostrado. */
  public static Optional<String> current() {
    SpanContext span = Span.current().getSpanContext();
    if (!span.isValid() || !span.isSampled()) {
      return Optional.empty();
    }
    Map<String, String> carrier = new HashMap<>();
    W3CTraceContextPropagator.getInstance().inject(Context.current(), carrier,
        Map::put);
    return Optional.ofNullable(carrier.get(FIELD));
  }

  /** O campo do envelope de uma mensagem, quando ele é texto. */
  public static Optional<String> of(JsonNode envelope) {
    JsonNode value = envelope.path(FIELD);
    if (!value.isTextual()) {
      return Optional.empty();
    }
    return Optional.of(value.asText());
  }

  static Optional<SpanContext> spanContextOf(String traceparent) {
    Context extracted = W3CTraceContextPropagator.getInstance()
        .extract(Context.root(), traceparent, ONLY_THE_PARENT);
    SpanContext span = Span.fromContext(extracted).getSpanContext();
    return span.isValid() ? Optional.of(span) : Optional.empty();
  }

  static boolean isValid(String traceparent) {
    return spanContextOf(traceparent).isPresent();
  }
}
