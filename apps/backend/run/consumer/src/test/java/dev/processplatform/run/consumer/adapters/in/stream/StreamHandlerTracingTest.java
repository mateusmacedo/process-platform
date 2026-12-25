package dev.processplatform.run.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Context;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.trace.ReadWriteSpan;
import io.opentelemetry.sdk.trace.ReadableSpan;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.SpanProcessor;
import io.opentelemetry.sdk.trace.data.SpanData;

/** O span de cada execução do leitor do stream do {@code run} (ADR 0055). */
class StreamHandlerTracingTest {

  private static final String TWO_RECORDS = """
      {"Records":[
        {"eventName":"INSERT","dynamodb":{"SequenceNumber":"1",
          "NewImage":{"pk":{"S":"WS#w-1#OUTBOX#e-1"},"sk":{"S":"EVENT"},
          "type":{"S":"run.started.v1"}}}},
        {"eventName":"MODIFY","dynamodb":{"SequenceNumber":"2",
          "NewImage":{"pk":{"S":"WS#w-1#RUN#r-1"}}}}]}
      """;

  /** Guarda cada span encerrado. */
  private static final class Ended implements SpanProcessor {

    private final List<SpanData> spans = new ArrayList<>();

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
  }

  private final Ended ended = new Ended();
  private final StreamHandler handler = new StreamHandler(new ObjectMapper(),
      new LoggedChanges());
  private OpenTelemetrySdk telemetry;

  @BeforeEach
  void startRecording() {
    GlobalOpenTelemetry.resetForTest();
    telemetry = OpenTelemetrySdk.builder().setTracerProvider(
        SdkTracerProvider.builder().addSpanProcessor(ended).build())
        .buildAndRegisterGlobal();
  }

  @AfterEach
  void stopRecording() {
    telemetry.close();
    GlobalOpenTelemetry.resetForTest();
  }

  private void handle(String event) throws IOException {
    handler.handleRequest(
        new ByteArrayInputStream(event.getBytes(StandardCharsets.UTF_8)),
        new ByteArrayOutputStream(), null);
  }

  @Test
  void tracesEachRunOnceWhateverTheRecordsOfTheBatch() throws IOException {
    handle(TWO_RECORDS);

    assertEquals(List.of("process stream"),
        ended.spans.stream().map(SpanData::getName).toList());
    SpanData span = ended.spans.getFirst();
    assertEquals(SpanKind.CONSUMER, span.getKind());
    assertEquals(StatusCode.UNSET, span.getStatus().getStatusCode());
    assertFalse(span.getParentSpanContext().isValid());
    assertEquals(List.of(), span.getLinks());
  }

  @Test
  void marksTheRunThatCouldNotReadTheBatch() {
    assertThrows(IOException.class, () -> handle("não é JSON"));

    SpanData span = ended.spans.getFirst();
    assertEquals(StatusCode.ERROR, span.getStatus().getStatusCode());
    assertEquals(JsonParseException.class.getName(),
        span.getAttributes().get(AttributeKey.stringKey("error.type")));
  }
}
