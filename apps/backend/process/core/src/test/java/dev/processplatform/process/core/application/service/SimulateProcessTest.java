package dev.processplatform.process.core.application.service;

import static dev.processplatform.process.core.application.service.Scenario.OTHER;
import static dev.processplatform.process.core.application.service.Scenario.WS;
import static dev.processplatform.process.core.application.service.Scenario.await;
import static dev.processplatform.process.core.application.service.Scenario.failureOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.model.IdempotencyKey;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessPermission;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.Simulation;
import dev.processplatform.process.core.domain.model.SimulationResult;
import dev.processplatform.process.graph.domain.model.CalledProcess;
import dev.processplatform.process.graph.domain.model.Edge;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.Ports;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.StartPoint;
import dev.processplatform.process.graph.domain.model.StepField;

class SimulateProcessTest {

  private final Scenario scenario = new Scenario();

  private SimulateProcess simulate() {
    return new SimulateProcess(scenario.grants, scenario.definitions,
        scenario.versions, new Simulation(new NoExpressions()));
  }

  private SimulationResult run(ProcessSummary process, Graph graph,
      Map<String, Map<String, Object>> input, RunEvent... answers) {
    return await(simulate().execute(new SimulateProcess.Command(WS,
        process.id(), Scenario.document(graph), input,
        List.of(answers))));
  }

  private static RunEvent complete(String step) {
    return new RunEvent.Complete(step, null, Map.of(), null);
  }

  private static Edge link(String source, String target) {
    return Edge.of(source + "-" + target, source, Ports.SINGLE_OUTPUT,
        target);
  }

  private static Node end() {
    return Node.of("e", NodeKind.END, "Fim").with(NodeField.OUTCOME,
        "completed");
  }

  private static Graph withRequiredField() {
    StepField required = new StepField("f", "Valor", "text", true, null, null,
        null);
    return Graph.of(
        List.of(Node.of("s", NodeKind.START, "Início"),
            Node.of("t", NodeKind.TASK, "Etapa").with(NodeField.FIELDS,
                List.of(required)),
            end()),
        List.of(link("s", "t"), link("t", "e")));
  }

  private static Graph callingAPublishedVersion(CalledProcess called) {
    Node call = Node.of("sp", NodeKind.SUBPROCESS, "Pagamento")
        .with(NodeField.CALLED, called);
    return Graph.of(List.of(Node.of("s", NodeKind.START, "Início"), call,
        end()), List.of(link("s", "sp"), link("sp", "e")));
  }

  @Test
  void stopsAtTheFirstStepThatAsksForAPerson() {
    ProcessSummary created = scenario.create("Admissão");

    SimulationResult result = run(created, Graphs.valid(), Map.of());

    assertEquals(SimulationResult.Status.RUNNING, result.status());
    assertEquals(0, result.applied());
    assertEquals(1, result.open().size());
    assertEquals("t", result.open().get(0).step());
    assertInstanceOf(RunEffect.ProcessStarted.class, result.trail().get(0));
  }

  @Test
  void replaysTheAnswersUpToTheEnd() {
    ProcessSummary created = scenario.create("Admissão");

    SimulationResult result = run(created, Graphs.valid(), Map.of(),
        complete("t"));

    assertTrue(result.finished());
    assertEquals(1, result.applied());
    assertEquals(RunStep.Outcome.COMPLETED, result.outcome());
    assertTrue(result.open().isEmpty());
  }

  @Test
  void simulatesTheDocumentOfTheRequestAndNotTheDraft() {
    ProcessSummary created = scenario.create("Admissão");

    SimulationResult result = run(created, Graphs.renamed("Triagem"),
        Map.of());

    assertEquals("Triagem", result.open().get(0).name());
  }

  @Test
  void stopsAtTheFirstRefusedAnswerWithoutFailing() {
    ProcessSummary created = scenario.create("Admissão");

    SimulationResult result = run(created, Graphs.valid(), Map.of(),
        complete("t"), complete("t"), complete("t"));

    assertEquals(1, result.applied());
    assertEquals(1, result.issues().size());
    assertEquals(1, result.issues().get(0).answer());
  }

  @Test
  void usesTheSamplesInTheFieldsTheAnswerLeavesEmpty() {
    ProcessSummary created = scenario.create("Admissão");
    Map<String, Map<String, Object>> samples = Map.of("t",
        Map.of("f", "1500"));

    SimulationResult refused = run(created, withRequiredField(), Map.of(),
        complete("t"));
    SimulationResult accepted = run(created, withRequiredField(), samples,
        complete("t"));

    assertEquals(0, refused.applied());
    assertEquals("missing-fields", refused.issues().get(0).code());
    assertTrue(accepted.finished());
  }

  @Test
  void readsTheVersionTheSubprocessCallsWhenTheNodeHasNoCopy() {
    ProcessSummary called = scenario.create("Pagamento");
    await(scenario.publishVersion().execute(new PublishVersion.Command(WS,
        called.id(), called.draftRevision().id(), new IdempotencyKey("k-1"),
        "hash-1")));
    ProcessSummary created = scenario.create("Admissão");
    CalledProcess call = new CalledProcess(called.id().value(), "Pagamento",
        1);

    SimulationResult result = run(created, callingAPublishedVersion(call),
        Map.of(), complete("sp/t"));

    assertTrue(result.finished());
    assertEquals(1, result.applied());
  }

  @Test
  void readsTheVersionsThatTheCalledVersionsCallLevelByLevel() {
    ProcessSummary payment = scenario.create("Pagamento");
    publish(payment, "k-1");
    ProcessSummary middle = scenario.create("Meio", callingAPublishedVersion(
        new CalledProcess(payment.id().value(), "Pagamento", 1)));
    publish(middle, "k-2");
    ProcessSummary created = scenario.create("Admissão");
    CalledProcess call = new CalledProcess(middle.id().value(), "Meio", 1);

    SimulationResult result = run(created, callingAPublishedVersion(call),
        Map.of(), complete("sp/sp/t"));

    assertTrue(result.finished());
    assertEquals(1, result.applied());
  }

  private void publish(ProcessSummary process, String key) {
    await(scenario.publishVersion().execute(new PublishVersion.Command(WS,
        process.id(), process.draftRevision().id(), new IdempotencyKey(key),
        "hash-" + key)));
  }

  @Test
  void refusesToSimulateWithoutThePermissionToRead() {
    ProcessSummary created = scenario.create("Admissão");
    scenario.grants.allow(WS, ProcessPermission.CREATE,
        ProcessPermission.UPDATE, ProcessPermission.PUBLISH);

    assertEquals(ProcessError.Code.FORBIDDEN,
        failureOf(simulate().execute(new SimulateProcess.Command(WS,
            created.id(), Scenario.document(Graphs.valid()), Map.of(),
            List.of()))));
  }

  @Test
  void answersNotFoundForAProcessOfAnotherWorkspace() {
    ProcessSummary created = scenario.create("Admissão");
    scenario.grants.allowAll(OTHER);

    assertEquals(ProcessError.Code.NOT_FOUND,
        failureOf(simulate().execute(new SimulateProcess.Command(OTHER,
            created.id(), Scenario.document(Graphs.valid()), Map.of(),
            List.of()))));
  }

  @Test
  void startsWhereTheRequestSays() {
    ProcessSummary created = scenario.create("Admissão");

    SimulationResult result = await(simulate()
        .execute(new SimulateProcess.Command(WS, created.id(),
            Scenario.document(Graphs.valid()), Map.of(), List.of(),
            new StartPoint.Plain("nada"))));

    assertEquals(SimulationResult.Status.NOT_STARTED, result.status());
    assertEquals("unknown-start", result.issues().getFirst().code());
  }

  @Test
  void answersNotFoundForAMissingProcess() {
    assertEquals(ProcessError.Code.NOT_FOUND,
        failureOf(simulate().execute(new SimulateProcess.Command(WS,
            new ProcessId("p-9"), Scenario.document(Graphs.valid()),
            Map.of(), List.of()))));
  }
}
