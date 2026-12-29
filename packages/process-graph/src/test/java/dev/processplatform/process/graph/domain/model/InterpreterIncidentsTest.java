package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunGraphs.hours;
import static dev.processplatform.process.graph.domain.model.RunGraphs.task;
import static dev.processplatform.process.graph.domain.model.RunGraphs.timeout;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.end;
import static dev.processplatform.process.graph.domain.model.TestGraphs.graph;
import static dev.processplatform.process.graph.domain.model.TestGraphs.link;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class InterpreterIncidentsTest {

  private static final Assignee ROLE = new Assignee("role", "financeiro");

  @Test
  void theDueInOfAStepThatOpensAnIncidentOrReassignsHasNoExpiredExit() {
    Node human = node("h", NodeKind.HUMAN_TASK).with(NodeField.DUE_IN,
        hours(8));

    assertEquals(List.of(Ports.SINGLE_OUTPUT, Ports.EXPIRED),
        Ports.outputIdsOf(human.with(NodeField.ON_EXPIRY, "expired-path")));
    assertEquals(List.of(Ports.SINGLE_OUTPUT), Ports.outputIdsOf(
        human.with(NodeField.ON_EXPIRY, "open-incident")));
    assertEquals(List.of(Ports.APPROVED, Ports.REJECTED),
        Ports.outputIdsOf(node("a", NodeKind.APPROVAL)
            .with(NodeField.DUE_IN, hours(8))
            .with(NodeField.ON_EXPIRY, "reassign")));
  }

  @Test
  void readsThePolicyAndTheAssigneeOfTheReassignment() {
    RunStep reassigns = stepOf(node("h", NodeKind.HUMAN_TASK)
        .with(NodeField.DUE_IN, hours(8))
        .with(NodeField.ON_EXPIRY, "reassign")
        .with(NodeField.EXPIRY_ASSIGNEE, ROLE));
    RunStep plain = stepOf(node("h", NodeKind.HUMAN_TASK)
        .with(NodeField.DUE_IN, hours(8)));

    assertEquals(ExpiryPolicy.REASSIGN, reassigns.expiryPolicy());
    assertEquals(new StepAssignee(StepAssignee.Kind.ROLE, "financeiro"),
        reassigns.expiryAssignee());
    assertFalse(reassigns.expiresByDeadline());
    assertEquals(ExpiryPolicy.EXPIRED_PATH, plain.expiryPolicy());
    assertNull(plain.expiryAssignee());
    assertTrue(plain.expiresByDeadline());
  }

  @Test
  void anUnknownPolicyOrAStepOfAnotherKindKeepsTheExpiredPath() {
    RunStep unknown = stepOf(node("h", NodeKind.APPROVAL)
        .with(NodeField.ON_EXPIRY, "other")
        .with(NodeField.EXPIRY_ASSIGNEE, new Assignee("role", null)));
    RunStep other = stepOf(node("h", NodeKind.TASK)
        .with(NodeField.ON_EXPIRY, "open-incident")
        .with(NodeField.EXPIRY_ASSIGNEE, ROLE));

    assertEquals(ExpiryPolicy.EXPIRED_PATH, unknown.expiryPolicy());
    assertNull(unknown.expiryAssignee());
    assertEquals(ExpiryPolicy.EXPIRED_PATH, other.expiryPolicy());
    assertNull(other.expiryAssignee());
    assertEquals("open-incident", ExpiryPolicy.OPEN_INCIDENT.value());
  }

  @Test
  void theDeadlineOfAStepThatOpensAnIncidentGoesToTheTimeoutExceptionOnly() {
    Node human = node("h", NodeKind.HUMAN_TASK)
        .with(NodeField.DUE_IN, hours(8))
        .with(NodeField.ON_EXPIRY, "open-incident");

    assertEquals(RunRefusal.NO_DEADLINE, RunDriver.started(around(human))
        .refuse(new RunEvent.DeadlineReached("h", null, null)));
    RunDriver guarded = BoundaryGraphs
        .startedWithoutClocks(withTimeout(human));
    guarded.apply(new RunEvent.DeadlineReached("h", null, null));
    assertEquals(List.of("handle"), guarded.refs());
  }

  @Test
  void theDeadlineOfTheIncidentDoesNotFireTheClockOfTheBoundary() {
    RunDriver run = RunDriver.started(withTimeout(
        node("h", NodeKind.HUMAN_TASK).with(NodeField.DUE_IN, hours(8))
            .with(NodeField.ON_EXPIRY, "open-incident")));

    assertEquals(RunRefusal.NO_DEADLINE,
        run.refuse(new RunEvent.DeadlineReached("h", null, null)));
    run.apply(new RunEvent.DeadlineReached("h", null, "x"));
    assertEquals(List.of("handle"), run.refs());
  }

  @Test
  void reopensThePersonStepAsANewActivationWithoutTheMilestoneAgain() {
    Node human = node("h", NodeKind.HUMAN_TASK)
        .with(NodeField.MILESTONE, "Em análise");
    RunDriver run = RunDriver.started(around(human));
    String first = run.state().tokens().get(0).id();

    run.apply(new RunEvent.Reopen("h", first));

    RunToken reopened = run.state().tokens().get(0);
    assertEquals(1, run.state().tokens().size());
    assertEquals("h", reopened.ref());
    assertNotEquals(first, reopened.id());
    assertEquals(List.of(new RunEffect.StepOpened("h", reopened.id(),
        NodeKind.HUMAN_TASK, human.name(), RunStep.Waiting.PERSON)),
        run.effects());
    assertEquals(1, run.state().milestone().count());
  }

  @Test
  void onlyAPendingPersonStepReopensOrSkips() {
    RunDriver tasked = RunDriver.started(around(task("t")));
    RunDriver human = RunDriver.started(around(node("h",
        NodeKind.HUMAN_TASK)));

    assertEquals(RunRefusal.NOT_ACTIONABLE,
        tasked.refuse(new RunEvent.Reopen("t", null)));
    assertEquals(RunRefusal.NOT_ACTIONABLE,
        tasked.refuse(new RunEvent.Skip("t", null, List.of(), null)));
    assertEquals(RunRefusal.UNKNOWN_TOKEN,
        human.refuse(new RunEvent.Reopen("h", "token-99")));
  }

  @Test
  void aWaitingTokenIsNotReopened() {
    RunLevel plan = RunGraphs.plan(around(node("h", NodeKind.HUMAN_TASK)));
    RunState state = new RunState(RunState.Status.RUNNING,
        List.of(new RunToken("token-1", "h", RunToken.State.WAITING)), 2,
        List.of(), Map.of(), null, null);

    InterpreterResult result = new Interpreter(new ScriptedExpressions())
        .apply(plan, state, new RunEvent.Reopen("h", "token-1"));

    assertEquals(new InterpreterResult.Refused(RunRefusal.NOT_ACTIONABLE),
        result);
  }

  @Test
  void skipsTheHumanTaskWithoutTheRequiredValues() {
    Node human = RunGraphs.withFields(node("h", NodeKind.HUMAN_TASK),
        RunGraphs.required("nota", "text"));
    RunDriver run = RunDriver.started(around(human));

    run.apply(new RunEvent.Skip("h", null, List.of(), "  sem retorno  "));

    RunEffect.StepResolved resolved = run
        .effect(RunEffect.StepResolved.class);
    assertEquals(RunEffect.ResolvedBy.PERSON, resolved.by());
    assertEquals(List.of(), resolved.entries());
    assertEquals("sem retorno", resolved.note());
    assertEquals(Map.of(), run.values("h"));
    run.assertFinishedWith("Concluído");
  }

  @Test
  void theHumanTaskSkipsOnlyByItsSingleExit() {
    RunDriver run = RunDriver.started(around(node("h",
        NodeKind.HUMAN_TASK)));

    assertEquals(RunRefusal.NOTHING_TO_CHOOSE, run.refuse(
        new RunEvent.Skip("h", null, List.of(Ports.SINGLE_OUTPUT), null)));
  }

  @Test
  void skipsTheApprovalByTheChosenExitWithoutTheNoteOfTheRejection() {
    RunDriver run = RunDriver.started(verdicts());

    assertEquals(RunRefusal.ONE_EXIT_ONLY,
        run.refuse(new RunEvent.Skip("a", null, List.of(), null)));
    assertEquals(RunRefusal.INVALID_EXIT, run.refuse(
        new RunEvent.Skip("a", null, List.of(Ports.EXPIRED), null)));
    run.apply(new RunEvent.Skip("a", null, List.of(Ports.REJECTED), null));

    assertEquals(List.of("no"), run.refs());
    assertEquals("Rejeitado", run.state().data().get("a").exit());
  }

  @Test
  void findsTheStepOfAnAddressAlsoInsideASubprocess() {
    RunLevel plan = RunGraphs.plan(around(RunGraphs.subprocess("sp",
        around(task("t")))));

    assertEquals("t", plan.stepAt("sp/t").orElseThrow().id());
    assertEquals("sp", plan.stepAt("sp").orElseThrow().id());
    assertEquals(Optional.empty(), plan.stepAt("missing"));
    assertEquals(Optional.empty(), plan.stepAt("missing/t"));
  }

  private static RunStep stepOf(Node node) {
    return RunGraphs.plan(around(node)).step(node.id()).orElseThrow();
  }

  private static Graph withTimeout(Node human) {
    List<Node> nodes = new ArrayList<>(around(human).nodes());
    List<Edge> edges = new ArrayList<>(around(human).edges());
    nodes.add(timeout("x", human.id(), hours(1)));
    nodes.add(task("handle"));
    edges.add(link("x", "handle"));
    edges.add(link("handle", "e"));
    return graph(nodes, edges);
  }

  /**
   * A aprovação {@code a}, com o aprovado em {@code yes} e o rejeitado em
   * {@code no}.
   */
  private static Graph verdicts() {
    return graph(
        List.of(node("s", NodeKind.START), node("a", NodeKind.APPROVAL),
            task("yes"), task("no"), end("e")),
        List.of(link("s", "a"), link("a", Ports.APPROVED, "yes"),
            link("a", Ports.REJECTED, "no"), link("yes", "e"),
            link("no", "e")));
  }
}
