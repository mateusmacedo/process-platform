package dev.processplatform.run.worker.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.context.Context;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.samplers.Sampler;

class TraceSamplingTest {

  @Test
  void startsATraceOnlyOnTheConsumptionOfAMessageAndThenFollowsTheParent() {
    Sampler sampler = new TraceSampling().rootsOnConsumption();
    try (SdkTracerProvider provider = SdkTracerProvider.builder()
        .setSampler(sampler).addSpanProcessor(new RecordedSpans()).build()) {
      Span agenda = span(provider, SpanKind.INTERNAL, Context.root());
      Span message = span(provider, SpanKind.CONSUMER, Context.root());
      Span child = span(provider, SpanKind.CLIENT,
          Context.root().with(message));
      Span orphan = span(provider, SpanKind.CONSUMER,
          Context.root().with(agenda));

      assertEquals(false, agenda.getSpanContext().isSampled());
      assertEquals(true, message.getSpanContext().isSampled());
      assertEquals(true, child.getSpanContext().isSampled());
      assertEquals(false, orphan.getSpanContext().isSampled());
      assertEquals("ParentBased", sampler.getDescription().substring(0, 11));
    }
  }

  private static Span span(SdkTracerProvider provider, SpanKind kind,
      Context parent) {
    return provider.get("test").spanBuilder(kind.name()).setSpanKind(kind)
        .setParent(parent).startSpan();
  }
}
