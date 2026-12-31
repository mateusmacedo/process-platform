package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** O mesmo arquivo que o Vitest do painel lê, para os dois escreverem igual. */
class ConditionWritingConformanceTest {

  @ParameterizedTest
  @MethodSource("writing")
  void writesTheSameExpressionAsThePanel(JsonNode given) {
    assertEquals(given.get("expression").asText(),
        ConditionWriting.write(referenceOf(given),
            given.get("fieldType").asText(), given.get("operator").asText(),
            given.get("value").asText()));
  }

  @ParameterizedTest
  @MethodSource("reading")
  void readsTheSameExpressionsAsThePanel(JsonNode given) {
    String expression = given.get("expression").asText();
    JsonNode expected = given.get("result");

    if ("branch".equals(given.get("target").asText())) {
      assertBranch(expected, expression);
    } else {
      assertField(expected, ConditionWriting.readFieldRule(expression));
    }
  }

  // WHY: a troca do símbolo é do painel; o servidor confere que o texto
  // trocado segue legível, com o mesmo dado e valor e o operador novo.
  @ParameterizedTest
  @MethodSource("operatorSwaps")
  void stillReadsTheSameDataAfterTheOperatorIsSwapped(JsonNode given) {
    var before = ConditionWriting
        .readCondition(given.get("expression").asText()).orElseThrow();
    var after = ConditionWriting
        .readCondition(given.get("expected").asText()).orElseThrow();

    assertEquals(given.get("operator").asText(), after.operator());
    assertEquals(before.stepKey(), after.stepKey());
    assertEquals(before.dataKey(), after.dataKey());
    assertEquals(before.value(), after.value());
  }

  private static void assertBranch(JsonNode expected, String expression) {
    var condition = ConditionWriting.readCondition(expression);
    var presence = ConditionWriting.readPresence(expression, "etapas");
    if (expected.isNull()) {
      assertEquals(Optional.empty(), condition);
      assertEquals(Optional.empty(), presence);
    } else if ("compare".equals(expected.get("kind").asText())) {
      var read = condition.orElseThrow();
      assertEquals(expected.get("stepKey").asText(), read.stepKey());
      assertEquals(expected.get("dataKey").asText(), read.dataKey());
      assertEquals(expected.get("operator").asText(), read.operator());
      assertEquals(valueOf(expected.get("value")), read.value());
    } else {
      var read = presence.orElseThrow();
      assertEquals(expected.get("stepKey").asText() + "."
          + expected.get("dataKey").asText(), read.path());
      assertEquals(expected.get("filled").asBoolean(), read.filled());
    }
  }

  private static void assertField(JsonNode expected,
      Optional<ConditionWriting.FieldRule> rule) {
    if (expected.isNull()) {
      assertEquals(Optional.empty(), rule);
      return;
    }
    String kind = expected.get("kind").asText();
    if ("compare".equals(kind)) {
      var read = (ConditionWriting.Comparison) rule.orElseThrow();
      assertEquals(expected.get("dataKey").asText(), read.name());
      assertEquals(expected.get("operator").asText(), read.operator());
      assertEquals(valueOf(expected.get("value")), read.value());
    } else {
      var read = (ConditionWriting.Presence) rule.orElseThrow();
      assertEquals(expected.get("dataKey").asText(), read.path());
      assertEquals(expected.get("filled").asBoolean(), read.filled());
    }
  }

  private static Object valueOf(JsonNode value) {
    if (value.isNumber()) {
      return value.doubleValue();
    }
    return value.isBoolean() ? value.booleanValue() : value.asText();
  }

  private static String referenceOf(JsonNode given) {
    String dataKey = given.get("dataKey").asText();
    return switch (given.get("target").asText()) {
      case "branch" ->
        "etapas." + given.get("stepKey").asText() + "." + dataKey;
      case "field" -> "formulario." + dataKey;
      default -> "linha." + dataKey;
    };
  }

  private static Stream<Named<JsonNode>> writing() {
    return cases("writing");
  }

  private static Stream<Named<JsonNode>> reading() {
    return cases("reading");
  }

  private static Stream<Named<JsonNode>> operatorSwaps() {
    return cases("operatorSwaps");
  }

  private static Stream<Named<JsonNode>> cases(String list) {
    try (InputStream content = ConditionWritingConformanceTest.class
        .getResourceAsStream(
            "/conformance/condition-writing-cases.json")) {
      List<Named<JsonNode>> cases = new ArrayList<>();
      new ObjectMapper().readTree(content).get(list).forEach(
          item -> cases.add(Named.of(item.get("name").asText(), item)));
      return cases.stream();
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }
}
