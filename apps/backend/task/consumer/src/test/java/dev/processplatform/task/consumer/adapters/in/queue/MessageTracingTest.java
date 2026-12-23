package dev.processplatform.task.consumer.adapters.in.queue;

import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.JSON;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.batch;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.dispatched;
import static dev.processplatform.task.consumer.adapters.in.queue.InboxEvents.event;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.task.core.application.service.ApplyDecisionRejection;
import dev.processplatform.task.core.application.service.BlockRunTasks;
import dev.processplatform.task.core.application.service.CloseRunTasks;
import dev.processplatform.task.core.application.service.CompleteDelegatedTask;
import dev.processplatform.task.core.application.service.InMemoryTasks;
import dev.processplatform.task.core.application.service.OpenTask;
import dev.processplatform.task.core.application.service.ReleaseRunTasks;
import dev.processplatform.task.core.application.service.SupersedeMigratedTasks;
import dev.processplatform.task.core.application.service.WithdrawTask;
import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** O span de cada mensagem da fila do {@code task} (ADR 0055). */
@QuarkusTest
@TestProfile(MessageTracingTest.TracedProfile.class)
class MessageTracingTest {

  private static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";
  private static final String ORIGIN = "00-" + TRACE_ID
      + "-00f067aa0ba902b7-01";
  private static final String DISPATCHED = "task.dispatched.v1";

  @Inject
  RecordedSpans recorded;

  private final InMemoryTasks tasks = new InMemoryTasks();
  private final Clock clock = Clock.systemUTC();
  private final CommandsHandler handler = new CommandsHandler(JSON,
      new InboxMessages(new OpenTask(tasks, clock),
          new BlockRunTasks(tasks, clock), new ReleaseRunTasks(tasks, clock),
          new ApplyDecisionRejection(tasks, clock),
          new RunEndings(new CloseRunTasks(tasks, clock),
              new SupersedeMigratedTasks(tasks, clock)),
          new CompleteDelegatedTask(tasks, clock, new CelExpressionEngine()),
          new WithdrawTask(tasks, clock)));

  @Test
  void marksOnlyTheMessageThatFailedAndLinksEachToItsOrigin()
      throws IOException {
    int before = recorded.all().size();
    String dispatch = traced("evt-1", "token-1", ORIGIN);

    JsonNode response = handle(batch(dispatch, "não é JSON", dispatch,
        traced("evt-2", "token-2", "lixo")));

    assertEquals(List.of("m-2"), response.path("batchItemFailures")
        .findValuesAsText("itemIdentifier"));
    List<SpanData> spans = recorded.all().subList(before,
        recorded.all().size());
    assertEquals(List.of("process " + DISPATCHED, "process unknown",
        "process " + DISPATCHED, "process " + DISPATCHED),
        spans.stream().map(SpanData::getName).toList());
    assertEquals(List.of(StatusCode.UNSET, StatusCode.ERROR,
        StatusCode.UNSET, StatusCode.UNSET),
        spans.stream().map(span -> span.getStatus().getStatusCode()).toList());
    assertEquals(List.of(1, 0, 1, 0),
        spans.stream().map(span -> span.getLinks().size()).toList());
    assertEquals(TRACE_ID,
        spans.get(0).getLinks().get(0).getSpanContext().getTraceId());
  }

  private static String traced(String eventId, String token,
      String traceparent) {
    ObjectNode event = event(DISPATCHED, eventId, 3, dispatched(token));
    ((ObjectNode) event.path("detail")).put("traceparent", traceparent);
    return event.toString();
  }

  private JsonNode handle(byte[] messages) throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    handler.handleRequest(new ByteArrayInputStream(messages), output, null);
    return JSON.readTree(output.toByteArray());
  }

  public static final class TracedProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
      return Map.of("OTEL_EXPORTER_OTLP_ENDPOINT", "http://localhost:1",
          "quarkus.otel.bsp.schedule.delay", "100ms");
    }
  }
}
