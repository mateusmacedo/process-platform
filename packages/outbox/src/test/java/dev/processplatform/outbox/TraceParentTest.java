package dev.processplatform.outbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.context.Scope;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

class TraceParentTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  @Test
  void writesTheContextOfTheSampledSpan() {
    try (Scope caller = InMemoryTraces.calledBy(true)) {
      assertEquals(Optional.of(InMemoryTraces.ORIGIN), TraceParent.current());
    }
  }

  @Test
  void keepsTheRandomTraceIdFlagThatTheSdkSets() {
    String recorded = "00-" + InMemoryTraces.TRACE_ID + "-"
        + InMemoryTraces.SPAN_ID + "-03";
    SpanContext span = SpanContext.create(InMemoryTraces.TRACE_ID,
        InMemoryTraces.SPAN_ID, TraceFlags.fromHex("03", 0),
        TraceState.getDefault());

    try (Scope caller = Span.wrap(span).makeCurrent()) {
      assertEquals(Optional.of(recorded), TraceParent.current());
    }
    assertTrue(TraceParent.isValid(recorded));
  }

  @Test
  void writesNothingWithoutASampledSpan() {
    assertEquals(Optional.empty(), TraceParent.current());
    try (Scope caller = InMemoryTraces.calledBy(false)) {
      assertEquals(Optional.empty(), TraceParent.current());
    }
  }

  @Test
  void readsOnlyATextFieldOfTheEnvelope() throws Exception {
    assertEquals(Optional.of("a"),
        TraceParent.of(tree("{\"traceparent\":\"a\"}")));
    assertEquals(Optional.empty(), TraceParent.of(tree("{\"traceparent\":1}")));
    assertEquals(Optional.empty(), TraceParent.of(tree("{}")));
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "lixo",
      "00-00000000000000000000000000000000-00f067aa0ba902b7-01",
      "00-4bf92f3577b34da6a3ce929d0e0e4736-0000000000000000-01",
      "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01-sobra",
      "ff-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01",
      "00-zzf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01"})
  void treatsAnInvalidValueAsAbsent(String traceparent) {
    assertFalse(TraceParent.isValid(traceparent));
  }

  @Test
  void treatsAHugeValueAsAbsent() {
    assertFalse(TraceParent.isValid("0".repeat(100_000)));
  }

  @Test
  void acceptsAValidValue() {
    assertTrue(TraceParent.isValid(InMemoryTraces.ORIGIN));
  }

  @Test
  void storesTheContextInTheOutboxItem() {
    try (Scope caller = InMemoryTraces.calledBy(true)) {
      assertEquals(AttributeValue.fromS(InMemoryTraces.ORIGIN),
          Samples.pending(Samples.start()).get(TraceParent.FIELD));
    }
  }

  @Test
  void leavesTheOutboxItemAsItWasWithoutASampledSpan() {
    Map<String, AttributeValue> untraced = Samples.pending(Samples.start());

    try (Scope caller = InMemoryTraces.calledBy(false)) {
      assertEquals(untraced, Samples.pending(Samples.start()));
    }
    assertFalse(untraced.containsKey(TraceParent.FIELD));
  }

  private static JsonNode tree(String text) throws Exception {
    return JSON.readTree(text);
  }
}
