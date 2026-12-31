package dev.processplatform.assistance.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.application.service.FakeGrants;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.Purchase;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;

/** O span de cada pedido lido da fila (ADR 0055). */
@QuarkusTest
@TestProfile(SuggestionsTracingTest.TracedSuggestions.class)
class SuggestionsTracingTest {

  private static final String TYPE = "assistance.suggestion-requested.v1";
  private static final String SPAN = "process " + TYPE;
  private static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";
  private static final String MARK = "marca-do-texto-da-pessoa";

  @Inject
  ConsumerWorld world;

  @Inject
  StubPermissions permissions;

  @Inject
  StubInference inference;

  @Inject
  RecordedSpans recorded;

  private Suggestion pending;

  @BeforeEach
  void startWithOnePendingSuggestion() {
    world.clear();
    permissions.clear();
    inference.clear();
    world.data().seed(AssistanceSettings.untouched(Scenario.WORKSPACE).change(
        true, InferenceProvider.ANTHROPIC, 0, FakeGrants.ANA,
        Instant.now().minus(Duration.ofDays(1))));
    Suggestion.Origin origin = new Suggestion.Origin(
        SuggestionId.of(Scenario.WORKSPACE, FakeGrants.ANA,
            new IdempotencyKey("key-trace")),
        Scenario.WORKSPACE, FakeGrants.ANA, "hash-1");
    pending = Suggestion.requested(origin, Scenario.branchRequest(MARK),
        Purchase.graph(), Scenario.LIMITS, Instant.now());
    world.seed(pending);
  }

  @Test
  void linksTheAnswerToTheRequestWithoutTheTextOfThePerson() {
    SpanData span = spanOfTheDelivery(List.of());

    assertEquals(StatusCode.UNSET, span.getStatus().getStatusCode());
    assertEquals(TRACE_ID,
        span.getLinks().getFirst().getSpanContext().getTraceId());
    assertFalse(recorded.asProduced(span).toString().contains(MARK));
  }

  @Test
  void marksTheSuggestionThatCouldNotBeAnsweredWithoutTheCause() {
    world.breakWith(new IllegalStateException(MARK));

    SpanData span = spanOfTheDelivery(List.of("m-1"));

    assertEquals(StatusCode.ERROR, span.getStatus().getStatusCode());
    assertFalse(recorded.asProduced(span).toString().contains(MARK));
  }

  private SpanData spanOfTheDelivery(List<String> failures) {
    int before = recorded.all().size();
    String body = "{\"type\":\"" + TYPE + "\",\"workspaceId\":\"w-1\","
        + "\"suggestionId\":\"" + pending.id().value()
        + "\",\"traceparent\":\"00-" + TRACE_ID
        + "-00f067aa0ba902b7-01\"}";

    assertEquals(failures, SqsEvents.failuresOf(body));

    List<SpanData> spans = recorded.all()
        .subList(before, recorded.all().size()).stream()
        .filter(span -> span.getName().equals(SPAN)).toList();
    assertEquals(1, spans.size());
    return spans.getFirst();
  }

  public static final class TracedSuggestions
      extends
        QueueProfile.Suggestions {

    @Override
    public Map<String, String> getConfigOverrides() {
      Map<String, String> config = new HashMap<>(super.getConfigOverrides());
      config.put("OTEL_EXPORTER_OTLP_ENDPOINT", "http://localhost:1");
      config.put("quarkus.otel.bsp.schedule.delay", "100ms");
      return config;
    }
  }
}
