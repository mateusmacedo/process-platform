package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunGraphs.plan;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class FileFieldRunTest {

  private static final FileRules PDF = new FileRules(List.of("pdf"), 2000);

  private static StepField contract() {
    return new StepField("f", "Contrato", StepField.FILE_TYPE, true, null,
        "contrato", null).withFile(PDF);
  }

  private static Map<String, Object> reference(String name, int size) {
    return new FileReference("f-1", "t-1", name, "application/pdf", size)
        .toValue();
  }

  private static RunFieldValues.Check check(Object value) {
    Map<String, Object> values = new HashMap<>();
    values.put("f", value);
    return RunFieldValues.checkShown(List.of(contract()), values);
  }

  private static RunLevel level(Node step) {
    return plan(graph(List.of(node("s", NodeKind.START), step, end("e")),
        List.of(link("s", step.id()), link(step.id(), "e"))));
  }

  @Test
  void keepsTheReferenceAndShowsTheNameInTheTrail() {
    Map<String, Object> sent = reference("contrato.pdf", 1500);

    RunFieldValues.Check check = check(sent);

    assertEquals(Map.of("contrato", sent), check.data());
    assertEquals(
        List.of(new RunEffect.Entry("Contrato", "contrato.pdf")),
        check.entries());
  }

  @Test
  void refusesWhatTheFieldDoesNotAccept() {
    for (Object wrong : Arrays.asList("f-1", null, Map.of("name", "x.pdf"),
        reference("contrato.pdf", 2001), reference("contrato.png", 1500),
        List.of(reference("contrato.pdf", 1500)))) {
      assertEquals(List.of("Contrato"), check(wrong).invalid());
    }
  }

  @Test
  void asksForTheRequiredFile() {
    assertEquals(List.of("Contrato"), RunFieldValues
        .checkShown(List.of(contract()), Map.of()).missing());
  }

  @Test
  void aFieldWithoutValidRulesAcceptsNoFile() {
    Map<String, Object> sent = Map.of("f", reference("contrato.pdf", 1500));
    for (FileRules rules : Arrays.asList(null,
        new FileRules(List.of("exe"), 2000),
        new FileRules(List.of("pdf"), 0))) {
      RunFieldValues.Check check = RunFieldValues
          .checkShown(List.of(contract().withFile(rules)), sent);

      assertEquals(List.of("Contrato"), check.invalid());
    }
  }

  @Test
  void theExpressionsReadOnlyTheName() {
    Map<String, Object> sent = reference("contrato.pdf", 1500);
    RunStepData data = new RunStepData(
        Map.of("contrato", sent, "notas", Arrays.asList(sent, null)), null,
        null, Map.of());

    assertEquals(Optional.of("contrato.pdf"),
        RunFieldValues.answerOf(contract(), Map.of("f", sent)));
    assertEquals("contrato.pdf", data.offered().get("contrato"));
    assertEquals(Arrays.asList("contrato.pdf", null),
        data.offered().get("notas"));
    assertEquals(sent, data.values().get("contrato"));
  }

  @Test
  void theFormCompilesOnlyTheFileFieldWithValidRules() {
    StepField drawn = contract().withInitial("entrada.x");
    StepField broken = StepField.of("b", "Outro", StepField.FILE_TYPE);

    List<StepField> compiled = plan(
        around(withFields(task("t"), drawn, broken))).step("t").orElseThrow()
        .fields();

    assertEquals(List.of("f"), compiled.stream().map(StepField::id).toList());
    assertEquals(PDF, compiled.get(0).file());
    assertNull(compiled.get(0).initial());
  }

  @Test
  void theCarriedFileIsCheckedAgainstTheTargetVersion() {
    RunLevel origin = level(withFields(task("t1"), contract()));
    RunLevel smaller = level(withFields(task("t1"),
        contract().withFile(new FileRules(List.of("pdf"), 1000))));
    Map<String, RunMigrationData.Carried> carried = Map.of("t1",
        new RunMigrationData.Carried(origin.step("t1").orElseThrow(),
            new RunStepData(
                Map.of("contrato", reference("contrato.pdf", 1500)), null,
                null, Map.of())));

    assertEquals(List.of(), RunMigrationData.check(origin, carried,
        new ScriptedExpressions()));
    assertEquals(
        List.of(new RunMigrationData.Problem("t1", RunMigrationData.INVALID,
            List.of("Contrato"))),
        RunMigrationData.check(smaller, carried, new ScriptedExpressions()));
  }

  @Test
  void theFilesOfAForEachAreTheColumnOfItsResult() {
    RunLevel each = level(
        withFields(node("t1", NodeKind.FOR_EACH), contract()));
    RunStepData data = new RunStepData(
        Map.of("contrato", List.of(reference("a.pdf", 1),
            reference("b.pdf", 2001))),
        null, null, Map.of());

    assertEquals(
        List.of(new RunMigrationData.Problem("t1", RunMigrationData.INVALID,
            List.of("Contrato"))),
        RunMigrationData.check(each,
            Map.of("t1", new RunMigrationData.Carried(
                each.step("t1").orElseThrow(), data)),
            new ScriptedExpressions()));
  }
}
