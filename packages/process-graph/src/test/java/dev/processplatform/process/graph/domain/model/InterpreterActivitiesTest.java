package dev.processplatform.process.graph.domain.model;

import static dev.processplatform.process.graph.domain.model.RunGraphs.field;
import static dev.processplatform.process.graph.domain.model.RunGraphs.withFields;
import static dev.processplatform.process.graph.domain.model.TestActivities.EMAIL_SEND;
import static dev.processplatform.process.graph.domain.model.TestActivities.HTTP_REQUEST;
import static dev.processplatform.process.graph.domain.model.TestActivities.block;
import static dev.processplatform.process.graph.domain.model.TestActivities.request;
import static dev.processplatform.process.graph.domain.model.TestGraphs.around;
import static dev.processplatform.process.graph.domain.model.TestGraphs.node;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * A etapa que executa uma atividade do catálogo (semântica 3, ADR 0044): o
 * formulário vem da saída da atividade, e os incidentes da atividade reabrem
 * a etapa ou a seguem sem os valores.
 */
class InterpreterActivitiesTest {

  @Test
  void theFormOfTheStepThatRunsTheActivityIsItsOutput() {
    Node stale = withFields(request("r"), field("protocolo", "text"));

    RunLevel plan = RunLevel.of(around(stale), PublishedGraphs.none(),
        Semantics.CURRENT, TestActivities.catalog());
    RunLevel workflow = RunLevel.withChildRuns(around(stale),
        PublishedGraphs.none(), Semantics.CURRENT, TestActivities.catalog());

    assertEquals(HTTP_REQUEST.resultFields(),
        plan.step("r").orElseThrow().formFields());
    assertEquals(HTTP_REQUEST.resultFields(),
        workflow.step("r").orElseThrow().formFields());
  }

  @Test
  void theOlderSemanticsKeepsTheDrawnFieldsOfThePerson() {
    Node stale = withFields(request("r"), field("protocolo", "text"));

    RunLevel second = RunLevel.of(around(stale), PublishedGraphs.none(),
        new Semantics(2), TestActivities.catalog());
    RunLevel withoutCatalog = RunLevel.of(around(stale),
        PublishedGraphs.none(), Semantics.CURRENT);

    assertEquals(List.of("protocolo"), second.step("r").orElseThrow()
        .formFields().stream().map(StepField::id).toList());
    assertEquals(List.of(), withoutCatalog.step("r").orElseThrow()
        .formFields());
  }

  @Test
  void theActivityResultKeepsTheOutputByItsNames() {
    RunDriver run = started(request("r"));

    run.apply(new RunEvent.ActivityResult("r", null,
        Map.of("status", 201.0, "body", "{}", "other", "x")));

    assertEquals(Map.of("status", 201.0, "body", "{}"), run.values("r"));
    assertEquals(RunEffect.ResolvedBy.ACTIVITY,
        run.effect(RunEffect.StepResolved.class).by());
    run.assertFinishedWith("Concluído");
  }

  @Test
  void confirmingTheEffectAsksForTheRequiredOutput() {
    RunDriver run = started(block("m", NodeKind.SEND_MESSAGE, EMAIL_SEND,
        "c-mail", "to", "\"a@b.c\"", "subject", "\"s\"", "body", "\"b\""));

    assertEquals("missing-fields",
        run.refuse(RunDriver.complete("m", Map.of())).code());
    run.apply(RunDriver.complete("m", Map.of("messageId", "msg-1")));

    assertEquals(Map.of("messageId", "msg-1"), run.values("m"));
  }

  @Test
  void retryingReopensTheStepAsANewActivation() {
    RunDriver run = started(request("r"));
    String first = run.state().tokens().get(0).id();

    run.apply(new RunEvent.Reopen("r", first));

    RunToken reopened = run.state().tokens().get(0);
    assertEquals("r", reopened.ref());
    assertNotEquals(first, reopened.id());
    assertEquals(List.of(new RunEffect.StepOpened("r", reopened.id(),
        NodeKind.AUTOMATED_TASK, "r", RunStep.Waiting.ACTIVITY)),
        run.effects());
  }

  @Test
  void skippingFollowsWithoutTheOutput() {
    RunDriver run = started(block("m", NodeKind.SEND_MESSAGE, EMAIL_SEND,
        "c-mail"));

    run.apply(new RunEvent.Skip("m", null, List.of(), " sem envio "));

    RunEffect.StepResolved resolved = run
        .effect(RunEffect.StepResolved.class);
    assertEquals(RunEffect.ResolvedBy.PERSON, resolved.by());
    assertEquals("sem envio", resolved.note());
    assertEquals(Map.of(), run.values("m"));
    run.assertFinishedWith("Concluído");
  }

  @Test
  void theActivityStepSkipsOnlyByItsSingleExit() {
    RunDriver run = started(request("r"));

    assertEquals(RunRefusal.NOTHING_TO_CHOOSE, run.refuse(
        new RunEvent.Skip("r", null, List.of(Ports.SINGLE_OUTPUT), null)));
  }

  @Test
  void anOlderVersionDoesNotReopenNorSkipTheActivityBlock() {
    RunDriver second = RunDriver.started(RunLevel.of(around(request("r")),
        PublishedGraphs.none(), new Semantics(2), TestActivities.catalog()));
    RunDriver withoutActivity = RunDriver.started(around(
        node("r", NodeKind.AUTOMATED_TASK)));

    assertEquals(RunRefusal.NOT_ACTIONABLE,
        second.refuse(new RunEvent.Reopen("r", null)));
    assertEquals(RunRefusal.NOT_ACTIONABLE,
        second.refuse(new RunEvent.Skip("r", null, List.of(), null)));
    assertEquals(RunRefusal.NOT_ACTIONABLE,
        withoutActivity.refuse(new RunEvent.Reopen("r", null)));
  }

  private static RunDriver started(Node node) {
    return RunDriver.started(RunLevel.of(around(node),
        PublishedGraphs.none(), Semantics.CURRENT, TestActivities.catalog()));
  }
}
