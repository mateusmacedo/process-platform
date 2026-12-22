package dev.processplatform.process.cel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Broken;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Check;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Checked;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluation;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.NotEvaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * Roda os casos de conformidade do dialeto contra o {@code
 * CelExpressionEngine}; o painel não avalia CEL. O arquivo vem de {@code
 * packages/contracts}, copiado para o classpath de teste pelo {@code
 * build.gradle}. Uma lista do arquivo vira {@link List}.
 */
class CelExpressionEngineConformanceTest {

  private static final String CASES_FILE = "/conformance/expression-cases.json";
  private static final JsonNode CASES = readCases();
  private static final Scope SCOPE = scopeOf(CASES.get("scope"));

  private final ExpressionEngine engine = new CelExpressionEngine();

  static Stream<Arguments> evaluateCases() {
    return casesOf("evaluate");
  }

  static Stream<Arguments> checkCases() {
    return casesOf("check");
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("evaluateCases")
  void evaluatesLikeTheSharedCases(String name, String expression,
      JsonNode expected) {
    Evaluation evaluation = engine.evaluate(expression, SCOPE);

    if (expected.get("ok").asBoolean()) {
      Evaluated evaluated = assertInstanceOf(Evaluated.class, evaluation);
      assertValue(expected.get("value"), evaluated.value());
    } else {
      NotEvaluated notEvaluated = assertInstanceOf(NotEvaluated.class,
          evaluation);
      if (expected.has("message")) {
        assertEquals(expected.get("message").asText(),
            notEvaluated.message());
      }
    }
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("checkCases")
  void checksLikeTheSharedCases(String name, String expression,
      JsonNode expected) {
    Check check = engine.check(expression);

    if (expected.get("ok").asBoolean()) {
      Checked checked = assertInstanceOf(Checked.class, check);
      assertEquals(referencesOf(expected.get("references")),
          checked.references());
    } else {
      assertInstanceOf(Broken.class, check);
    }
  }

  private static void assertValue(JsonNode expected, Object actual) {
    if (expected.isArray()) {
      List<?> items = assertInstanceOf(List.class, actual);
      assertEquals(expected.size(), items.size());
      for (int index = 0; index < items.size(); index++) {
        assertValue(expected.get(index), items.get(index));
      }
    } else if (expected.isNumber()) {
      Double number = assertInstanceOf(Double.class, actual);
      assertEquals(expected.doubleValue(), number, 0.0);
    } else if (expected.isBoolean()) {
      assertEquals(expected.booleanValue(), actual);
    } else {
      assertEquals(expected.textValue(), actual);
    }
  }

  private static Stream<Arguments> casesOf(String group) {
    List<Arguments> cases = new ArrayList<>();
    for (JsonNode node : CASES.get(group)) {
      cases.add(Arguments.of(node.get("name").asText(),
          node.get("expression").asText(), node.get("result")));
    }
    return cases.stream();
  }

  private static List<List<String>> referencesOf(JsonNode references) {
    List<List<String>> paths = new ArrayList<>();
    for (JsonNode reference : references) {
      List<String> path = new ArrayList<>();
      reference.forEach(name -> path.add(name.asText()));
      paths.add(path);
    }
    return paths;
  }

  private static Scope scopeOf(JsonNode scope) {
    Map<String, Map<String, Object>> steps = new HashMap<>();
    scope.get(ExpressionEngine.STEPS_ROOT).properties()
        .forEach(step -> steps.put(step.getKey(), valuesOf(step.getValue())));
    return new Scope(steps, valuesOf(scope.get(ExpressionEngine.INPUT_ROOT)));
  }

  private static Map<String, Object> valuesOf(JsonNode values) {
    Map<String, Object> data = new HashMap<>();
    values.properties()
        .forEach(field -> data.put(field.getKey(), valueOf(field.getValue())));
    return data;
  }

  private static Object valueOf(JsonNode value) {
    if (value.isArray()) {
      List<Object> items = new ArrayList<>();
      value.forEach(item -> items.add(valueOf(item)));
      return items;
    }
    if (value.isNumber()) {
      return value.doubleValue();
    }
    if (value.isBoolean()) {
      return value.booleanValue();
    }
    return value.textValue();
  }

  private static JsonNode readCases() {
    try (InputStream file = CelExpressionEngineConformanceTest.class
        .getResourceAsStream(CASES_FILE)) {
      return new ObjectMapper().readTree(file);
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }
}
