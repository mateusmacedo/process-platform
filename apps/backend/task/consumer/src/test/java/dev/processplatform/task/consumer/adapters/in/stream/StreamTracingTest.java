package dev.processplatform.task.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonParseException;

import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/** O span de cada execução do leitor do stream do {@code task} (ADR 0055). */
@QuarkusTest
@TestProfile(StreamTracingTest.TracedProfile.class)
class StreamTracingTest {

  private static final String TWO_RECORDS = """
      {"Records":[
        {"eventName":"INSERT","dynamodb":{"SequenceNumber":"1",
          "NewImage":{"pk":{"S":"WS#w-1#OUTBOX#e-1"},"sk":{"S":"EVENT"},
          "type":{"S":"task.opened.v1"}}}},
        {"eventName":"MODIFY","dynamodb":{"SequenceNumber":"2",
          "NewImage":{"pk":{"S":"WS#w-1#TASK#t-1"}}}}]}
      """;

  @Inject
  RecordedSpans recorded;

  @Inject
  @Named("stream")
  StreamHandler handler;

  private List<SpanData> spansOf(String event) throws IOException {
    int before = recorded.all().size();
    handle(event);
    return recorded.all().subList(before, recorded.all().size());
  }

  private void handle(String event) throws IOException {
    handler.handleRequest(
        new ByteArrayInputStream(event.getBytes(StandardCharsets.UTF_8)),
        new ByteArrayOutputStream(), null);
  }

  @Test
  void tracesEachRunOnceWhateverTheRecordsOfTheBatch() throws IOException {
    List<SpanData> spans = spansOf(TWO_RECORDS);

    assertEquals(List.of("process stream"),
        spans.stream().map(SpanData::getName).toList());
    SpanData span = spans.getFirst();
    assertEquals(SpanKind.CONSUMER, span.getKind());
    assertEquals(StatusCode.UNSET, span.getStatus().getStatusCode());
    assertFalse(span.getParentSpanContext().isValid());
    assertEquals(List.of(), span.getLinks());
  }

  @Test
  void marksTheRunThatCouldNotReadTheBatch() {
    int before = recorded.all().size();

    assertThrows(IOException.class, () -> handle("não é JSON"));

    SpanData span = recorded.all().get(before);
    assertEquals("process stream", span.getName());
    assertEquals(StatusCode.ERROR, span.getStatus().getStatusCode());
    assertEquals(JsonParseException.class.getName(),
        span.getAttributes().get(AttributeKey.stringKey("error.type")));
  }

  public static final class TracedProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      return Map.of("OTEL_EXPORTER_OTLP_ENDPOINT", "http://localhost:1",
          "quarkus.otel.bsp.schedule.delay", "100ms");
    }
  }
}
