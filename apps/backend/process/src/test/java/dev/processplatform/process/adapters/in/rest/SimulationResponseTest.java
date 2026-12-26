package dev.processplatform.process.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.Duration;
import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunKeyOwner;
import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.RunTimer;
import dev.processplatform.process.graph.domain.model.RunToken;
import dev.processplatform.process.graph.domain.model.StepField;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

@QuarkusTest
class SimulationResponseTest {

  @Inject
  ObjectMapper json;

  /**
   * WHY: o Jackson só escreve o {@code type} quando o tipo declarado da lista
   * é a interface; por isso os efeitos passam pela resposta, como na rota, e
   * não por uma lista solta.
   */
  @Test
  void writesEachEffectWithItsTypeInKebabCase() {
    List<RunEffect> effects = List.of(new RunEffect.ProcessStarted(),
        new RunEffect.StepOpened("a", "token-1", NodeKind.HUMAN_TASK,
            "Pedido", RunStep.Waiting.PERSON),
        new RunEffect.StepResolved("a", "Pedido", RunEffect.ResolvedBy.PERSON,
            List.of(new RunEffect.ExitTaken("out", "Seguir", null)),
            List.of(new RunEffect.Entry("Valor", "1500")), "ok"),
        new RunEffect.DecisionTaken("d", "Valor alto?",
            List.of(new RunEffect.ExitTaken("sim", "Sim", "valor > 1000")),
            false),
        new RunEffect.DecisionLeftToPerson("d2", "Região",
            "Nenhuma condição foi atendida."),
        new RunEffect.ExceptionRaised("a", "Pedido", "x", "Erro", true,
            "fora do ar"),
        new RunEffect.SubprocessEntered("p", "Pagamento",
            Map.of("valor", 1500.0)),
        new RunEffect.SubprocessFinished("p", "Pagamento",
            Map.of("aprovado", true, "total", 12.5)),
        new RunEffect.MilestoneReached("a", "Pedido", "Em aprovação"),
        new RunEffect.PathEnded("e", "Fim", RunStep.Outcome.COMPLETED),
        new RunEffect.ProcessFinished(RunStep.Outcome.DEAD_END),
        new RunEffect.NodeProblem("a", "Pedido", "invalid-value",
            "Valor inválido."),
        new RunEffect.LoopPassed("l", "Refazer", 3, 2, true),
        new RunEffect.CycleStopped("m", "Voltar", "token-1", 100));

    SimulationResponse response = new SimulationResponse("running", false,
        null, 0, effects.stream().map(SimulationEffectResponse::of).toList(),
        List.of(), Map.of(), List.of(), Map.of(),
        Map.of("l", new SimulationResponse.Progress(1, 2)), List.of(),
        List.of());

    JsonNode trail = json.valueToTree(response).get("trail");

    assertEquals(List.of("process-started", "step-opened", "step-resolved",
        "decision-taken", "decision-left-to-person", "exception-raised",
        "subprocess-entered", "subprocess-finished", "milestone-reached",
        "path-ended", "process-finished", "node-problem", "loop-passed",
        "cycle-stopped"),
        trail.findValuesAsText("type"));
    assertEquals(3, trail.get(12).get("pass").asInt());
    assertEquals(2, trail.get(12).get("maxPasses").asInt());
    assertTrue(trail.get(12).get("exhausted").asBoolean());
    assertEquals("token-1", trail.get(13).get("token").asText());
    assertEquals(100, trail.get(13).get("maxPasses").asInt());
    assertEquals(2, json.valueToTree(response).get("progress").get("l")
        .get("total").asInt());
    assertEquals("human-task", trail.get(1).get("kind").asText());
    assertEquals("person", trail.get(1).get("waiting").asText());
    assertEquals("person", trail.get(2).get("by").asText());
    assertTrue(trail.get(2).get("exits").get(0).get("condition").isNull());
    assertEquals("1500", trail.get(2).get("entries").get(0).get("text")
        .asText());
    assertFalse(trail.get(3).get("byDefault").asBoolean());
    assertEquals("Concluído",
        trail.get(9).get("outcome").get("label").asText());
    assertEquals("other", trail.get(10).get("outcome").get("kind").asText());
  }

  @Test
  void writesTheErrorEffectsWithTheCodeAndTheOrigin() {
    List<RunEffect> effects = List.of(
        new RunEffect.ErrorThrown("sp/x", "Falhou", "NO_STOCK", "SemEstoque",
            RunEffect.ErrorOrigin.EVENT),
        new RunEffect.ErrorCaught("sp", "Pedido", "b", "Sem estoque",
            "NO_STOCK"),
        new RunEffect.ErrorUnresolved("a", "Cobrar", "token-2", null,
            "Outro", RunEffect.ErrorOrigin.ACTIVITY),
        new RunEffect.ErrorPropagated("NO_STOCK", "SemEstoque",
            Map.of("valor", 10.0)));

    JsonNode trail = json.valueToTree(effects.stream()
        .map(SimulationEffectResponse::of)
        .toArray(SimulationEffectResponse[]::new));

    assertEquals(List.of("error-thrown", "error-caught", "error-unresolved",
        "error-propagated"), trail.findValuesAsText("type"));
    assertEquals("event", trail.get(0).get("origin").asText());
    assertEquals("b", trail.get(1).get("exception").asText());
    assertEquals("activity", trail.get(2).get("origin").asText());
    assertTrue(trail.get(2).get("errorCode").isNull());
    assertEquals(10, trail.get(3).get("values").get("valor").asLong());
  }

  /** O motivo já vai no problema da etapa, que sai antes na trilha. */
  @Test
  void theScriptThatStoppedIsAnErrorThatNobodyCaught() {
    JsonNode stopped = json.valueToTree(SimulationEffectResponse
        .of(new RunEffect.ScriptStopped("c", "Calcular", "token-1",
            "script_error", "A expressão divide por zero.")));

    assertEquals("error-unresolved", stopped.get("type").asText());
    assertEquals("token-1", stopped.get("token").asText());
    assertEquals("script_error", stopped.get("errorCode").asText());
    assertEquals("activity", stopped.get("origin").asText());
  }

  @Test
  void writesWholeNumbersWithoutTheDecimalPart() {
    JsonNode entered = json.valueToTree(SimulationEffectResponse
        .of(new RunEffect.SubprocessEntered("p", "Pagamento",
            Map.of("valor", 1500.0, "taxa", 12.5))));

    assertTrue(entered.get("inputs").get("valor").isIntegralNumber());
    assertEquals(1500, entered.get("inputs").get("valor").asLong());
    assertFalse(entered.get("inputs").get("taxa").isIntegralNumber());
  }

  @Test
  void writesTheOpenStepWithTheFieldsDeadlinesAndExceptions() {
    RunOpenStep open = new RunOpenStep("token-2", "pay/aprovacao",
        NodeKind.APPROVAL, "Aprovação", List.of("Pagamento"),
        RunToken.State.PENDING, RunStep.Waiting.PERSON,
        RunStep.Resolution.CHOOSE,
        List.of(new RunOpenStep.Choice("approved", "Aprovado")), false,
        List.of(
            new RunStep.Boundary("x", "Tempo esgotado", "timeout", true,
                new Duration(2, "days"), "fim"),
            new RunStep.Boundary("y", "Erro", "error", false, null, null)),
        List.of(
            new StepField("f-motivo", "Motivo", "text", false, null,
                "motivo", null),
            new StepField("f-tipo", "Tipo", "choice", true,
                List.of("A", "B"), "tipo", null)
                .withVisibleWhen("has(formulario.motivo)")),
        Map.of("f-motivo", "Compra acima de 1000"), "Diretoria",
        new RunOpenStep.Times(new Duration(8, "hours"), null, null, null));

    JsonNode shown = json
        .valueToTree(SimulationOpenStepResponse.of(open, null));

    assertEquals("pending", shown.get("state").asText());
    assertEquals("person", shown.get("waiting").asText());
    assertEquals("choose", shown.get("resolution").asText());
    assertEquals("Pagamento", shown.get("within").get(0).asText());
    assertEquals(2, shown.get("exceptions").get(0).get("timeout").get("amount")
        .asLong());
    assertEquals("days", shown.get("exceptions").get(0).get("timeout")
        .get("unit").asText());
    assertTrue(shown.get("exceptions").get(1).get("timeout").isNull());
    assertFalse(shown.get("fields").get(0).has("options"));
    assertEquals("B", shown.get("fields").get(1).get("options").get(1)
        .asText());
    assertEquals("motivo", shown.get("fields").get(0).get("key").asText());
    assertFalse(shown.get("fields").get(0).has("visibleWhen"));
    assertEquals("has(formulario.motivo)",
        shown.get("fields").get(1).get("visibleWhen").asText());
    assertEquals("Compra acima de 1000",
        shown.get("initialValues").get("f-motivo").asText());
    assertEquals(8, shown.get("times").get("dueIn").get("amount").asLong());
    assertTrue(shown.get("times").get("deadline").isNull());
    assertTrue(shown.get("times").has("until"));
  }

  @Test
  void writesTheScopeAndJunctionTokensWithoutAnAction() {
    RunOpenStep scope = new RunOpenStep("token-3", "pay", NodeKind.SUBPROCESS,
        "Pagamento", List.of(), RunToken.State.SCOPE, null, null, List.of(),
        false, List.of(), List.of(), Map.of(), null,
        new RunOpenStep.Times(null, null, null, null));

    JsonNode shown = json
        .valueToTree(SimulationOpenStepResponse.of(scope, null));

    assertEquals("scope", shown.get("state").asText());
    assertTrue(shown.get("waiting").isNull());
    assertTrue(shown.get("resolution").isNull());
    assertTrue(shown.get("role").isNull());
  }
  @Test
  void writesEveryEffectOfAnEscalation() {
    List<RunEffect> effects = List.of(
        new RunEffect.EscalationThrown("x", "Avisar", "LATE", "Atraso",
            RunEffect.EscalationOrigin.EVENT),
        new RunEffect.EscalationCaught("sp", "Cobrar", "b", "Atrasou",
            "LATE", false),
        new RunEffect.EscalationUnresolved("x", "Avisar", null, "Outro",
            RunEffect.EscalationOrigin.CHILD),
        new RunEffect.EscalationPropagated("LATE", "Atraso",
            Map.of("valor", 10.0)));

    JsonNode trail = json.valueToTree(effects.stream()
        .map(SimulationEffectResponse::of)
        .toArray(SimulationEffectResponse[]::new));

    assertEquals(List.of("escalation-thrown", "escalation-caught",
        "escalation-unresolved", "escalation-propagated"),
        trail.findValuesAsText("type"));
    assertEquals("event", trail.get(0).get("origin").asText());
    assertFalse(trail.get(1).get("interrupting").asBoolean());
    assertEquals("child", trail.get(2).get("origin").asText());
    assertEquals(10, trail.get(3).get("values").get("valor").asLong());
  }

  @Test
  void writesEveryEffectOfASignal() {
    List<RunEffect> effects = List.of(
        new RunEffect.SignalThrown("x", "Avisar", "parada.geral",
            Map.of("motivo", "prazo")),
        new RunEffect.SignalCaught("sp", "Cobrar", "b", "Parou",
            "parada.geral", true),
        new RunEffect.SubscriptionOpened("w", "token-1", null),
        new RunEffect.SubscriptionClosed("w", "token-1", "parada.geral"));

    JsonNode trail = json.valueToTree(effects.stream()
        .map(SimulationEffectResponse::of)
        .toArray(SimulationEffectResponse[]::new));

    assertEquals(List.of("signal-thrown", "signal-caught",
        "subscription-opened", "subscription-closed"),
        trail.findValuesAsText("type"));
    assertEquals("prazo", trail.get(0).get("values").get("motivo").asText());
    assertTrue(trail.get(1).get("interrupting").asBoolean());
    assertTrue(trail.get(2).get("signalName").isNull());
    assertEquals("token-1", trail.get(3).get("token").asText());
  }

  @Test
  void writesEveryEffectOfTheCorrelationWithNamesOnly() {
    List<RunEffect> effects = List.of(
        new RunEffect.CorrelationUpdated("m", "Enviar", "pedido.recebido",
            RunKeyOwner.RUN, "key-pedido", "Pedido",
            RunEffect.KeyOrigin.SENT),
        new RunEffect.CorrelationMismatched("m", "Enviar", "pedido.recebido",
            List.of("Pedido")),
        new RunEffect.CorrelationNotEvaluated("r", "Receber", "pedido.pago",
            List.of("Número")));

    JsonNode trail = json.valueToTree(effects.stream()
        .map(SimulationEffectResponse::of)
        .toArray(SimulationEffectResponse[]::new));

    assertEquals(
        List.of("correlation-updated", "correlation-mismatched",
            "correlation-not-evaluated"),
        trail.findValuesAsText("type"));
    assertEquals("Pedido", trail.get(0).get("keyName").asText());
    assertEquals("sent", trail.get(0).get("origin").asText());
    assertEquals("Pedido", trail.get(1).get("keys").get(0).asText());
    assertEquals("Número", trail.get(2).get("properties").get(0).asText());
  }

  @Test
  void writesTheKeyThatTheDataOfTheProcessChangedWithoutAStep() {
    RunEffect ofTheRun = new RunEffect.CorrelationUpdated(null, null, null,
        RunKeyOwner.RUN, "key-pedido", "Pedido", RunEffect.KeyOrigin.CONTEXT);

    JsonNode written = json
        .valueToTree(SimulationEffectResponse.of(ofTheRun));

    assertEquals("correlation-updated", written.get("type").asText());
    assertEquals("context", written.get("origin").asText());
    assertEquals("Pedido", written.get("keyName").asText());
    assertTrue(written.get("step").isNull());
    assertTrue(written.get("messageName").isNull());
  }

  @Test
  void writesTheValueOfAKeyWithTheStepOfTheCalledVersion() {
    RunKeyValue filled = new RunKeyValue(RunKeyOwner.RUN, "key-pedido",
        Map.of("prop-numero", 7.0), List.of());
    RunKeyValue ofTheChild = new RunKeyValue(
        new RunKeyOwner(RunKeyOwner.Kind.RUN, "sp"), "key-pedido", Map.of(),
        List.of("Número"));

    JsonNode values = json.valueToTree(List.of(
        SimulationResponse.CorrelationValue.of(filled),
        SimulationResponse.CorrelationValue.of(ofTheChild)));

    assertTrue(values.get(0).get("step").isNull());
    assertEquals("7",
        values.get(0).get("values").get("prop-numero").toString());
    assertEquals("sp", values.get(1).get("step").asText());
    assertEquals("Número", values.get(1).get("failed").get(0).asText());
  }

  @Test
  void writesEveryEffectOfAMessage() {
    List<RunEffect> effects = List.of(
        new RunEffect.MessageSent("m", "Enviar", "pedido.recebido",
            Map.of("numero", 7.0)),
        new RunEffect.MessageCaught("a", "token-1", "Cobrar", "b", "Desistiu",
            "pedido.cancelado", true, List.of("token-1")),
        new RunEffect.MessageMismatched("r", "Receber", "pedido.recebido",
            List.of("numero")),
        new RunEffect.MessageWaitOpened("r", "token-2", null,
            "pedido.recebido"),
        new RunEffect.MessageWaitClosed("a", "token-1", "b",
            "pedido.cancelado"));

    JsonNode trail = json.valueToTree(effects.stream()
        .map(SimulationEffectResponse::of)
        .toArray(SimulationEffectResponse[]::new));

    assertEquals(
        List.of("message-sent", "message-caught", "message-mismatched",
            "message-wait-opened", "message-wait-closed"),
        trail.findValuesAsText("type"));
    assertEquals(7, trail.get(0).get("values").get("numero").asInt());
    assertEquals("token-1",
        trail.get(1).get("cancelledActivities").get(0).asText());
    assertEquals("numero", trail.get(2).get("fields").get(0).asText());
    assertTrue(trail.get(3).get("exception").isNull());
    assertEquals("b", trail.get(4).get("exception").asText());
  }

  @Test
  void writesEveryEffectOfTheClockOfABoundary() {
    List<RunEffect> effects = List.of(
        new RunEffect.BoundaryTimerArmed("a", "token-1", "b", "Prazo",
            new RunTimer(null, "PT1H")),
        new RunEffect.BoundaryTimerArmed("a", "token-1", "c", "Data",
            new RunTimer("2026-12-25T10:00Z", null)),
        new RunEffect.BoundaryTimerCarried("a", "token-2", "b", "token-1"),
        new RunEffect.BoundaryTriggered("a", "token-2", "Cobrar", "b",
            "Prazo", EventDefinition.Type.TIMER, true, List.of("token-2"),
            3));

    JsonNode trail = json.valueToTree(effects.stream()
        .map(SimulationEffectResponse::of)
        .toArray(SimulationEffectResponse[]::new));

    assertEquals(
        List.of("boundary-timer-armed", "boundary-timer-armed",
            "boundary-timer-carried", "boundary-triggered"),
        trail.findValuesAsText("type"));
    assertEquals("PT1H", trail.get(0).get("timeDuration").asText());
    assertTrue(trail.get(0).get("timeDate").isNull());
    assertEquals("2026-12-25T10:00Z", trail.get(1).get("timeDate").asText());
    assertEquals("token-1", trail.get(2).get("previousToken").asText());
    assertEquals("timer", trail.get(3).get("trigger").asText());
    assertTrue(trail.get(3).get("interrupting").asBoolean());
    assertEquals("token-2",
        trail.get(3).get("cancelledActivities").get(0).asText());
    assertEquals(3, trail.get(3).get("cancelledItems").asInt());
    assertTrue(trail.get(3).get("occurrence").isNull());
  }

  @Test
  void writesTheNumberOfTheOccurrenceOfACycle() {
    List<RunEffect> effects = List.of(
        new RunEffect.BoundaryTriggered("a", "token-1", "Cobrar", "b",
            "Aviso", EventDefinition.Type.TIMER, false, List.of(), 0, 1),
        new RunEffect.BoundaryTimerArmed("a", "token-1", "b", "Aviso",
            new RunTimer(null, null, "R3/PT1H", 2, null)));

    JsonNode trail = json.valueToTree(effects.stream()
        .map(SimulationEffectResponse::of)
        .toArray(SimulationEffectResponse[]::new));

    assertEquals(1, trail.get(0).get("occurrence").asInt());
    assertEquals(2, trail.get(1).get("occurrence").asInt());
    assertEquals("R3/PT1H", trail.get(1).get("timeCycle").asText());
    assertTrue(trail.get(1).get("timeDuration").isNull());
  }

  @Test
  void writesWhatATerminateEndClosedInItsLevel() {
    List<RunEffect> effects = List.of(
        new RunEffect.ScopeTerminated(null, "x", "Encerrar tudo",
            List.of("token-2"), 3, 2, 1),
        new RunEffect.ScopeTerminated("sp", "sp/x", "Encerrar", List.of(), 0,
            0, 0));

    JsonNode trail = json.valueToTree(effects.stream()
        .map(SimulationEffectResponse::of)
        .toArray(SimulationEffectResponse[]::new));

    assertEquals(List.of("scope-terminated", "scope-terminated"),
        trail.findValuesAsText("type"));
    JsonNode ofTheRun = trail.get(0);
    assertTrue(ofTheRun.get("scope").isNull());
    assertEquals("x", ofTheRun.get("step").asText());
    assertEquals("Encerrar tudo", ofTheRun.get("name").asText());
    assertEquals("token-2",
        ofTheRun.get("cancelledActivities").get(0).asText());
    assertEquals(3, ofTheRun.get("cancelledSteps").asInt());
    assertEquals(2, ofTheRun.get("cancelledItems").asInt());
    assertEquals(1, ofTheRun.get("droppedArrivals").asInt());
    assertEquals("sp", trail.get(1).get("scope").asText());
  }

  @Test
  void writesTheStartOnlyWhenItWasChosen() throws JsonProcessingException {
    JsonNode started = json.valueToTree(new SimulationEffectResponse[]{
        SimulationEffectResponse.of(new RunEffect.ProcessStarted()),
        SimulationEffectResponse.of(new RunEffect.ProcessStarted("sm",
            "Pedido recebido", EventDefinition.Type.MESSAGE,
            "pedido.recebido"))});

    assertEquals(json.readTree("{\"type\":\"process-started\"}"),
        started.get(0));
    assertEquals(
        json.readTree("{\"type\":\"process-started\",\"step\":\"sm\","
            + "\"name\":\"Pedido recebido\",\"trigger\":\"message\","
            + "\"eventName\":\"pedido.recebido\"}"),
        started.get(1));
  }

  @Test
  void writesTheEventThatDecidedAndTheWaitsThatLost()
      throws JsonProcessingException {
    JsonNode decided = json.valueToTree(new SimulationEffectResponse[]{
        SimulationEffectResponse.of(new RunEffect.EventRaceDecided("gw",
            "Resposta ou prazo?", "o", "Resposta", "token-2",
            List.of(new RunEffect.LostWait("clk", "token-1", "Prazo"))))});

    assertEquals(
        json.readTree("[{\"type\":\"event-race-decided\",\"step\":\"gw\","
            + "\"name\":\"Resposta ou prazo?\",\"winner\":\"o\","
            + "\"winnerName\":\"Resposta\",\"token\":\"token-2\","
            + "\"lost\":[{\"step\":\"clk\",\"token\":\"token-1\","
            + "\"name\":\"Prazo\"}]}]"),
        decided);
  }

  @Test
  void writesTheTimeThatAStepOfTheFlowWaitsFor() {
    JsonNode duration = timerOf(new RunTimer(null, "PT1H"));
    JsonNode cycle = timerOf(RunTimer.every("R/P1D"));

    assertEquals("PT1H", duration.get("timeDuration").asText());
    assertTrue(duration.get("timeDate").isNull());
    assertTrue(duration.get("timeCycle").isNull());
    assertEquals("R/P1D", cycle.get("timeCycle").asText());
    assertTrue(timerOf(null).isNull());
  }

  private JsonNode timerOf(RunTimer timer) {
    return json.valueToTree(SimulationOpenStepResponse.Times.of(
        new RunOpenStep.Times(null, null, null, null, timer))).get("timer");
  }

  @Test
  void saysWhenAPersonRaisedTheBoundary() {
    JsonNode raised = json.valueToTree(SimulationEffectResponse
        .of(new RunEffect.ExceptionRaised("a", "Pedido", "x", "Erro", true,
            "fora do ar", RunEffect.ResolvedBy.PERSON)));
    JsonNode expired = json.valueToTree(SimulationEffectResponse
        .of(new RunEffect.ExceptionRaised("a", "Pedido", "x", "Erro", true,
            null)));

    assertEquals("person", raised.get("origin").asText());
    assertEquals("fora do ar", raised.get("note").asText());
    assertTrue(expired.get("origin").isNull());
  }

  @Test
  void writesTheClocksOfTheBoundariesOfAnOpenStep() {
    RunOpenStep open = new RunOpenStep("token-1", "a", NodeKind.TASK, "Cobrar",
        List.of(), RunToken.State.PENDING, RunStep.Waiting.PERSON,
        RunStep.Resolution.COMPLETE, List.of(), false, List.of(), List.of(),
        Map.of(), null, null, RunOpenStep.Times.NONE, null, null, null, null,
        List.of(
            new RunOpenStep.BoundaryTimer("b", "Prazo", false,
                new RunTimer(null, "PT1H")),
            new RunOpenStep.BoundaryTimer("c", "Aviso", false,
                RunTimer.every("R/P1D"))));

    JsonNode clocks = json
        .valueToTree(SimulationOpenStepResponse.of(open, null))
        .get("boundaryTimers");
    JsonNode clock = clocks.get(0);

    assertEquals("b", clock.get("id").asText());
    assertEquals("Prazo", clock.get("name").asText());
    assertFalse(clock.get("interrupting").asBoolean());
    assertEquals("PT1H", clock.get("timeDuration").asText());
    assertTrue(clock.get("timeDate").isNull());
    assertTrue(clock.get("occurrence").isNull());
    assertEquals("R/P1D", clocks.get(1).get("timeCycle").asText());
    assertEquals(1, clocks.get(1).get("occurrence").asInt());
  }
}
