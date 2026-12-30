package dev.processplatform.assistance.consumer.adapters.in.tool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.consumer.adapters.in.queue.ConsumerWorld;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.inference.domain.model.LoopLimits;
import dev.processplatform.inference.domain.model.ToolResult;
import dev.processplatform.inference.domain.port.out.InferenceTool;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.tracing.fixtures.RecordedSpans;
import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.context.Context;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;

class ObservedSuggestionToolsTest {

  private static final String MARK = "marca-do-conteudo";

  private static final AnswerLimits LIMITS = new AnswerLimits(2,
      Duration.ofSeconds(45), Duration.ofMillis(1), 4_000,
      new LoopLimits(70, 8, 60, 3, Duration.ofSeconds(2)), 8_000, 60_000,
      Duration.ofMillis(5));

  private final Scenario scenario = new Scenario();
  private final ConsumerWorld world = new ConsumerWorld();
  private final List<String> measures = new ArrayList<>();
  private final Suggestion attempted = claimed();
  private final List<InferenceTool> tools = new ObservedSuggestionTools(
      LIMITS, scenario.clock,
      new MetricLines("assistance-consumer", scenario.clock, measures::add),
      Context.root()).of(attempted, world);

  @Test
  void offersTheReadingsAndThePartsOfTheIntent() {
    assertEquals(
        List.of("read_decision", "list_data_before", "declare_understanding",
            "set_branch_comparison", "ask_question", "explain",
            "revise_understanding", "revise_operation", "revise_question",
            "revise_explanation"),
        tools.stream().map(tool -> tool.definition().name()).toList());
  }

  @Test
  void measuresTheTimeToTheFirstPartOnlyOnce() {
    scenario.clock.advance(Duration.ofSeconds(2));

    ToolResult understood = declare("");
    ToolResult asked = call("ask_question",
        Map.of("question", "Qual valor?", "options", List.of(), "nodeId", ""));

    assertFalse(understood.refused());
    assertFalse(asked.refused());

    List<String> first = measuresOf("SuggestionFirstPartMillis");
    assertEquals(1, first.size());
    assertTrue(first.get(0).contains("\"SuggestionFirstPartMillis\":2000"));
  }

  @Test
  void countsARefusedPartWithItsReasonAndNotAsTheFirstOne() {
    ToolResult result = declare("um trecho que ninguém escreveu");

    assertTrue(result.refused());
    assertEquals(1, measuresOf("PartsRejected").size());
    assertTrue(measuresOf("PartsRejected").get(0)
        .contains("\"Reason\":\"unknown_source\""));
    assertEquals(List.of(), measuresOf("SuggestionFirstPartMillis"));
  }

  @Test
  void announcesWhichReadingIsBeingConsulted() {
    call("read_decision", Map.of("nodeId", "nenhum"));

    assertEquals(List.of("consulting:read_decision"), world.stages());
  }

  @Test
  void tracesEachCallByTheToolNameAndNothingOfWhatItCarried() {
    RecordedSpans recorded = new RecordedSpans();
    GlobalOpenTelemetry.resetForTest();
    try (OpenTelemetrySdk telemetry = OpenTelemetrySdk.builder()
        .setTracerProvider(
            SdkTracerProvider.builder().addSpanProcessor(recorded).build())
        .buildAndRegisterGlobal()) {
      call("declare_understanding",
          Map.of("understanding", MARK, "sourceExcerpt", ""));
      call("read_decision", Map.of("nodeId", MARK));

      List<SpanData> spans = recorded.asProduced();
      assertEquals(
          List.of("assistance tool declare_understanding",
              "assistance tool read_decision"),
          spans.stream().map(SpanData::getName).toList());
      for (SpanData span : spans) {
        assertTrue(span.getAttributes().isEmpty(), span.toString());
        assertEquals(List.of(), span.getEvents());
        assertFalse(span.toString().contains(MARK), span.toString());
      }
    } finally {
      GlobalOpenTelemetry.resetForTest();
    }
  }

  private ToolResult declare(String excerpt) {
    return call("declare_understanding",
        Map.of("understanding", "Compra", "sourceExcerpt", excerpt));
  }

  private ToolResult call(String name, Map<String, Object> arguments) {
    return tools.stream()
        .filter(tool -> tool.definition().name().equals(name)).findFirst()
        .orElseThrow().call(arguments).await().atMost(Duration.ofSeconds(5));
  }

  private List<String> measuresOf(String metric) {
    return measures.stream().filter(line -> line.contains(metric)).toList();
  }

  private Suggestion claimed() {
    Suggestion claimed = scenario.pending()
        .attempted(Scenario.NOW.plusSeconds(55));
    world.seed(claimed);
    return claimed;
  }
}
