package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.GroupFields.group;
import static dev.processplatform.process.graph.domain.model.GroupFields.partners;
import static dev.processplatform.process.graph.domain.model.RunGraphs.plan;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class GroupFieldRunTest {

  private static final List<Object> ROWS = List.of(Map.of("s1", "Ana"));

  private static RunStep step(Node node) {
    return plan(around(node)).step("t").orElseThrow();
  }

  private static RunLevel level(StepField... fields) {
    return plan(graph(
        List.of(node("s", NodeKind.START), withFields(task("t1"), fields),
            end("e")),
        List.of(link("s", "t1"), link("t1", "e"))));
  }

  @Test
  void theCheckKeepsTheRowsUnderTheKeyOfTheGroup() {
    RunFieldValues.Check check = RunFieldValues.checkShown(
        List.of(partners()), Map.of("g", ROWS));

    assertEquals(Map.of("socios", List.of(
        Map.of("nome", "Ana", "assina", false))), check.data());
    assertEquals(List.of(new RunEffect.Entry("Sócios",
        "Linha 1: Nome: Ana, Assina: Não")), check.entries());
  }

  @Test
  void theListAndTheFileOfACellReachTheDataOfTheRun() {
    Map<String, Object> sent = Map.of("fileId", "f-1", "taskId", "t-1",
        "name", "contrato.pdf", "mediaType", "application/pdf", "size", 100);
    StepField members = group(List.of(
        StepField.of("s1", "Apelidos", StepField.LIST).withItemType("text"),
        new StepField("s2", "Contrato", StepField.FILE_TYPE, false, null,
            "contrato", null, null, null, null,
            new FileRules(List.of("pdf"), 1000))));

    RunFieldValues.Check check = RunFieldValues.checkShown(List.of(members),
        Map.of("g", List.of(
            Map.of("s1", List.of("Ana", "Aninha"), "s2", sent))));

    assertTrue(check.ok());
    assertEquals(Map.of("socios", List.of(Map.of("s1",
        List.of("Ana", "Aninha"), "contrato",
        FileReference.of(sent).orElseThrow().toValue()))), check.data());
  }

  @Test
  void anOptionalGroupWithoutRowsLeavesNoData() {
    RunFieldValues.Check check = RunFieldValues.checkShown(
        List.of(partners()), Map.of("g", List.of()));

    assertEquals(List.of(), check.entries());
    assertEquals(Map.of(), check.data());
    assertTrue(check.ok());
  }

  @Test
  void theSourceOfAForEachDoesNotListTheGroup() {
    Node form = withFields(task("t1"), partners(),
        StepField.of("l", "Itens", StepField.LIST).withItemType("text"));

    assertEquals(List.of("itens"), OfferedStep.listKeys(form));
  }

  @Test
  void theCheckCarriesTheRefusalsOfTheRows() {
    RunFieldValues.Check check = RunFieldValues.checkShown(
        List.of(partners()), Map.of("g", List.of(Map.of("s2", "1"))));

    assertEquals(List.of("Sócios, linha 1: Nome"), check.missing());
    assertEquals(Map.of(), check.data());
  }

  @Test
  void aGroupAnswersTheRuleOnlyWithReadableRows() {
    assertFalse(RunFieldValues
        .answerOf(partners(), Map.of("g", List.of())).isPresent());
    assertFalse(RunFieldValues
        .answerOf(partners(), Map.of("g", "x")).isPresent());
    assertTrue(RunFieldValues
        .answerOf(partners(), Map.of("g", ROWS)).isPresent());
  }

  @Test
  void theFormCompilesTheReadableSubfieldsWithTheirKeys() {
    StepField drawn = group(List.of(
        new StepField("a", "Saida", "text", false, null, null, "x", null,
            "true"),
        StepField.of("b", "Saida", "text"),
        StepField.of("b", "Outro", "text"),
        StepField.of("c", " ", "text"),
        StepField.of("d", "Lista", StepField.LIST).withItemType("text"),
        StepField.of("e", "Escolha", StepField.CHOICE)))
        .withInitial("entrada.x");

    StepField compiled = step(withFields(task("t"), drawn)).fields().get(0);

    assertNull(compiled.initial());
    assertEquals(List.of("a", "b", "d"),
        compiled.fields().stream().map(StepField::id).toList());
    assertEquals(
        new StepField("a", "Saida", "text", false, null, "saida", null, null,
            "true"),
        compiled.fields().get(0));
  }

  @Test
  void aGroupWithoutReadableSubfieldsStaysOut() {
    StepField empty = group(null);
    StepField unreadable = group(List.of(StepField.of("a", "", "text")));

    assertEquals(List.of(), step(withFields(task("t"), empty)).fields());
    assertEquals(List.of(), step(withFields(task("t"), unreadable)).fields());
  }

  @Test
  void aForEachLeavesOutTheGroupOfItsResult() {
    Node each = withFields(node("t", NodeKind.FOR_EACH), partners(),
        StepField.of("n", "Nota", "text"));

    assertEquals(List.of("n"),
        step(each).fields().stream().map(StepField::id).toList());
  }

  @Test
  void theCarriedRowsAreReadAgainByTheKeyOfEachSubfield() {
    RunLevel target = level(partners());
    Map<String, Object> row = new LinkedHashMap<>();
    row.put("nome", "Ana");
    row.put("assina", false);

    assertEquals(List.of(), problems(target, List.of(row)));
    assertEquals(
        List.of(new RunMigrationData.Problem("t1", RunMigrationData.MISSING,
            List.of("Sócios, linha 1: Nome"))),
        problems(target, List.of(Map.of("parte", 1.0))));
    for (Object wrong : new Object[]{"x", List.of("x")}) {
      assertEquals(
          List.of(new RunMigrationData.Problem("t1", RunMigrationData.INVALID,
              List.of("Sócios"))),
          problems(target, wrong));
    }
  }

  private static List<RunMigrationData.Problem> problems(RunLevel target,
      Object rows) {
    RunStepData data = new RunStepData(Map.of("socios", rows), null, null,
        Map.of());
    return RunMigrationData.check(target,
        Map.of("t1", new RunMigrationData.Carried(
            level().step("t1").orElseThrow(), data)),
        new ScriptedExpressions());
  }

  @Test
  void theRowsOfACommonStepAreNotAColumnOfAForEach() {
    Node each = withFields(node("t1", NodeKind.FOR_EACH),
        StepField.of("n", "Nota", "text"));
    RunLevel target = plan(graph(
        List.of(node("s", NodeKind.START), each, end("e")),
        List.of(link("s", "t1"), link("t1", "e"))));
    RunStepData data = new RunStepData(
        Map.of("socios", List.of(Map.of(), Map.of()), "n", "ok"), null, null,
        Map.of());

    assertEquals(List.of(), RunMigrationData.check(target,
        Map.of("t1", new RunMigrationData.Carried(
            level().step("t1").orElseThrow(), data)),
        new ScriptedExpressions()));
  }
}
