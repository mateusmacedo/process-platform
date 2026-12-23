package dev.processplatform.process.cel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.process.graph.domain.model.FormOutcome;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Roda os casos da regra que mostra um campo contra o {@code
 * CelExpressionEngine}, do valor que a tela guarda até o que a execução
 * mantém, cobra e recusa. O painel roda os mesmos casos em TypeScript.
 */
class FormVisibilityConformanceTest {

  private static final String CASES_FILE = "form-visibility-cases.json";

  static Stream<Arguments> cases() {
    List<Arguments> cases = new ArrayList<>();
    for (JsonNode node : ConformanceCases.read(CASES_FILE).get("cases")) {
      cases.add(Arguments.of(node.get("name").asText(),
          fieldsOf(node.get("fields")),
          ConformanceCases.valuesOf(node.get("values")),
          outcomeOf(node.get("result"))));
    }
    return cases.stream();
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("cases")
  void resolvesTheFormLikeTheSharedCases(String name, List<StepField> fields,
      Map<String, Object> values, FormOutcome expected) {
    ExpressionEngine unlimited = new CelExpressionEngine();
    ExpressionEngine limited = new CelExpressionEngine(1);

    assertEquals(expected, FormOutcome.of(fields, values, unlimited));
    assertEquals(expected, FormOutcome.of(fields, values, limited));
  }

  private static List<StepField> fieldsOf(JsonNode nodes) {
    List<StepField> fields = new ArrayList<>();
    for (JsonNode node : nodes) {
      List<String> options = node.has("options")
          ? ConformanceCases.textsOf(node.get("options"))
          : null;
      fields.add(new StepField(node.get("id").asText(),
          node.get("label").asText(), node.get("type").asText(),
          node.get("required").asBoolean(), options, textOf(node, "key"), null,
          textOf(node, "itemType"), textOf(node, "visibleWhen"),
          node.has("fields") ? fieldsOf(node.get("fields")) : null,
          rulesOf(node.get("file"))));
    }
    return fields;
  }

  private static FileRules rulesOf(JsonNode file) {
    return file == null
        ? null
        : new FileRules(ConformanceCases.textsOf(file.get("types")),
            file.get("maxBytes").asInt());
  }

  private static String textOf(JsonNode node, String name) {
    return node.has(name) ? node.get(name).asText() : null;
  }

  private static FormOutcome outcomeOf(JsonNode result) {
    return new FormOutcome(ConformanceCases.textsOf(result.get("visible")),
        ConformanceCases.valuesOf(result.get("values")),
        ConformanceCases.textsOf(result.get("missing")),
        ConformanceCases.textsOf(result.get("invalid")));
  }
}
