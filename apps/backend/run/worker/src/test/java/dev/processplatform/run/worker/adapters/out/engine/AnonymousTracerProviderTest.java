package dev.processplatform.run.worker.adapters.out.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Context;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;

class AnonymousTracerProviderTest {

  private static final String SECRET = "r-1 do cliente";

  @Test
  void keepsOnlyTheNameTheParentAndTheOutcomeOfASpan() {
    RecordedSpans recorded = new RecordedSpans();
    try (SdkTracerProvider provider = SdkTracerProvider.builder()
        .addSpanProcessor(recorded).build()) {
      AnonymousTracerProvider anonymous = new AnonymousTracerProvider(
          provider);
      Tracer tracer = anonymous.get("scope", "1");
      Span parent = anonymous.get("scope").spanBuilder("parent")
          .setNoParent().startSpan();
      Span span = tracer.spanBuilder("draft")
          .setParent(Context.root().with(parent))
          .addLink(parent.getSpanContext())
          .addLink(parent.getSpanContext(), Attributes.empty())
          .setAttribute("a", SECRET).setAttribute("b", 1L)
          .setAttribute("c", 1.0).setAttribute("d", true)
          .setAttribute(AttributeKey.stringKey("e"), SECRET)
          .setSpanKind(SpanKind.CLIENT)
          .setStartTimestamp(Instant.EPOCH.getEpochSecond(),
              TimeUnit.SECONDS)
          .startSpan();

      span.setAttribute(AttributeKey.stringKey("f"), SECRET);
      span.addEvent(SECRET, Attributes.empty());
      span.addEvent(SECRET, Attributes.empty(), 1, TimeUnit.SECONDS);
      span.recordException(new IllegalStateException(SECRET),
          Attributes.empty());
      span.setStatus(StatusCode.ERROR, SECRET);
      span.updateName("kept");
      assertTrue(span.isRecording());
      span.end();
      parent.end(1, TimeUnit.SECONDS);

      SpanData data = recorded.asProduced().get(0);
      assertEquals("kept", data.getName());
      assertEquals(span.getSpanContext(), data.getSpanContext());
      assertEquals(parent.getSpanContext().getSpanId(),
          data.getParentSpanId());
      assertEquals(SpanKind.CLIENT, data.getKind());
      assertEquals(StatusCode.ERROR, data.getStatus().getStatusCode());
      assertEquals("", data.getStatus().getDescription());
      assertTrue(data.getAttributes().isEmpty());
      assertTrue(data.getEvents().isEmpty());
      assertTrue(data.getLinks().isEmpty());
    }
  }
}
