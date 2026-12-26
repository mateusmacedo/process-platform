package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunGraphs.choice;
import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.plan;
import static dev.processplatform.process.graph.domain.model.RunGraphs.required;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

class RunMigrationDataTest {

  private static final String IS_COMPANY = "formulario.tipo == \"PJ\"";

  /** Quantidade e observação, com a chave diferente do id de cada campo. */
  private static RunLevel target() {
    Node form = withFields(task("t1"),
        required("f1", "number").withKey("q"),
        field("f2", "text").withKey("obs"));
    return plan(graph(List.of(node("s", NodeKind.START), form, end("e")),
        List.of(link("s", "t1"), link("t1", "e"))));
  }

  private static RunStepData data(Map<String, Object> values) {
    return new RunStepData(values, null, null, Map.of());
  }

  /** Etapas sem formulário na origem: o que o destino exige é novo. */
  private static RunLevel origin() {
    return plan(graph(List.of(node("s", NodeKind.START), task("t1"),
        task("ghost"), end("e")),
        List.of(link("s", "t1"),
            link("t1", "ghost"), link("ghost", "e"))));
  }

  private static List<RunMigrationData.Problem> check(RunLevel target,
      Map<String, RunStepData> carried) {
    return check(origin(), target, carried);
  }

  private static List<RunMigrationData.Problem> check(RunLevel origin,
      RunLevel target, Map<String, RunStepData> data) {
    Map<String, RunMigrationData.Carried> carried = new LinkedHashMap<>();
    data.forEach((step, values) -> carried.put(step,
        new RunMigrationData.Carried(origin.step(step).orElseThrow(),
            values)));
    ScriptedExpressions engine = new ScriptedExpressions().computing(
        IS_COMPANY, scope -> new ExpressionEngine.Evaluated(
            "PJ".equals(scope.form().get("tipo"))));
    return RunMigrationData.check(target, carried, engine);
  }

  /** O tipo e o documento, que a regra só mostra para a empresa. */
  private static RunLevel targetWithRule() {
    Node form = withFields(task("t1"),
        choice("f1", "PF", "PJ").withKey("tipo"), required("f2", "text")
            .withKey("cnpj").withVisibleWhen(IS_COMPANY));
    return plan(graph(List.of(node("s", NodeKind.START), form, end("e")),
        List.of(link("s", "t1"), link("t1", "e"))));
  }

  @Test
  void aRequiredFieldThatTheCarriedAnswersHideIsNotMissing() {
    assertEquals(List.of(), check(targetWithRule(),
        Map.of("t1", data(Map.of("tipo", "PF")))));
  }

  @Test
  void aRequiredFieldThatTheCarriedAnswersShowIsMissing() {
    assertEquals(
        List.of(new RunMigrationData.Problem("t1", RunMigrationData.MISSING,
            List.of("Campo f2"))),
        check(targetWithRule(), Map.of("t1", data(Map.of("tipo", "PJ")))));
  }

  @Test
  void theStepThatEndedWithoutItsFormIsNotChargedInAnEqualVersion() {
    Map<String, RunStepData> carried = Map.of("t1", data(Map.of()));

    assertEquals(List.of(), check(target(), target(), carried));
    assertEquals(
        List.of(new RunMigrationData.Problem("t1", RunMigrationData.MISSING,
            List.of("Campo f1"))),
        check(target(), carried));
  }

  @Test
  void theOutputsOfAFinishedChildRunKeepTheirTypes() {
    RunLevel level = plan(graph(
        List.of(node("s", NodeKind.START), InterpreterChildRunsTest.called(),
            end("e")),
        List.of(link("s", "sp"), link("sp", "e"))));

    assertEquals(List.of(), check(level, level,
        Map.of("sp", data(Map.of("total", 10.5, "aprovado", true)))));
  }

  @Test
  void aCarriedValueThatFitsTheTargetFieldHasNoProblem() {
    assertTrue(check(target(), Map.of("t1",
        data(Map.of("q", 1500, "obs", "ok")))).isEmpty());
  }

  @Test
  void aCarriedValueThatDoesNotFitIsInvalidWithItsField() {
    List<RunMigrationData.Problem> problems = check(target(),
        Map.of("t1", data(Map.of("q", "não é número"))));
    assertEquals(List.of(new RunMigrationData.Problem("t1",
        RunMigrationData.INVALID, List.of("Campo f1"))), problems);
  }

  @Test
  void aRequiredFieldWithoutAValueIsMissing() {
    List<RunMigrationData.Problem> problems = check(target(),
        Map.of("t1", data(Map.of("obs", "só isto"))));
    assertEquals(List.of(new RunMigrationData.Problem("t1",
        RunMigrationData.MISSING, List.of("Campo f1"))), problems);
  }

  @Test
  void dataOfAStepThatTheTargetDoesNotHaveIsNotChecked() {
    assertTrue(check(target(),
        Map.of("ghost", data(Map.of("q", "lixo")))).isEmpty());
  }

  @Test
  void aStepWithoutFieldsAcceptsAnyCarriedData() {
    RunLevel level = plan(graph(List.of(node("s", NodeKind.START),
        task("t1"), end("e")), List.of(link("s", "t1"), link("t1", "e"))));
    assertTrue(check(level, Map.of("t1",
        data(Map.of("qualquer", "coisa")))).isEmpty());
  }

  @Test
  void aValueUnderTheFieldIdIsNotTheCarriedAnswer() {
    assertEquals(
        List.of(new RunMigrationData.Problem("t1", RunMigrationData.MISSING,
            List.of("Campo f1"))),
        check(target(), Map.of("t1", data(Map.of("f1", 1500)))));
  }

  /** O "para cada" com o documento obrigatório de cada item. */
  private static RunLevel forEachTarget() {
    Node each = withFields(node("t1", NodeKind.FOR_EACH),
        required("f1", "text").withKey("doc"),
        field("f2", "number").withKey("valor"));
    return plan(graph(List.of(node("s", NodeKind.START), each, end("e")),
        List.of(link("s", "t1"), link("t1", "e"))));
  }

  private static List<Object> column(Object... values) {
    return Collections.unmodifiableList(Arrays.asList(values));
  }

  @Test
  void theItemsOfAForEachAreCheckedOneByOne() {
    RunStepData carried = data(Map.of("doc", column("a", "b"), "valor",
        column(null, 10)));

    assertEquals(List.of(), check(forEachTarget(), Map.of("t1", carried)));
  }

  @Test
  void aFieldThatFailsInSomeItemsIsReportedOnce() {
    RunStepData carried = data(Map.of("doc", column("a", null, null),
        "valor", column("dez", "vinte")));

    assertEquals(
        List.of(
            new RunMigrationData.Problem("t1", RunMigrationData.INVALID,
                List.of("Campo f2")),
            new RunMigrationData.Problem("t1", RunMigrationData.MISSING,
                List.of("Campo f1"))),
        check(forEachTarget(), Map.of("t1", carried)));
  }

  @Test
  void aForEachWithoutItemsHasNoProblem() {
    assertEquals(List.of(),
        check(forEachTarget(), Map.of("t1", data(Map.of()))));
  }

  @Test
  void aFieldThatLeftTheDrawingStillTellsHowManyItemsThereWere() {
    RunStepData carried = data(Map.of("antigo", column("a", "b")));

    assertEquals(
        List.of(new RunMigrationData.Problem("t1", RunMigrationData.MISSING,
            List.of("Campo f1"))),
        check(forEachTarget(), Map.of("t1", carried)));
  }

  @Test
  void aSingleAnswerCarriedToAForEachCountsAsOneItem() {
    assertEquals(
        List.of(new RunMigrationData.Problem("t1", RunMigrationData.MISSING,
            List.of("Campo f1"))),
        check(forEachTarget(), Map.of("t1", data(Map.of("valor", 10)))));
  }

  private static RunLevel answering(ItemField... output) {
    return RunLevel.of(
        TestGraphs.around(ContractGraphs.reserving("t1")).withDeclarations(
            ContractGraphs.withReserveOutput(ContractGraphs.declarations(),
                output)),
        PublishedGraphs.none(), Semantics.CURRENT, ContractGraphs.catalog());
  }

  @Test
  void theObjectsAndListsThatAnOperationLeftAreCheckedToo() {
    RunLevel target = answering(StructureGraphs.items(),
        new ObjectField("cliente", "Cliente", true,
            StructureGraphs.customer().fields()));
    RunLevel before = answering(StructureGraphs.items());

    assertEquals(
        List.of(
            new RunMigrationData.Problem("t1", RunMigrationData.INVALID,
                List.of("itens[0].quantidade")),
            new RunMigrationData.Problem("t1", RunMigrationData.MISSING,
                List.of("Cliente"))),
        check(before, target, Map.of("t1", data(Map.of("itens",
            List.of(StructureGraphs.itemOf("caixa-c", "três")))))));
    assertEquals(List.of(), check(target, target, Map.of("t1",
        data(Map.of("itens",
            List.of(StructureGraphs.itemOf("caixa-c", 3.0)))))));
  }
}
