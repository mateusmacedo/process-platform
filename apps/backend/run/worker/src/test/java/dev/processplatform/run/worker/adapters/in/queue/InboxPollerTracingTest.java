package dev.processplatform.run.worker.adapters.in.queue;

import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.MAPPER;
import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.START;
import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.envelope;
import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.event;
import static dev.processplatform.run.worker.adapters.in.queue.InboxSamples.message;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.outbox.MetricLines;
import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.LinkData;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import io.smallrye.mutiny.Uni;

/** O span de consumo de cada mensagem da run-inbox (ADR 0055). */
class InboxPollerTracingTest {

  private static final String ORIGIN_TRACE = "0af7651916cd43dd8448eb211c80319c";
  private static final String ORIGIN = "00-" + ORIGIN_TRACE
      + "-b7ad6b7169203331-01";
  private static final String REFUSED = "evt-refused";
  private static final String COMMAND = "run.signal-requested.v1";

  private final FakeSqs sqs = new FakeSqs();
  private final List<String> delivering = new CopyOnWriteArrayList<>();
  private final RecordedSpans recorded = new RecordedSpans();
  private OpenTelemetrySdk telemetry;
  private InboxPoller poller;

  /** A rota que guarda o trace em andamento e recusa um dos eventos. */
  private InboxRoute routeOf(String type) {
    return new InboxRoute() {

      @Override
      public String type() {
        return type;
      }

      @Override
      public Uni<String> deliver(InboxMessage message) {
        delivering.add(Span.current().getSpanContext().getTraceId());
        if (message.eventId().equals(REFUSED)) {
          return Uni.createFrom()
              .failure(new IllegalStateException("recusado"));
        }
        return Uni.createFrom().item("delivered=true");
      }
    };
  }

  @BeforeEach
  void startRecording() {
    GlobalOpenTelemetry.resetForTest();
    telemetry = OpenTelemetrySdk.builder().setTracerProvider(
        SdkTracerProvider.builder().addSpanProcessor(recorded).build())
        .buildAndRegisterGlobal();
    poller = new InboxPoller(sqs, new InboxRoutes(List.of(
        routeOf(START), routeOf(COMMAND), routeOf("run.unlisted.v1"))),
        InboxSamples.reading(), MAPPER,
        new MetricLines("run-worker", Clock.systemUTC(), line -> {
        }), Clock.systemUTC());
  }

  @AfterEach
  void stop() {
    poller.stop(new ShutdownEvent());
    telemetry.close();
    GlobalOpenTelemetry.resetForTest();
  }

  private List<SpanData> consumed(int batches) throws InterruptedException {
    poller.start(new StartupEvent());
    sqs.awaitReceives(batches + 1);
    return recorded.all();
  }

  private static String traced(String eventId) {
    ObjectNode detail = envelope(START, eventId, "person-1");
    detail.put("traceparent", ORIGIN);
    return event(START, detail);
  }

  @Test
  void deliversInsideItsOwnSpanLinkedToTheOrigin() throws Exception {
    sqs.willReceive(message("r-1", traced("evt-1")));

    SpanData span = consumed(1).get(0);

    assertEquals("process " + START, span.getName());
    assertEquals(SpanKind.CONSUMER, span.getKind());
    assertFalse(span.getParentSpanContext().isValid());
    assertNotEquals(ORIGIN_TRACE, span.getTraceId());
    LinkData link = span.getLinks().get(0);
    assertEquals(ORIGIN_TRACE, link.getSpanContext().getTraceId());
    assertEquals(List.of(span.getTraceId()), delivering);
  }

  @Test
  void namesTheInternalCommandsOfTheServiceAndNoOtherType() throws Exception {
    sqs.willReceive(message("r-1", event(COMMAND, "evt-1")));
    sqs.willReceive(message("r-2", event("run.unlisted.v1", "evt-2")));

    assertEquals(List.of("process " + COMMAND, "process unknown"),
        consumed(2).stream().map(SpanData::getName).toList());
  }

  @Test
  void marksTheFailureOnlyInTheSpanOfTheRefusedMessage() throws Exception {
    sqs.willReceive(message("r-1", traced(REFUSED)));
    sqs.willReceive(message("r-2", event(START, "evt-2")));

    List<SpanData> spans = consumed(2);

    assertEquals(StatusCode.ERROR, spans.get(0).getStatus().getStatusCode());
    assertEquals(StatusCode.UNSET, spans.get(1).getStatus().getStatusCode());
    assertEquals(List.of("r-2"), sqs.deleted);
  }

  @Test
  void startsAnUnlinkedTraceForTheMessageWithoutOne() throws Exception {
    sqs.willReceive(message("r-1", traced("evt-1")));
    sqs.willReceive(message("r-2", event(START, "evt-2")));

    List<SpanData> spans = consumed(2);

    assertEquals(List.of(), spans.get(1).getLinks());
    assertFalse(spans.get(1).getParentSpanContext().isValid());
    assertNotEquals(spans.get(0).getTraceId(), spans.get(1).getTraceId());
    assertFalse(Span.current().getSpanContext().isValid());
  }
}
