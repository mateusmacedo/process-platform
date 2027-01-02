package dev.processplatform.assistance.consumer.adapters.in.tool;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.assistance.core.application.service.DeliverPart;
import dev.processplatform.assistance.core.application.service.ListDataBefore;
import dev.processplatform.assistance.core.application.service.ReadForm;
import dev.processplatform.assistance.core.application.service.ReadStepDetail;
import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.model.PartTool;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionStage;
import dev.processplatform.assistance.core.domain.port.out.SuggestionProgress;
import dev.processplatform.assistance.core.domain.port.out.SuggestionTools;
import dev.processplatform.inference.domain.model.OutputShape;
import dev.processplatform.inference.domain.model.ToolDefinition;
import dev.processplatform.inference.domain.model.ToolKind;
import dev.processplatform.inference.domain.model.ToolResult;
import dev.processplatform.inference.domain.port.out.InferenceTool;
import dev.processplatform.outbox.MetricLines;
import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.context.Context;
import io.smallrye.mutiny.Uni;

/**
 * As ferramentas de uma sugestão: as leituras do desenho e a entrega de partes
 * da intenção, cada chamada com o span dela.
 */
public final class ObservedSuggestionTools implements SuggestionTools {

  private static final String NODE_ID = "nodeId";
  private static final String FIELD_ID = "fieldId";
  private static final String FIRST_PART = "SuggestionFirstPartMillis";
  private static final String PARTS_REJECTED = "PartsRejected";
  private static final String PARTS_BY_TOOL = "PartsByTool";

  private final AnswerLimits limits;
  private final Clock clock;
  private final MetricLines metrics;
  private final Context parent;
  private final Instant startedAt;
  private final ExpressionEngine dialect;
  private final AtomicBoolean delivered = new AtomicBoolean();

  public ObservedSuggestionTools(AnswerLimits limits, Clock clock,
      MetricLines metrics, Context parent) {
    this(limits, clock, metrics, parent, null);
  }

  public ObservedSuggestionTools(AnswerLimits limits, Clock clock,
      MetricLines metrics, Context parent, ExpressionEngine dialect) {
    this.dialect = dialect;
    this.limits = limits;
    this.clock = clock;
    this.metrics = metrics;
    this.parent = parent;
    this.startedAt = clock.instant();
  }

  @Override
  public List<InferenceTool> of(Suggestion attempted,
      SuggestionProgress progress) {
    List<InferenceTool> offered = new ArrayList<>(
        readingsOf(attempted, progress));
    for (PartTool part : PartTool.offeredTo(attempted.intent())) {
      offered.add(tool(part.definition(),
          arguments -> deliver(attempted, progress, part, arguments)));
    }
    return offered;
  }

  private List<InferenceTool> readingsOf(Suggestion attempted,
      SuggestionProgress progress) {
    return switch (attempted.intent()) {
      case DESCRIBE_PROCESS, CHANGE_PROCESS -> attempted.base().hasProcess()
          ? List.of(readStep(attempted, progress, "read_step"),
              listDataBefore(attempted, progress))
          : List.of();
      case EDIT_BRANCH ->
        List.of(readStep(attempted, progress, "read_decision"),
            listDataBefore(attempted, progress));
      case EDIT_FIELD -> List.of(readForm(attempted, progress),
          readField(attempted, progress));
      case EDIT_DEADLINE, FILL_FIELD -> List.of();
    };
  }

  private InferenceTool readStep(Suggestion attempted,
      SuggestionProgress progress, String name) {
    return reading(attempted, progress, name, "Lê um bloco do desenho",
        List.of(NODE_ID),
        arguments -> new ReadStepDetail(limits).execute(attempted,
            (String) arguments.get(NODE_ID)));
  }

  private InferenceTool listDataBefore(Suggestion attempted,
      SuggestionProgress progress) {
    return reading(attempted, progress, "list_data_before",
        "Lista os dados que os blocos anteriores deixam", List.of(NODE_ID),
        arguments -> new ListDataBefore(limits).execute(attempted,
            (String) arguments.get(NODE_ID)));
  }

  private InferenceTool readForm(Suggestion attempted,
      SuggestionProgress progress) {
    return reading(attempted, progress, "read_form",
        "Lê o formulário de um bloco",
        List.of(NODE_ID), arguments -> new ReadForm(limits).execute(attempted,
            (String) arguments.get(NODE_ID), ""));
  }

  private InferenceTool readField(Suggestion attempted,
      SuggestionProgress progress) {
    return reading(attempted, progress, "read_field",
        "Lê um campo do formulário de um bloco",
        List.of(NODE_ID, FIELD_ID),
        arguments -> new ReadForm(limits).execute(attempted,
            (String) arguments.get(NODE_ID),
            (String) arguments.get(FIELD_ID)));
  }

  private InferenceTool reading(Suggestion attempted,
      SuggestionProgress progress, String name, String description,
      List<String> identifiers,
      Function<Map<String, Object>, ToolResult> answer) {
    Map<String, OutputShape> fields = new LinkedHashMap<>();
    for (String identifier : identifiers) {
      fields.put(identifier,
          new OutputShape.Text("O identificador no desenho"));
    }
    ToolDefinition definition = new ToolDefinition(name, description,
        ToolKind.READ, new OutputShape.ObjectOf(description, fields));
    return tool(definition,
        arguments -> progress
            .enter(attempted, SuggestionStage.CONSULTING, name)
            .map(entered -> answer.apply(arguments)));
  }

  private Uni<ToolResult> deliver(Suggestion attempted,
      SuggestionProgress progress, PartTool part,
      Map<String, Object> arguments) {
    return new DeliverPart(progress, limits, clock, dialect)
        .execute(new DeliverPart.Command(attempted, part.partOf(arguments)))
        .invoke(result -> measure(part.definition().name(), result));
  }

  private void measure(String tool, ToolResult result) {
    metrics.count(PARTS_BY_TOOL, 1, Map.of("Tool", tool, "Result",
        result.refused() ? "refused" : "accepted"));
    if (result.refused()) {
      metrics.count(PARTS_REJECTED, 1,
          Map.of("Reason", String.valueOf(result.value().get("code"))));
    } else if (delivered.compareAndSet(false, true)) {
      metrics.milliseconds(FIRST_PART,
          Duration.between(startedAt, clock.instant()), Map.of());
    }
  }

  private InferenceTool tool(ToolDefinition definition,
      Function<Map<String, Object>, Uni<ToolResult>> answer) {
    return new InferenceTool() {
      @Override
      public ToolDefinition definition() {
        return definition;
      }

      @Override
      public Uni<ToolResult> call(Map<String, Object> arguments) {
        return Uni.createFrom().deferred(() -> {
          Span span = GlobalOpenTelemetry
              .getTracer("dev.processplatform.assistance")
              .spanBuilder("assistance tool " + definition.name())
              .setParent(parent).startSpan();
          return answer.apply(arguments).onTermination()
              .invoke(span::end);
        });
      }
    };
  }
}
