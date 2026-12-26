package dev.processplatform.process.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.graph.domain.model.CandidateLookup;
import dev.processplatform.process.graph.domain.model.CandidateLookup.Problem;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.RunToken;
import dev.processplatform.process.graph.domain.model.StepCandidate;
import dev.processplatform.process.graph.domain.model.StepCandidate.Kind;
import dev.processplatform.process.graph.domain.model.StepCandidates;

/** Quem receberia a tarefa, na resposta da simulação. */
class SimulationCandidatesTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private static JsonNode shown(List<CandidateLookup> candidates) {
    RunOpenStep open = new RunOpenStep("token-1", "h", NodeKind.HUMAN_TASK,
        "Conferir", List.of(), RunToken.State.PENDING, RunStep.Waiting.PERSON,
        RunStep.Resolution.COMPLETE, List.of(), false, List.of(), List.of(),
        Map.of(), null, null, RunOpenStep.Times.NONE, null, null,
        new StepCandidates(List.of()));
    return JSON
        .valueToTree(SimulationOpenStepResponse.of(open, candidates))
        .get("candidates");
  }

  private static CandidateLookup fixed(StepCandidate candidate,
      String... values) {
    return new CandidateLookup(candidate, List.of(values), null, null);
  }

  @Test
  void showsTheCandidatesInTheOrderOfTheDrawing()
      throws JsonProcessingException {
    assertEquals(JSON.readTree("""
        [{"kind":"card-assignee","id":null},{"kind":"group","id":"g-1"}]"""),
        shown(List.of(fixed(StepCandidate.CARD_ASSIGNEE),
            fixed(new StepCandidate(Kind.GROUP, "g-1"), "g-1"))));
  }

  @Test
  void showsWhatTheRunWouldAskTheDirectory() throws JsonProcessingException {
    StepCandidate manager = new StepCandidate(Kind.POSITION, "Gestor", null,
        "execucao.iniciadaPor");
    StepCandidate buyer = new StepCandidate(Kind.PERSON, null,
        "etapas.pedido.comprador", null);

    assertEquals(JSON.readTree("""
        [{"kind":"position","id":"Gestor","lookup":{"expression":null,
        "values":["Gestor"],"sameUnitAs":"p-1","problem":null}},
        {"kind":"person","id":null,
        "lookup":{"expression":"etapas.pedido.comprador","values":[],
        "sameUnitAs":null,"problem":"expression_failed"}}]"""),
        shown(List.of(
            new CandidateLookup(manager, List.of("Gestor"), "p-1", null),
            new CandidateLookup(buyer, List.of(), null,
                Problem.EXPRESSION_FAILED))));
  }

  @Test
  void theStepWithoutCandidatesShowsNoList() {
    assertTrue(shown(null).isNull());
  }
}
