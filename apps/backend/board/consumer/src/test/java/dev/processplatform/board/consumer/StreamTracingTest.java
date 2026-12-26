package dev.processplatform.board.consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.amazonaws.services.lambda.runtime.RequestStreamHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.board.consumer.adapters.in.stream.ReconcilerHandler;
import dev.processplatform.board.consumer.adapters.in.stream.ScheduleSweepHandler;
import dev.processplatform.board.consumer.adapters.in.stream.StreamHandler;
import dev.processplatform.board.core.application.service.ReconcileCapacityWaits;
import dev.processplatform.board.core.application.service.ReconcileWaitingOccurrences;
import dev.processplatform.board.core.application.service.RunScheduledAutomations;
import dev.processplatform.outbox.StreamChanges;
import dev.processplatform.outbox.StreamRecord;
import dev.processplatform.outbox.TraceParent;
import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;

/**
 * O span de cada fato que o stream trata, com ou sem esquema, e o de cada
 * execução das funções que a agenda aciona (ADR 0055).
 */
@QuarkusTest
@TestProfile(MessageTracingTest.TracedProfile.class)
class StreamTracingTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";
  private static final String ORIGIN = "00-" + TRACE_ID
      + "-00f067aa0ba902b7-01";
  private static final String FAILS = "column.wip-limit-set.v1";
  private static final AttributeKey<String> ERROR_TYPE = AttributeKey
      .stringKey("error.type");
  private static final List<String> READ = List.of("card.moved.v1",
      "card.archived.v1", "column.wip-limit-set.v1",
      "column.wip-limit-removed.v1", "card.capacity-wait-retried.v1",
      "card.created.v1");

  @Inject
  RecordedSpans recorded;

  @Inject
  StreamChanges changes;

  private final ReconcileCapacityWaits reconcile = mock(
      ReconcileCapacityWaits.class);
  private final ReconcileWaitingOccurrences reconcileOccurrences = mock(
      ReconcileWaitingOccurrences.class);
  private final RunScheduledAutomations sweep = mock(
      RunScheduledAutomations.class);

  private String handle(RequestStreamHandler handler, String event)
      throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    handler.handleRequest(
        new ByteArrayInputStream(event.getBytes(StandardCharsets.UTF_8)),
        output, null);
    return output.toString(StandardCharsets.UTF_8);
  }

  private List<SpanData> spansOf(RequestStreamHandler handler, String event)
      throws IOException {
    int before = recorded.all().size();
    handle(handler, event);
    return recorded.all().subList(before, recorded.all().size());
  }

  private static String inserted(List<String> types) {
    ObjectNode batch = JSON.createObjectNode();
    ArrayNode records = batch.putArray("Records");
    for (String type : types) {
      ObjectNode change = records.addObject().put("eventName", "INSERT")
          .putObject("dynamodb")
          .put("SequenceNumber", String.valueOf(records.size()));
      ObjectNode image = change.putObject("NewImage");
      image.putObject("pk").put("S", "WS#w-1#OUTBOX#e-1");
      image.putObject("sk").put("S", "EVENT");
      image.putObject("type").put("S", type);
      image.putObject("traceparent").put("S", ORIGIN);
    }
    return batch.toString();
  }

  private StreamChanges applying(List<Optional<String>> contexts) {
    return new StreamChanges() {
      @Override
      public Uni<Void> apply(StreamRecord change) {
        contexts.add(TraceParent.current());
        if (change.text("type").filter(FAILS::equals).isPresent()) {
          return Uni.createFrom()
              .failure(new IllegalStateException("tabela fora"));
        }
        return Uni.createFrom().voidItem();
      }

      @Override
      public Optional<String> tracedType(StreamRecord change) {
        return changes.tracedType(change);
      }
    };
  }

  @Test
  void namesEveryFactTheStreamHandlesEvenWithoutASchema() throws IOException {
    List<SpanData> spans = spansOf(new StreamHandler(JSON, changes),
        inserted(READ));

    assertEquals(READ.stream().map(type -> "process " + type).toList(),
        spans.stream().map(SpanData::getName).toList());
    for (SpanData span : spans) {
      assertEquals(SpanKind.CONSUMER, span.getKind());
      assertEquals(TRACE_ID,
          span.getLinks().getFirst().getSpanContext().getTraceId());
    }
  }

  @Test
  void opensNoSpanForTheFactItDoesNotHandle() throws IOException {
    List<Optional<String>> contexts = new ArrayList<>();

    List<SpanData> spans = spansOf(
        new StreamHandler(JSON, applying(contexts)),
        inserted(List.of("card.renamed.v1")));

    assertEquals(List.of(), spans);
    assertEquals(List.of(Optional.empty()), contexts);
  }

  @Test
  void appliesTheFactWithinItsSpanAndMarksTheOneThatFailed()
      throws IOException {
    List<Optional<String>> contexts = new ArrayList<>();
    StreamHandler handler = new StreamHandler(JSON, applying(contexts));
    int before = recorded.all().size();

    String response = handle(handler,
        inserted(List.of("card.archived.v1", FAILS, "card.moved.v1")));

    assertEquals("{\"batchItemFailures\":[{\"itemIdentifier\":\"2\"}]}",
        response);
    List<SpanData> spans = recorded.all().subList(before,
        recorded.all().size());
    assertEquals(List.of("process card.archived.v1", "process " + FAILS),
        spans.stream().map(SpanData::getName).toList());
    assertEquals(List.of(StatusCode.UNSET, StatusCode.ERROR),
        spans.stream().map(span -> span.getStatus().getStatusCode()).toList());
    assertEquals(IllegalStateException.class.getName(),
        spans.getLast().getAttributes().get(ERROR_TYPE));
    for (int position = 0; position < spans.size(); position++) {
      assertTrue(contexts.get(position).orElseThrow()
          .contains(spans.get(position).getSpanId()));
    }
  }

  @Test
  void tracesEachRunOfTheReconciler() throws IOException {
    when(reconcile.execute()).thenReturn(Uni.createFrom()
        .item(new ReconcileCapacityWaits.Report(0, 0, 0, 0, 0, 0)));
    when(reconcileOccurrences.execute()).thenReturn(Uni.createFrom().item(
        new ReconcileWaitingOccurrences.Report(0, List.of(), 0, 0)));

    SpanData span = only(spansOf(
        new ReconcilerHandler(JSON, reconcile, reconcileOccurrences), "{}"));

    assertRun("process reconciler", StatusCode.UNSET, span);
  }

  @Test
  void marksTheRunOfTheReconcilerThatStopped() throws IOException {
    when(reconcile.execute()).thenReturn(
        Uni.createFrom().failure(new IllegalStateException("tabela fora")));

    SpanData span = only(spansOf(
        new ReconcilerHandler(JSON, reconcile, reconcileOccurrences), "{}"));

    assertRun("process reconciler", StatusCode.ERROR, span);
    assertEquals(IllegalStateException.class.getName(),
        span.getAttributes().get(ERROR_TYPE));
  }

  @Test
  void tracesEachRunOfTheScheduleSweep() throws IOException {
    when(sweep.execute(anyInt())).thenReturn(Uni.createFrom()
        .item(new RunScheduledAutomations.Report(List.of())));

    SpanData span = only(spansOf(new ScheduleSweepHandler(JSON, sweep),
        "{}"));

    assertRun("process schedule-sweep", StatusCode.UNSET, span);
  }

  @Test
  void marksTheRunOfTheScheduleSweepThatStopped() throws IOException {
    when(sweep.execute(anyInt())).thenReturn(
        Uni.createFrom().failure(new IllegalStateException("tabela fora")));

    SpanData span = only(spansOf(new ScheduleSweepHandler(JSON, sweep),
        "{}"));

    assertRun("process schedule-sweep", StatusCode.ERROR, span);
    assertEquals(IllegalStateException.class.getName(),
        span.getAttributes().get(ERROR_TYPE));
  }

  private static SpanData only(List<SpanData> spans) {
    assertEquals(1, spans.size());
    return spans.getFirst();
  }

  private static void assertRun(String name, StatusCode status,
      SpanData span) {
    assertEquals(name, span.getName());
    assertEquals(SpanKind.CONSUMER, span.getKind());
    assertEquals(status, span.getStatus().getStatusCode());
    assertFalse(span.getParentSpanContext().isValid());
    assertEquals(List.of(), span.getLinks());
  }
}
