package dev.processplatform.assistance.consumer.adapters.out.inference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.assistance.consumer.adapters.in.queue.CapturedLines;
import dev.processplatform.assistance.core.application.service.FakeGrants;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.ToolCall;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.port.out.TurnInference;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.Context;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jboss.logmanager.Level;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class ObservedTurnInferenceTest {

  private static final String MARK = "marca-do-conteudo";
  private static final InferenceUsage USAGE = new InferenceUsage("claude-teste",
      1000, 200, 777, 300, 100);

  @Test
  void tracesTheBrokenTurnWithoutWhatItCarried() {
    RecordedSpans recorded = new RecordedSpans();
    List<String> measures = new ArrayList<>();
    GlobalOpenTelemetry.resetForTest();
    try (OpenTelemetrySdk telemetry = OpenTelemetrySdk.builder()
        .setTracerProvider(
            SdkTracerProvider.builder().addSpanProcessor(recorded).build())
        .buildAndRegisterGlobal()) {
      ObservedTurnInference observed = new ObservedTurnInference(broken(),
          new MetricLines("assistance-consumer", Clock.systemUTC(),
              measures::add),
          suggestion(), Context.root());

      var waiting = observed.turn(request()).collect().asList().await();
      Duration patience = Duration.ofSeconds(5);

      assertThrows(IllegalStateException.class,
          () -> waiting.atMost(patience));

      List<SpanData> spans = recorded.asProduced();
      assertEquals(List.of("assistance turn"),
          spans.stream().map(SpanData::getName).toList());
      assertEquals(List.of(), spans.get(0).getEvents());
      assertEquals(StatusCode.ERROR, spans.get(0).getStatus().getStatusCode());
      assertEquals("", spans.get(0).getStatus().getDescription());
      assertFalse(spans.get(0).toString().contains(MARK));
      List<String> held = named(measures, "SpendHeldAtMaximum");
      assertEquals(1, held.size(), measures.toString());
      assertTrue(held.get(0).contains("\"Provider\":\"anthropic\""),
          held.get(0));
      assertTrue(measures.stream().noneMatch(line -> line.contains(MARK)),
          measures.toString());
    } finally {
      GlobalOpenTelemetry.resetForTest();
    }
  }

  @Test
  void countsTheReservationHeldWhenTheTurnEndsWithoutItsEnd() {
    Seen seen = observe(Multi.createFrom().<InferenceEvent>empty());

    assertEquals(1, named(seen.measures, "SpendHeldAtMaximum").size());
  }

  @Test
  void countsNothingHeldWhenTheTurnSaysWhatItConsumed() {
    Seen seen = observe(ending(TurnStatus.COMPLETED, InferenceUsage.NONE));

    assertEquals(0, named(seen.measures, "SpendHeldAtMaximum").size());
  }

  @ParameterizedTest
  @EnumSource(TurnStatus.class)
  void countsTheTurnByProviderAndStatus(TurnStatus status) {
    Seen seen = observe(ending(status, InferenceUsage.NONE));

    List<String> turns = named(seen.measures, "ProviderTurns");
    assertEquals(1, turns.size(), seen.measures.toString());
    assertTrue(turns.get(0).contains("\"Provider\":\"anthropic\""));
    assertTrue(turns.get(0).contains("\"Status\":\"" + status.name() + "\""),
        turns.get(0));
    assertTrue(turns.get(0).contains("\"ProviderTurns\":1"), turns.get(0));
  }

  @Test
  void timesTheTurn() {
    Multi<InferenceEvent> slow = Uni.createFrom().voidItem().onItem().delayIt()
        .by(Duration.ofMillis(100)).onItem()
        .transformToMulti(ignored -> ending(TurnStatus.COMPLETED, USAGE));

    List<String> timed = named(observe(slow).measures, "ProviderTurnMillis");

    assertEquals(1, timed.size());
    assertTrue(timed.get(0).contains("\"Provider\":\"anthropic\""));
    Matcher millis = Pattern.compile("\"ProviderTurnMillis\":(\\d+)")
        .matcher(timed.get(0));
    assertTrue(millis.find(), timed.get(0));
    assertTrue(Long.parseLong(millis.group(1)) >= 90, timed.get(0));
  }

  @ParameterizedTest
  @CsvSource({"input,1000", "output,200", "cache_read,300",
      "cache_write,100"})
  void countsTheTokensByKind(String kind, long tokens) {
    Seen seen = observe(ending(TurnStatus.COMPLETED, USAGE));

    List<String> counted = named(seen.measures, "ProviderTokens").stream()
        .filter(line -> line.contains("\"Kind\":\"" + kind + "\"")).toList();

    assertEquals(1, counted.size(), seen.measures.toString());
    assertTrue(counted.get(0).contains("\"Provider\":\"anthropic\""));
    assertTrue(counted.get(0).contains("\"ProviderTokens\":" + tokens),
        counted.get(0));
  }

  @Test
  void countsWhatTheTurnCost() {
    List<String> cost = named(
        observe(ending(TurnStatus.COMPLETED, USAGE)).measures,
        "ProviderCostMicros");

    assertEquals(1, cost.size());
    assertTrue(cost.get(0).contains("\"Provider\":\"anthropic\""));
    assertTrue(cost.get(0).contains("\"ProviderCostMicros\":777"), cost.get(0));
  }

  @ParameterizedTest
  @EnumSource(names = "COMPLETED", mode = EnumSource.Mode.EXCLUDE)
  void warnsOnceAboutTheTurnThatDidNotComplete(TurnStatus status) {
    Seen seen = observe(ending(status, InferenceUsage.NONE));

    assertEquals(1, seen.warnings.size(), seen.logs.toString());
    String warning = seen.warnings.get(0);
    assertTrue(warning.contains("suggestionId=" + suggestion().value()),
        warning);
    assertTrue(warning.contains("provider=anthropic"), warning);
    assertTrue(warning.contains("status=" + status.name()), warning);
  }

  @Test
  void saysNothingAboutTheCompletedTurn() {
    assertEquals(List.of(),
        observe(ending(TurnStatus.COMPLETED, USAGE)).warnings);
  }

  // NOTE: o span já limpo; atributo fora de span-attributes.json some aqui.
  @Test
  void tracesWhatTheTurnConsumed() {
    SpanData span = observe(ending(TurnStatus.COMPLETED, USAGE)).cleaned;

    assertEquals("anthropic", attribute(span, "gen_ai.provider.name"));
    assertEquals("claude-teste", attribute(span, "gen_ai.response.model"));
    assertEquals("1000", attribute(span, "gen_ai.usage.input_tokens"));
    assertEquals("200", attribute(span, "gen_ai.usage.output_tokens"));
    assertEquals("COMPLETED", attribute(span, "turn.status"));
    assertEquals(StatusCode.UNSET, span.getStatus().getStatusCode());
  }

  @ParameterizedTest
  @EnumSource(names = {"UNAVAILABLE", "MISCONFIGURED"})
  void marksTheFailedTurnWithoutAMessage(TurnStatus status) {
    SpanData span = observe(ending(status, InferenceUsage.NONE)).cleaned;

    assertEquals(status.name(), attribute(span, "turn.status"));
    assertEquals(StatusCode.ERROR, span.getStatus().getStatusCode());
    assertEquals("", span.getStatus().getDescription());
  }

  @Test
  void keepsTheContentOutOfEverySignal() {
    Multi<InferenceEvent> answered = Multi.createFrom().items(
        new InferenceEvent.ToolRequested(
            new ToolCall("call-1", MARK, Map.of("text", MARK))),
        new InferenceEvent.TurnEnded(TurnStatus.REFUSED, USAGE,
            Duration.ZERO));

    Seen seen = observe(answered);

    assertTrue(seen.logs.stream().noneMatch(line -> line.contains(MARK)),
        seen.logs.toString());
    assertTrue(seen.measures.stream().noneMatch(line -> line.contains(MARK)),
        seen.measures.toString());
    assertFalse(seen.produced.toString().contains(MARK));
  }

  @Test
  void doesNotMarkAsBrokenTheTurnSomeoneCancelled() {
    SpanData span = observe(Multi.createFrom().nothing(),
        turn -> turn.subscribe().with(event -> {
        }).cancel()).cleaned;

    assertEquals("UNFINISHED", attribute(span, "turn.status"));
    assertEquals(StatusCode.UNSET, span.getStatus().getStatusCode());
  }

  private record Seen(List<String> measures, List<String> warnings,
      List<String> logs, SpanData cleaned, SpanData produced) {
  }

  private static Seen observe(Multi<InferenceEvent> answered) {
    return observe(answered, turn -> turn.collect().asList().await()
        .atMost(Duration.ofSeconds(5)));
  }

  private static Seen observe(Multi<InferenceEvent> answered,
      Consumer<Multi<InferenceEvent>> reader) {
    RecordedSpans recorded = new RecordedSpans();
    List<String> measures = new CopyOnWriteArrayList<>();
    GlobalOpenTelemetry.resetForTest();
    try (OpenTelemetrySdk telemetry = OpenTelemetrySdk.builder()
        .setTracerProvider(
            SdkTracerProvider.builder().addSpanProcessor(recorded).build())
        .buildAndRegisterGlobal();
        CapturedLines everyLine = CapturedLines.of("");
        CapturedLines ownLines = CapturedLines
            .of(ObservedTurnInference.class.getName())) {
      reader.accept(new ObservedTurnInference(scripted(answered),
          new MetricLines("assistance-consumer", Clock.systemUTC(),
              measures::add),
          suggestion(), Context.root()).turn(request()));
      return new Seen(measures, ownLines.atLevel(Level.WARN),
          everyLine.everything(), recorded.all().get(0),
          recorded.asProduced().get(0));
    } finally {
      GlobalOpenTelemetry.resetForTest();
    }
  }

  private static Multi<InferenceEvent> ending(TurnStatus status,
      InferenceUsage usage) {
    return Multi.createFrom()
        .item(new InferenceEvent.TurnEnded(status, usage, Duration.ZERO));
  }

  private static SuggestionId suggestion() {
    return SuggestionId.of(Scenario.WORKSPACE, FakeGrants.ANA,
        new IdempotencyKey("key-1"));
  }

  private static List<String> named(List<String> measures, String name) {
    return measures.stream().filter(line -> line.contains("\"" + name + "\":"))
        .toList();
  }

  private static String attribute(SpanData span, String key) {
    return span.getAttributes().asMap().entrySet().stream()
        .filter(entry -> entry.getKey().getKey().equals(key))
        .map(entry -> String.valueOf(entry.getValue())).findFirst()
        .orElse(null);
  }

  private static TurnInference scripted(Multi<InferenceEvent> answered) {
    return new TurnInference() {
      @Override
      public Multi<InferenceEvent> turn(TurnRequest request) {
        return answered;
      }

      @Override
      public long maxCostMicros(TurnRequest request) {
        return 0;
      }
    };
  }

  private static TurnRequest request() {
    return new TurnRequest(InferenceProvider.ANTHROPIC, "instruções",
        Map.of("text", MARK), List.of(), List.of(), 100,
        Duration.ofSeconds(1));
  }

  private static TurnInference broken() {
    return scripted(
        Multi.createFrom().failure(new IllegalStateException(MARK)));
  }
}
