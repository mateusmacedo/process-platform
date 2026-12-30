package dev.processplatform.tracing.fixtures;

import io.opentelemetry.api.trace.SpanKind;
import dev.processplatform.tracing.SpanCleaning;
import io.opentelemetry.context.Context;
import io.opentelemetry.sdk.trace.ReadWriteSpan;
import io.opentelemetry.sdk.trace.ReadableSpan;
import io.opentelemetry.sdk.trace.SpanProcessor;
import io.opentelemetry.sdk.trace.data.SpanData;
import jakarta.enterprise.context.ApplicationScoped;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import org.awaitility.Awaitility;

/**
 * Guarda em memória cada span encerrado, já limpo como sai do serviço, para o
 * teste de uma API os ler.
 *
 * <p>
 * WHY: é um processador, e não um exportador, para o envio ao Collector seguir
 * ligado no teste.
 */
@ApplicationScoped
public class RecordedSpans implements SpanProcessor {

  private static final Duration ARRIVAL_LIMIT = Duration.ofSeconds(5);

  private final List<SpanData> spans = new CopyOnWriteArrayList<>();
  private final List<SpanData> produced = new CopyOnWriteArrayList<>();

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
    SpanData original = span.toSpanData();
    produced.add(original);
    spans.add(SpanCleaning.clean(original));
  }

  @Override
  public boolean isEndRequired() {
    return true;
  }

  /** Espera até 5 s o span encerrado do trace e do tipo pedidos. */
  public SpanData await(String traceId, SpanKind kind) {
    return Awaitility.await("o span " + kind + " do trace " + traceId)
        .atMost(ARRIVAL_LIMIT)
        .until(() -> find(traceId, kind), Optional::isPresent)
        .orElseThrow();
  }

  /** Espera até 5 s o span encerrado com o nome pedido. */
  public SpanData awaitNamed(String name) {
    return Awaitility.await("o span " + name).atMost(ARRIVAL_LIMIT)
        .until(() -> findNamed(name), Optional::isPresent).orElseThrow();
  }

  private Optional<SpanData> findNamed(String name) {
    return spans.stream().filter(span -> span.getName().equals(name))
        .findFirst();
  }

  private Optional<SpanData> find(String traceId, SpanKind kind) {
    return ofTrace(traceId).stream().filter(span -> span.getKind() == kind)
        .findFirst();
  }

  public List<SpanData> ofTrace(String traceId) {
    return spans.stream().filter(span -> span.getTraceId().equals(traceId))
        .toList();
  }

  public List<SpanData> all() {
    return List.copyOf(spans);
  }

  /**
   * Os spans como a instrumentação os produziu, antes da limpeza.
   *
   * <p>
   * WHY: a afirmação de que um dado não foi posto no span passaria sempre sobre
   * o span limpo.
   */
  public List<SpanData> asProduced() {
    return List.copyOf(produced);
  }

  /** O span dado, como a instrumentação o produziu, antes da limpeza. */
  public SpanData asProduced(SpanData cleaned) {
    return produced.stream()
        .filter(span -> span.getSpanContext().getSpanId()
            .equals(cleaned.getSpanId()))
        .findFirst().orElseThrow();
  }
}
