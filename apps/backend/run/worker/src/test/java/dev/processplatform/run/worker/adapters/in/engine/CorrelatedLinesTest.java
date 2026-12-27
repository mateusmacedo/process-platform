package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import org.jboss.logging.MDC;
import org.jboss.logmanager.ExtLogRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.outbox.LogContext;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;
import dev.processplatform.run.core.domain.model.SignalBroadcast;
import dev.processplatform.run.worker.CapturedLog;
import dev.processplatform.run.worker.adapters.in.engine.EffectView.StepOpened;
import io.temporal.common.interceptors.ActivityInboundCallsInterceptor;
import io.temporal.common.interceptors.ActivityInboundCallsInterceptor.ActivityInput;
import io.temporal.common.interceptors.ActivityInboundCallsInterceptor.ActivityOutput;
import io.temporal.common.interceptors.Header;

/** As chaves de correlação nas linhas do workflow e das atividades. */
class CorrelatedLinesTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String RUN = "r-1";
  private static final String MILESTONE = "Em análise";

  private final ActivityInboundCallsInterceptor activity = mock(
      ActivityInboundCallsInterceptor.class);
  private final ActivityInboundCallsInterceptor correlated = new CorrelatedLines()
      .interceptActivity(activity);

  @AfterEach
  void clearTheThread() {
    LogContext.clear();
  }

  private static ActivityInput inputOf(Object... arguments) {
    return new ActivityInput(Header.empty(), arguments);
  }

  private static MilestoneAnswer applied(String eventId) {
    return new MilestoneAnswer(eventId, MILESTONE, "applied", "col-1", null);
  }

  private static void assertOfTheRun(ExtLogRecord line) {
    assertEquals(WorkflowRig.WORKSPACE, line.getMdc(LogContext.WORKSPACE_ID));
    assertEquals(RUN, line.getMdc(LogContext.RUN_ID));
    assertEquals(WorkflowRig.CORRELATION,
        line.getMdc(LogContext.OPERATION_ID));
  }

  @Test
  void givesTheKeysOfTheRunToTheLinesOfTheLoopAndOfTheSignalHandler() {
    Node marked = task("t").with(NodeField.MILESTONE, MILESTONE);
    try (CapturedLog log = CapturedLog.of(InterpreterWorkflow.class);
        WorkflowRig rig = WorkflowRig.of(around(marked))) {
      RunWorkflow workflow = rig.start(RUN, List.of(MILESTONE));
      rig.activities().nextProjection();
      workflow.milestoneAnswered(applied("evt-m1"));
      StepOpened opened = assertInstanceOf(StepOpened.class,
          rig.activities().nextProjection().effects().get(1));

      workflow.milestoneAnswered(applied("evt-m2"));
      workflow.signalBroadcast(
          new SignalBroadcast("evt-b1", "nenhum", Map.of()));
      WorkflowRig.settleSignals(workflow);
      workflow.decide(InterpreterWorkflowTest.complete("e-1",
          opened.activation(), "t"));
      rig.stub(RUN).getResult(Object.class);

      assertOfTheRun(log.lineStartingWith("Resposta de marco sem espera"));
      assertOfTheRun(log.lineStartingWith("Sinal difundido descartado"));
    }
  }

  @Test
  void keepsTheKeysOfTheInputForTheLineOfTheFailureAfterTheActivity() {
    Map<String, Object> seen = new HashMap<>();
    when(activity.execute(any())).thenAnswer(call -> {
      seen.put(LogContext.RUN_ID, MDC.get(LogContext.RUN_ID));
      seen.put(LogContext.TASK_ID, MDC.get(LogContext.TASK_ID));
      throw new IllegalStateException("dynamo down");
    });
    ActivityInput input = inputOf(new Rejection("w-1", RUN, "t-1",
        "run_closed", null, "evt-1", "corr-1"));

    assertThrows(IllegalStateException.class,
        () -> correlated.execute(input));

    assertEquals(Map.of(LogContext.RUN_ID, RUN, LogContext.TASK_ID, "t-1"),
        seen);
    assertEquals("w-1", MDC.get(LogContext.WORKSPACE_ID));
    assertEquals("corr-1", MDC.get(LogContext.OPERATION_ID));
  }

  @Test
  void dropsTheKeysOfThePreviousActivityWhenTheInputHasNone() {
    ActivityOutput output = new ActivityOutput("done");
    when(activity.execute(any())).thenReturn(output);
    LogContext.open(Map.of(LogContext.RUN_ID, "r-old"));

    assertSame(output, correlated.execute(inputOf()));
    assertNull(MDC.get(LogContext.RUN_ID));

    assertSame(output, correlated.execute(inputOf("text")));
    assertNull(MDC.get(LogContext.RUN_ID));
  }

  @Test
  void eachInputSaysWhatElseItIsAbout() {
    assertEquals("incident-1", new ResolutionRejection("w-1", RUN,
        "incident-1", "incident_resolved", null, "evt-1", "corr-1")
        .logFields().get(LogContext.INCIDENT_ID));
    assertEquals("a-1", new SignalRejection("w-1", RUN, "a-1", "pago", "k-1",
        "run_closed", "evt-1", "corr-1").logFields()
        .get(LogContext.ACTIVATION_ID));
    assertEquals("a-1", new MessageRejection("w-1", RUN, "a-1", "pago", "m-1",
        "run_closed", "evt-1", "corr-1").logFields()
        .get(LogContext.ACTIVATION_ID));
    assertEquals("c-erp", new ConnectionRequest("w-1", "c-erp", RUN, "corr-1")
        .logFields().get(LogContext.CONNECTION_ID));
    Map<String, String> child = childRecord().logFields();
    assertEquals(RUN, child.get(LogContext.RUN_ID));
    assertEquals("r-1.a-1", child.get(LogContext.CHILD_RUN_ID));
    assertEquals("a-1", child.get(LogContext.ACTIVATION_ID));
  }

  private static ChildRecord childRecord() {
    return new ChildRecord("w-1", RUN, "a-1", "r-1.a-1", "p-pay", 3, "key",
        "corr-1");
  }

  @Test
  void theKeysDoNotEnterTheJsonOfTheHistory() {
    JsonNode child = JSON.valueToTree(childRecord());

    TreeSet<String> names = new TreeSet<>();
    child.fieldNames().forEachRemaining(names::add);
    assertEquals(new TreeSet<>(List.of("workspaceId", "parentRunId",
        "parentActivationId", "childRunId", "processId", "processVersion",
        "key", "correlationId")), names);
  }

  @Test
  void readsTheRequestsOfAHistoryRecordedBeforeTheKeys()
      throws JsonProcessingException {
    VersionRequest version = JSON.readValue(
        "{\"workspaceId\":\"w-1\",\"processId\":\"p-1\",\"version\":2}",
        VersionRequest.class);
    ConnectionRequest connection = JSON.readValue(
        "{\"workspaceId\":\"w-1\",\"connectionId\":\"c-1\"}",
        ConnectionRequest.class);

    assertEquals(new VersionRequest("w-1", "p-1", 2, null, null), version);
    assertEquals(new ConnectionRequest("w-1", "c-1", null, null), connection);
  }
}
