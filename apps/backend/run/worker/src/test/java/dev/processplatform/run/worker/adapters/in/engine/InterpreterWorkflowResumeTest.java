package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.process.graph.domain.model.CorrelationGraphs;
import dev.processplatform.process.graph.domain.model.FlowEventGraphs;
import dev.processplatform.process.graph.domain.model.MessageGraphs;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.RunKeyOwner;
import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.process.graph.domain.model.RunStepData;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.StepAssignee;
import dev.processplatform.run.core.domain.model.TaskAssignee;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.CorrelationKeys;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.TimerStarted;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;

/**
 * A execução que começa numa etapa de espera pela entrada de retomada da
 * migração: a etapa abre com a ficha, o responsável e o prazo da origem.
 */
class InterpreterWorkflowResumeTest {

  private static final Instant DUE = Instant.parse("2026-12-30T12:00:00Z");

  @Test
  void aResumedTaskOpensWithTheOriginTokenAssigneeAndDue() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      ResumeEntry entry = entry("t", "token-1", 2,
          new StepAssignee(StepAssignee.Kind.PERSON, "p-9"), DUE);

      RunWorkflow workflow = startResumed(rig, "r-2", entry);

      StepOpened opened = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(0));
      assertEquals("token-1", opened.activation());
      assertEquals("t", opened.step());
      assertEquals(TaskAssignee.Kind.PERSON.value(), opened.assignee().kind());
      assertEquals("p-9", opened.assignee().id());
      assertEquals(DUE.toString(), opened.dueAt());

      workflow.decide(InterpreterWorkflowTest.complete("e-2", "token-1", "t"));
      rig.activities().nextProjection();
    }
  }

  private static Stream<Node> timers() {
    return Stream.of(node("w", NodeKind.TIMER),
        FlowEventGraphs.lasting("w", NodeKind.TIMER, "PT2H"),
        FlowEventGraphs.lasting("w", NodeKind.WAIT_EVENT, "PT2H"));
  }

  @ParameterizedTest
  @MethodSource("timers")
  void aResumedTimerKeepsItsAbsoluteDue(Node timer) {
    try (WorkflowRig rig = WorkflowRig.of(FlowEventGraphs.chain(timer),
        Semantics.CURRENT)) {
      ResumeEntry entry = entry("w", "token-1", 2, null, DUE);

      startResumed(rig, "r-3", entry);

      TimerStarted started = assertInstanceOf(TimerStarted.class,
          rig.activities().nextProjection().effects().get(0));
      assertEquals(DUE.toString(), started.dueAt());
    }
  }

  @Test
  void aResumedExecutionKeepsWhichFieldsWereNotChecked() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      RunStepData order = new RunStepData(
          Map.of("documento", "1", "cep", "2"), null, null, Map.of());
      ResumeEntry entry = new ResumeEntry("t", "token-1", 2, List.of(),
          Map.of("pedido", order), Map.of(), null, null, null,
          Map.of("pedido", List.of("documento")));

      RunWorkflow workflow = startResumed(rig, "r-5", entry);
      Projection opened = rig.activities().nextProjection();
      workflow.decide(InterpreterWorkflowTest.complete("e-2", "token-1", "t"));
      Projection last = rig.activities().nextProjection();

      assertEquals(List.of("documento"),
          opened.steps().data().get("pedido").uncheckedFields());
      assertEquals(List.of("documento"),
          last.steps().data().get("pedido").uncheckedFields());
    }
  }

  @Test
  void aResumedExecutionKeepsItsCorrelationKeys() {
    RunKeyValue order = new RunKeyValue(RunKeyOwner.RUN, "key-pedido",
        Map.of("prop-numero", 7.0), List.of());
    ResumeEntry entry = new ResumeEntry("p", "token-4", 5, List.of(),
        Map.of(), Map.of(), null, null, null, Map.of(), List.of(order));
    try (WorkflowRig rig = WorkflowRig.of(
        CorrelationGraphs.sequence(MessageGraphs.receiving("p", "pago")),
        Semantics.CURRENT)) {
      startResumed(rig, "r-6", entry);

      assertEquals(new CorrelationKeys(List.of(order)),
          rig.activities().nextProjection().effects().getFirst());
      assertEquals(order.values(), rig.activities().nextLookup().waits()
          .getFirst().keys().getFirst().values());
    }
  }

  @Test
  void aNewExecutionWithoutResumeStartsAtTheBeginning() {
    try (WorkflowRig rig = WorkflowRig.of(around(task("t")))) {
      rig.start("r-4", List.of());

      StepOpened opened = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(0));
      assertEquals("token-1", opened.activation());
    }
  }

  private static RunWorkflow startResumed(WorkflowRig rig, String runId,
      ResumeEntry entry) {
    RunWorkflow workflow = rig.client().newWorkflowStub(RunWorkflow.class,
        WorkflowOptions.newBuilder().setWorkflowId(runId)
            .setTaskQueue(WorkflowRig.QUEUE).build());
    WorkflowClient.start(workflow::run, new RunInput(WorkflowRig.WORKSPACE,
        runId, "p-buy", 2, List.of(), WorkflowRig.CAUSE,
        WorkflowRig.CORRELATION, null, null, null, entry));
    return workflow;
  }

  private static ResumeEntry entry(String step, String activationId,
      int nextToken, StepAssignee assignee, Instant dueAt) {
    return new ResumeEntry(step, activationId, nextToken, List.of(), Map.of(),
        Map.of(), assignee, dueAt, null);
  }
}
