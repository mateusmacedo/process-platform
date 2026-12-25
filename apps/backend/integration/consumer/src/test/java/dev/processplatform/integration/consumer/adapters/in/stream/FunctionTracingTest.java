package dev.processplatform.integration.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.integration.core.application.service.SweepDueDeliveries;
import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.smallrye.mutiny.Uni;

/** O span das funções que não tratam uma mensagem (ADR 0055). */
class FunctionTracingTest {

  private static final AttributeKey<String> ERROR_TYPE = AttributeKey
      .stringKey("error.type");

  private final RecordedSpans recorded = new RecordedSpans();
  private OpenTelemetrySdk telemetry;

  @BeforeEach
  void startRecording() {
    GlobalOpenTelemetry.resetForTest();
    telemetry = OpenTelemetrySdk.builder().setTracerProvider(
        SdkTracerProvider.builder().addSpanProcessor(recorded).build())
        .buildAndRegisterGlobal();
  }

  @AfterEach
  void stopRecording() {
    telemetry.close();
    GlobalOpenTelemetry.resetForTest();
  }

  private static void read(String event) throws IOException {
    new StreamHandler(new ObjectMapper(), new LoggedChanges()).handleRequest(
        new ByteArrayInputStream(event.getBytes(StandardCharsets.UTF_8)),
        new ByteArrayOutputStream(), null);
  }

  private void assertOnly(String name, StatusCode status) {
    assertEquals(1, recorded.all().size());
    SpanData span = recorded.all().getFirst();
    assertEquals(name, span.getName());
    assertEquals(SpanKind.CONSUMER, span.getKind());
    assertEquals(status, span.getStatus().getStatusCode());
    assertFalse(span.getParentSpanContext().isValid());
    assertEquals(List.of(), span.getLinks());
  }

  @Test
  void tracesEachRunOfTheStreamReader() throws IOException {
    read("{\"Records\":[]}");

    assertOnly("process stream", StatusCode.UNSET);
  }

  @Test
  void marksTheRunThatCouldNotReadTheBatch() {
    assertThrows(IOException.class, () -> read("não é JSON"));

    assertOnly("process stream", StatusCode.ERROR);
  }

  @Test
  void tracesEachRunOfTheDeliverySweep() {
    SweepDueDeliveries sweep = mock(SweepDueDeliveries.class);
    when(sweep.execute()).thenReturn(Uni.createFrom().item(2));

    new DeliverySweepHandler(sweep).handleRequest(null, null, null);

    assertOnly("process delivery-sweep", StatusCode.UNSET);
  }

  @Test
  void marksTheDeliverySweepThatStopped() {
    SweepDueDeliveries sweep = mock(SweepDueDeliveries.class);
    when(sweep.execute()).thenReturn(
        Uni.createFrom().failure(new IllegalStateException("down")));
    DeliverySweepHandler handler = new DeliverySweepHandler(sweep);

    assertThrows(IllegalStateException.class,
        () -> handler.handleRequest(null, null, null));

    assertOnly("process delivery-sweep", StatusCode.ERROR);
    assertEquals(IllegalStateException.class.getName(),
        recorded.all().getFirst().getAttributes().get(ERROR_TYPE));
  }
}
