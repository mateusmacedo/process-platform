package dev.processplatform.process.core.domain.model;

import static dev.processplatform.process.core.domain.model.TestIssues.issue;
import static dev.processplatform.process.core.domain.model.TestIssues.keys;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.StepField;

class GroupFieldRulesTest {

  private static StepField group(StepField... subfields) {
    return StepField.of("g", "Sócios", StepField.GROUP)
        .withFields(List.of(subfields));
  }

  private static Node with(NodeKind kind, StepField field) {
    return node("h", kind).with(NodeField.FIELDS, List.of(field));
  }

  private static List<ValidationIssue> of(StepField field) {
    return StepFieldRules.of(with(NodeKind.HUMAN_TASK, field));
  }

  @Test
  void acceptsAWellWrittenGroup() {
    assertEquals(List.of(), of(group(StepField.of("s1", "Nome", "text"),
        StepField.of("s2", "Papel", StepField.CHOICE)
            .withOptions(List.of("A")))));
  }

  @Test
  void asksForOneToTenSubfields() {
    List<StepField> many = new ArrayList<>();
    for (int index = 0; index <= StepField.MAX_GROUP_FIELDS; index++) {
      many.add(StepField.of("s" + index, "Nome " + index, "text"));
    }

    ValidationIssue empty = issue(of(group()), "group-without-fields:g:h");
    ValidationIssue full = issue(of(group().withFields(many)),
        "too-many-group-fields:g:h");

    assertEquals("h: o grupo \"Sócios\" não tem subcampos.",
        empty.message());
    assertEquals("h: o grupo \"Sócios\" passa de 10 subcampos.",
        full.message());
    assertEquals("fields", empty.field());
  }

  @Test
  void flagsEachProblemAtItsOwnSubfield() {
    StepField drawn = group(StepField.of("s1", " ", "text"),
        StepField.of("s2", "Nome", "text"),
        StepField.of("s3", "nome ", "text"),
        StepField.of("s4", "Papel", StepField.CHOICE),
        StepField.of("s5", "Filiais", StepField.GROUP),
        StepField.of("s6", "Valor", "number").withInitial("1"),
        StepField.of("s7", "Anexos", StepField.LIST))
        .withInitial("entrada.x");

    List<ValidationIssue> issues = of(drawn);

    assertEquals(List.of("group-initial:g:h", "unnamed-subfield:s1:h",
        "duplicate-subfield:s3:h", "subfield-without-options:s4:h",
        "invalid-subfield-type:s5:h", "subfield-initial:s6:h",
        "invalid-list-item-type:s7:h"), keys(issues));
    assertEquals("h: o grupo \"Sócios\": o subcampo \"Papel\" não tem "
        + "opções.", issues.get(3).message());
    assertEquals("h: o grupo \"Sócios\" tem o subcampo 1 sem nome.",
        issues.get(1).message());
  }

  @Test
  void acceptsLongTextListFileAndARuleInASubfield() {
    StepField drawn = group(
        StepField.of("s1", "Resumo", "long-text"),
        StepField.of("s2", "Telefones", StepField.LIST).withItemType("text"),
        StepField.of("s3", "Contrato", StepField.FILE_TYPE)
            .withFile(new FileRules(List.of("pdf"), 1)),
        StepField.of("s4", "Observação", "text").withVisibleWhen("true"));

    assertEquals(List.of(), of(drawn));
  }

  @Test
  void refusesAGroupInsideAGroup() {
    StepField nested = StepField.of("s1", "Filiais", StepField.GROUP)
        .withFields(List.of(StepField.of("s2", "Nome", "text")));

    assertEquals(List.of("invalid-subfield-type:s1:h"),
        keys(of(group(nested))));
  }

  @Test
  void refusesAGroupInTheResultOfAForEach() {
    ValidationIssue nested = issue(StepFieldRules.of(with(NodeKind.FOR_EACH,
        group(StepField.of("s1", "Nome", "text")))),
        "for-each-list-field:g:h");

    assertEquals("h: o resultado de cada item não pode ser um grupo "
        + "(\"Sócios\").", nested.message());
  }

  @Test
  void aGroupIsNotTheSourceOfAForEach() {
    Node form = with(NodeKind.HUMAN_TASK,
        group(StepField.of("s1", "Nome", "text")));
    Node each = node("fe", NodeKind.FOR_EACH).with(NodeField.SOURCE,
        "etapas.h.socios");
    Graph drawing = graph(
        List.of(node("s", NodeKind.START), form, each, end("e")),
        List.of(link("s", "h"), link("h", "fe"), link("fe", "e")));

    List<ValidationIssue> issues = new DataRules(new FakeExpressions())
        .of(drawing, null);

    assertEquals(List.of("for-each-source-not-list:fe"), keys(issues));
  }

  @Test
  void checksTheKeysWrittenInTheSubfields() {
    StepField drawn = group(
        StepField.of("s1", "Um", "text").withKey("1x"),
        StepField.of("s2", "Saída", "text").withKey("saida"),
        StepField.of("s3", "Três", "text").withKey("saida"),
        StepField.of("s4", "Quatro", "text"))
        .withInitial("valor +");
    DataRules rules = new DataRules(new FakeExpressions());

    List<ValidationIssue> issues = rules
        .of(around(with(NodeKind.HUMAN_TASK, drawn)), null);

    assertEquals("h: a chave \"1x\" do subcampo Um de Sócios não serve; "
        + "use letras minúsculas, números e \"_\", começando por letra.",
        issue(issues, "field-key-format:h:s1").message());
    assertEquals("h: a chave \"saida\" é usada por mais de um subcampo de "
        + "Sócios.", issue(issues, "field-key-repeated:h:s3").message());
    assertFalse(keys(issues).contains("field-initial:h:g"));
  }

  @Test
  void theSubfieldsEnterTheHashOnlyOfTheFormThatHasAGroup() {
    StepField plain = StepField.of("f", "F", "text");
    Graph without = around(with(NodeKind.TASK, plain));
    Graph sameAsBefore = around(with(NodeKind.TASK, plain.withFields(
        List.of(StepField.of("s", "S", "text")))));
    Graph one = around(with(NodeKind.TASK,
        group(StepField.of("s", "S", "text"))));
    Graph other = around(with(NodeKind.TASK,
        group(StepField.of("s", "T", "text"))));

    assertEquals(CanonicalGraph.text(without),
        CanonicalGraph.text(sameAsBefore));
    assertNotEquals(GraphHash.of(one), GraphHash.of(other));
  }
}
