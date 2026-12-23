package dev.processplatform.outbox;

import java.util.List;

import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.context.Scope;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;

/** O SDK em memória no lugar do que o Quarkus registra como global. */
final class InMemoryTraces implements AutoCloseable {

  static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";
  static final String SPAN_ID = "00f067aa0ba902b7";
  static final String ORIGIN = "00-" + TRACE_ID + "-" + SPAN_ID + "-01";

  private final RecordedSpans recorded = new RecordedSpans();
  private final SdkTracerProvider provider = SdkTracerProvider.builder()
      .addSpanProcessor(recorded).build();

  InMemoryTraces() {
    GlobalOpenTelemetry.resetForTest();
    GlobalOpenTelemetry.set(
        OpenTelemetrySdk.builder().setTracerProvider(provider).build());
  }

  /** Um span de quem chama, já em andamento. */
  static Scope calledBy(boolean sampled) {
    TraceFlags flags = sampled
        ? TraceFlags.getSampled()
        : TraceFlags.getDefault();
    return Span.wrap(SpanContext.create(TRACE_ID, SPAN_ID, flags,
        TraceState.getDefault())).makeCurrent();
  }

  List<SpanData> spans() {
    return recorded.all();
  }

  @Override
  public void close() {
    provider.close();
    GlobalOpenTelemetry.resetForTest();
  }
}
