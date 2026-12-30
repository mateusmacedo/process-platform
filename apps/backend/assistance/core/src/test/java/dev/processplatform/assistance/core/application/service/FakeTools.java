package dev.processplatform.assistance.core.application.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.SuggestionStage;
import dev.processplatform.assistance.core.domain.port.out.SuggestionProgress;
import dev.processplatform.assistance.core.domain.port.out.SuggestionTools;
import dev.processplatform.inference.domain.model.OutputShape;
import dev.processplatform.inference.domain.model.ToolDefinition;
import dev.processplatform.inference.domain.model.ToolKind;
import dev.processplatform.inference.domain.model.ToolResult;
import dev.processplatform.inference.domain.port.out.InferenceTool;
import io.smallrye.mutiny.Uni;

/**
 * Uma ferramenta de leitura e uma de parte sobre os casos de uso de verdade; o
 * argumento é só a chave da parte pronta ou o bloco a ler.
 */
final class FakeTools implements SuggestionTools {

  static final String READ = "read_step";
  static final String PART = "deliver_part";

  private final AnswerLimits limits;
  private final java.time.Clock clock;
  private final Map<String, SuggestionPart> catalog = new HashMap<>();

  FakeTools(AnswerLimits limits, java.time.Clock clock) {
    this.limits = limits;
    this.clock = clock;
  }

  FakeTools holding(String item, SuggestionPart part) {
    catalog.put(item, part);
    return this;
  }

  @Override
  public List<InferenceTool> of(Suggestion attempted,
      SuggestionProgress progress) {
    return List.of(
        tool(READ, ToolKind.READ,
            item -> progress
                .enter(attempted, SuggestionStage.CONSULTING, READ)
                .map(entered -> new ReadStepDetail(limits).execute(attempted,
                    item))),
        tool(PART, ToolKind.PART,
            item -> new DeliverPart(progress, limits, clock).execute(
                new DeliverPart.Command(attempted, catalog.get(item)))));
  }

  private static InferenceTool tool(String name, ToolKind kind,
      Function<String, Uni<ToolResult>> answer) {
    ToolDefinition definition = new ToolDefinition(name, "ferramenta", kind,
        new OutputShape.ObjectOf("argumentos",
            Map.of("id", new OutputShape.Text("o item"))));
    return new InferenceTool() {
      @Override
      public ToolDefinition definition() {
        return definition;
      }

      @Override
      public Uni<ToolResult> call(Map<String, Object> arguments) {
        return answer.apply((String) arguments.get("id"));
      }
    };
  }
}
