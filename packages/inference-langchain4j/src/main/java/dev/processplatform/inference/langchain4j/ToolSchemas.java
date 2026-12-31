package dev.processplatform.inference.langchain4j;

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonArraySchema;
import dev.langchain4j.model.chat.request.json.JsonBooleanSchema;
import dev.langchain4j.model.chat.request.json.JsonEnumSchema;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchemaElement;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;
import dev.processplatform.inference.domain.model.OutputShape;
import dev.processplatform.inference.domain.model.ToolDefinition;
import dev.processplatform.inference.domain.model.ToolKind;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Traduz a lista de ferramentas e a forma da resposta para o esquema. */
final class ToolSchemas {

  static final int MAX_STRICT_TOOLS = 20;

  private ToolSchemas() {
  }

  /**
   * Na ordem recebida. Com {@code strictTools}, marca como estritas no máximo
   * {@link #MAX_STRICT_TOOLS}, as de entrega primeiro.
   */
  static List<ToolSpecification> specifications(List<ToolDefinition> tools,
      boolean strictTools) {
    Set<String> strict = strictTools ? strictNames(tools) : Set.of();
    return tools.stream()
        .map(tool -> specification(tool, strict.contains(tool.name())))
        .toList();
  }

  static JsonSchemaElement element(OutputShape shape) {
    return switch (shape) {
      case OutputShape.Text(String description) -> JsonStringSchema.builder()
          .description(description)
          .build();
      case OutputShape.Choice(String description, List<String> options) ->
        JsonEnumSchema.builder()
            .description(description)
            .enumValues(options)
            .build();
      case OutputShape.Flag(String description) -> JsonBooleanSchema.builder()
          .description(description)
          .build();
      case OutputShape.ListOf(String description, OutputShape items) ->
        JsonArraySchema.builder()
            .description(description)
            .items(element(items))
            .build();
      case OutputShape.ObjectOf object -> object(object);
    };
  }

  // WHY: o modo estrito dos fornecedores exige todos os campos obrigatórios e
  // nenhum a mais.
  private static JsonObjectSchema object(OutputShape.ObjectOf shape) {
    Map<String, JsonSchemaElement> properties = new LinkedHashMap<>();
    shape.properties()
        .forEach((name, property) -> properties.put(name, element(property)));
    return JsonObjectSchema.builder()
        .description(shape.description())
        .addProperties(properties)
        .required(List.copyOf(properties.keySet()))
        .additionalProperties(false)
        .build();
  }

  private static Set<String> strictNames(List<ToolDefinition> tools) {
    return tools.stream()
        .sorted(Comparator.comparing(tool -> tool.kind() == ToolKind.READ))
        .limit(MAX_STRICT_TOOLS)
        .map(ToolDefinition::name)
        .collect(Collectors.toSet());
  }

  // WHY: a marca vai sempre explícita, porque sem ela vale a do modelo, que
  // passaria do limite de ferramentas estritas.
  private static ToolSpecification specification(ToolDefinition tool,
      boolean strict) {
    return ToolSpecification.builder()
        .name(tool.name())
        .description(tool.description())
        .parameters(object(tool.input()))
        .strict(strict)
        .build();
  }
}
