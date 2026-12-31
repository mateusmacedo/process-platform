package dev.processplatform.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.core.domain.model.GraphValidator;
import dev.processplatform.process.core.domain.model.ValidationIssue;
import dev.processplatform.process.graph.domain.model.Branch;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * O que a assistência escreve é aceito pela validação daqui: a condição não
 * acrescenta nenhum problema ao desenho que ela já tinha sem ela.
 */
class ConditionWritingValidationTest {

  private final ExpressionEngine engine = new CelExpressionEngine();
  private final GraphValidator validator = new GraphValidator(engine);

  @ParameterizedTest
  @MethodSource("writing")
  void acceptsWhatTheAssistanceWrites(JsonNode given) {
    String expression = given.get("expression").asText();
    String target = given.get("target").asText();
    if ("subfield".equals(target)) {
      assertInstanceOf(ExpressionEngine.Checked.class,
          engine.checkFormRule(expression));
      return;
    }
    boolean branch = "branch".equals(target);

    List<ValidationIssue> added = new ArrayList<>(
        validator.validate(design(given, branch, expression)));
    added.removeAll(validator.validate(design(given, branch, null)));

    assertEquals(List.of(), added);
  }

  private static Graph design(JsonNode given, boolean branch,
      String expression) {
    String dataKey = given.get("dataKey").asText();
    String step = branch ? given.get("stepKey").asText() : "pedido";
    String type = given.get("fieldType").asText();
    List<String> options = "choice".equals(type)
        ? List.of(given.get("value").asText())
        : null;
    List<StepField> fields = new ArrayList<>();
    fields.add(new StepField("campo-dado", "Dado", type, false, options,
        dataKey, null, null, null, null, null));
    fields.add(new StepField("campo-nota", "Nota", "text", false, null,
        "nota_da_regra", null, null, branch ? null : expression, null, null));
    Node request = Node.of(step, NodeKind.HUMAN_TASK, step)
        .with(NodeField.FIELDS, fields);
    Node decision = Node.of("decisao-da-regra", NodeKind.DECISION, "Decisão")
        .with(NodeField.BRANCHES,
            List.of(
                new Branch("alto", "Alto", branch ? expression : null, null),
                new Branch("normal", "Normal", null, null)))
        .with(NodeField.DEFAULT_BRANCH_ID, "normal");
    List<Edge> links = List.of(link("inicio", "out", step),
        link(step, "out", "decisao-da-regra"),
        link("decisao-da-regra", "alto", "fim"),
        link("decisao-da-regra", "normal", "fim"));
    return Graph.of(List.of(Node.of("inicio", NodeKind.START, "Início"),
        request, decision, Node.of("fim", NodeKind.END, "Fim")), links);
  }

  private static Edge link(String source, String port, String target) {
    return Edge.of(source + "-" + port + "-" + target, source, port, target);
  }

  private static Stream<Named<JsonNode>> writing() {
    try (InputStream content = ConditionWritingValidationTest.class
        .getResourceAsStream(
            "/conformance/condition-writing-cases.json")) {
      List<Named<JsonNode>> cases = new ArrayList<>();
      new ObjectMapper().readTree(content).get("writing").forEach(
          item -> cases.add(Named.of(item.get("name").asText(), item)));
      return cases.stream();
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }
}
