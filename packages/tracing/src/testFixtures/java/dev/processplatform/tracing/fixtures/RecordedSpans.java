package dev.processplatform.tracing.fixtures;

import io.opentelemetry.context.Context;
import io.opentelemetry.sdk.trace.ReadWriteSpan;
import io.opentelemetry.sdk.trace.ReadableSpan;
import io.opentelemetry.sdk.trace.SpanProcessor;
import io.opentelemetry.sdk.trace.data.SpanData;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Guarda em memória cada span encerrado, para o teste de uma API os ler.
 *
 * <p>
 * WHY: é um processador, e não um exportador, para o envio ao Collector seguir
 * ligado no teste.
 */
@ApplicationScoped
public class RecordedSpans implements SpanProcessor {

  private final List<SpanData> spans = new CopyOnWriteArrayList<>();

  @Override
  public void onStart(Context parent, ReadWriteSpan span) {
    throw new UnsupportedOperationException("o início não é observado");
  }

  @Override
  public boolean isStartRequired() {
    return false;
  }

  @Override
  public void onEnd(ReadableSpan span) {
    spans.add(span.toSpanData());
  }

  @Override
  public boolean isEndRequired() {
    return true;
  }

  public List<SpanData> ofTrace(String traceId) {
    return spans.stream().filter(span -> span.getTraceId().equals(traceId))
        .toList();
  }

  public List<SpanData> all() {
    return List.copyOf(spans);
  }
}
