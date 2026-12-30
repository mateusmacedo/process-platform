package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.StepField;

class FileFieldRulesTest {

  private static final FileRules PDF = new FileRules(List.of("pdf"),
      FileRules.MAX_BYTES);

  private static StepField file(FileRules rules) {
    return StepField.of("f", "Contrato", StepField.FILE_TYPE).withFile(rules);
  }

  private static Node with(NodeKind kind, StepField field) {
    return node("h", kind).with(NodeField.FIELDS, List.of(field));
  }

  private static List<ValidationIssue> of(NodeKind kind, StepField field) {
    return StepFieldRules.of(with(kind, field));
  }

  @Test
  void acceptsAFileInTheStepsThatAPersonResolves() {
    for (NodeKind kind : List.of(NodeKind.TASK, NodeKind.HUMAN_TASK,
        NodeKind.APPROVAL, NodeKind.FOR_EACH)) {
      assertEquals(List.of(), of(kind, file(PDF)));
    }
  }

  @Test
  void refusesAFileInTheStepWithoutAPerson() {
    for (NodeKind kind : List.of(NodeKind.AUTOMATED_TASK,
        NodeKind.SEND_MESSAGE)) {
      ValidationIssue found = issue(of(kind, file(PDF)),
          "file-without-person:f:h");

      assertEquals("h: o campo de arquivo \"Contrato\" só pode ficar numa "
          + "etapa que uma pessoa resolve.", found.message());
      assertEquals("fields", found.field());
    }
  }

  @Test
  void asksForAKnownTypeAndAValidSize() {
    List<ValidationIssue> without = of(NodeKind.TASK, file(null));
    List<ValidationIssue> unknown = of(NodeKind.TASK,
        file(new FileRules(List.of("pdf", "exe"), 1)));
    List<ValidationIssue> large = of(NodeKind.TASK,
        file(new FileRules(List.of(), FileRules.MAX_BYTES + 1)));

    assertEquals(List.of("invalid-file-types:f:h"), keys(without));
    assertEquals(List.of("invalid-file-types:f:h"), keys(unknown));
    assertEquals(List.of("invalid-file-types:f:h", "invalid-file-size:f:h"),
        keys(large));
    assertEquals("h: o campo de arquivo \"Contrato\" precisa de ao menos um "
        + "tipo de arquivo da lista.", without.get(0).message());
    assertEquals("h: o campo de arquivo \"Contrato\" aceita no máximo 500 KB "
        + "por arquivo.", large.get(1).message());
  }

  @Test
  void refusesAnInitialValueOnce() {
    StepField drawn = file(PDF).withInitial("valor +");
    DataRules rules = new DataRules(new FakeExpressions());

    assertEquals(List.of("file-initial:f:h"),
        keys(of(NodeKind.TASK, drawn)));
    assertFalse(keys(rules.of(around(with(NodeKind.TASK, drawn)), null))
        .contains("field-initial:h:f"));
  }

  @Test
  void aFileEntersAGroupWithTheSameRules() {
    StepField group = StepField.of("g", "Sócios", StepField.GROUP)
        .withFields(List.of(file(PDF)));
    StepField untyped = group.withFields(List.of(file(null)));

    assertEquals(List.of(), of(NodeKind.TASK, group));
    assertEquals(List.of("invalid-file-types:f:h"),
        keys(of(NodeKind.TASK, untyped)));
  }

  @Test
  void whatTheFieldAcceptsEntersTheHashOnlyOfTheFormWithAFile() {
    StepField plain = StepField.of("f", "F", "text");
    String without = CanonicalGraph.text(around(with(NodeKind.TASK, plain)));
    String ignored = CanonicalGraph
        .text(around(with(NodeKind.TASK, plain.withFile(PDF))));
    GraphHash one = GraphHash.of(around(with(NodeKind.TASK, file(PDF))));
    GraphHash other = GraphHash.of(around(with(NodeKind.TASK,
        file(new FileRules(List.of("pdf"), 1000)))));

    assertEquals(without, ignored);
    assertNotEquals(one, other);
  }
}
