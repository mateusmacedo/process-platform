package dev.processplatform.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.Scope;
import io.opentelemetry.sdk.trace.data.LinkData;
import io.opentelemetry.sdk.trace.data.SpanData;

class MessageSpanTest {

  private static final AttributeKey<String> ERROR_TYPE = AttributeKey
      .stringKey("error.type");

  private InMemoryTraces traces;

  @BeforeEach
  void startRecording() {
    traces = new InMemoryTraces();
  }

  @AfterEach
  void stop() {
    traces.close();
  }

  @Test
  void startsItsOwnTraceLinkedToTheOrigin() {
    try (Scope caller = InMemoryTraces.calledBy(true);
        MessageSpan span = MessageSpan.process("card.moved.v1",
            Optional.of(InMemoryTraces.ORIGIN))) {
      assertTrue(TraceParent.current().isPresent());
    }

    SpanData span = only();
    assertEquals("process card.moved.v1", span.getName());
    assertEquals(SpanKind.CONSUMER, span.getKind());
    assertFalse(span.getParentSpanContext().isValid());
    assertNotEquals(InMemoryTraces.TRACE_ID, span.getTraceId());
    LinkData link = span.getLinks().get(0);
    assertEquals(InMemoryTraces.TRACE_ID, link.getSpanContext().getTraceId());
    assertEquals(InMemoryTraces.SPAN_ID, link.getSpanContext().getSpanId());
    assertTrue(link.getAttributes().isEmpty());
    assertTrue(span.getAttributes().isEmpty());
  }

  @Test
  void keepsTheMessageWithoutContextUnlinked() {
    MessageSpan.publish("card.moved.v1", Optional.empty()).close();
    MessageSpan.publish("card.moved.v1", Optional.of("lixo")).close();

    for (SpanData span : traces.spans()) {
      assertEquals(SpanKind.PRODUCER, span.getKind());
      assertEquals(List.of(), span.getLinks());
    }
    assertEquals(2, traces.spans().size());
  }

  @Test
  void namesOnlyTheTypesOfTheContracts() {
    MessageSpan.process("pessoa-ana@example.test", Optional.empty()).close();
    MessageSpan.processWebhookDelivery(Optional.empty()).close();

    assertEquals("process unknown", traces.spans().get(0).getName());
    assertEquals("process webhook delivery", traces.spans().get(1).getName());
  }

  @Test
  void namesTheCommandsTheServiceDeclares() {
    Messages declared = Messages
        .withSchemasAndCommands(Set.of("run.signal-requested.v1"));

    MessageSpan.publish("run.signal-requested.v1", Optional.empty(), declared)
        .close();
    MessageSpan.process("run.signal-requested.v1", Optional.empty(), declared)
        .close();
    MessageSpan.process("run.other-requested.v1", Optional.empty(), declared)
        .close();
    MessageSpan.process("run.signal-requested.v1", Optional.empty()).close();

    assertEquals(
        List.of("publish run.signal-requested.v1",
            "process run.signal-requested.v1", "process unknown",
            "process unknown"),
        traces.spans().stream().map(SpanData::getName).toList());
  }

  @Test
  void marksTheFailureWithTheClassOfTheErrorOnly() {
    try (MessageSpan span = MessageSpan.process("card.moved.v1",
        Optional.empty())) {
      span.failed(new IllegalStateException("segredo"));
    }

    SpanData span = only();
    assertEquals(StatusCode.ERROR, span.getStatus().getStatusCode());
    assertEquals("java.lang.IllegalStateException",
        span.getAttributes().get(ERROR_TYPE));
    assertTrue(span.getEvents().isEmpty());
    assertFalse((span.getStatus() + " " + span.getAttributes())
        .contains("segredo"));
  }

  @Test
  void recordsNothingForTheRecordThatIsNotTraced() {
    try (MessageSpan span = MessageSpan.none()) {
      span.failed("ignored");
    }

    assertEquals(List.of(), traces.spans());
  }

  @Test
  void attachesTheRootContextForTheRecordThatIsNotTraced() {
    try (Scope caller = InMemoryTraces.calledBy(true)) {
      Context before = Context.current();

      try (MessageSpan span = MessageSpan.none()) {
        assertEquals(Context.root(), Context.current());
        assertEquals(Optional.empty(), TraceParent.current());
      }

      assertEquals(before, Context.current());
    }
  }

  @Test
  void writesNoContextWithoutTheSdk() {
    GlobalOpenTelemetry.resetForTest();

    try (MessageSpan span = MessageSpan.process("card.moved.v1",
        Optional.of(InMemoryTraces.ORIGIN))) {
      assertEquals(Optional.empty(), TraceParent.current());
    }
  }

  private SpanData only() {
    assertEquals(1, traces.spans().size());
    return traces.spans().get(0);
  }
}
